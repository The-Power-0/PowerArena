package com.power.powerarena;

/** Served only through the short-lived setup capability URL. */
final class SoundStudio {
    static String page(){
        return """
<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>PowerArena Sound Studio</title><style>
*{box-sizing:border-box}body{margin:0;background:#10141d;color:#e9edf6;font:16px system-ui,sans-serif}
main{max-width:950px;margin:auto;padding:36px 22px}header{display:flex;align-items:center;gap:14px}
.logo{background:#d53b46;color:white;border-radius:12px;padding:12px;font-weight:900;font-size:23px}
h1{margin:0;font-size:32px}h2{font-size:18px;margin:0 0 14px}p{color:#acb7c9;line-height:1.5}
section{margin-top:24px;background:#19212e;border:1px solid #303b4e;border-radius:16px;padding:22px}
.row{display:flex;align-items:center;gap:10px;padding:13px 0;border-top:1px solid #303b4e;flex-wrap:wrap}
.row strong{flex:1;min-width:170px}.state{color:#a4b1c5;font-size:13px;min-width:90px}
button,.choose{font:inherit;background:#29364b;border:1px solid #43536c;border-radius:8px;color:white;padding:9px 13px;cursor:pointer}
button:hover,button:focus-visible,.choose:hover{background:#394c68}button:disabled{opacity:.4;cursor:default}.accent{background:#c23845;border-color:#d94d59}
#status{min-height:24px;color:#ffcb8e}a{color:#a4cfff}input[type=file]{max-width:100%;color:#b8c3d4}label{display:block}
@media(max-width:560px){main{padding:20px 12px}section{padding:16px}h1{font-size:24px}}
</style></head><body><main><header><div class="logo">PA</div><div><h1>Sound Studio</h1><p style="margin:3px 0">PowerArena · Private Fire TV library</p></div></header>
<p>Upload your own audio and map it to verified match events. Audio stays on this Fire TV; no sounds are bundled.</p>
<label><input type="checkbox" id="rights"> I have permission to use and copy the audio I upload.</label>
<section><h2>Import a sound pack</h2><p>Choose a .powerpack generated with the companion utility. Existing slots named in the pack will be replaced.</p>
<input type="file" id="pack" accept=".powerpack,.zip"><button class="accent" id="import">Import pack</button></section>
<section><h2>Match event audio</h2><div id="events"></div></section>
<section><h2>Personal MVP anthems</h2><p>Primary and secondary correspond to the paired Steam accounts. Playback requires a verified MVP increase.</p><div id="mvps"></div></section>
<p id="status" role="status" aria-live="polite"></p><p>Close this page and start Arena on your TV when finished. Do not share the setup URL or expose port 8787 to the internet.</p>
<script>
'use strict';
const events={round_start:'Round start / freeze time',ct_win:'Counter-Terrorists win',t_win:'Terrorists win',bomb_planted:'Bomb planted',bomb_defused:'Bomb defused',bomb_exploded:'Bomb exploded',match_win:'Match victory',match_loss:'Match defeat',match_draw:'Match draw',mvp_primary:'Primary player anthem',mvp_secondary:'Secondary player anthem'};
const base=location.pathname+'/';
const status=document.querySelector('#status');let busy=false;
async function request(path,body){const options=body===undefined?{}:{method:'POST',headers:{'X-PowerArena-Local':'1'},body};const res=await fetch(base+path,options);if(!res.ok)throw Error((await res.text())||('Request failed: '+res.status));return res;}
async function refresh(){const state=await (await request('inventory')).json();for(const [id,label] of Object.entries(events)){
 const row=document.createElement('div');row.className='row';const title=document.createElement('strong');title.textContent=label;
 const badge=document.createElement('span');badge.className='state';badge.textContent=state[id]?'Installed':'Not set';
 const input=document.createElement('input');input.type='file';input.accept='.mp3,.wav,.ogg,.flac,.m4a';input.hidden=true;
 const add=document.createElement('button');add.textContent=state[id]?'Replace':'Upload';add.onclick=()=>input.click();
 input.onchange=()=>{const file=input.files[0];if(file)act(async()=>{requireRights();const ext=file.name.split('.').pop().toLowerCase();await request('upload/'+id+'/'+ext,file);},'Audio saved');};
 const preview=document.createElement('button');preview.textContent='Preview on TV';preview.disabled=!state[id];preview.onclick=()=>act(()=>request('preview/'+id,''),'Preview started');
 const remove=document.createElement('button');remove.textContent='Remove';remove.disabled=!state[id];remove.onclick=()=>{if(confirm('Remove this audio from the TV?'))act(()=>request('remove/'+id,''),'Audio removed');};
 row.append(title,badge,input,add,preview,remove);document.querySelector(id.startsWith('mvp_')?'#mvps':'#events').append(row);
 }}
function requireRights(){if(!document.querySelector('#rights').checked)throw Error('Confirm that you have permission to use the audio first.');}
async function act(fn,success){if(busy)return;busy=true;status.textContent='Working…';try{await fn();document.querySelector('#events').replaceChildren();document.querySelector('#mvps').replaceChildren();await refresh();status.textContent=success;}catch(e){status.textContent=e.message;}finally{busy=false;}}
document.querySelector('#import').onclick=()=>act(async()=>{requireRights();const f=document.querySelector('#pack').files[0];if(!f)throw Error('Choose a sound pack first.');await request('pack',f);},'Sound pack imported');
refresh().catch(e=>status.textContent=e.message);
</script></main></body></html>
""";
    }
}
