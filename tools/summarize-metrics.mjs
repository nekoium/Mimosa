import { readFileSync, writeFileSync } from 'node:fs';
const evidence = '.local/evidence/';
const samples = readFileSync(evidence+'full-asr-repeat-metrics.jsonl','utf8').trim().split('\n').map(line=>JSON.parse(line));
const pss = samples.map(row=>({at:row.at,kb:Number(/TOTAL PSS:\s+(\d+)/.exec(row.memory)?.[1])})).filter(row=>Number.isFinite(row.kb));
const temperatures = samples.map(row=>({at:row.at,c:Number(/temperature:\s*(\d+)/.exec(row.battery)?.[1])/10})).filter(row=>Number.isFinite(row.c));
if (!pss.length || !temperatures.length) throw Error('No valid phone measurements');
const runs = ['qwen-short.json','qwen-full.json','qwen-full-repeat.json'].map(file=>{
  const run = JSON.parse(readFileSync(evidence+file,'utf8'));
  return {file,model:run.model,runtime:run.runtime,audioSeconds:run.audioSeconds,totalMs:run.totalMs,
    decodeAndLoadMs:run.decodeAndLoadMs,inferenceMs:run.segments.reduce((sum,segment)=>sum+segment.elapsedMs,0),
    maxSegmentPssKb:Math.max(...run.segments.map(segment=>segment.pssKb)),rtf:run.totalMs/1000/run.audioSeconds};
});
const summary = {runs,phoneSamples:samples.length,sampleIntervalSeconds:10,
  sampleStart:samples[0].at,sampleEnd:samples.at(-1).at,
  maxSampledPss:pss.reduce((a,b)=>a.kb>b.kb?a:b),
  batteryTemperatureMinC:Math.min(...temperatures.map(row=>row.c)),
  batteryTemperatureMax:temperatures.reduce((a,b)=>a.c>b.c?a:b),
  thermalStatuses:[...new Set(samples.map(row=>Number(/Thermal Status:\s*(\d+)/.exec(row.thermal)?.[1])).filter(Number.isFinite))],
  charging:samples.every(row=>/AC powered: true|USB powered: true/.test(row.battery)),
  cpuTemperatureAvailable:false};
writeFileSync(evidence+'performance-summary.json',JSON.stringify(summary,null,2));
console.log('Performance evidence summarized.');
