import { createReadStream, statSync, readdirSync, writeFileSync, mkdirSync } from 'node:fs';
import { createHash } from 'node:crypto';
import { join, relative } from 'node:path';
const root = '.local/models/sherpa-onnx-qwen3-asr-0.6B-int8-2026-03-25';
const walk = path => readdirSync(path, { withFileTypes:true }).flatMap(e => e.isDirectory() ? walk(join(path,e.name)) : [join(path,e.name)]);
const files = walk(root).filter(p => !p.includes('test_wavs') && !p.endsWith('README.md'));
const manifest = [];
for (const path of files) {
  const hash = createHash('sha256');
  for await (const chunk of createReadStream(path)) hash.update(chunk);
  manifest.push({file:relative(root,path).replaceAll('\\','/'),bytes:statSync(path).size,sha256:hash.digest('hex')});
}
mkdirSync('.local/evidence',{recursive:true});
writeFileSync('.local/evidence/model-manifest.json', JSON.stringify({source:'https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-qwen3-asr-0.6B-int8-2026-03-25.tar.bz2',bytes:manifest.reduce((n,f)=>n+f.bytes,0),files:manifest},null,2));
console.log('Model bytes',manifest.reduce((n,f)=>n+f.bytes,0));
