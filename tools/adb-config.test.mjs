import { test } from 'node:test';
import assert from 'node:assert/strict';
import { adbConfig } from './adb-config.mjs';

test('requires explicit device selection', () => {
  for (const serial of [undefined, '', ' ', '--invalid']) {
    assert.throws(() => adbConfig([], { ANDROID_SERIAL: serial }), /ANDROID_SERIAL/);
  }
  assert.throws(() => adbConfig(['--serial'], { ANDROID_SERIAL: 'env-device' }), /ANDROID_SERIAL/);
  assert.throws(() => adbConfig(['--serial', '--bad'], {}), /ANDROID_SERIAL/);
});

test('uses environment device and PATH by default without mutating arguments', () => {
  const args = ['shell', 'getprop'];
  assert.deepEqual(adbConfig(args, { ANDROID_SERIAL: 'test-device' }), {
    adb: 'adb', serial: 'test-device', args: ['shell', 'getprop'],
  });
  assert.deepEqual(args, ['shell', 'getprop']);
});

test('CLI device overrides environment and preserves command arguments', () => {
  for (const args of [['--serial', 'cli-device', 'install', 'app.apk'], ['install', 'app.apk', '--serial=cli-device']]) {
    assert.deepEqual(adbConfig(args, { ANDROID_SERIAL: 'env-device', ADB_PATH: 'sdk/platform-tools/adb' }), {
      adb: 'sdk/platform-tools/adb', serial: 'cli-device', args: ['install', 'app.apk'],
    });
  }
});
