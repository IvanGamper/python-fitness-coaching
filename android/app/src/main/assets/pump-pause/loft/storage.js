/* Save adapter. Only this file touches localStorage. */
const FitnessSave = ((game)=>{
  const key='pythonfitness.pump-pause.v1';
  const int=(x,min=0,max=1e9)=>Number.isInteger(x)&&x>=min&&x<=max;
  function validate(rawState) {
    const s={endurance:0,flexibility:0,...rawState};
    const invalid=()=>{throw new Error('Ungültiger Spielstand. Wähle eine Sicherung von Pump & Pause.');};
    if (s.version!==1 || typeof s.name!=='string' || !s.name.trim() || s.name.length>16 ||
      !int(s.minute,480) || !int(s.xp) || !int(s.energy,0,100) || !int(s.hunger,0,100) ||
      !int(s.endurance) || !int(s.flexibility) ||
      !int(s.sessions,0,3) || !int(s.pending,0,25) || !int(s.totalWorkouts,s.sessions) ||
      !int(s.cycles,0,s.totalWorkouts) || typeof s.ate!=='boolean' ||
      !['workout','food','sleep'].includes(s.area) || !Array.isArray(s.log) || s.log.length>game.maxLog) invalid();
    let end=s.minute;
    const log=s.log.map(rawEntry=>{
      const entry={endurance:0,flexibility:0,...rawEntry};
      if(typeof entry.id!=='string' || !game.actionLabel(entry.id) ||
        !int(entry.start,480) || !int(entry.minutes,1,960) || entry.start+entry.minutes!==end ||
        !int(entry.energy,-100,100)||!int(entry.hunger,-100,100)||!int(entry.xp,0,30)||
        !int(entry.endurance)||!int(entry.flexibility)||
        !int(entry.extra,0,10)||typeof entry.complete!=='boolean') invalid();
      end=entry.start;
      return entry;
    });
    return {...Object.fromEntries(Object.keys(game.fresh()).map(k=>[k,s[k]])),log};
  }
  // Import the short JSON format used by the private ChatGPT edition.
  // Entries are newest first. Their end time is the following move's start.
  function fromCompact(s){
    const areas={gym:'workout',food:'food',sleep:'sleep'};
    if(!Object.hasOwn(areas,s.pos)||!Array.isArray(s.log)||s.log.length>game.maxLog)throw Error('Ungültiger Code');
    const log=s.log.map(([start,id,energy,hunger,xp,complete],i)=>({
      start,id:id==='bowl'?'bigMeal':id,energy,hunger,xp,complete,
      minutes:(i===0?s.t:s.log[i-1][0])-start,extra:0
    }));
    return validate({version:1,name:s.name,minute:s.t,energy:s.e,hunger:s.h,xp:s.m,
      pending:s.bonus,sessions:s.reps,ate:s.ate,totalWorkouts:s.total,cycles:s.cycles,
      area:areas[s.pos],log});
  }
  function decode(raw) {
    const data=JSON.parse(raw);
    if(data?.v===1)return {state:fromCompact(data),sound:false,fast:false};
    return {state:validate(data.state),sound:data.sound===true,fast:data.fast===true};
  }
  const encode=(state,sound,fast)=>JSON.stringify({state:validate(state),sound,fast});
  function local(getStore=()=>window.localStorage) {
    return {
      read(){
        try{
          const raw=getStore().getItem(key);
          return raw===null ? null : decode(raw);
        } catch {return {failed:true};}
      },
      write(state,sound,fast){
        try{getStore().setItem(key,encode(state,sound,fast));return true;}catch{return false;}
      }
    };
  }
  return {encode,decode,local};
})(typeof FitnessGame==='undefined'? require('./game.js') : FitnessGame);
if(typeof module!=='undefined') module.exports=FitnessSave;
