const assert=require('node:assert/strict');
const fs=require('node:fs'),path=require('node:path'),vm=require('node:vm');
const {webcrypto,createHash}=require('node:crypto');
const code=fs.readFileSync(__dirname+'/PowerArena-SoundPack.html','utf8').match(/<script>([\s\S]*?)<\/script>/)[1];
const ctx=vm.createContext({Blob,TextEncoder,Uint8Array,DataView,Array,Error,Set,JSON,crypto:webcrypto});
vm.runInContext(code,ctx);
const file=b=>new Blob([b]);
const wave=Buffer.from('RIFF0000WAVE','ascii');
const sha=b=>createHash('sha256').update(b).digest('hex');
const clip=(p,event,category='events',team='',agent='',b=wave)=>({path:p,event,category,team,agent,bytes:b.length,sha256:sha(b)});
function fixture(clips){
 const files={};for(const c of clips)files[c.path]=file(wave);
 files['manifest.json']=file(JSON.stringify({format:'PowerArena Sound Studio',schema_version:2,total_clips:clips.length,clips}));
 return files;
}
async function run(){
 const clips=[];
 for(let i=1;i<=220;i++){const team=i<=130?'ct':'t', agent='agent_'+team, p='voices/round_start/'+team+'/'+agent+'/round_start_'+String(i).padStart(3,'0')+'.wav';clips.push(clip(p,'round_start','voices',team,agent));}
 for(const event of ['ct_win','t_win','bomb_planted','bomb_defused','bomb_exploded','round_draw','round_result_win','round_result_loss','last_round_half','side_switch_ct','side_switch_t','match_final','player_milestone','mvp_primary','mvp_secondary'])clips.push(clip('events/'+event+'/'+event+'.wav',event));
 for(const event of ['match_found','match_accepted','rank_reveal','countdown_tick','countdown_finished'])clips.push(clip('pending/'+event+'/'+event+'.wav',event,'pending'));
 const result=await ctx.createPack(fixture(clips));
 assert.equal(result.total,240);assert.equal(result.ct,130);assert.equal(result.t,90);assert.equal(result.pending,5);
 const bytes=Buffer.from(await result.blob.arrayBuffer());let offset=0;const names=[];
 while(bytes.readUInt32LE(offset)===0x04034b50){const size=bytes.readUInt32LE(offset+18),n=bytes.readUInt16LE(offset+26),start=offset+30+n;names.push(bytes.subarray(offset+30,start).toString());assert.equal(bytes.readUInt32LE(offset+14),ctx.crc32(bytes.subarray(start,start+size)));offset=start+size;}
 assert.equal(names.length,241);assert.equal(names[0],'manifest.json');assert.equal(bytes.readUInt32LE(offset),0x02014b50);
 await assert.rejects(()=>ctx.createPack(fixture([clip('../bad.wav','ct_win')])),/Invalid/);
 const corrupt=fixture([clips[0]]);corrupt[clips[0].path]=file(Buffer.from('RIFF1111WAVE'));
 await assert.rejects(()=>ctx.createPack(corrupt),/SHA-256/);
 await assert.rejects(()=>ctx.createPack(fixture([clips[0],clips[0]])),/duplicate/);
 const missing=fixture([clips[0]]);delete missing[clips[0].path];await assert.rejects(()=>ctx.createPack(missing),/Missing/);
 console.log('SoundPack v2 checks passed: 240 clips, manifest-first archive, CRC, hash, bad path and missing/duplicate entries');
 if(process.argv[2]){
  const root=process.argv[2],files={};function walk(dir){for(const n of fs.readdirSync(dir,{withFileTypes:true})){const full=path.join(dir,n.name);if(n.isDirectory())walk(full);else files[path.relative(root,full).split(path.sep).join('/')]=file(fs.readFileSync(full));}}walk(root);
  const actual=await ctx.createPack(files);console.log('Local supplied collection:',actual.total,'clips,',actual.ct,'CT,',actual.t,'T,',actual.pending,'pending,',actual.blob.size,'bytes');
 }
}
run().catch(e=>{console.error(e);process.exitCode=1;});
