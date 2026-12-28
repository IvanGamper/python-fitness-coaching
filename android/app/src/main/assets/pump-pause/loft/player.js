const Player = (()=>{
  const edge='#20192f',skin='#ffb475',shine='#ffdb9c',shade='#d9704a',dark='#a84336',navy='#3e4563',white='#fffcf0',blue='#8998bc',red='#f34e32';
  const face=[
    '......##....###',
    '....##HH####hhh##.##',
    '...#hHhhHHhhhHHhh#h#',
    '..#hhHlhhhHHHhhhhhh#',
    '.##hhlhhHHhhhhhHHhhh#',
    '#hHhhhhhhhhhHhhhhhHh#',
    '.#hhHhhhhhHhhhHHhhhH#',
    '#hhhhhHHhhhhHHh#HhH#',
    '.#HhhhhHhhHHh#aS###',
    '.#hHhhHHH##aaSsssss#',
    '.#HHhHH#SSsssssssss#',
    '..#HHHh#Ssss###ss###',
    '..##HH#Ssssssssssss#',
    '.#aa#H#Ssssssswssss#',
    '.#SsS#sSsssssssssws#',
    '.#aSS#sSsssssssasss#',
    '..###HSAsssssssssss#',
    '....#HaaSsssss###s#',
    '.....#aaaSSsssssSa#',
    '......##aaaaSSSaa#',
    '........#########'
  ];
  const headPalette={H:'#302038',h:'#503143',l:'#805055',s:skin,S:'#ef915b',a:shade,A:dark,w:shine,'#':edge};
  function head(p,x,y,blink,eating=false){
    p.grid(x,y,face,headPalette);
    const {r}=p;
    for(const a of [13,18]){
      r(x+a-1,y+13,2,2,skin);
      if(!blink){r(x+a-1,y+13,2,3,edge);r(x+a-1,y+13,1,1,'#655260')}
      else r(x+a-1,y+14,2,1,edge);
    }
    if(eating)r(x+14,y+16,3,2,edge);
  }
  function portrait(c) {
    c.width=c.height=25;
    const p=LoftArt.paint(c);
    p.box(2,20,20,10,'#fc5c25');p.box(8,16,9,7,shade);head(p,1,0,false);
  }
  function limb(p,start,joint,end,width,color=skin){
    for(const [thickness,ink] of [[width+2,edge],[width,color]]){
      p.line(...start,...joint,thickness,ink);
      p.line(...joint,...end,thickness,ink);
    }
  }
  function benchPress(p,t,blink){
    const {ctx,r,box,line,dot}=p;
    const barY=32-Math.round(19*(.5-.5*Math.cos(t*2*Math.PI/940)));
    dot(42,74,31,2,'#2d1f3090');
    // Bench and legs. The near foot stays planted as the bar moves.
    box(21,54,38,7,navy);
    r(23,55,34,2,blue);
    box(24,60,5,11,navy);
    box(51,60,5,11,navy);
    box(19,70,15,4,blue);
    box(47,70,15,4,blue);
    limb(p,[51,48],[63,49],[64,67],5,shade);
    box(61,67,11,6,white);
    limb(p,[53,49],[65,54],[69,69],6);
    box(65,68,12,6,white);
    r(68,71,7,1,blue);
    line(28,48,51,49,13,edge);
    line(28,48,48,49,10,'#ff7b32');
    line(30,46,47,47,2,'#ffb547');
    box(46,45,11,10,navy);
    ctx.save();
    ctx.translate(22,51);
    ctx.rotate(-Math.PI/2);
    head(p,-10,-11,blink);
    ctx.restore();
    // Two hands follow the bar, with elbows opening as it rises.
    const elbowY=Math.round((barY+49)/2)+6;
    limb(p,[32,46],[28,elbowY],[32,barY],5,shade);
    limb(p,[38,48],[50,elbowY],[48,barY],5);
    box(15,barY-2,51,5,blue);
    r(17,barY-1,47,1,white);
    for(const x of [18,57]){
      box(x,barY-8,6,17,navy);
      box(x+1,barY-7,4,15,blue);
      r(x+2,barY-5,1,10,'#abc8e2');
    }
    box(30,barY-3,5,6,skin);
    box(46,barY-3,5,6,skin);
  }
  function cycle(p,t,blink){
    const {r,box,line,dot}=p;
    const angle=t*2*Math.PI/650;
    const pedal=phase=>[46+Math.round(9*Math.cos(phase)),58+Math.round(8*Math.sin(phase))];
    const far=pedal(angle+Math.PI);
    const near=pedal(angle);
    dot(43,75,31,2,'#2d1f3090');
    // The flywheel, pedals and frame stay anchored to the floor.
    box(14,71,58,4,navy);
    box(20,66,8,7,blue);
    box(57,66,8,7,blue);
    dot(56,58,13,13,edge);
    dot(56,58,11,11,navy);
    dot(56,58,9,9,blue);
    line(56,58,56+Math.round(Math.cos(angle)*8),58+Math.round(Math.sin(angle)*8),2,white);
    limb(p,[32,46],[45,48],far,5,shade);
    box(far[0]-3,far[1]-3,8,5,white);
    line(32,47,44,66,6,edge);
    line(32,47,44,66,3,'#43a58f');
    line(44,66,62,37,6,edge);
    line(44,66,62,37,3,'#43a58f');
    box(25,45,15,5,navy);
    line(62,37,60,29,4,edge);
    box(54,27,13,5,navy);
    line(46,58,...near,3,edge);
    dot(46,58,3,3,blue);
    limb(p,[32,44],[46,46+Math.round(Math.sin(angle)*4)],near,6);
    box(near[0]-3,near[1]-3,9,5,white);
    r(near[0]-2,near[1],6,1,blue);
    line(32,42,44,29,14,edge);
    line(32,42,44,29,10,'#ff7b32');
    line(34,40,44,27,2,'#ffb547');
    box(27,39,12,8,navy);
    limb(p,[44,29],[51,37],[59,29],5);
    head(p,29,5,blink);
  }
  function middleSplit(p,t,blink){
    const {r,box,line,dot}=p;
    const slide=Math.min(1,t/880);
    const spread=slide*slide*(3-2*slide);
    const hipY=47+Math.round(16*spread);
    const reach=22+Math.round(10*spread);
    dot(40,74,34,2,'#2d1f3090');
    box(5,68,70,7,'#9678c8',edge,2);
    r(9,69,62,2,'#c7adee');
    r(12,72,56,1,'#71549a');
    for(const side of [-1,1]){
      const footX=40+side*reach;
      const kneeX=40+side*Math.round(15+9*spread);
      limb(p,[40+side*4,hipY],[kneeX,57+Math.round(7*spread)],[footX,65],7,side<0?shade:skin);
      box(footX-4,63,8,6,white);
      r(footX-2,66,4,1,blue);
      limb(p,[40+side*8,hipY-18],[40+side*14,hipY-6],[40+side*11,Math.min(67,hipY+7)],5);
    }
    box(31,hipY-24,18,21,'#ff7b32',edge,2);
    line(35,hipY-20,35,hipY-7,2,'#ffb547');
    box(32,hipY-6,16,10,navy,edge,2);
    box(36,hipY-28,8,6,shade);
    head(p,29,hipY-43,blink);
  }
  const trainingScenes={lift:benchPress,bike:cycle,split:middleSplit};
  function draw(canvas,mode,t,dir,level,still){
    const p=LoftArt.paint(canvas);
    const {ctx,r,line,dot,grid,box,plus}=p;
    ctx.clearRect(0,0,80,80);ctx.save();
    if(dir<0){ctx.translate(80,0);ctx.scale(-1,1)}
    const walk=mode==='walk', curl=mode==='quick',eat=mode==='food',sleep=mode==='sleep',rest=mode==='wait';
    const swing=walk?Math.sin(t*0.022):0;
    const lift=curl?(0.5-.5*Math.cos(t*0.009)):0;
    const bob=still?0:walk?-Math.round(Math.abs(swing)*2):curl?Math.round(lift):Math.floor((Math.sin(t*.003)+1)*.92);
    const blink=(!still&&t%3800<130)||sleep;
    const size=Math.min(3,Math.floor((level-1)/2));
    const scene=trainingScenes[mode];
    if(scene){
      scene(p,t,blink);
      ctx.restore();
      return;
    }
    if(sleep){
      ctx.save();ctx.translate(55,43);ctx.rotate(Math.PI/2);head(p,-9,-10,true);ctx.restore();
      box(14,41,33,12,'#386080','#24233d',3);
      r(15,44,31,5,'#5887ac');r(18,42,26,2,'#83adc3');
      for(let i=0;i<3;i++) {
        const yy=25-i*7-Math.round(Math.sin(t*.004+i)*2);
        grid(48+i*6,yy,['#####','WWW#W','WW#WW','W#WWW','#####'],{W:null,'#':white});
      }
      ctx.restore();return;
    }
    dot(40,74,16,2,'#4d213d61');dot(40,74,11,1,'#2d1f3090');
    // Knees and shoes step in opposite phases.
    function leg(side){
      const x=40+side*5;
      const foot=x+Math.round(swing*side*6)+side;
      const fy=69-(walk ? Math.round(Math.max(0,Math.cos(t*.022)*side)*4) :0);
      const knee=x+Math.round((foot-x)*0.45)+(fy<68?3:0);
      for(const [w,col] of [[7,edge],[5,side<0?'#e98a58':skin]]){
        line(x,52+bob,knee,60,w,col);line(knee,60,foot,fy,w,col);
      }
      r(knee-2,59,5,2,shade);
      r(foot-2,fy-5,5,5,white);r(foot-2,fy-4,5,1,blue);
      box(foot-4,fy-1,10,7,white);r(foot+4,fy+1,3,4,edge);r(foot+4,fy+1,2,3,white);
      r(foot-3,fy,3,2,red);r(foot-3,fy+3,9,1,blue);
      r(foot,fy+1,3,1,navy);r(foot-3,fy+4,9,1,white);
    }
    leg(1);leg(-1);
    ctx.translate(0,bob);
    function arm(side){
      const x=40+side*(9+size)+(side===1?1:0);
      const elbow=x+side*2;
      const w=5+size;
      let hand=elbow+Math.round(-side*swing*8),hy=53-Math.round(Math.abs(swing)*4);
      if(curl){hand=elbow+side*Math.round(3+5*Math.sin(Math.PI*lift));hy-=Math.round(lift*16)}
      if(eat&&side===-1){
        hand=44;hy=42-Math.round(9*(.5+.5*Math.sin(t*.009)));
      }
      if(rest){hand=x-side*5;hy=47}
      for(const [width,col] of [[w+2,edge],[w,skin]]){
        line(x,38,elbow,45,width,col);line(elbow,45,hand,hy,width,col);
        dot(x,38,Math.floor(width/2),Math.floor(width/2)+1,col);
      }
      r(x-1,36,3,2,shine);r(elbow-1,44,3,1,shade);
      box(hand-3,hy-2,7,6,skin);r(hand-2,hy+2,5,1,shade);r(hand+1,hy,1,2,shade);
      if(curl){
        box(hand-6,hy-1,13,3,blue);
        for(const z of [-6,3]){
          box(hand+z,hy-4,4,9,navy);r(hand+z+1,hy-3,2,2,blue);
        }
      }
      if(eat&&side===-1){
        box(hand-4,hy-4,11,5,'#d8523f');r(hand-3,hy-3,9,1,'#ffb04e');
        r(hand-2,hy-5,7,1,edge);r(hand-1,hy-5,5,1,white);
      }
    }
    arm(1);
    box(30,48,21,11,navy,edge,2);r(31,50,19,3,'#28293f');
    r(40,54,2,6,edge);r(39,57,4,3,edge);
    r(31,51,2,7,blue);r(33,51,1,7,white);r(42,51,1,3,white);
    r(33,57,6,1,'#252137');r(43,57,7,1,'#252137');
    box(31-size,34,19+size*2,12,'#ff7b32',edge,2);
    r(31,41,19,10,edge);r(32,40,17,10,'#ff792b');
    r(33,36,3,13,'#d8382a');r(36,43,2,6,'#eb4a20');r(36,48,12,2,'#ed4e29');
    r(46,37,2,7,'#ffb547');r(37,36,9,2,red);
    box(36,30,10,8,shade,edge,2);r(38,35,6,3,skin);
    r(38,38,6,1,'#ac3023');r(37,37,1,1,'#ac3023');
    grid(40,41,['..WWW','.WWW','WWWW','..W','.W']);
    arm(-1);
    head(p,29,15,blink,eat&&Math.sin(t*.009)>.65);
    if(!walk&&!curl&&!eat&&!rest){
      ctx.translate(0,still?0:Math.round(Math.sin(.004*t)*1.5));
      grid(33,1,['##############','#WWWWWWWWWWWW#','#WGGGGGGGGGGD#','.#WGGGGGGGGD#','..#WGGGGGGD#','...#WGGGGD#','....#WGGD#','.....#GD#','......##'],{G:'#9cfa45',D:'#40ac3b'});
    }
    if(rest){grid(55,16,['...####','...#..#','...#..#','...#.##','.###.##','.###']);plus(57,12,1,white)}
    ctx.restore();
  }
  return {draw,portrait};
})();
