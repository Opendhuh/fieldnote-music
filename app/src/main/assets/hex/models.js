'use strict'
// Physical mounts and logical screens are deliberately independent. The eight
// native stacks and their DOM (text drafts, history, media) survive a case swap.
function roundRim(x,z,r) {
 const points=[]
 for(let side=0;side<4;side++){
  for(let j=0;j<=6;j++){
   const t=(side*90+j*15)*rad
   points.push([(side<2?1:-1)*(x-r)+r*Math.sin(t),
                (side===0||side===3?1:-1)*(z-r)+r*Math.cos(t)])
  }
 }
 return points
}
const bodies=[
 {id:0,key:'hex',name:'HEX',code:'H–06',halfHeight:250,depth:apothem,rim:hexRim,
  sides:6,defaults:[1,2,3,4,5,0],finish:['#ff491d',1,0],span:636},
 {id:1,key:'cube',name:'CUBE',code:'C–04',halfHeight:250,depth:242,rim:roundRim(242,242,39),
  sides:4,defaults:[1,2,5,0],finish:['#c4ea46',2,2],span:564},
 {id:2,key:'tape',name:'TAPE',code:'T–01',halfHeight:324,depth:77,rim:roundRim(229,77,21),
  sides:2,defaults:[1,0],finish:['#bcc2ca',0,0],span:472}
]
// Frame the whole swept volume, not this instant's most protruding corner.
// Rotating about local Y leaves this cylinder (and the camera) unchanged.
for(const model of bodies)model.radius=Math.max(...model.rim.map(p=>Math.hypot(...p)))
function orbitBounds(R){
 // The projected silhouette of a cylinder is bounded by its two circular
 // end plates. Solve the two tangent rays to each circle along X and Y.
 const r2=body.radius**2, nz=R[5]
 function extent(n){
  let lo=Infinity,hi=-Infinity
  for(const offset of [-body.halfHeight,body.halfHeight]){
   const d=focal+apothem-offset*nz, center=offset*n
   const a=d*d-r2*(1-nz*nz), b=d*center-r2*n*nz
   const c=center*center-r2*(1-n*n)
   const width=Math.sqrt(Math.max(0,b*b-a*c))
   lo=Math.min(lo,focal*(b-width)/a)
   hi=Math.max(hi,focal*(b+width)/a)
  }
  return [lo,hi]
 }
 return [...extent(R[3]),...extent(R[4])]
}
let body=bodies[0]
const profiles=bodies.map(b=>b.finish.slice())
const banks=bodies.map(b=>b.defaults.slice())
const hardware=[]
let fittings=[]
let reels=null
const rackKeyNames=['曲库','播放','队列','日历','账号','机身','桌搭','刻盘']

// All faces of each chassis are convex and only outward-facing planes are
// painted. Project each as an independent, flat sheet. Sharing a preserve-3d
// sorting context for the desk, panel contents and lights can drop entire
// layers at particular angles on Android. The local screen flip stays 3D.
function projectSheet(el,f,R,x,y,scale){
 const u=transform(R,...f.x),v=transform(R,...f.y)
 const [cx,cy,cz]=transform(R,...f.center)
 const a=-u[2]*f.scale/focal,b=-v[2]*f.scale/focal,d=1+(apothem-cz)/focal
 const k=scale*f.scale
 // Homography for a point on the sheet at local z=0. Z stays flat while
 // W carries true perspective. Its inverse is projectHand in motion.js.
 el.style.transform='matrix3d('+[
   k*u[0]+x*a,k*u[1]+y*a,0,a,
   k*v[0]+x*b,k*v[1]+y*b,0,b,
   0,0,1,0,scale*cx+x*d,scale*cy+y*d,0,d
 ].join(',')+')'
}
// Fittings have fixed local transforms. Parse only on a hardware change,
// never during a gesture. The fallback rim follows the same projection.
function collectFittings(){
 fittings=all('.accessory,.spine,.cap-rim').map(el=>{
  if(!el.mount){
   const m=new DOMMatrixReadOnly(el.style.transform)
   const z=[m.m31,m.m32,m.m33],center=[m.m41,m.m42,m.m43]
   el.mount={x:[m.m11,m.m12,m.m13],y:[m.m21,m.m22,m.m23],z,center,scale:1,
     cutoff:dot(z,center)/(focal+apothem),skin:el.matches('.spine,.cap-rim'),
     decorative:el.hasAttribute('aria-hidden')}
  }
  return el
 })
}
function projectFittings(R,x,y,scale){
 const eye=[R[2],R[5],R[8]]
 for(const el of fittings){
  const f=el.mount
  const shown=(!f.skin||(!gpu&&body.id===0))&&dot(f.z,eye)>f.cutoff
  if(shown!==el.shown){
   el.shown=shown
   el.style.visibility=shown?'visible':'hidden'
   el.inert=!shown
   if(!f.decorative)el.setAttribute('aria-hidden',String(!shown))
  }
  if(shown)projectSheet(el,f,R,x,y,scale)
 }
}
function attachment(cls,width,height,transform,content=''){
 const el=document.createElement('div')
 el.className='plane accessory '+cls
 el.style.cssText='width:'+width+'px;height:'+height+'px;left:'+(-width/2)+'px;top:'+(-height/2)+'px;transform:'+transform
 el.innerHTML=content
 solid.appendChild(el)
 return el
}
function fallbackSkin(){
 const b=body
 if(b.id===0||gpu)return
 const points=b.rim
 const x=b.id===1?242:229
 const polygon=points.map(([u,v])=> (50+50*u/x)+'% '+(50+50*v/b.depth)+'%').join(',')
 for(const a of [-90,90]){
  const cap=attachment('backup',2*x,2*b.depth,'rotateX('+a+'deg) translateZ('+b.halfHeight+'px)')
  cap.style.clipPath='polygon('+polygon+')'
 }
 for(let i=0;i<points.length;i++){
  const [u,v]=points[i],[p,r]=points[(i+1)%points.length]
  const angle=Math.atan2(v-r,p-u)/rad
  attachment('backup',Math.hypot(p-u,r-v)+.45,b.halfHeight*2,
   'translate3d('+((u+p)/2)+'px,0,'+((v+r)/2)+'px) rotateY('+angle+'deg)')
 }
}
function fallbackChanged(){
 all('.backup').forEach(n=>n.remove())
 fallbackSkin()
 collectFittings()
 lastPose=''
 drawDevice()
}
function mountSide(i,slot,angle,height,cx=0,cy=0,scale=1){
 const a=angle*rad
 const normal=[Math.sin(a),0,Math.cos(a)]
 const frame=frames[i]={x:[normal[2],0,-normal[0]],y:[0,1,0],z:normal,height,slot,scale,cx,cy,
                        ox:i<6?141.25:300,oy:i<6?250:260}
 frame.center=normal.map((v,j)=>v*height+frame.x[j]*cx+frame.y[j]*cy)
 return frame
}
function mountScreens(){
 const map=banks[body.id]
 frames.fill(null)
 for(let slot=0;slot<body.sides;slot++){
  const i=map[slot]
  const angle=slot*(360/body.sides)
  if(body.id===0)mountSide(i,slot,angle,apothem)
  else{
   const tape=body.id===2
   const cy=tape?(slot?0:87):0
   const cx=tape&&i<6?-48:-53
   const scale=i===6?.526:i===7?.65:tape?1.002:1.03
   mountSide(i,slot,angle,body.depth+1.2,cx,cy,scale)
   const panel=hardware[slot]
   panel.el.dataset.current=i
   panel.keys.forEach((k,j)=>k.setAttribute('aria-pressed',String(i===j)))
  }
 }
 if(body.id!==2){
  for(let i=6;i<=7;i++){
   const sign=i===6?1:-1,scale=body.id===1?.76:1
   frames[i]={x:[1,0,0],y:[0,0,sign],z:[0,-sign,0],height:250,slot:i,ox:300,oy:260,cx:0,cy:0,scale}
   frames[i].center=[0,-sign*250,0]
  }
 }
 for(let i=0;i<8;i++){
  const el=allFaces[i]
  el.classList.toggle('unmounted',!frames[i])
  el.shown=null
  el.tone=null
 }
 lastPose='';lastMedia=-500
}
function exchangeScreen(slot,i){
 if(body.id===0||dock.busy||i<0||i>=(body.id===1?6:8))return
 const map=banks[body.id],other=map.indexOf(i)
 if(!hardware[slot]||map[slot]===i)return
 if(other>=0)map[other]=map[slot]
 map[slot]=i
 mountScreens()
 drawDevice()
 flips.select(i)
 persist();wake()
}
function buildBody(index){
 body=bodies[index]
 root.dataset.body=body.key
 hardware.splice(0)
 reels=null
 get('.tape-timer')?.remove()
 all('.accessory').forEach(n=>n.remove())
 fallbackSkin()
 if(index!==0){
  const tape=index===2
  const size=tape?8:6
  for(let slot=0;slot<body.sides;slot++){
   const angle=slot*(360/body.sides)
   let buttons=''
   for(let i=0;i<size;i++){
    buttons+='<button data-bank="'+slot+'" data-screen="'+i+'" aria-label="切到'+labels[i]+'"><i></i>'+rackKeyNames[i]+'</button>'
   }
   const front=tape&&slot===0
   const name=tape?'FIELDNOTE     /     T–01':'FIELDNOTE     /     C–04'
   const panel=attachment('module '+(front?'tape-a':tape?'tape-b':'cube-side'),
     tape?410:405,tape?609:458,
     'rotateY('+angle+'deg) translateZ('+(body.depth+.48)+'px)',
     '<div class="rail"><div class="keybank">'+buttons+'</div></div>'+
     '<div class="perfs"></div><div class="rail-id">'+name+'</div>'+
     '<i class="fast"></i><i class="fast"></i><i class="fast"></i><i class="fast"></i>'+
     (front?transportWindow():tape?'<div class="cass-back"><b>B</b> STEREO &nbsp; // &nbsp; AUTO REVERSE</div>':
        '<button class="knob" data-finish="tint" aria-label="切换面板色温"><b></b></button>'))
   hardware.push({el:panel,slot,keys:Array.from(panel.querySelectorAll('[data-bank]'))})
   if(front){
    get('.record').insertAdjacentHTML('beforeend',tapeGauge())
    reels=makeReels(panel)
   }
  }
  if(tape){
   for(const sign of [-1,1]){
    attachment('t-side',110,612,'rotateY('+(90*sign)+'deg) translateZ(229.6px)',
     '<i class="fast"></i><b>STEREO</b><button data-do="prev" aria-label="上一首">◀◀</button><button data-do="next" aria-label="下一首">▶▶</button><span></span><i class="fast"></i>')
    attachment('t-end',394,96,'rotateX('+(90*sign)+'deg) translateZ(324.8px)',
     '<i class="fast"></i><strong></strong><b>T–01 &nbsp; / &nbsp; '+(sign>0?'PHONES':'FIELDNOTE')+'</b><em></em><i class="fast"></i>')
   }
  }
 }
 collectFittings()
 mountScreens()
}
function rememberShell(){
 profiles[body.id]=[s.shell,s.finish,s.color]
}
function useProfile(index){
 ;[s.shell,s.finish,s.color]=profiles[index]
 finishPanel.update()
 refreshFinish()
 flips.refreshColors()
}
// The tape window is only mounted on TAPE. Hub angular velocities follow
// the changing spool radii; a seek winds both hubs to their new positions.
function transportWindow(){
 const reel=side=>'<div class="reel '+side+'"><div class="wind"></div><div class="hub">'+
  Array.from({length:6},(_,i)=>'<i style="transform:rotate('+(60*i)+'deg)"></i>').join('')+
  '<b></b></div></div>'
 return '<button class="cassette" data-cassette="toggle" aria-label="磁带窗，播放或暂停"><span class="chassis"></span>'+
   '<div class="tape-ruler"><b>A</b><span>TYPE II</span><em>C–60</em></div>'+
   '<div class="bridge"></div><div class="belt"></div><i></i><i></i>'+
   reel('feed')+reel('take')+'<div class="glass"></div></button>'
}
function tapeGauge(){
 let ticks=''
 for(let i=0;i<=50;i++){
  const emphasis=i%10===0
  ticks+='<path d="M112 31v'+(emphasis?11:i%5===0?8:5)+'" stroke-width="'+(emphasis?2.5:1.3)+
    '" transform="rotate('+((i-25)*2.04)+' 112 149)"/>'
 }
 return '<div class="tape-timer" aria-hidden="true"><div><strong></strong><span>REM &nbsp; / &nbsp; MIN.S</span></div>'+
  '<svg viewBox="0 0 224 137" stroke="currentColor" fill="none">'+ticks+
  '<path d="M20 75A118 118 0 0 1 204 75" stroke-width="1.3"/>'+
  '<path d="M177 51A118 118 0 0 1 204 75" stroke-width="3.8"/></svg>'+
  '<i></i><b></b><small>FIELDNOTE &nbsp; • &nbsp; T–01</small></div>'
}
function makeReels(el){
 const hubs=el.querySelectorAll('.hub'),rolls=el.querySelectorAll('.wind')
 let stamp=-1,lastTrack=null,mode=null,length=-1
 const counter=get('.tape-timer b'),needle=get('.tape-timer i'),legend=get('.tape-timer strong')
 return function updateReels(){
  const duration=songs[s.index][2]
  const total=Math.max(duration,1),fraction=duration>0?clamp(s.elapsed/total,0,1):0
  if(walls[1].shown&&!flips.active(1)){
   const text='−'+clock(Math.max(0,duration-s.elapsed))
   const label=s.playing?'▶  PLAY':'Ⅱ  STOP'
   if(counter.textContent!==text)counter.textContent=text
   if(legend.textContent!==label)legend.textContent=label
   const angle='rotate('+Number(((fraction-.5)*102).toFixed(2))+'deg)'
   if(needle.style.transform!==angle)needle.style.transform=angle
  }
  if(!hardware[0].el.shown||(stamp===s.elapsed&&lastTrack===s.index&&length===duration&&mode===reduced.matches))return
  stamp=s.elapsed;lastTrack=s.index;length=duration;mode=reduced.matches
  for(let i=0;i<2;i++){
   // Wound area, rather than radius, is proportional to the amount of tape.
   const r=Math.sqrt(.36+.64*(i?fraction:1-fraction))
   const turns=(i?r-.6:1-r)*total*.64
   hubs[i].style.transform='rotate('+(reduced.matches?0:(turns%1)*360)+'deg)'
   rolls[i].style.transform='scale('+r.toFixed(4)+')'
  }
 }
}
