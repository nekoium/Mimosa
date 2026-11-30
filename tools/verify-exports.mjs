import { spawnSync } from 'node:child_process';
import { existsSync, statSync, writeFileSync, createReadStream } from 'node:fs';
import { createHash } from 'node:crypto';
import { basename } from 'node:path';
const [source,...files] = process.argv.slice(2);
if (!source || !files.length || ![source,...files].every(existsSync)) throw Error('Provide local source and export paths');
const run = (command,args) => {
  const result = spawnSync(command,args,{encoding:'utf8',windowsHide:true,maxBuffer:8*1024*1024});
  if (result.status !== 0) throw Error(`${command} failed: ${result.stderr}`);
  return result;
};
const probe = file => JSON.parse(run('ffprobe',['-v','error','-show_format','-show_streams','-of','json',file]).stdout);
const rms = file => {
  const output = run('ffmpeg',['-hide_banner','-v','info','-i',file,'-vn','-af','volumedetect','-f','null','-']).stderr;
  return Number(/mean_volume:\s*([\-\d.]+) dB/.exec(output)?.[1]);
};
const original = probe(source);
const sourceVideo = original.streams.find(stream=>stream.codec_type==='video');
const rotation = Number(sourceVideo.side_data_list?.find(side=>side.rotation!==undefined)?.rotation || 0);
const rotated = Math.abs(rotation)%180===90;
const w = rotated ? sourceVideo.height : sourceVideo.width;
const h = rotated ? sourceVideo.width : sourceVideo.height;
const scale = Math.min(1,720/Math.min(w,h));
const width = Math.max(2,Math.floor(w*scale/2)*2);
const height = Math.max(2,Math.floor(h*scale/2)*2);
const sourceMeanDb = rms(source);
const results = [];
for (const file of files) {
  const data = probe(file);
  const video = data.streams.find(stream=>stream.codec_type==='video');
  const audio = data.streams.find(stream=>stream.codec_type==='audio');
  const bytes = statSync(file).size;
  const difference = Math.abs(Number(data.format.duration)-Number(original.format.duration));
  const outputRotation = Number(video?.side_data_list?.find(side=>side.rotation!==undefined)?.rotation || 0);
  if (bytes >= 100_000_000 || difference >= .1 || video?.width!==width || video?.height!==height || outputRotation!==0 || video?.codec_name!=='h264' || audio?.codec_name!=='aac') throw Error(`Export does not meet media acceptance: ${file}`);
  run('ffmpeg',['-hide_banner','-v','error','-xerror','-err_detect','explode','-i',file,'-map','0:v:0','-map','0:a:0','-f','null','-']);
  const hash = createHash('sha256');
  for await (const chunk of createReadStream(file)) hash.update(chunk);
  const frame = `.local/evidence/frame-${basename(file,'.mp4')}.png`;
  run('ffmpeg',['-hide_banner','-v','error','-y','-ss','1','-i',file,'-frames:v','1',frame]);
  const meanDb = rms(file);
  results.push({file,bytes,durationSeconds:Number(data.format.duration),durationDifferenceSeconds:difference,
    width:video.width,height:video.height,rotation:outputRotation,videoCodec:video.codec_name,audioCodec:audio.codec_name,
    audioChannels:audio.channels,audioDurationSeconds:Number(audio.duration),videoFrames:Number(video.nb_frames),
    strictDecode:'passed',meanAudioDb:meanDb,sourceMeanAudioDb:sourceMeanDb,gainDb:meanDb-sourceMeanDb,
    sha256:hash.digest('hex'),frame});
  console.log(`Verified ${basename(file)}: ${bytes} bytes, duration difference ${difference.toFixed(6)}s, strict decode passed`);
}
writeFileSync('.local/evidence/media-validation.json',JSON.stringify({sourceDurationSeconds:Number(original.format.duration),sourceVideoFrames:Number(sourceVideo.nb_frames),sourceRotation:rotation,results},null,2));
