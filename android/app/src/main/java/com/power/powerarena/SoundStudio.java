package com.power.powerarena;

/** Private local setup page. No audio is downloaded or bundled. */
final class SoundStudio {
    static String page(){return """
<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>PowerArena Sound Studio v2</title><style>
*{box-sizing:border-box}body{margin:0;background:#10141d;color:#e9edf6;font:16px system-ui}main{max-width:1000px;margin:auto;padding:32px 18px}header{display:flex;align-items:center;gap:14px}h1{margin:0;font-size:32px}h2{font-size:19px;margin:0 0 12px}p{color:#acb7c9;line-height:1.5}.logo{background:#c23845;color:white;border-radius:12px;padding:14px;font-size:24px;font-weight:900}section{margin-top:22px;background:#19212e;border:1px solid #303b4e;border-radius:16px;padding:20px}.row{display:flex;align-items:center;gap:12px;flex-wrap:wrap;border-top:1px solid #303b4e;padding:9px 0}.row strong{flex:1;min-width:200px;font-size:14px;overflow-wrap:anywhere}button,select,input{font:inherit}button,select{background:#29364b;border:1px solid #43536c;border-radius:8px;color:white;padding:8px 12px}button{cursor:pointer}button:disabled{opacity:.45}.accent{background:#c23845}label{display:block;margin:12px 0}input[type=range]{width:180px;vertical-align:middle;accent-color:#e3505e}input[type=search]{width:100%;background:#10141d;border:1px solid #43536c;border-radius:8px;padding:10px;color:#fff}#status{min-height:24px;color:#ffcb8e}#list{max-height:440px;overflow:auto}.metrics{display:grid;grid-template-columns:repeat(auto-fit,minmax(120px,1fr));gap:12px}.metric{padding:12px;background:#101827;border-radius:8px;color:#b7c5dc}.metric b{display:block;color:white;font-size:25px}small{color:#a7b4c7}
</style></head><body><main><header><div class="logo">PA</div><div><h1>Sound Studio v2</h1><p>PowerArena · private sound library</p></div></header>
<section><h2>SoundPack library</h2><div class="metrics" id="metrics"></div><p>Import the v2 pack built from your organized folder. Import replaces the entire v2 library after validation. Your media stays on this Fire TV.</p>
<label><input id="rights" type="checkbox"> I have permission to copy and use this audio.</label>
<input id="pack" type="file" accept=".powerpack,.zip"><button class="accent" id="import">Import v2 pack</button> <button id="clear">Clear library</button></section>
<section><h2>Arena audio levels</h2><div id="levels"></div><label>CT preferred agent <select id="ctAgent"></select></label><label>T preferred agent <select id="tAgent"></select></label><button id="save">Save audio settings</button><p><small>All agents rotate without immediate repeats. MVP and match-final cues preempt lower-priority audio. Pending clips can be previewed but cannot trigger automatically.</small></p></section>
<section><h2>Preview library</h2><label>Show <select id="category"><option value="">All clips</option><option value="events">Events / MVP</option><option value="ct">CT voices</option><option value="t">T voices</option><option value="pending">Pending cues</option></select></label><input id="search" type="search" placeholder="Search event, agent or filename"><div id="list"></div></section>
<p id="status" role="status" aria-live="polite"></p><p>Return to Arena mode on the TV after setup. Keep the temporary setup URL private.</p></main>
<script>
'use strict';
const $=id=>document.getElementById(id),base=location.pathname+'/',status=$('status');let clips=[],busy=false;
async function req(path,body){const opt=body===undefined?{}:{method:'POST',headers:{'X-PowerArena-Local':'1'},body};const r=await fetch(base+path,opt);if(!r.ok)throw Error((await r.text())||'Request failed: '+r.status);return r;}
function agentOptions(id,team,selected){const el=$(id);el.replaceChildren(new Option('All agents', ''));for(const a of [...new Set(clips.filter(c=>c.team===team).map(c=>c.agent))].sort())el.append(new Option(a,a));el.value=selected||'';}
function render(){
 const category=$('category').value,q=$('search').value.toLowerCase();$('list').replaceChildren();
 for(const c of clips){if(category&&category!==c.category&&category!==c.team)continue;if(q&&!c.path.toLowerCase().includes(q))continue;
 const row=document.createElement('div');row.className='row';const title=document.createElement('strong');title.textContent=c.path;const b=document.createElement('button');b.textContent='Preview on TV';b.onclick=()=>act(()=>req('preview/'+c.id,''),'Preview requested',false);row.append(title,b);$('list').append(row);}
 if(!$('list').children.length)$('list').textContent='No matching clips';
}
async function refresh(){
 const state=await (await req('inventory')).json();if(state.schema_version!==2)throw Error('Sound Studio v2 required');clips=state.clips;
 $('metrics').replaceChildren();for(const [name,count] of [['Total',clips.length],['CT voices',clips.filter(c=>c.team==='ct').length],['T voices',clips.filter(c=>c.team==='t').length],['Pending',clips.filter(c=>c.category==='pending').length]]){const m=document.createElement('div');m.className='metric';const b=document.createElement('b');b.textContent=count;m.append(b,name);$('metrics').append(m);}
 $('levels').replaceChildren();for(const [key,label] of [['announcer','Announcer / event cues'],['voice','Agent voices'],['music','MVP music']]){const l=document.createElement('label'),x=document.createElement('input'),v=document.createElement('span');x.id=key;x.type='range';x.min='0';x.max='100';x.value=state.settings[key];v.textContent=x.value+'%';x.oninput=()=>v.textContent=x.value+'%';l.append(label+' ',x,' ',v);$('levels').append(l);}
 agentOptions('ctAgent','ct',state.settings.ctAgent);agentOptions('tAgent','t',state.settings.tAgent);render();
}
async function act(fn,message,update=true){if(busy)return;busy=true;status.textContent='Working…';try{await fn();if(update)await refresh();status.textContent=message;}catch(e){status.textContent=e.message;}finally{busy=false;}}
$('import').onclick=()=>act(async()=>{if(!$('rights').checked)throw Error('Confirm permission first');const f=$('pack').files[0];if(!f)throw Error('Select a v2 soundpack');if(f.size>128*1024*1024)throw Error('Pack exceeds 128 MiB');await req('pack',f);},'V2 soundpack installed');
$('clear').onclick=()=>{if(confirm('Remove the entire v2 sound library from this TV?'))act(()=>req('clear',''),'Library cleared');};
$('save').onclick=()=>act(()=>req('settings',JSON.stringify({announcer:+$('announcer').value,voice:+$('voice').value,music:+$('music').value,ctAgent:$('ctAgent').value,tAgent:$('tAgent').value})),'Audio settings saved');
$('category').onchange=render;$('search').oninput=render;refresh().catch(e=>status.textContent=e.message);
</script></body></html>
""";}
}
