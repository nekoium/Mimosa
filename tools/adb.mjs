import { spawnSync } from 'node:child_process';
import { adbConfig } from './adb-config.mjs';
const { adb, serial, args } = adbConfig();
const child = spawnSync(adb, ['-s', serial, ...args], {stdio:'inherit', windowsHide:true});
if (child.error) throw child.error;
process.exit(child.status ?? 1);
