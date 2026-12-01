import { spawnSync } from 'node:child_process';
import { mkdirSync, writeFileSync } from 'node:fs';
import { adbConfig } from './adb-config.mjs';
const { adb, serial, args } = adbConfig();
const name = args[0];
if (!/^[a-z0-9-]+$/.test(name || '')) throw Error('Expected capture name');
const run = args => {
  const result = spawnSync(adb,['-s',serial,...args],{windowsHide:true,maxBuffer:32*1024*1024,timeout:20000});
  if (result.error) throw result.error;
  if (result.status !== 0) throw Error(result.stderr?.toString() || 'Capture failed');
  return result.stdout;
};
mkdirSync('.local/evidence',{recursive:true});
const png = run(['exec-out','screencap','-p']);
if (png[0] !== 137 || png.subarray(1,4).toString() !== 'PNG') throw Error('Screenshot is not PNG');
writeFileSync(`.local/evidence/${name}.png`,png);
run(['shell','uiautomator','dump','/sdcard/Android/data/dev.nekoium.mimosa/files/ui.xml']);
writeFileSync(`.local/evidence/${name}.xml`,run(['exec-out','cat','/sdcard/Android/data/dev.nekoium.mimosa/files/ui.xml']));
console.log(`Captured ${name}`);
