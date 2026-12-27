// Run from the Android root with a production build of the web checkout as the argument.
import { execFileSync, spawn } from 'node:child_process'
import { randomBytes } from 'node:crypto'
import { copyFileSync, mkdtempSync, rmSync, writeFileSync } from 'node:fs'
import { createServer } from 'node:net'
import { setTimeout as delay } from 'node:timers/promises'
import { pathToFileURL } from 'node:url'
import { tmpdir } from 'node:os'
import { join, resolve } from 'node:path'

if (!process.argv[2] || !process.env.JAVA_HOME) throw new Error('Supply the web checkout path and set JAVA_HOME.')
const web = resolve(process.argv[2])
const android = process.cwd()

const flags = process.argv.slice(3)
const protocol = flags.includes('--protocol')
const liveVision = flags.includes('--live-vision')
if (protocol && liveVision || flags.some(f => !['--protocol', '--live-vision', '--portable'].includes(f))) {
  throw new Error('Choose at most one of --protocol and --live-vision. Optionally add --portable.')
}
const temp = mkdtempSync(join(tmpdir(), 'dhanora-connected-'))
const cert = join(temp, 'loopback.pem')
const key = join(temp, 'loopback.key')
const trust = join(temp, 'truststore')
const init = join(temp, 'connected.gradle')
const token = randomBytes(32).toString('hex')
let fixture
let server
try {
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
  let model = liveVision ? 'SmolVLM2-2.2B-Instruct' : ''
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
    DHANORA_ADMIN_TOKEN: randomBytes(32).toString('hex'),
    DHANORA_DB: join(temp, 'ledger.sqlite'),
    DHANORA_VISION_MODEL: model,
    DHANORA_EXTERNAL_INFERENCE: '0',
    DHANORA_CHAT_MODEL: '',
    DHANORA_MODEL_KEY: liveVision ? process.env.DHANORA_MODEL_KEY || '' : '',
    DHANORA_WEB_ORIGIN: origin,
    DHANORA_DEFER_PAYMENT: '0',
    DHANORA_VISION_BASE_URL: fixture?.url || 'http://127.0.0.1:11434/v1'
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
  args.push('--no-configuration-cache', '-I', init, ':app:testDebugUnitTest')
  if (model) args.push('--tests', '*.VisionBoundaryTest')
  const child = spawn(gradle, args, {
    cwd: android,
    stdio: 'inherit',
    env: {
      ...process.env,
      DHANORA_TEST_VISION_MODEL: model,
      DHANORA_TEST_HTTPS_ORIGIN: origin,
      DHANORA_TEST_TOKEN: token,
      DHANORA_TEST_TRUSTSTORE: trust,
      DHANORA_TEST_ORDER_PDF: join(web, 'scripts/fixtures/alternate-order.pdf')
    }
  })
  const code = await new Promise((resolve, reject) => child.once('error', reject).once('exit', resolve))
  if (code !== 0) throw new Error('Android connected test failed.')
  fixture?.assertUsed()
} finally {
  await fixture?.close()
  if (server && server.exitCode === null) {
    const done = new Promise((resolve) => server.once('exit', resolve))
    server.kill()
    await done
  }
  rmSync(temp, { recursive: true, force: true })
}
