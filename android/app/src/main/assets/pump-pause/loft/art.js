/* Hand-painted pixel sprites. All geometry is in whole pixels on a small canvas. */
const LoftArt=(()=>{
  const ink='#242139', bright='#fffdf1', gold='#ffbe39', tangerine='#ef7732', lilac='#aea0ef';
  function paint(c){
    const ctx=c.getContext('2d');
    const r=(x,y,w,h,color)=>{ctx.fillStyle=color;ctx.fillRect(Math.round(x),Math.round(y),w,h);};
    function box(x,y,w,h,fill,edge=ink,cut=1){
      r(x+cut,y,w-2*cut,h,edge);r(x,y+cut,w,h-2*cut,edge);
      r(x+cut,y+1,w-2*cut,h-2,fill);r(x+1,y+cut,w-2,h-2*cut,fill);
    }
    function grid(x,y,rows,pal={}){
      const palette={'#':ink,W:bright,Y:gold,O:tangerine,B:'#6e7c9f',S:'#afc8e0',L:'#ede7ff',V:lilac,R:'#fa6365',G:'#71c754',D:'#328462',...pal};
      rows.forEach((row,i)=>[...row].forEach((v,j)=>{if(palette[v])r(x+j,y+i,1,1,palette[v])}));
    }
    function line(x,y,x2,y2,width,color) {
      const n=Math.max(Math.abs(x2-x),Math.abs(y2-y),1);
      const offset=Math.floor(width/2);
      for(let i=0;i<=n;i++)r(x-offset+(x2-x)*i/n,y-offset+(y2-y)*i/n,width,width,color);
    }
    function dot(x,y,a,b,color){
      for(let i=-b;i<=b;i++){
        const w=Math.round(Math.sqrt(1-i*i/(b*b+.8))*a);
        r(x-w,y+i,2*w+1,1,color);
      }
    }
    const plus=(x,y,k,col)=>{r(x-k,y,2*k+1,1,col);r(x,y-k,1,2*k+1,col)};
    return {ctx,r,box,grid,line,dot,plus};
  }
  const stamps={
    energy:[
      '.......######','......#WYYY#','.....#WYYY#','....#WYYO#','...#WYYO#','..#WYYY#####','.#WYYYYYYYY#','#WYYYYYYYO#','#####YYYO#','....#YYO#','...#YYO#','...#YO#','..#YO#','..#O#','..##'],
    hunger:[
      '.......#####','.....##aaaaa#','....#aWWaaaat#','...#aWaaaaaat#','...#aaaaotoat#','..#aaaoaaaatt#','..#aaooaaatt#','..#tooooottt#','...#tooottt#','...#t######','..#WW#','.##WS#','#WWS#','#WS##','.##'],
    muscle:[
      '.....#####','....#aaaaa#','...#aWWaaa#','...#aa#too#','..#aato###','..#aao#..###','.#aWao###aaa#','.#aWaaooaWWaa#','#aaaaaaoaaaaa#','#aaatoaaaaaaa#','#oaaaotoaaaao#','.#toaaaaaaaoo#','..##toooooo##','....#######'],
    endurance:[
      '...###...###','..#GGG#.#GGG#','.#GGGGG#GGGGG#','.#GGGGGGGGGGG#','.#GGWWWWGGGGG#',
      '.#GWGGGGWGGGG#','..#GGGGGGWGG#','...#GGGGGGW#','....#GGGGG#','.....#GGG#','......#G#','.......#'],
    flexibility:[
      '......###','.....#VVV#','.....#VVV#','......###','.....#VVV#','....#WWVV#',
      '...#W#VVVW#','..#W##VVV#W#','.####VVVVV####','#WWVVVVVVVVVWW#','###############'],
    star:['......##','.....#YY#','.....#YY#','....#YWYY#','####YWYYYY####','#WYYYYYYYYYYY#','.#YYYYYYYYYO#','..#YYYYYYYO#','...#YYYYYO#','..#YYYOYYYO#','..#YY#O#YYO#','.#YO#.#.#YOO#','.###.....###'],
    book:['..##########','.##WWWWWWWW#','#a##########','#o#aaaaoooo#','#o#aooooooo#','#o#oYYYYYYo#','#o#oYYYYYYo#','#o#oooooooo#','#o#oooooooo#','#o#oooooRRo#','#o#oooooRRo#','#o#oooooRRt#','#############'],
    controller:['..####....####','.#SSS######SSS#','.#WWWWWWWWWWWW#','#WWW#WWWWWWWGWV#','#WW###WWWWBRWWV#','#VWW#WW##WWWWVV#','#VVWWWWWWWWWVVV#','#VVV########VVV#','#VV#........#VV#','.##..........##'],
    disk:['###########.','#VV#WWWW#VV#','#VV#WW#W#VV#','#VV#WW#W#VV#','#VV######VV#','#VVVVVVVVVV#','#V########V#','#V#WWWWWW#V#','#V#WSSSSW#V#','#V#WWWWWW#V#','#B#LLLLLL#B#','############'],
    sun:['.......#','......#Y#','..#...#Y#...#','. #Y#.#####.#Y#','..## #WWYYY###','....#WWYYYY#','.#.#WYYYYYYO#.#','#Y##WYYYYYYO##Y#','.#.#YYYYYYYO#.#','....#YYYYYO#','..###OOOOOO###','.#Y#.######.#Y#','..#...#Y#....#','......#Y#','.......#'],
    play:['##....##','###...###','####..####','#####.#####','############','#####.#####','####..####','###...###','##....##'],
    gear:['.....####','.....####','.###.####.###','.############','..##########','######..######','#####....#####','#####....#####','######..######','..##########','.############','.###.####.###','.....####','.....####'],
    mute:['.....##','....###','...####','.######..#...#','#######..##.##','#######...###','#######...###','#######..##.##','.######..#...#','...####','....###','.....##'],
    sound:['.....##....#','....###.....#','...####..#..##','.######...#..#','#######...##.##','#######...##.##','#######...##.##','#######...##.##','.######...#..#','...####..#..##','....###.....#','.....##....#'],
    close:['##......##','###....###','.###..###','..######','...####','...####','..######','.###..###','###....###','##......##'],
    clock:['....######','..##WWWWWW##','.#WWWWWWWWWW#','.#WWWW##WWWW#','#WWWWW##WWWWW#','#WWWWW##WWWWW#','#WWWWW##WWWWW#','#WWWWWW##WWWW#','#WWWWWWW##WWW#','#LWWWWWWW##WL#','.#LWWWWWWWWL#','.#LLWWWWWWLL#','..##LLLLLL##','....######'],
    heart:['.####...####','#WRRR#.#RRRR#','#RWWRR#RRRRR#','#RWRRRRRRRRR#','#RRRRRRRRRRR#','#RRRRRRRRRRo#','.#RRRRRRRRo#','..#RRRRRRo#','...#RRRRo#','....#RRo#','.....#o#','......#']
  };
  function icon(c,type){
    if(stamps[type]){
      const rows=stamps[type];
      c.width=Math.max(...rows.map(s=>s.length)); c.height=rows.length;
      paint(c).grid(0,0,rows,{a:type==='muscle'?'#ffcd85':'#ffaf56',t:'#a94a38',o:'#ed803d'});
      return;
    }
    c.width=c.height=32;
    const {ctx,r,box,grid,line,dot,plus}=paint(c);
    if(type==='weight'){
      const steel='#647291',dark='#454764',light='#b1c9de';
      line(4,27,27,4,5,ink);
      line(4,27,27,4,3,steel);
      line(4,26,26,4,1,bright);
      line(4,27,27,4,1,light);
      for(const [x,y,t] of [[3,21,7],[15,5,11],[5,15,11],[21,3,7]]){
        const w=t===11 ? 5:4;
        line(x,y,x+t,y+t,w,ink);
        line(x+1,y,x+t,y+t-1,w-1,ink);
        line(x,y,x+t-1,y+t-1,w-2,steel);
        line(x+1,y-1,x+t,y+t-2,w-2,light);
        line(x-1,y+1,x+t-2,y+t,1,dark);
        line(x+2,y-1,x+4,y+1,1,bright);
        line(x+4,y+3,x+t,y+t-1,1,steel);
      }
      plus(6,6,2,bright);plus(25,25,2,bright);
      r(1,11,2,2,bright);r(30,21,1,1,bright);
    }else if(type==='bowl'){
      line(18,15,24,2,2,ink);line(24,16,30,4,2,ink);
      line(18,16,24,3,1,tangerine);line(24,17,30,5,1,tangerine);
      dot(15,16,11,8,ink);dot(15,16,10,7,bright);
      for(const [x,y] of [[8,14],[6,17],[12,16],[22,14],[25,15],[19,17]]){
        dot(x,y,4,4,ink);dot(x,y,3,3,'#298558');dot(x,y-1,3,2,'#85c846');r(x-1,y-2,2,1,'#e1f288');
      }
      dot(15,14,7,6,ink);dot(15,14,6,5,bright);dot(16,14,3,3,tangerine);dot(16,13,3,2,gold);r(15,12,2,1,bright);
      grid(2,17,['############################','#WWWWWWWWWWWWWWWWWWWWWWWWWW#','.##########################','.#rrrRRRRRRRRRRRRRRRRRRRdd#','..#rrrRWWRRRRRRRRRRRRRddd#','..#rrrRRWWRRRRRRRRRRRdddd#','...#rrrRRRRRRRRRRRRRdddd#','....#rrrrRRRRRRRRRddddd#','.....##rrrrrrrrdddddd##','.......##dddddddddd##','.........##########','.........#WWWWLLLL#','.........##########'],{R:'#ff6951',r:'#ce4150',d:'#923952'});
    }else if(type==='moon'){
      grid(3,3,['.........#####','.......##WWWY#','.....##WWYYY#','....#WWYYYYO#','...#WWYYYYO#','..#WWYYYYYO#','..#WYYYYYYO#','.#WWYYYYYYO#','.#WYYYYYYYO#','#WWYYYYYYYYO#','#WYYYYYYYYYO#','#WYYYYYYYYYYO#','#WYYYYYYYYYYYO##','#YYYYYYYYYYYYYOO####....##','#YYYYYYYYYYYYYYYOOOO####Y#','.#YYYYYYYYYYYYYYYYYYYYYO#','.#OYYYYYYYYYYYYYYYYYYYYO#','..#OYYYYYYYYYYYYYYYYYYO#','..#OOYYYYYYYYYYYYYYYYOO#','...#OOYYYYYYYYYYYYYYOO#','....#OOOYYYYYYYYYYOOO#','.....##OOOOYYYYOOOO##','.......##OOOOOOOO##','.........########']);
      grid(20,3,['...#','..#Y#','..#W#','##WYY##','..#Y#','..#Y#','...#']);
      plus(20,13,2,bright);plus(5,5,1,bright);plus(29,12,1,bright);
      grid(1,19,['......####','.....#WWWW#','..###WWWWWW#','. #WWWWWWWWW###','.#WWWWWWWWWWWW#','#LWWWWWWWWWWWWW#','#VLWWWWWWWWWWWL#','.##############']);
    }
  }
  function decorate(el=document){
    el.querySelectorAll('canvas[data-icon]').forEach(c=>icon(c,c.dataset.icon));
  }
  function backdrop(canvas,night){
    const w=canvas.width=Math.ceil((canvas.clientWidth||innerWidth)/3),h=canvas.height=Math.ceil((canvas.clientHeight||innerHeight)/3);
    const {r,box,plus,ctx}=paint(canvas);
    let seed=147;
    function random(n){seed=(seed*16807)%2147483647;return Math.floor(seed/2147483647*n)}
    const grad=ctx.createLinearGradient(0,0,0,h);
    (night?['#29234d','#68599a','#d09099']:['#91d5ff','#c6edff','#ffefcc']).forEach((v,i)=>grad.addColorStop(i*.5,v));
    r(0,0,w,h,grad);
    if(night)for(let i=0;i<80;i++)plus(random(w),random(h*.7),random(9)?0:1,'#faf1d6');
    const cloud=(x,y,s)=>{
      const levels=[0,3,6,8,8,12,15,15,19,21,21,21,18,16,12,12,13,13,11,6,6,4,4,2];
      const draw=(yOffset,color,trim)=>{
        levels.forEach((a,i)=>{if(a>=trim)r(x+i*3*s,y-a*s+yOffset,3*s,(a+1-trim)*s,color)});
      };
      draw(3*s,night?'#5e5590':'#b1e0f9',0);
      draw(0,night?'#70649a':'#e5f7ff',0);
      draw(0,night?'#8071a7':'#fffdf3',4);
    };
    cloud(-29,27,1);cloud(w*.38,18,1);cloud(w-50,36,1);
    cloud(-69,h*.49,2);cloud(w-70,h*.61,2);cloud(w*.22,h*.62,1);cloud(w*.58,h*.64,2);
    for(let i=0;i<3;i++){
      const colors=night?['#665d94','#4b4b81','#393c6d']:['#bddbef','#9ac6e8','#80aed9'];
      for(let x=-6;x<w;){
        const b=10+random(16);
        const y=h-Math.floor(h*(.08+random(21)/100-i*.065));
        const col=colors[i];
        r(x,y,b,h-y,col);
        r(x+b-4,y,4,h-y,'#50509114');
        r(x+3,y-3,b-8,3,col);
        if(random(3)===0)r(x+4,y-10,1,9,col);
        for(let wy=y+4;wy<h-2;wy+=6)
          for(let wx=x+2;wx<x+b-3;wx+=5)if(random(4))r(wx,wy,2,3,night?'#ffcb9090':'#efffff60');
        x+=b+random(4);
      }
    }
  }
  return {paint,icon,decorate,backdrop};
})();
