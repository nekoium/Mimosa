import { createWriteStream, existsSync, statSync, mkdirSync } from 'node:fs';
import { pipeline } from 'node:stream/promises';
import { Readable } from 'node:stream';
import { dirname } from 'node:path';
const [url, destination] = process.argv.slice(2);
mkdirSync(dirname(destination), { recursive: true });
for (let attempt = 0; attempt < 2; attempt++) {
  try {
    const offset = existsSync(destination) ? statSync(destination).size : 0;
    const response = await fetch(url, {
      headers: offset ? { Range: `bytes=${offset}-` } : {}, signal: AbortSignal.timeout(1800000)
    });
    if (!response.ok) throw Error(`HTTP ${response.status}`);
    console.log(`Downloading ${destination}: ${response.status}, ${response.headers.get('content-length')} bytes`);
    await pipeline(Readable.fromWeb(response.body), createWriteStream(destination, { flags: offset && response.status === 206 ? 'a' : 'w' }));
    console.log(`Complete ${destination}: ${statSync(destination).size} bytes`);
    process.exit(0);
  } catch (e) { console.error(`Attempt ${attempt + 1}: ${e.message}, ${e.cause?.code || ''}`); }
}
process.exit(1);
