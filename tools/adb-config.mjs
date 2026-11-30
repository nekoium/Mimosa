export function adbConfig(argv = process.argv.slice(2), env = process.env) {
  const args = [...argv];
  let serial = env.ANDROID_SERIAL;
  const index = args.findIndex(arg => arg === '--serial' || arg.startsWith('--serial='));
  if (index !== -1) {
    if (args[index] === '--serial') {
      serial = args[index + 1];
      args.splice(index, 2);
    } else {
      serial = args[index].slice('--serial='.length);
      args.splice(index, 1);
    }
  }
  if (!serial || !serial.trim() || serial.startsWith('-')) {
    throw Error('Set ANDROID_SERIAL or pass --serial <device-serial>; use adb devices -l to list devices.');
  }
  return { adb: env.ADB_PATH || 'adb', serial, args };
}
