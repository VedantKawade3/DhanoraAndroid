import assert from 'node:assert/strict'
import test from 'node:test'
import { installedApkDigest, waitForAndroid, withReversePort } from './vision-emulator.mjs'

const ready = '1\n1\n28\n9\nx86_64\npackage:/system/framework/framework-res.apk\nprivate mounted null\nState: RUNNING_UNLOCKED\n'

test('only a single installed APK with a readable digest can be reused', () => {
  const pkg = 'com.vedant.dhanora'
  const file = '/data/app/~~O28-_=/' + pkg + '-p3N_7==/base.apk'
  const sha = '1a'.repeat(32)
  const run = args => {
    if (args[1] === 'pm') return 'package:' + file + '\r\n'
    assert.deepEqual(args, ['exec-out', 'sha256sum', file])
    return sha + '  ' + file + '\n'
  }
  assert.equal(installedApkDigest(run, pkg), sha)
  for (const listing of ['', 'package:/elsewhere/base.apk', 'package:/data/app/../base.apk',
    'package:' + file + '\npackage:/data/app/split.apk']) {
    assert.equal(installedApkDigest(args => {
      assert.equal(args[1], 'pm')
      return listing
    }, pkg), null)
  }
  assert.equal(installedApkDigest(args => args[1] === 'pm' ? run(args) : 'permission denied', pkg), null)
})

test('a stale boot flag is insufficient while Android restarts services', async () => {
  const results = ['1\n\n28\n9\nx86_64\n', ready.replace('private mounted', 'private unmounted'),
    ready.replace('package:', 'unavailable:'), ready.replace('RUNNING_UNLOCKED', 'RUNNING_LOCKED'), ready]
  const device = await waitForAndroid(() => results.shift(), { interval: 1, timeout: 1000 })
  assert.deepEqual(device, { sdk: '28', release: '9', abi: 'x86_64' })
  assert.equal(results.length, 0)
})

test('no installation on a phone or an unavailable emulator', async () => {
  await assert.rejects(waitForAndroid(() => '0' + ready.slice(1)), /Select an Android emulator/)
  await assert.rejects(waitForAndroid(() => ready.replace('private mounted', 'private unmounted'),
    { timeout: 0 }), /did not become ready/)
})

test('a disconnect keeps the original error and attempts both cleanup commands', () => {
  const commands = []
  const run = args => {
    commands.push(args)
    if (args[1] === '--remove') throw new Error('offline')
  }
  assert.throws(() => withReversePort(run, 'tcp:1234', 'example.test', () => {
    throw new Error('instrumentation failed')
  }), error => {
    assert.deepEqual(error.errors.map(e => e.message), ['instrumentation failed', 'offline'])
    return true
  })
  assert.deepEqual(commands[0], ['reverse', '--no-rebind', 'tcp:1234', 'tcp:1234'])
  assert.deepEqual(commands[1], ['reverse', '--remove', 'tcp:1234'])
  assert.ok(commands[2].includes('cache/vision-input.json'))
})

test('an occupied reverse port is left alone', () => {
  let calls = 0
  const run = () => { calls++; throw new Error('already bound') }
  assert.throws(() => withReversePort(run, 'tcp:1234', 'example.test', () => assert.fail()), /already bound/)
  assert.equal(calls, 1)
})
