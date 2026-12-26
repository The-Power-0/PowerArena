const assert=require('node:assert/strict');
const fs=require('node:fs');
const vm=require('node:vm');
const code=fs.readFileSync(__dirname+'/PowerArena-SoundPack.html','utf8').match(/<script>([\s\S]*?)<\/script>/)[1];
const ctx=vm.createContext({Blob,TextEncoder,Uint8Array,DataView,Array,Error});
vm.runInContext(code,ctx);
async function run(){
 const audio=Buffer.from('RIFF0000WAVE','ascii');
 const file={name:'test.wav',size:audio.length,arrayBuffer:async()=>audio};
 const result=await ctx.createPack({ct_win:file,mvp_primary:file});
 const bytes=Buffer.from(await result.arrayBuffer());
 let offset=0;const names=[];
 while(bytes.readUInt32LE(offset)===0x04034b50){
  const size=bytes.readUInt32LE(offset+18), n=bytes.readUInt16LE(offset+26), start=offset+30+n;
  names.push(bytes.subarray(offset+30,start).toString());
  assert.equal(bytes.readUInt32LE(offset+14),ctx.crc32(bytes.subarray(start,start+size)));
  offset=start+size;
 }
 assert.deepEqual(names,['format.txt','ct_win.wav','mvp_primary.wav']);
 assert.equal(bytes.readUInt32LE(offset),0x02014b50);
 assert.equal(bytes.readUInt32LE(bytes.length-22),0x06054b50);
 await assert.rejects(()=>ctx.createPack({}),/at least one/);
 await assert.rejects(()=>ctx.createPack({ct_win:{...file,name:'wrong.mp3'}}),/invalid audio/);
 await assert.rejects(()=>ctx.createPack({ct_win:{...file,size:9*1024*1024}}),/8 MiB/);
 await assert.rejects(()=>ctx.createPack({'../bad':file}),/Unknown event/);
 console.log('SoundPack generator checks passed');
 if(process.argv[2])fs.writeFileSync(process.argv[2],bytes);
}
run().catch(e=>{console.error(e);process.exitCode=1;});
