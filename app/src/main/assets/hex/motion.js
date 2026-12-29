// The three anchors already include every parent transform. Undo the perspective
// along the ruler, so a touch near the receding end still picks the right second.
function scrub(point){
 const [a,m,b]=anchor.map(i=>i.getBoundingClientRect())
 const dx=b.x-a.x,dy=b.y-a.y,len=dx*dx+dy*dy
 if(len<100)return
 const project=p=>((p.x-a.x)*dx+(p.y-a.y)*dy)/len
 const x=clamp(project(point),0,1),mid=clamp(project(m),.1,.9)
 const k=mid/(1-mid)
 s.elapsed=Math.round(songs[s.index][2]*x/(k+(1-k)*x))
 syncTime(true)
}
function pair(){
 const [a,b]=contacts.values(),dx=b.x-a.x,dy=b.y-a.y
 return {length:Math.max(12,Math.hypot(dx,dy)),angle:Math.atan2(dy,dx)/rad,x:(a.x+b.x)/2,y:(a.y+b.y)/2}
}
// q is the user's orientation. Time only adds a secondary attitude to the drawn frame.
// XY points down and right in the CSS plane. Z points toward the viewer.
const Q=(a,b)=>[
 a[3]*b[0]+a[0]*b[3]+a[1]*b[2]-a[2]*b[1],
 a[3]*b[1]+a[1]*b[3]+a[2]*b[0]-a[0]*b[2],
 a[3]*b[2]+a[2]*b[3]+a[0]*b[1]-a[1]*b[0],
 a[3]*b[3]-a[0]*b[0]-a[1]*b[1]-a[2]*b[2]]
const unit=q=>{const len=Math.hypot(...q);return q.map(v=>v/len)}
const axis=(x,y,z,a)=>{const t=a*rad*.5,k=Math.sin(t);return [k*x,k*y,k*z,Math.cos(t)]}
const X=a=>axis(1,0,0,a),Y=a=>axis(0,1,0,a),Z=a=>axis(0,0,1,a)
function mat([x,y,z,w]){
 return [1-2*(y*y+z*z),2*(x*y+z*w),2*(x*z-y*w),
         2*(x*y-z*w),1-2*(x*x+z*z),2*(y*z+x*w),
         2*(x*z+y*w),2*(y*z-x*w),1-2*(x*x+y*y)]
}
const transform=(R,x,y,z)=>[R[0]*x+R[3]*y+R[6]*z,R[1]*x+R[4]*y+R[7]*z,R[2]*x+R[5]*y+R[8]*z]
const dot=(a,b)=>a[0]*b[0]+a[1]*b[1]+a[2]*b[2]
const cssMatrix=m=>'matrix3d('+[m[0],m[1],m[2],0,m[3],m[4],m[5],0,m[6],m[7],m[8],0,0,0,0,1].join(',')+')'
const allFaces=[...walls,...caps]
const frames=allFaces.map((el,i)=>{
 if(i>5){
  const sign=i===6?1:-1
  return {x:[1,0,0],y:[0,0,sign],z:[0,-sign,0],height:250,ox:300,oy:260}
 }
 const a=(i-1)*60*rad
 return {x:[Math.cos(a),0,-Math.sin(a)],y:[0,1,0],z:[Math.sin(a),0,Math.cos(a)],height:apothem,ox:141.25,oy:250}
})
labels.push('桌搭屏','记忆刻盘')
const rest=Q(Z(7),Q(X(-29),Y(-14)))
let q=rest.slice(),w=0,h=0,base=1,maxScale=1,dragSpan=160
let phase=0,rot=0,visible=true,anim=0,lastPose='',then=performance.now(),lastMedia=-500
let hand=null,quiet=1,zoomTimer=0,scene=null
const wrap=a=>mod(a+180,360)-180
const anchor=all('.bar i'),bar=get('.bar'),contacts=new Map()
const finishPanel=makeFinish(views[5]),deskScreen=makeDesk(caps[0]),memory=makeDial(caps[1])
screws()
const flips=makeFlips()

function persist(){
 const {scale,shell,finish,color,soft}=s
 send('pose',JSON.stringify({q,scale,shell,finish,color,soft}))
}
function restore(p){
 if(!p||hand)return
 q=unit(p.q)
 s.shell=p.shell;s.finish=p.finish;s.scale=clamp(p.scale,.75,maxScale)
 s.color=p.color;s.soft=p.soft
 finishPanel.update();refreshFinish();drawDevice()
}
function announce(){get('.sr').textContent=labels[s.face]+'，'+songs[s.index][0]+(s.playing?'，播放中':'，已暂停')}
function resize(){
 w=area.clientWidth;h=area.clientHeight
 base=Math.min(Math.max(120,w-20)/636,Math.max(120,h-62)/667)
 maxScale=clamp((h-10)/(Math.max(base,.1)*525),1.2,1.85)
 dragSpan=clamp(w*.385,116,214)
 s.scale=clamp(s.scale,.75,maxScale)
 lastPose=''
}
function dispatch(key){
 if(!key||key.disabled||!key.isConnected)return
 const t=key.dataset
 targetFace=Number(key.closest('[data-face]')?.dataset.face)
 try{
 if(key.closest('.fx-page'))flips.tap(key)
 else if(t.desk)deskScreen.tap(t.desk)
 else if(t.finish)finishPanel.tap(t.finish)
 else if(t.do)command(t.do)
 else if(t.dial==='play')command('play')
 }finally{targetFace=null}
}
function projectHand(p,i){
 // Ray to the receiving plane in the very same pose used for the CSS & GL passes.
 const a=area.getBoundingClientRect(),f=frames[i],R=scene.R
 const dx=(p.x-a.x-a.width*.5-scene.x)/scene.scale
 const dy=(p.y-a.y-a.height*.5-scene.y)/scene.scale
 const n=transform(R,...f.z)
 const origin=focal+apothem
 const ray=[dx,dy,-focal],den=dot(n,ray)
 if(Math.abs(den)<.1)return [NaN,NaN]
 const t=(f.height-origin*n[2])/den
 const hit=[dx*t,dy*t,origin-focal*t]
 return [dot(hit,transform(R,...f.x))+f.ox,dot(hit,transform(R,...f.y))+f.oy]
}
function cancelGesture(committed=false){
 if(hand?.flip)flips.cancel(hand)
 if(!committed&&hand?.kind==='seek'){
  s.elapsed=hand.originalTime
  syncTime(true)
 }
 if(hand?.kind==='dial')memory.end(true)
 if(hand?.timer)clearTimeout(hand.timer)
 if(hand?.key)hand.key.classList.remove('held','lifting')
 if(hand?.kind==='sort'){
  hand.key.style.transform=''
  hand.rows.forEach(el=>el.classList.remove('over'))
 }
 area.classList.remove('grab')
 bar.classList.remove('dragging')
 hand=null
}
function beginPair(){
 cancelGesture()
 hand={kind:'pair',start:pair(),q,scale:s.scale}
}
function sortStart(g){
 if(hand!==g||g.kind!=='press'||!g.key.isConnected)return
 g.rows=Array.from(views[2].querySelectorAll('.item'))
 g.from=g.to=g.rows.indexOf(g.key)
 if(g.from<0)return
 g.kind='sort'
 g.startY=projectHand(g.start,2)[1]
 g.key.classList.add('lifting')
}
const point=e=>({x:e.clientX,y:e.clientY})
area.addEventListener('pointerdown',e=>{
 if(e.button!==0||contacts.has(e.pointerId)||!scene)return
 const start=point(e)
 contacts.set(e.pointerId,start)
 area.setPointerCapture(e.pointerId)
 if(contacts.size>1){beginPair();return}
 // Android can redirect a touch to an adjacent button rather than the ruler.
 // Prefer the painted position on a tilted screen over that expanded hit box.
 const pick=document.elementFromPoint(start.x,start.y)
 const target=pick&&area.contains(pick)?pick:e.target
 const key=target.closest('button')
 const sliding=s.canSeek&&!!target.closest('.bar')
 const i=Number(target.closest('[data-face]')?.dataset.face)
 const g=hand={kind:sliding?'seek':'press',start,q,key}
 // The foreshortened edge is still a grip when the user is flipping the box.
 if(Number.isInteger(i))flips.select(i)
 if(flips.begin(g,i,target))return
 if(i===7&&s.face===7&&!key?.dataset.do){
  const grip=memory.begin(...projectHand(start,7))
  if(grip){g.kind='dial';g.center=grip==='press';return}
 }
 if(i===2&&key?.dataset.do?.startsWith('song'))g.timer=setTimeout(()=>sortStart(g),490)
 key?.classList.add('held')
 if(sliding){
  g.originalTime=s.elapsed
  const a=anchor[0].getBoundingClientRect(),b=anchor[2].getBoundingClientRect()
  g.line=[b.x-a.x,b.y-a.y]
  bar.classList.add('dragging')
 }
})
function turnQ(from,dx,dy){
 // Orbit around the local long axis on the six side walls. Near either pole
 // the lateral drag continuously becomes a camera-space arcball rotation.
 const R=mat(from)
 const t=clamp((Math.abs(R[5])-.59)/.35,0,1)
 const sign=R[4]<0?-1:1
 const a=unit([R[3]*sign*(1-t),R[4]*sign*(1-t)+t,R[5]*sign*(1-t)])
 return unit(Q(X(-dy),Q(axis(...a,dx),from)))
}
function move(e){
 if(!contacts.has(e.pointerId)||!hand)return
 const p=point(e)
 contacts.set(e.pointerId,p)
 if(hand.kind==='rest')return
 if(hand.kind==='pair'){
  const fingers=pair()
  s.scale=clamp(hand.scale*fingers.length/hand.start.length,.75,maxScale)
  q=unit(Q(Z(wrap(fingers.angle-hand.start.angle)),turnQ(hand.q,(fingers.x-hand.start.x)*60/dragSpan,(fingers.y-hand.start.y)*71/dragSpan)))
  return
 }
 if(hand.flip&&flips.move(hand,p,e.type==='pointerup'))return
 if(hand.kind==='seek'){
  const dx=p.x-hand.start.x,dy=p.y-hand.start.y
  if(!hand.scrubbing&&Math.hypot(dx,dy)>7){
   const [u,v]=hand.line
   if(Math.abs(dx*v-dy*u)>1.25*Math.abs(dx*u+dy*v)){
    hand.kind='turn'
    bar.classList.remove('dragging');area.classList.add('grab')
   }else hand.scrubbing=true
  }
  if(hand.kind==='seek'){
   if(hand.scrubbing||e.type==='pointerup')scrub(p)
   return
  }
 }
 if(hand.kind==='dial'){
  // The wheel owns scrubbing. A swipe across the display can still turn the case.
  if(!hand.center){memory.move(...projectHand(p,7));return}
  if(Math.hypot(p.x-hand.start.x,p.y-hand.start.y)<9)return
  memory.end(true)
  hand.kind='turn';area.classList.add('grab')
 }
 if(hand.kind==='sort'){
  const dy=projectHand(p,2)[1]-hand.startY
  if(!Number.isFinite(dy))return
  const step=hand.key.offsetHeight
  hand.to=clamp(hand.from+Math.round(dy/step),0,hand.rows.length-1)
  hand.key.style.transform='translateY('+clamp(dy,-step*hand.from,step*(hand.rows.length-1-hand.from))+'px)'
  hand.rows.forEach((el,i)=>el.classList.toggle('over',i===hand.to))
  return
 }
 const dx=p.x-hand.start.x,dy=p.y-hand.start.y
 if(hand.kind==='press'){
  if(Math.hypot(dx,dy)<6)return
  clearTimeout(hand.timer)
  hand.key?.classList.remove('held')
  hand.kind='turn';area.classList.add('grab')
 }
 q=turnQ(hand.q,dx*60/dragSpan,dy*71/dragSpan)
}
area.addEventListener('pointermove',move)
function release(e){
 if(!contacts.has(e.pointerId))return
 const done=e.type==='pointerup'
 if(done)move(e)
 const last=hand
 if(last?.flip&&done)flips.end(last)
 contacts.delete(e.pointerId)
 if(last?.kind==='dial'&&done){memory.end(false);hand=null}
 cancelGesture(done)
 if(contacts.size>1){beginPair();return}
 if(contacts.size){if(done&&last?.kind==='pair')persist();hand={kind:'rest'};return}
 if(!done||!last)return
 if(last.kind==='press'){dispatch(last.key);return}
 if(last.kind==='seek'){commitSeek(s.elapsed);return}
 if(last.kind==='sort'&&last.key.isConnected&&last.to!==last.from){
  const token=i=>last.rows[i].dataset.do.slice(4)
  send('move',token(last.from)+':'+token(last.to))
 }
 if(last.kind==='turn'){drawDevice();flips.select(s.face);persist()}
}
for(const event of ['pointerup','pointercancel','lostpointercapture'])area.addEventListener(event,release)
function drop(){cancelGesture();contacts.clear()}
window.addEventListener('blur',drop)
area.addEventListener('contextmenu',e=>e.preventDefault())
area.addEventListener('click',e=>{if(!e.detail)dispatch(e.target.closest('button'))})
root.addEventListener('keydown',e=>{
 if(e.target.closest('input,textarea')||e.altKey||e.ctrlKey||e.metaKey)return
 if(!['ArrowLeft','ArrowRight','ArrowUp','ArrowDown','+','=','-','q','e'].includes(e.key))return
 e.preventDefault()
 const inc=e.shiftKey?3:15
 if(e.key==='ArrowLeft')q=turnQ(q,-inc,0)
 if(e.key==='ArrowRight')q=turnQ(q,inc,0)
 if(e.key==='ArrowUp')q=turnQ(q,0,-inc)
 if(e.key==='ArrowDown')q=turnQ(q,0,inc)
 if(e.key==='q'||e.key==='e')q=unit(Q(Z(inc*(e.key==='q'?-1:1)),q))
 if(e.key==='+'||e.key==='=')s.scale=Math.min(s.scale+.1,maxScale)
 if(e.key==='-')s.scale=Math.max(s.scale-.1,.75)
 drawDevice()
 if(e.target.closest('[data-face]')!==allFaces[s.face])allFaces[s.face].querySelector('button:not([disabled])')?.focus({preventScroll:true})
 persist()
})
area.addEventListener('wheel',e=>{
 if(!e.shiftKey||e.ctrlKey||e.metaKey)return
 e.preventDefault()
 s.scale=clamp(s.scale*Math.exp(-(e.deltaY||e.deltaX)*.0015),.75,maxScale)
 clearTimeout(zoomTimer);zoomTimer=setTimeout(persist,200)
},{passive:false})
seek.addEventListener('input',()=>{s.elapsed=Number(seek.value);syncTime(true)})
seek.addEventListener('change',()=>commitSeek(seek.valueAsNumber))

// Keep interactive layers at the browser's native resolution. Only scale the metal shader.
let resolution=1, slow=0, stable=0
function frameBudget(dt){
 if(reduced.matches||!gpu||dt<=0)return
 slow=dt>.024?slow+1:Math.max(0,slow-1)
 stable=dt<.019?stable+1:0
 if(slow>24&&resolution>.64){resolution=Math.max(.64,resolution-.18);slow=0;lastPose=''}
 if(stable>300&&resolution<1){resolution=Math.min(1,resolution+.18);stable=0;lastPose=''}
}
function drawDevice(){
 if(w<=0||h<=0)return
 const amp=reduced.matches?0:quiet
 const wave=Math.sin(phase)
 const drift=Q(Z(amp*1.15*Math.sin(phase*.68)),Q(X(amp*1.4*Math.sin(phase*.8)),Y(amp*design.sway*Math.sin(phase*.5))))
 const R=mat(Q(drift,q))
 // Measure the projected physical corners once per pose. Only the largest
 // silhouettes need extra room. User pinch magnification is always preserved.
 let left=0,right=0,top=0,bottom=0
 for(const [a,b] of rim)for(let y=-250;y<=250;y+=500){
  const [u,v,z]=transform(R,a,y,b)
  const factor=focal/(focal+apothem-z)
  left=Math.min(left,u*factor);right=Math.max(right,u*factor)
  top=Math.min(top,v*factor);bottom=Math.max(bottom,v*factor)
 }
 const scale=s.scale*Math.min(base,(w-18)/(right-left),(h-60)/(bottom-top))
 const x=-.5*(left+right)*scale+amp*2.6*Math.sin(phase*.44)
 const y=-.5*(top+bottom)*scale-8+amp*design.travel*wave
 const tr='translate3d('+x+'px,'+y+'px,0) scale3d('+scale+','+scale+','+scale+') perspective('+focal+'px) translateZ('+(-apothem)+'px) '+cssMatrix(R)
 if(lastPose===tr)return
 lastPose=tr
 scene={R,x,y,scale}
 solid.style.transform=tr
 gpu?.draw(R,scale,x,y,w,h)
 shadow.style.opacity=.84+amp*.15*wave
 shadow.style.transform='translateX(-50%) scale('+(1+amp*.07*wave)+')'
 const light=frames.map(f=>dot(f.z,[R[2],R[5],R[8]]))
 let best=0
 for(let i=0;i<8;i++){
  const lit=light[i],plane=allFaces[i]
  if(lit>light[best])best=i
  const shown=lit>frames[i].height/(focal+apothem)
  if(plane.shown!==shown){
   plane.shown=shown
   plane.style.visibility=shown?'visible':'hidden'
   plane.setAttribute('aria-hidden',String(!shown));plane.inert=!shown
   if(i===6)lastMedia=-500
  }
  if(i>=6)continue
  const shade=clamp(.5-.29*(lit+light[(i+1)%6]),0,.68).toFixed(2)
  if(!gpu&&spines[i].tone!==shade){spines[i].tone=shade;spines[i].overlay.style.opacity=shade}
  if(!shown)continue
  const facing=lit/Math.max(.0001,Math.hypot(R[2],R[8]))
  const intensity=clamp((facing-.647)/.292,0,1)
  const dim=clamp((1-lit)*.63,0,.64)
  const lum=intensity.toFixed(2),tone=dim.toFixed(2)
  if(plane.lit!==lum){
   glows[i].style.opacity=lum
   views[i].style.opacity=(.65+.35*intensity).toFixed(2)
   plane.lit=lum
  }
  if(plane.tone!==tone){plane.overlay.style.opacity=tone;plane.tone=tone}
 }
 if(best!==s.face){s.face=best;root.dataset.side=best;flips.select(best);announce()}
}
function frame(t){
 anim=0
 if(!root.isConnected){deskScreen.dispose();memory.dispose();return}
 if(!foreground||!visible||document.hidden)return
 const dt=clamp((t-then)*.001,0,.25)
 then=t
 frameBudget(dt)
 if(s.playing&&hand?.kind!=='seek'){
  s.elapsed=Math.min(s.elapsed+dt,songs[s.index][2]||Infinity)
  syncTime()
  if(!reduced.matches&&walls[1].shown){
   rot=(rot+dt*19)%360
   disc.style.transform='rotate('+rot+'deg)'
  }
 }
 phase+=Math.min(dt,.055)*.865
 quiet+=((s.soft?.4:1)-quiet)*(1-Math.exp(-4*dt))
 drawDevice()
 if(t-lastMedia>=105){
  lastMedia=t
  deskScreen.update(!!caps[0].shown&&!flips.active(6),reduced.matches)
  if(caps[1].shown&&!flips.active(7))memory.update()
  flips.tick()
 }
 if(reduced.matches&&!hand){
  // Under reduced motion the native status messages and input wake the next draw.
  return
 }
 anim=requestAnimationFrame(frame)
}
function wake(){
 if(!foreground||!visible||document.hidden){drop();deskScreen.update(false,true);cancelAnimationFrame(anim);anim=0;return}
 if(!anim){then=performance.now();lastMedia=-500;anim=requestAnimationFrame(frame)}
}

function reduceChanged(){finishPanel.update();lastPose='';wake()}
function receive(packet){
 const split=packet.indexOf('|'),key=packet.slice(0,split),value=JSON.parse(packet.slice(split+1))
 if(/^flip[0-7]$/.test(key))flips.show(value)
 switch(key){
  case 'visible': foreground=value;wake();break
  case 'reduce': nativeReduced=value;reduceChanged();break
  case 'status': player(value);break
  case 'pose': restore(value);break
  case 'media': deskScreen.media(value);break
  case 'library': libraryData=value;library();accounts();break
  case 'queue':
   if(hand?.kind==='sort')drop()
   order=value;queue();library();break
  case 'calendar': days=value.days;notes=value.notes;calendar();break
 }
 if(reduced.matches)wake()
}
resize();boot();refreshFinish();drawDevice()
new ResizeObserver(()=>{resize();wake()}).observe(area)
new IntersectionObserver(entries=>{visible=entries[0].isIntersecting;wake()}).observe(root)
document.addEventListener('visibilitychange',wake)
motionPreference.addListener(reduceChanged)
area.addEventListener('pointerdown',wake)
area.addEventListener('pointerup',wake)
window.addEventListener('pagehide',()=>{drop();deskScreen.dispose();memory.dispose();port?.close()})
// The desk clock must tick even with no song and all animation suspended.
setInterval(()=>{if(reduced.matches)wake()},10000)
window.addEventListener('message',event=>{
 if(port||event.data!=='hex'||event.ports.length!==1)return
 port=event.ports[0]
 port.onmessage=e=>receive(e.data)
 send('ready')
 flips.select(s.face,true)
})
