(()=>{
'use strict';
// Keep the site's navigation outside the game.
const root=document.getElementById('pump-free').attachShadow({mode:'open'});
root.append(document.getElementById('pump-template').content.cloneNode(true));
const container=root.querySelector('.loft-game');
const G=FitnessGame, A=LoftArt, by=id=>root.getElementById(id);
const modal=by('modal'),content=by('content'),player=by('player');
const store=FitnessSave.local();
const loaded=store.read();
const reduce=window.matchMedia('(prefers-reduced-motion: reduce)');
let state=loaded?.state||G.fresh(),sound=loaded?.sound??false,fast=loaded?.fast??reduce.matches;
let busy=false,noticeTimer,ambient,skyNight,pose='idle',dir=1;
const locations={workout:50,food:17,sleep:85};
const statLabels={energy:'Energie',hunger:'Hunger',xp:'Muskeln',endurance:'Ausdauer',flexibility:'Beweglichkeit'};
const meterColors={energy:'#64d898',hunger:'#ff9c52',xp:'#a790ef'};
const skills=['endurance','flexibility'];
const icon=k=>'<canvas aria-hidden="true" data-icon="'+(k==='xp'?'muscle':k)+'"></canvas>';
const signed=n=>n>0?'+'+n:String(n).replace('-','−');
const tileButtons=root.querySelectorAll('button[data-group]');
let x=locations[state.area],originTime=performance.now();
function clock(m){return 'Tag '+G.day(m)+' · '+G.time(m)}
function paintSky(night){
  skyNight=night;A.backdrop(by('sky'),night);
  container.classList.toggle('dark',night);
}
function light(minute){
  const h=minute%1440/60, night=h>=20||h<6;
  if(skyNight!==night)paintSky(night);
  by('night').style.opacity=night?1:h>=18?.25:h<7?.18:0;
  by('sunset').style.opacity=(h>=17&&h<20)||(h>=6&&h<7)?1:0;
  const phase=night?'moon':'sun';
  if(by('phase').dataset.icon!==phase){
    A.icon(by('phase'),phase);by('phase').dataset.icon=phase;
  }
}
function position(value){
  x=value;player.style.left=value+'%';
  by('room').style.setProperty('--camera',-Math.min(32.43,Math.max(0,value-33.785))+'%');
}
function frame(t){
  if(document.hidden)return;
  const stopped=fast||reduce.matches;
  if(!stopped && !busy)Player.draw(player,pose,t-originTime,dir,G.level(state.xp),stopped);
}
let lastFrame=0;
function loop(t){
  if(t-lastFrame>45){frame(t);lastFrame=t}
  requestAnimationFrame(loop);
}
function soundIcon(){
  const b=by('sound'),label=sound?'Ton ausschalten':'Ton einschalten';
  b.title=label;b.setAttribute('aria-label',label);b.setAttribute('aria-pressed',String(sound));
  A.icon(b.firstElementChild,sound?'sound':'mute');
}
function beep(complete=false){
  if(!sound)return;
  try{
    ambient ||= new (window.AudioContext||window.webkitAudioContext)();
    if(ambient.state==='suspended')ambient.resume().catch(()=>{});
    const start=ambient.currentTime;
    (complete?[523,659,784]:[440,587]).forEach((frequency,i)=>{
      const osc=ambient.createOscillator(),gain=ambient.createGain(),t=start+i*.078;
      osc.type='triangle';osc.frequency.value=frequency;
      osc.connect(gain);gain.connect(ambient.destination);
      gain.gain.setValueAtTime(.0001,t);gain.gain.exponentialRampToValueAtTime(.083,t+.01);
      gain.gain.exponentialRampToValueAtTime(.0001,t+.17);osc.start(t);osc.stop(t+.18);
    });
  }catch{sound=false;soundIcon()}
}
function save(){
  const ok=store.write(state,sound,fast);
  by('saveLabel').textContent=ok?'Lokal gespeichert':'Speichern blockiert';
  by('saveLabel').classList.toggle('danger',!ok);
  return ok;
}
function render(){
  by('day').textContent='Tag '+G.day(state.minute);
  by('time').textContent=G.time(state.minute);
  by('name').textContent=state.name;
  by('level').textContent='Level '+G.level(state.xp);
  Object.keys(meterColors).forEach(k=>{
    const v=k==='xp'?state.xp%100:state[k];
    const m=by(k);m.setAttribute('aria-valuenow',v);m.firstChild.style.width=v+'%';
    by(k+'-value').textContent=v;
  });
  for(const skill of skills) by(skill+'-value').textContent=state[skill];
  light(state.minute);soundIcon();
  Player.draw(player,pose,0,dir,G.level(state.xp),fast||reduce.matches);
}
function notice(message,ms=2800){
  clearTimeout(noticeTimer);
  const el=by('notice');el.hidden=false;el.textContent=message;
  if(ms) noticeTimer=setTimeout(()=>el.hidden=true,ms);
}
function show(title,kind,html){
  by('modalTitle').innerHTML=icon(kind)+title;
  content.innerHTML=html;A.decorate(modal);
  if(!modal.open)modal.showModal();
  modal.scrollTop=0;modal.querySelector('.dismiss').focus({preventScroll:true});
}
function effects(change){
  return '<span class="effects">'+Object.keys(statLabels).filter(k=>change[k]).map(k=>
    '<span aria-label="'+statLabels[k]+' '+signed(change[k])+'" title="'+statLabels[k]+'">'+icon(k)+signed(change[k])+'</span>').join('')+'</span>';
}
function summary(){
  return '<div class="summary"><time>'+clock(state.minute)+'</time><span>'+icon('energy')+state.energy+'</span><span>'+icon('hunger')+state.hunger+'</span><span>'+icon('muscle')+(state.xp%100)+'</span></div>';
}
function menu(group){
  if(busy)return;
  beep();
  const hints={
    workout:'Curls und Bankdrücken bringen Muskelpunkte und einen Schlafbonus. Auf dem Rad sammelst du Ausdauer, beim Middle Split Beweglichkeit. Nach drei Einheiten sind 6 Stunden Schlaf nötig.',
    food:'Je niedriger der Hunger, desto besser. Mit höchstens 55 Hunger vor dem Schlafen bekommst du den vollen Schlafbonus.',
    sleep:state.pending ? 'Ab 6 Stunden Schlaf bekommst du '+G.preview(state,'night').bonus+' von '+state.pending+' möglichen Muskelpunkten als Schlafbonus. Für den vollen Bonus darf dein Hunger höchstens 55 betragen.' : 'Nach mindestens 6 Stunden Schlaf kannst du wieder drei Einheiten trainieren.',
    wait:'Während der Pause vergehen die Stunden. Du verbrauchst Energie und bekommst Hunger.'
  };
  const rows=Object.keys(G.choices).filter(id=>G.choices[id][0]===group).map(id=>{
    const p=G.preview(state,id);
    const detail=p.reason?'<em>'+p.reason+'</em>':effects(p.change)+
      (p.extra?'<span class="tip">+'+p.extra+' Punkte bei erholsamem Schlaf</span>':'')+
      (p.tip?'<span class="tip">'+p.tip+'</span>':'');
    return '<button class="choice" data-id="'+id+'" data-group="'+group+'" '+(p.reason?'disabled':'')+'><span class="row-title">'+p.label+
      '<small>'+(p.minutes<=960?G.duration(p.minutes):'')+'</small></span>'+detail+'</button>';
  }).join('');
  show(G.groups[group].label,G.groups[group].icon,summary()+rows+'<p class="tip">'+hints[group]+'</p>');
  content.querySelectorAll('[data-id]').forEach(btn=>btn.onclick=()=>act(btn.dataset.id));
}
function journal(){
  if(busy)return;
  const goals=[[state.sessions,'Trainieren'],[state.ate,'Essen'],[false,'6 Std. Schlaf']];
  const rows=state.log.map(e=>{
    const label=G.actionLabel(e.id);
    return '<div class="entry"><div class="row-title"><strong>'+label+'</strong><time>'+clock(e.start)+'</time></div>'+
     '<div class="line">'+effects(e)+'<span class="tip">'+G.duration(e.minutes)+'</span></div>'+
     (e.complete?'<span class="tip">Tagesziel geschafft · 5 Bonuspunkte enthalten</span>':'')+'</div>';
  }).join('');
  show('Tagebuch','book',summary()+
   '<h3>Tagesziel · +5 Muskelpunkte</h3><div class="checks">'+goals.map(([done,text])=>
     '<span class="'+(done?'done':'')+'">'+(done?'✓ ':'○ ')+text+'</span>').join('')+
   '</div><p class="tip">Trainiere und iss in beliebiger Reihenfolge. Schließe dann den Tag mit mindestens 6 Stunden Schlaf ab. Danach startet das nächste Ziel.</p>'+
   '<p><b>'+G.mood(state)+'</b> · '+state.totalWorkouts+(state.totalWorkouts===1?' Training':' Trainings')+' · '+state.cycles+(state.cycles===1?' Tagesziel':' Tagesziele')+'<br>Schlafbonus bis zu <b>+'+state.pending+'</b> · Noch <b>'+(100-state.xp%100)+'</b> '+(state.xp%100===99?'Punkt':'Punkte')+' bis Level '+(G.level(state.xp)+1)+'</p>'+
   '<h3>Verlauf</h3>'+(rows||'<p class="tip">Dein erster Tag beginnt. Wähle eine Aktion im Loft.</p>'));
}
function help(){
  if(busy)return;
  show('Spielhilfe','controller',
   '<p>Tippe auf das Fitnessstudio, die Küche oder das Bett. Du kannst auch die drei Aktionsknöpfe benutzen. Erst die Wahl einer Variante lässt Zeit vergehen.</p>'+
   '<p><b>Training</b> kostet Energie und erhöht den Hunger. Krafttraining als dritte Einheit bringt weniger Muskelpunkte. Radfahren und Middle Split geben eigene Fortschrittspunkte. Nach drei Einheiten ist Erholung nötig.</p>'+
   '<p><b>Essen</b> senkt den Hunger. Je weniger der orange Balken gefüllt ist, desto satter bist du.</p>'+
   '<p><b>Schlaf</b> lädt die Energie auf. Ab 6 Stunden erhältst du den gesammelten Schlafbonus. Bei mehr als 55 Hunger vor dem Schlafen bekommst du die Hälfte, aufgerundet.</p>'+
   '<p><b>Level</b> steigen alle 100 Muskelpunkte. Dann beginnt der Balken bei 0 und überschüssige Punkte zählen weiter. Im Tagebuch findest du dein Tagesziel und die letzten 80 Aktionen.</p>'+
   '<p><b>Steuerung</b> · 1 Training, 2 Essen, 3 Schlaf, 4 Zeit, T Tagebuch, Esc Schließen.</p>'+
   '<p class="tip">Die Spielwerte sind frei erfunden. Dein Fortschritt bleibt in diesem Browser. Sichere ihn in den Einstellungen, bevor du die Browserdaten löschst oder die Website wechselst.</p>');
}
function settings(){
  if(busy)return;
  show('Einstellungen','gear',
   '<label class="line">Name<input type="text" maxlength="16" id="newName" autocomplete="off"></label>'+
   '<label class="line">Aktionen ohne Animation<input type="checkbox" id="fast"></label>'+
   '<button class="minor primary" id="apply">Übernehmen</button>'+
   '<h3>Spielstand</h3><p class="tip">Der Browser speichert lokal. Eine Sicherung lässt sich auch auf einem anderen Gerät laden.</p>'+
   '<span id="err" class="danger" role="alert" hidden></span>'+
   '<details id="codeField"><summary>Speichercode aus der privaten Version</summary>'+
   '<textarea aria-label="Speichercode einfügen" id="paste" maxlength="300000" spellcheck="false" placeholder="Kopierten Speichercode hier einfügen"></textarea>'+
   '<button class="minor" id="readCode">Code laden</button></details>'+
   '<button class="plain danger" id="reset">Neues Spiel starten</button>');
  by('newName').value=state.name;by('fast').checked=fast;
  by('apply').onclick=()=>{
    state={...state,name:by('newName').value.trim()||state.name};fast=by('fast').checked;
    modal.close();save();render();
  };
  by('newName').onkeydown=e=>{if(e.key==='Enter')by('apply').click()};
  by('reset').onclick=()=>confirmChange('Neues Spiel','Dein Fortschritt wird gelöscht. Du beginnst wieder an Tag 1.','Neu starten',{state:{...G.fresh(),name:state.name},sound,fast});
  by('readCode').onclick=()=>{
    try{
      const data=FitnessSave.decode(by('paste').value.trim());
      confirmChange('Spiel laden','Den Spielstand von '+clock(data.state.minute)+' auf Level '+G.level(data.state.xp)+' übernehmen? Dein aktueller Stand wird ersetzt.','Laden',data);
    }catch{
      by('err').hidden=false;
      by('err').textContent='Der Code ist ungültig. Dein Spielstand bleibt erhalten.';
    }
  };
}
function confirmChange(title,info,label,data){
  show(title,'disk','<p>'+info+'</p><div class="line"><button class="minor" id="cancel">Abbrechen</button><button class="minor primary" id="ok">'+label+'</button></div>');
  by('cancel').onclick=settings;
  by('ok').onclick=()=>{
    ({state,sound,fast}=data);modal.close();position(locations[state.area]);render();save();notice(clock(state.minute));
  };
}
function animate(action,oldTime){
  if(fast||reduce.matches)return Promise.resolve();
  return new Promise(resolve=>{
    const start=performance.now(),from=x,to=locations[action.group]??x;
    const walking=Math.abs(from-to)*17;
    const actionPose=action.group==='workout'?action.id:action.group;
    const length={workout:2200,sleep:1580,wait:650}[action.group]??1350;
    function tick(now){
      const elapsed=now-start;
      if(elapsed<walking){
        pose='walk';dir=to<from?-1:1;
        position(from+(to-from)*elapsed/walking);
      }else if(elapsed<walking+length){
        if(pose!==actionPose)originTime=now;
        pose=actionPose;dir=1;
        const sleeping=pose==='sleep';
        position(sleeping?87:to);
        player.style.bottom=sleeping?'34%':'';
        const fraction=(elapsed-walking)/length;
        const m=oldTime+Math.round(action.minutes*fraction);
        by('day').textContent='Tag '+G.day(m);by('time').textContent=G.time(m);
        light(m);
      }else{ resolve();return; }
      Player.draw(player,pose,now-originTime,dir,G.level(state.xp),false);
      requestAnimationFrame(tick);
    }
    requestAnimationFrame(tick);
  });
}
async function act(id){
  if(busy)return;
  const p=G.preview(state,id);
  if(p.reason)return;
  const before=state;
  busy=true;modal.close();container.classList.add('busy');
  // Keep the clock and the avatar in sight when the controls were below the fold.
  by('loft').scrollIntoView({block:'nearest',behavior:'instant'});
  root.querySelectorAll('#shell button').forEach(b=>b.disabled=true);
  root.querySelector('.tile[data-group="'+p.group+'"]')?.classList.add('active');
  beep();state=G.advance(state,id);
  // Persist the whole move before the first animation frame, even if the tab closes.
  const saved=save();notice(p.label+' · '+G.duration(p.minutes),0);
  try{await animate(p,before.minute)}
  finally{
    pose='idle';dir=1;position(locations[state.area]);player.style.bottom='';
    container.classList.remove('busy');root.querySelector('.tile.active')?.classList.remove('active');
    root.querySelectorAll('#shell button').forEach(b=>b.disabled=false);busy=false;
    render();beep(true);
    const leveled=G.level(before.xp)!==G.level(state.xp);
    const result=Object.keys(statLabels).filter(k=>p.change[k]).map(k=>statLabels[k]+' '+signed(p.change[k])).join(' · ');
    const prefix=leveled?'Level '+G.level(state.xp)+'! ':p.complete?'Tagesziel geschafft! ':'';
    notice(saved?prefix+(result||clock(state.minute)):'Speichern blockiert. Sichere das Spiel in den Einstellungen.',leveled||!saved?4300:2700);
  }
}
by('meters').innerHTML=Object.entries(meterColors).map(([k,color])=>
  '<div class="meter">'+icon(k)+'<span>'+statLabels[k]+'</span>'+
  '<div class="track" role="progressbar" id="'+k+'" aria-label="'+statLabels[k]+'" aria-valuemin="0" aria-valuemax="100"><div style="--color:'+color+'"></div></div>'+
  '<b><span id="'+k+'-value"></span><small> / 100</small></b></div>').join('');
by('skill-points').innerHTML=skills.map(skill=>
  '<div><dt>'+statLabels[skill]+'</dt><dd id="'+skill+'-value"></dd></div>').join('');
A.decorate(root);Player.portrait(by('face'));
tileButtons.forEach(b=>b.onclick=()=>menu(b.dataset.group));
by('journal').onclick=journal;by('settings').onclick=settings;by('help').onclick=help;
by('sound').onclick=()=>{sound=!sound;beep(true);soundIcon();save()};
modal.querySelector('.dismiss').onclick=()=>modal.close();
modal.addEventListener('click',e=>{
  if(e.target!==modal)return;
  const r=modal.getBoundingClientRect();
  if(e.clientX<r.left||e.clientX>r.right||e.clientY<r.top||e.clientY>r.bottom)modal.close();
});
window.addEventListener('keydown',e=>{
  if(document.body.classList.contains("menu-open")||e.repeat||busy||modal.open||e.altKey||e.ctrlKey||e.metaKey)return;
  const group=['workout','food','sleep','wait'][Number(e.key)-1];
  if(group)menu(group);
  if(e.key.toLowerCase()==='t')journal();
});
new ResizeObserver(()=>paintSky(skyNight)).observe(container);
position(x);render();
if(loaded?.failed){by('saveLabel').textContent='Spielstand nicht geladen';notice('Speicher nicht lesbar. Neue Aktionen starten einen neuen Spielstand.',6000)}
else if(!loaded) by('saveLabel').textContent='Speichert beim Spielen';
requestAnimationFrame(loop);
})();

window.pumpPauseFiles = {
  exportBackup(){
    return busy ? null : FitnessSave.encode(state,sound,fast);
  },
  importBackup(text){
    if(busy)return 'busy';
    try{
      const data=FitnessSave.decode(text);
      confirmChange('Spiel laden','Diese Sicherung ('+clock(data.state.minute)+', Level '+G.level(data.state.xp)+') ersetzt deinen aktuellen Spielstand.','Laden',data);
      return 'confirm';
    }catch{
      return 'invalid';
    }
  }
};
