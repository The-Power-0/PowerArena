"use strict";
const $ = id => document.getElementById(id);
const arena = $("arena");
const demo = new URLSearchParams(location.search).get("demo") === "1";
const reduced = matchMedia("(prefers-reduced-motion: reduce)").matches;
const titles = {
  idle:["POWERARENA","Waiting for your match"],
  warmup:["WARMUP","Find your rhythm"],
  freeze:["GET READY","Buy phase"],
  live:["IN THE ARENA","Round in progress"],
  round_win:["ROUND WON","Keep the momentum"],
  round_loss:["ROUND LOST","Reset and refocus"],
  round_over:["ROUND COMPLETE","Scoreboard updated"],
  intermission:["INTERMISSION","Take a breath"],
  match_win:["VICTORY","Match complete"],
  match_loss:["MATCH COMPLETE","Come back stronger"],
  match_draw:["DRAW","Match complete"]
};
const palette = {
  idle:[118,147,204],warmup:[136,143,205],freeze:[108,151,219],
  round_win:[47,220,151],round_loss:[230,63,82],round_over:[155,166,196],
  intermission:[161,143,222],match_win:[244,192,91],match_loss:[219,79,101],
  match_draw:[150,170,200]
};
let scene="idle", nextColor=palette.idle, color=palette.idle.slice(), lastKey="", demoId=0;
let demoTeam="CT", beat=0, lastPayload="";
function setState(s, status){
  const payload=JSON.stringify(s)+status;
  if(payload===lastPayload)return;
  lastPayload=payload;
  const valid=Object.prototype.hasOwnProperty.call(titles,s.scene);
  scene=valid?s.scene:"idle";
  arena.dataset.scene=scene;
  arena.dataset.team=s.team||"CT";
  nextColor=s.mvp?[255,199,75]:(scene==="live"?(s.team==="T"?[255,156,64]:[66,155,252]):palette[scene]||palette.idle);
  arena.style.setProperty("--accent",`rgb(${nextColor.join(",")})`);
  arena.style.setProperty("--accent-rgb",nextColor.join(","));
  const [headline,subtitle]=titles[scene];
  $("headline").textContent=headline;
  $("subtitle").textContent=subtitle;
  $("eyebrow").textContent=scene==="idle"?"THE POWER • GAME ROOM":s.team==="T"?"TERRORIST SIDE":s.team==="CT"?"COUNTER-TERRORIST SIDE":"MATCH DISPLAY";
  $("map-name").textContent=s.map?s.map.replace(/^(de_|cs_)/,"").replace(/_/g," ").toUpperCase():"GAME ROOM";
  $("game-mode").textContent=s.game_mode?s.game_mode.replace(/_/g," ").toUpperCase():"COUNTER-STRIKE 2";
  const score=s.score;
  const visible=scene!=="idle"&&score;
  $("scoreboard").hidden=!visible;
  if(visible){
    $("score-ct").textContent=score.CT;
    $("score-t").textContent=score.T;
    const total=score.CT+score.T;
    const completed=scene.startsWith("round_")||scene.startsWith("match_")||scene==="intermission";
    $("round-label").textContent=scene.startsWith("match_")?"FINAL SCORE":scene==="warmup"?"WARMUP":`ROUND ${Math.max(1,total+(completed?0:1))}`;
    const pips=$("round-track");
    pips.replaceChildren();
    // Score proportions, not chronological round history.
    const num=Math.min(24,Math.max(12,total));
    const ct=total>num?Math.round(num*score.CT/total):score.CT;
    const t=total>num?num-ct:score.T;
    for(let i=0;i<num;i++){
      const p=document.createElement("i");if(i<ct)p.className="ct-pip";else if(i<ct+t)p.className="t-pip";
      pips.append(p);
    }
  }
  $("mvp").hidden=!s.mvp||scene==="idle";
  $("mvp").textContent=s.mvp?`MVP SPOTLIGHT • ${s.mvp.toUpperCase()}`:"";
  $("player-row").hidden=!visible||!s.players||!s.players.some(p=>p.stats);
  for(let i=0;i<2;i++){
    const card=$("player-"+i),p=s.players&&s.players[i];
    if(!p){card.hidden=true;continue;}
    card.hidden=false;
    card.querySelector(".player-name").textContent=p.name;
    card.querySelector(".player-caption").textContent=p.stats?"COMPLETED-ROUND TOTALS":"NO COMPLETED-ROUND DATA";
    for(const stat of card.querySelectorAll("[data-stat]"))stat.textContent=p.stats?p.stats[stat.dataset.stat]??"—":"—";
  }
  $("connection-text").textContent=status;
  $("connection-dot").className="connection-dot "+(demo?"demo":status==="CONNECTED"?"online":"");
  $("footer-status").textContent=demo?"DEMO • NOT LIVE":"COMPETITIVE-CONSERVATIVE";
  const key=scene+":"+s.scene_id;
  if(lastKey!==key){
    lastKey=key;beat=0.95;
    arena.classList.remove("scene-change");
    void arena.offsetWidth;
    arena.classList.add("scene-change");
  }
}
const idle=()=>({scene:"idle",scene_id:-1,players:[]});
async function poll(){
  const controller=new AbortController();
  const timeout=setTimeout(()=>controller.abort(),3000);
  try{
    const res=await fetch("/api/v1/state",{cache:"no-store",signal:controller.signal});
    if(!res.ok)throw Error("offline");
    setState(await res.json(),"CONNECTED");
  }catch(e){setState(idle(),"DISCONNECTED");}
  finally{clearTimeout(timeout);setTimeout(poll,750);}
}
function showDemo(mode){
  if(mode==="team"){demoTeam=demoTeam==="CT"?"T":"CT";mode=scene==="idle"?"live":scene;}
  const mvp=mode==="mvp";
  if(mvp)mode="round_win";
  setState(mode==="idle"?idle():{
    scene:mode,scene_id:++demoId,map:"de_mirage",game_mode:"premier",team:demoTeam,
    score:{CT:mode==="match_win"?(demoTeam==="CT"?13:9):9,T:mode==="match_win"?(demoTeam==="T"?13:9):7},
    mvp:mvp?"Player Two":null,players:[
      {name:"Player One",stats:{kills:18,deaths:10,assists:4,mvps:3}},
      {name:"Player Two",stats:{kills:15,deaths:11,assists:6,mvps:4}}
    ]
  },"DEMO");
  document.querySelectorAll("#demo-controls button[data-demo]").forEach(b=>b.classList.toggle("active",b.dataset.demo===(mvp?"mvp":mode)));
}
if(demo){
  arena.dataset.demo="true";$("demo-controls").hidden=false;
  document.querySelectorAll("#demo-controls button[data-demo]").forEach(b=>b.addEventListener("click",()=>showDemo(b.dataset.demo)));
  showDemo("live");
}else{setState(idle(),"CONNECTING");poll();}
$("fullscreen").addEventListener("click",()=>{
  if(document.fullscreenElement){document.exitFullscreen?.().catch(()=>{});}
  else{document.documentElement.requestFullscreen?.().catch(()=>{});}
});
document.addEventListener("keydown",e=>{
  if(e.key.toLowerCase()==="f"&&!e.ctrlKey&&!e.metaKey){$("fullscreen").click();}
});

// A single low-resolution canvas layer, capped at 30 FPS. Time-based movement,
// no video decoding, audio, textures, WebGL or layout changes per frame.
const canvas=$("atmosphere"),ctx=canvas.getContext("2d",{alpha:false});
const particles=Array.from({length:38},()=>({x:Math.random(),y:Math.random(),r:Math.random()*1.3+.3,v:.006+Math.random()*.012}));
let w=1,h=1,last=0,phase=0;
function resize(){
  const scale=Math.min(1,960/Math.max(1,innerWidth),540/Math.max(1,innerHeight));
  canvas.width=Math.max(1,Math.round(innerWidth*scale));
  canvas.height=Math.max(1,Math.round(innerHeight*scale));
  w=canvas.width;h=canvas.height;
}
window.addEventListener("resize",resize);resize();
function draw(t){
  requestAnimationFrame(draw);
  const step=reduced?200:33.3;
  if(t-last<step)return;
  const dt=Math.min(.1,(t-last)/1000);last=t;
  if(document.hidden)return;
  phase+=reduced?0:dt;
  beat=Math.max(0,beat-dt*.65);
  color=color.map((v,i)=>v+(nextColor[i]-v)*Math.min(1,dt*3));
  const rgb=color.map(Math.round).join(",");
  ctx.fillStyle="#05070c";ctx.fillRect(0,0,w,h);
  for(let i=0;i<3;i++){
    const x=w*(.18+.32*i+Math.sin(phase*.15+i*1.6)*.1);
    const y=h*(.43+Math.cos(phase*.18+i)*.21);
    const g=ctx.createRadialGradient(x,y,0,x,y,w*.58);
    g.addColorStop(0,`rgba(${rgb},${.14+beat*.045})`);
    g.addColorStop(1,`rgba(${rgb},0)`);
    ctx.fillStyle=g;ctx.fillRect(0,0,w,h);
  }
  ctx.lineWidth=.75;
  for(let j=0;j<5;j++){
    ctx.beginPath();
    for(let x=0;x<=w+12;x+=12){
      let y=h*(.68+j*.048)+Math.sin(x/w*7+phase*.5+j*.48)*h*.065+
        Math.sin(x/w*12-phase*.27+j)*h*.025;
      if(x===0)ctx.moveTo(x,y);else ctx.lineTo(x,y);
    }
    ctx.strokeStyle=`rgba(${rgb},${.09+j*.022})`;ctx.stroke();
  }
  ctx.strokeStyle="rgba(200,220,255,.035)";
  for(let i=-5;i<16;i++){ctx.beginPath();ctx.moveTo(i*w/12,0);ctx.lineTo((i+4)*w/12,h);ctx.stroke();}
  for(const p of particles){
    p.y-=reduced?0:dt*p.v*(scene==="match_win"?2.5:1);
    if(p.y<0){p.y=1;p.x=Math.random();}
    ctx.fillStyle=`rgba(${rgb},${.2+p.r*.18})`;ctx.beginPath();
    ctx.arc(p.x*w,p.y*h,p.r,0,Math.PI*2);ctx.fill();
  }
}
if(ctx)requestAnimationFrame(draw);
