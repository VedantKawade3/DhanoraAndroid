// Only the opt-in instrumentation process trusts the temporary certificate.
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { createHash } from 'node:crypto'
import { readFileSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import { setTimeout as delay } from 'node:timers/promises'

// sys.boot_completed can stay set when Android restarts system_server. A
// package install also needs the package manager and mounted private storage.
export async function waitForAndroid(run, { timeout = 600_000, interval = 5_000 } = {}) {
  const deadline = Date.now() + timeout
  let waiting = false
  do {
    let output
    try {
      output = run(['shell', 'getprop ro.kernel.qemu; boot=$(getprop sys.boot_completed); echo "$boot"; ' +
        'getprop ro.build.version.sdk; getprop ro.build.version.release; getprop ro.product.cpu.abi; ' +
        'if [ "$boot" = 1 ]; then cmd package path android; sm list-volumes private; ' +
        'dumpsys user | grep -m 1 RUNNING_UNLOCKED; fi; true'],
        { timeout: 75_000, stdio: 'pipe' }).toString()
    } catch (error) {
      if (error.code !== 'ETIMEDOUT') throw error
    }
    if (output) {
      const [virtual, ready, sdk, release, abi, ...checks] = output.split(/\r?\n/)
      assert.equal(virtual, '1', 'Select an Android emulator')
      assert.ok(Number(sdk) >= 24 && release && abi, 'Expected Android API 24 or newer')
      if (ready === '1' && checks.some(line => line.startsWith('package:')) &&
          checks.some(line => /^private mounted\b/.test(line)) &&
          checks.some(line => line.includes('RUNNING_UNLOCKED'))) {
        return { sdk, release, abi }
      }
    }
    if (!waiting) console.log('Waiting for Android to unlock and mount storage before installation.')
    waiting = true
    if (Date.now() >= deadline) break
    await delay(interval)
  } while (Date.now() < deadline)
  throw new Error('Android did not become ready. Check the emulator, package manager and private storage.')
}

// A device can disconnect mid-test. Attempt both cleanups and retain the
// original test failure, even if adb can no longer reach the emulator.
export function withReversePort(run, address, pkg, test) {
  run(['reverse', '--no-rebind', address, address])
  const errors = []
  try { test() } catch (error) { errors.push(error) }
  for (const args of [
    ['reverse', '--remove', address],
    ['shell', 'run-as', pkg, 'rm', '-f', 'cache/vision-input.json',
      'cache/vision-output.json', 'cache/vision-0.png', 'cache/vision-1.png',
      'cache/originals/bill.pdf', 'cache/originals/scan.png']
  ]) {
    try { run(args) } catch (error) { errors.push(error) }
  }
  if (errors.length === 1) throw errors[0]
  if (errors.length) throw new AggregateError(errors, 'Android verification or cleanup failed.')
}

// Reinstalling a large debug APK can spend minutes on dex verification in
// software emulation. Reuse only the exact single-APK build being tested.
export function installedApkDigest(run, pkg) {
  assert.ok(['com.vedant.dhanora', 'com.vedant.dhanora.test'].includes(pkg))
  const listing = run(['exec-out', 'pm', 'path', pkg]).toString().trim()
  const path = /^package:(\/data\/app\/[a-zA-Z0-9_./~+=-]+\/base\.apk)$/.exec(listing)?.[1]
  if (!path || path.includes('..')) return null
  const result = run(['exec-out', 'sha256sum', path]).toString()
  return /^([a-f0-9]{64})\s/.exec(result)?.[1] ?? null
}

export async function verifyEmulator(serial, { origin, token, model, port, cert, pdf, scan, report, temp, headless }) {
  assert.match(serial, /^emulator-\d+$/, 'Select a disposable emulator explicitly')
  const pkg = 'com.vedant.dhanora'
  const adb = process.env.ANDROID_HOME
    ? join(process.env.ANDROID_HOME, 'platform-tools', process.platform === 'win32' ? 'adb.exe' : 'adb')
    : 'adb'
  const run = (args, options = {}) => execFileSync(adb, ['-s', serial, ...args], {
    timeout: 600_000, maxBuffer: 16_000_000, ...options
  })
  const { sdk, release, abi } = await waitForAndroid(run)
  const apkSha256 = {}
  const packages = [
    [pkg, 'debug/app-debug.apk'],
    [pkg + '.test', 'androidTest/debug/app-debug-androidTest.apk']
  ]
  for (const [name, apk] of packages) {
    const file = join('app/build/outputs/apk', apk)
    apkSha256[apk] = createHash('sha256').update(readFileSync(file)).digest('hex')
    if (installedApkDigest(run, name) !== apkSha256[apk]) {
      console.log('Installing', apk, 'on', serial)
      assert.match(run(['install', '-r', file], { timeout: 1_800_000 }).toString(), /Success/)
      assert.equal(installedApkDigest(run, name), apkSha256[apk], 'Installed APK differs from the local build')
    }
    console.log('Verified installed build of', name)
  }
  withReversePort(run, 'tcp:' + port, pkg, () => {
    // Stream the short-lived token directly to the debuggable app's private
    // cache. No token in command lines, test runner arguments or shared storage.
    const input = JSON.stringify({
      origin, token, model, certificate: readFileSync(cert, 'utf8'),
      'bill.pdf': readFileSync(pdf).toString('base64'), 'scan.png': readFileSync(scan).toString('base64')
    })
    run(['shell', '-T', "run-as " + pkg + " sh -c 'cat > cache/vision-input.json'"], { input })
    const test = headless ? '.InstalledInvoiceVisionTest' : '.LiveInvoiceVisionTest'
    console.log('Running', headless ? 'installed ViewModel without UI' : 'connected Compose upload', 'on', serial)
    const result = run(['shell', 'am', 'instrument', '-w', '-r', '-e', 'dhanoraVision', '1',
      '-e', 'class', pkg + test, pkg + '.test/androidx.test.runner.AndroidJUnitRunner'],
      { timeout: 1_200_000 }).toString()
    console.log(result)
    assert.match(result, /OK \(1 test\)/, 'Expected one successful native Android test')
    const pull = file => run(['exec-out', 'run-as', pkg, 'cat', 'cache/' + file])
    writeFileSync(report, pull('vision-output.json'))
    if (!headless) {
      for (const [i, label] of ['pdf', 'scan'].entries()) {
        const image = pull('vision-' + i + '.png')
        assert.equal(image.subarray(0, 8).toString('hex'), '89504e470d0a1a0a')
        writeFileSync(join(temp, 'emulator-' + label + '.png'), image)
      }
    }
    writeFileSync(join(temp, 'emulator-device.json'), JSON.stringify({
      packageName: pkg, virtual: true, api: Number(sdk), release, abi, apkSha256,
      mode: headless ? 'installed-viewmodel' : 'installed-compose'
    }, null, 2))
  })
}
