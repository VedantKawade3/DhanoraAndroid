// Run from the Android root with a production build of the web checkout as the argument.
import { execFileSync, spawn, spawnSync } from 'node:child_process'
import { randomBytes } from 'node:crypto'
import { copyFileSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs'
import { createServer } from 'node:net'
import { setTimeout as delay } from 'node:timers/promises'
import { pathToFileURL } from 'node:url'
import { tmpdir } from 'node:os'
import { join, resolve } from 'node:path'

if (!process.argv[2] || !process.env.JAVA_HOME) throw new Error('Supply the web checkout path and set JAVA_HOME.')
const web = resolve(process.argv[2])
const android = process.cwd()

const flags = process.argv.slice(3)
const deviceFlag = flags.indexOf('--emulator')
const emulator = deviceFlag < 0 ? undefined : flags.splice(deviceFlag, 2)[1]
const protocol = flags.includes('--protocol')
const liveVision = flags.includes('--live-vision')
const headless = flags.includes('--emulator-headless')
if (headless && !emulator) throw new Error('--emulator-headless requires --emulator emulator-PORT.')
if (deviceFlag >= 0 && (!liveVision || !/^emulator-\d+$/.test(emulator))) {
  throw new Error('Use --live-vision --emulator emulator-PORT on a disposable Android emulator.')
}
if (protocol && liveVision || flags.some(f => !['--protocol', '--live-vision', '--portable', '--emulator-headless'].includes(f))) {
  throw new Error('Choose at most one of --protocol and --live-vision. Optionally add --portable.')
}
const temp = mkdtempSync(join(tmpdir(), 'dhanora-connected-'))
const cert = join(temp, 'loopback.pem')
const key = join(temp, 'loopback.key')
const trust = join(temp, 'truststore')
const init = join(temp, 'connected.gradle')
const token = randomBytes(32).toString('hex')
const sandboxAdmin = randomBytes(32).toString('hex')
let fixture
let server
try {
  // A software emulator may run its guest clock behind the host. Where
  // OpenSSL supports it, allow for that skew on the throwaway certificate.
  // The hostname, one-day expiry and per-test trust store still apply.
  const skew = []
  if (emulator) {
    const help = spawnSync('openssl', ['req', '-help'], { encoding: 'utf8' })
    if ((help.stdout + help.stderr).includes('-not_before')) {
      const start = new Date(Date.now() - 2 * 60 * 60 * 1000)
      skew.push('-not_before', start.toISOString().replace(/\D/g, '').slice(0, 14) + 'Z')
    }
  }
  execFileSync(
    'openssl',
    [
      'req',
      '-x509',
      '-newkey',
      'rsa:2048',
      '-nodes',
      '-days',
      '1',
      ...skew,
      '-subj',
      '/CN=localhost',
      '-addext',
      'subjectAltName=IP:127.0.0.1',
      '-keyout',
      key,
      '-out',
      cert
    ],
    { stdio: 'ignore' }
  )
  copyFileSync(join(process.env.JAVA_HOME, 'lib/security/cacerts'), trust)
  execFileSync(
    join(process.env.JAVA_HOME, 'bin/keytool'),
    [
      '-importcert',
      '-noprompt',
      '-alias',
      'dhanora-loopback',
      '-file',
      cert,
      '-keystore',
      trust,
      '-storepass',
      'changeit'
    ],
    { stdio: 'ignore' }
  )
  writeFileSync(
    init,
    `allprojects {
    tasks.withType(Test).configureEach {
      systemProperty 'javax.net.ssl.trustStore', System.getenv('DHANORA_TEST_TRUSTSTORE')
      outputs.upToDateWhen { false }
    }
  }`
  )
  const probe = createServer()
  await new Promise((resolve) => probe.listen(0, '127.0.0.1', resolve))
  const port = probe.address().port
  await new Promise((resolve) => probe.close(resolve))
  const origin = 'https://127.0.0.1:' + port
  const live = liveVision ? await import(pathToFileURL(join(web, 'scripts/vision/live.mjs'))) : null
  const connection = await live?.localModel()
  let model = connection?.model || ''
  const report = join(temp, 'android.json')
  const scan = join(temp, 'scan.png')
  if (live) writeFileSync(scan, live.changedOrderPng())
  if (protocol) {
    const helpers = await import(pathToFileURL(join(web, 'scripts/vision/protocol.mjs')))
    fixture = await helpers.startProtocolFixture()
    model = helpers.fixtureModel
    console.log('Testing a fixed vision response. No model weights loaded.')
  }
  Object.assign(process.env, {
    DATABASE_URL: '',
    VERCEL: '',
    DHANORA_TEST_DATE: '2026-12-07',
    DHANORA_SANDBOX_TOKEN: token,
    DHANORA_ADMIN_TOKEN: sandboxAdmin,
    DHANORA_DB: join(temp, 'ledger.sqlite'),
    DHANORA_VISION_MODEL: model,
    DHANORA_EXTERNAL_INFERENCE: '0',
    DHANORA_CHAT_MODEL: '',
    DHANORA_MODEL_KEY: liveVision ? process.env.DHANORA_MODEL_KEY || '' : '',
    DHANORA_WEB_ORIGIN: origin,
    DHANORA_DEFER_PAYMENT: '0',
    DHANORA_VISION_BASE_URL: fixture?.url || connection?.url || ''
  })
  server = spawn(
    process.env.PYTHON || 'python',
    [
      '-m',
      'uvicorn',
      'api.index:app',
      '--host',
      '127.0.0.1',
      '--port',
      String(port),
      '--ssl-certfile',
      cert,
      '--ssl-keyfile',
      key
    ],
    { cwd: web, stdio: 'inherit' }
  )
  for (let i = 0; i < 180; i++) {
    try {
      execFileSync('curl', ['-fsS', '--max-time', '5', '--cacert', cert, origin + '/'], { stdio: 'ignore' })
      break
    } catch (error) {
      if (i === 179 || server.exitCode !== null || error.status !== 7) throw new Error('Python HTTPS startup failed')
      await delay(150)
    }
  }
  const gradle = process.env.GRADLE_BIN || 'sh'
  const args = process.env.GRADLE_BIN ? [] : [join(android, 'gradlew')]
  if (flags.includes('--portable')) args.push('-PdhanoraPortable=true')
  const capture = live && !flags.includes('--portable') && !emulator
  args.push('--no-configuration-cache')
  if (emulator) args.push(':app:assembleDebug', ':app:assembleDebugAndroidTest')
  else {
    args.push('-I', init, ':app:testDebugUnitTest')
    if (model) args.push('--tests', '*.VisionBoundaryTest')
  }
  // Neither a model key nor deployment credentials belong in the test process.
  const env = Object.fromEntries(Object.entries(process.env).filter(([key]) =>
    !key.startsWith('DHANORA_') && !['DATABASE_URL', 'TEST_DATABASE_URL', 'CRON_SECRET'].includes(key)))
  const child = spawn(gradle, args, {
    cwd: android,
    stdio: 'inherit',
    env: emulator ? env : {
      ...env,
      DHANORA_TEST_VISION_MODEL: model,
      DHANORA_TEST_HTTPS_ORIGIN: origin,
      DHANORA_TEST_TOKEN: token,
      DHANORA_TEST_TRUSTSTORE: trust,
      DHANORA_TEST_VISION_REPORT: report,
      // Only the regular payment regression needs to pause its own temporary shop.
      ...(!model && { DHANORA_ADMIN_TOKEN: sandboxAdmin }),
      ...(live && { DHANORA_TEST_SCAN: scan }),
      ...(capture && { DHANORA_TEST_VISION_CAPTURE_DIR: temp }),
      DHANORA_TEST_ORDER_PDF: join(web, 'scripts/fixtures/alternate-order.pdf')
    }
  })
  const code = await new Promise((resolve, reject) => child.once('error', reject).once('exit', resolve))
  if (code !== 0) throw new Error('Android connected test failed.')
  if (emulator) {
    const { verifyEmulator } = await import('./vision-emulator.mjs')
    await verifyEmulator(emulator, { origin, token, model, port, cert, pdf: live.orderPdf, scan, report, temp, headless })
  }
  fixture?.assertUsed()
  if (model) {
    // Reading a new report also rejects a skipped or cached Gradle test.
    const cases = JSON.parse(readFileSync(report, 'utf8'))
    if (live) {
      live.verifyEvidence(cases, model)
      const output = process.env.DHANORA_PROOF_DIR || 'app/build/vision'
      mkdirSync(output, { recursive: true })
      if (process.env.DHANORA_PROOF_DIR) {
        const { reopenAndroidBills } = await import(pathToFileURL(join(web, 'scripts/vision/browser.mjs')))
        const seen = await reopenAndroidBills({ origin, token, certificate: readFileSync(cert), cases })
        writeFileSync(join(output, emulator ? 'emulator-sync.json' : 'android-sync.json'), JSON.stringify(seen))
      }
      copyFileSync(report, join(output, emulator ? 'emulator.json' : 'android.json'))
      if (emulator) copyFileSync(join(temp, 'emulator-device.json'), join(output, 'emulator-device.json'))
      if ((emulator && !headless) || capture) {
        for (const label of ['pdf', 'scan']) {
          const name = (emulator ? 'emulator-' : 'android-') + label + '.png'
          copyFileSync(join(temp, name), join(output, name))
        }
      }
    }
  }
} finally {
  await fixture?.close()
  if (server && server.exitCode === null) {
    const done = new Promise((resolve) => server.once('exit', resolve))
    server.kill()
    await done
  }
  rmSync(temp, { recursive: true, force: true })
}
