import { spawnSync } from 'node:child_process';
import { mkdirSync, appendFileSync } from 'node:fs';
import { adbConfig } from './adb-config.mjs';
const { adb, serial, args } = adbConfig();
const run = (...args) => {
  const result = spawnSync(adb, ['-s', serial, ...args], {encoding:'utf8', windowsHide:true});
  if (result.error) throw result.error;
  if (result.status !== 0) throw Error(result.stderr || 'ADB measurement failed');
  return result.stdout.trim();
};
if (run('get-state') !== 'device') throw Error('Selected Android device is not ready');
const phase = args[0] || 'asr';
if (!/^[a-z0-9-]+$/.test(phase)) throw Error('Expected measurement phase name');
mkdirSync('.local/evidence', {recursive:true});
for (let i = 0; i < 90; i++) {
  appendFileSync(`.local/evidence/${phase}-metrics.jsonl`, JSON.stringify({at:new Date().toISOString(),
    memory:run('shell','dumpsys','meminfo','app.vlog.subtitles'),
    battery:run('shell','dumpsys','battery'),
    thermal:run('shell','dumpsys','thermalservice')}) + '\n');
  await new Promise(resolve => setTimeout(resolve, 10000));
}
