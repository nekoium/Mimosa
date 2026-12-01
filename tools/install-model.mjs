import { spawn, spawnSync } from 'node:child_process';
import { createReadStream, readdirSync, statSync } from 'node:fs';
import { createHash } from 'node:crypto';
import { join, resolve } from 'node:path';
import { adbConfig } from './adb-config.mjs';
const { adb, serial, args: requested } = adbConfig();
const name = 'sherpa-onnx-qwen3-asr-0.6B-int8-2026-03-25';
const directory = resolve('.local/models', name);
const run = (...args) => {
  const result = spawnSync(adb, ['-s', serial, ...args], {encoding:'utf8', windowsHide:true});
  if (result.error) throw result.error;
  if (result.status !== 0) throw Error(result.stderr || `ADB failed: ${args.join(' ')}`);
  return result.stdout.trim();
};
if (run('get-state') !== 'device') throw Error('Selected Android device is not ready');
run('shell','run-as','dev.nekoium.mimosa','mkdir','-p',`files/${name}/tokenizer`);
const files = ['conv_frontend.onnx','encoder.int8.onnx','decoder.int8.onnx',
  ...readdirSync(join(directory,'tokenizer')).map(file=>`tokenizer/${file}`)];
for (const file of files.filter(file => !requested.length || requested.includes(file))) {
  const hash = createHash('sha256');
  let carry = Buffer.alloc(0);
  // Windows adb shell treats binary Ctrl-Z as EOF; ASCII transfer avoids that corruption.
  const command = `"base64 -d > files/${name}/${file}"`;
  const child = spawn(adb, ['-s',serial,'shell','-T','run-as','dev.nekoium.mimosa','sh','-c',command], {stdio:['pipe','ignore','pipe'], windowsHide:true});
  let errors = '';
  child.stderr.on('data', chunk => errors += chunk);
  child.stdin.on('error', () => {});
  const exit = new Promise((resolve,reject)=>{child.on('error',reject);child.on('close',code=>resolve(code));});
  for await (const chunk of createReadStream(join(directory,file), {highWaterMark:3 * 1024 * 1024})) {
    hash.update(chunk);
    const bytes = Buffer.concat([carry,chunk]);
    const count = bytes.length - bytes.length % 3;
    carry = bytes.subarray(count);
    await new Promise((resolve,reject)=>child.stdin.write(bytes.subarray(0,count).toString('base64'), error=>error?reject(error):resolve()));
  }
  child.stdin.end(carry.toString('base64'));
  if (await exit !== 0) throw Error(errors);
  const remoteSize = Number(run('shell','run-as','dev.nekoium.mimosa','stat','-c','%s',`files/${name}/${file}`));
  const remoteHash = run('shell','run-as','dev.nekoium.mimosa','sha256sum',`files/${name}/${file}`).split(/\s+/)[0];
  if (remoteSize !== statSync(join(directory,file)).size || remoteHash !== hash.digest('hex')) throw Error(`Incomplete copy: ${file}`);
  console.log(`${file}: ${remoteSize} bytes, SHA256 verified`);
}
