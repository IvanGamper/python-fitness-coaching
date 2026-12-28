/* Pure rules. All units are game minutes or points. No DOM, I/O or wall clock. */
const FitnessGame = (() => {
  const DAY = 1440;
  const maxLog = 80;
  const groups = {
    workout: {label:'Trainieren', icon:'weight'},
    food: {label:'Essen', icon:'bowl'},
    sleep: {label:'Schlafen', icon:'moon'},
    wait: {label:'Zeit vorspulen', icon:'clock'}
  };
  const choices = {
    quick:   ['workout','Kurzhantel-Curls',       30,-14,10, 4, 3],
    lift:    ['workout','Langhantel-Bankdrücken',  60,-25,18, 8, 6],
    bike:    ['workout','Fahrradfahren',           30,-18,14, 0, 0, {endurance:6}],
    split:   ['workout','Middle Split',            20, -6, 4, 0, 0, {flexibility:5}],
    snack:   ['food','Banane',               15,  4,-16],
    meal:    ['food','Reis mit Ei',          30,  9,-35],
    bigMeal: ['food','Große Protein-Bowl',   60, 15,-58],
    nap:     ['sleep','Nickerchen',          60, 16, 5],
    night:   ['sleep','Ausschlafen',        480, 86,30],
    morning: ['sleep','Bis 08:00 Uhr',       0],
    hour:    ['wait','Eine Stunde Pause',    60],
    rest:    ['wait','Vier Stunden Pause',    240],
    evening: ['wait','Bis 22:00 Uhr',        0]
  };
  // Keep old intensive workouts readable in saved journals.
  function actionLabel(id) {
    if(id==='heavy') return 'Intensivtraining';
    return Object.hasOwn(choices,id) ? choices[id][1] : undefined;
  }
  const pad = x => String(x).padStart(2,'0');
  const clamp = n => Math.max(0,Math.min(100,n));
  const day = minutes => 1 + Math.floor(minutes/DAY);
  const time = minutes => pad(Math.floor(minutes/60)%24)+':'+pad(minutes%60);
  const level = xp => 1 + Math.floor(xp/100);
  const duration = m => [m>=60 ? Math.floor(m/60)+' Std.' : '',m%60 ? m%60+' Min.' : ''].filter(Boolean).join(' ');
  const fresh = () => ({
    version:1, name:'Ivan', minute:480, energy:80, hunger:30, xp:15, endurance:0, flexibility:0,
    pending:0, sessions:0, ate:false, totalWorkouts:0, cycles:0, area:'workout', log:[]
  });
  const mood = s => s.hunger>=80 ? 'Hungrig' : s.energy<=20 ? 'Erschöpft' :
    s.sessions>=3 ? 'Erholungszeit' : s.energy<=40 ? 'Müde' :
    s.hunger>=60 ? 'Appetit' : s.energy>=75 ? 'Topfit' : 'Fit';
  function preview(s,id) {
    if(!Object.hasOwn(choices,id)) throw new Error('Unbekannte Aktion');
    let [group, label, minutes, energy, hunger, xp=0, extra=0, focus={}] = choices[id];
    const {endurance=0, flexibility=0} = focus;
    let reason='', tip='', bonus=0, recovery=false, complete=false;
    const now = s.minute%DAY;
    if(group==='workout'){
      if(s.sessions>=3) reason='Erst 6 Stunden schlafen';
      else if(s.energy < -energy) reason='Zu müde – erst schlafen';
      else if(s.hunger+hunger>100) reason='Zu hungrig – erst essen';
      if(s.sessions===2 && xp) {
        xp = Math.ceil(xp/2);
        extra = Math.ceil(extra/2);
        tip='Dritte Einheit, halber Muskelzuwachs';
      }
    } else if(group==='food'){
      if(s.hunger<10) reason='Du bist noch satt';
    } else if(group==='sleep') {
      if(id==='morning') {
        minutes=(DAY+480-now)%DAY || DAY;
        if(minutes>960) reason='Ab 16:00 Uhr möglich';
        energy=Math.round(minutes*0.18);
        hunger=Math.round(minutes/16);
      }
      recovery=minutes>=360;
      if(!recovery&&s.sessions) tip='Zu kurz für den Schlafbonus';
      if(recovery) {
        bonus=s.hunger<=55 ? s.pending : Math.ceil(s.pending/2);
        complete=Boolean(s.sessions && s.ate);
        xp=bonus+(complete?5:0);
        if(complete) tip='Davon 5 Punkte fürs Tagesziel';
        else if(bonus) tip='Schlafbonus aus dem Training';
      }
    } else {
      if(id==='evening'){
        minutes=(DAY+1320-now)%DAY || DAY;
        if(minutes>960) reason='Ab 06:00 Uhr möglich';
      }
      energy=-Math.ceil(minutes/20);
      hunger=Math.ceil(minutes/12);
    }
    const change={
      energy:clamp(s.energy+energy)-s.energy,
      hunger:clamp(s.hunger+hunger)-s.hunger,
      xp, endurance, flexibility
    };
    if(!reason&&!change.energy&&!change.hunger&&!xp) reason='Erst etwas essen';
    return {id,group,label,minutes,change,extra,reason,tip,recovery,complete,bonus};
  }
  function advance(s,id) {
    const p=preview(s,id);
    if(p.reason) throw new RangeError(p.reason);
    const {energy,hunger,xp,endurance,flexibility}=p.change;
    const next={
      ...s, minute:s.minute+p.minutes, energy:s.energy+energy, hunger:s.hunger+hunger,
      xp:s.xp+xp, endurance:s.endurance+endurance, flexibility:s.flexibility+flexibility
    };
    if(p.group!=='wait') next.area=p.group;
    if(p.group==='workout') {
      next.sessions++;
      next.totalWorkouts++;
      next.pending+=p.extra;
    }
    if(p.group==='food') next.ate=true;
    if(p.recovery) {
      next.pending=0;
      next.sessions=0;
      next.ate=false;
      if(p.complete) next.cycles++;
    }
    next.log=[{id,start:s.minute,minutes:p.minutes,...p.change,extra:p.extra,complete:p.complete},...s.log].slice(0,maxLog);
    return next;
  }
  return {fresh,groups,choices,actionLabel,day,time,duration,level,mood,preview,advance,maxLog};
})();
if(typeof module!=='undefined') module.exports=FitnessGame;
