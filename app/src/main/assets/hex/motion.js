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
const allFaces=[...walls,...caps]
const frames=Array(8).fill(null)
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
const dock=makeStation()

function persist(){
 const {scale,shell,finish,color,soft}=s
 send('pose',JSON.stringify({q,scale,shell,finish,color,soft,rack:dock.data()}))
}
function restore(p){
 if(!p||hand||dock.busy)return
 q=unit(p.q)
 s.shell=p.shell;s.finish=p.finish;s.scale=p.scale
 s.color=p.color;s.soft=p.soft
 dock.restore(p.rack)
 s.scale=clamp(s.scale,.75,maxScale)
 finishPanel.update();refreshFinish();drawDevice()
}
function announce(){get('.sr').textContent=labels[s.face]+'，'+songs[s.index][0]+(s.playing?'，播放中':'，已暂停')}
function cameraBase(room){
 return Math.min(Math.max(100,w-20)/body.span,Math.max(100,room-21)/(body.halfHeight*2+52))
}
function resize(){
 w=area.clientWidth;h=area.clientHeight
 dock.measure()
 const room=dock.active?dock.cy-dock.width*.148:h-16
 base=cameraBase(room)
 maxScale=clamp((h-10)/(Math.max(base,.1)*body.halfHeight*2.1),1.2,1.85)
 dragSpan=clamp(w*.385,116,214)
 s.scale=clamp(s.scale,.75,maxScale)
 lastPose=''
}
function dispatch(key){
 if(!key||key.disabled||!key.isConnected||dock.busy)return
 const t=key.dataset
 if(t.cassette){command('play');return}
 if(t.bank!=null){exchangeScreen(+t.bank,+t.screen);return}
 targetFace=Number(key.closest('[data-face]')?.dataset.face)
 try{
 if(key.closest('.fx-page'))flips.tap(key)
 else if(t.desk)deskScreen.tap(t.desk)
 else if(t.finish)finishPanel.tap(t.finish)
 else if(t.do)command(t.do)
 else if(t.dial==='play')command('play')
 }finally{targetFace=null}
}
function pointerRay(p){
 const a=area.getBoundingClientRect()
 const dx=(p.x-a.x-a.width*.5-scene.x)/scene.scale
 const dy=(p.y-a.y-a.height*.5-scene.y)/scene.scale
 return [dx,dy,-focal]
}
// The GL canvas itself ignores pointer events. A touch on the exposed metal
// must still count as a grip, even where no DOM screen covers the chassis.
function hitsCase(p){
 const ray=pointerRay(p),R=scene.R
 let near=0,far=Infinity
 function inside(nx,ny,nz,d){
  const n=transform(R,nx,ny,nz)
  const gap=d-(focal+apothem)*n[2],slope=dot(n,ray)
  if(Math.abs(slope)<1e-7)return gap>=0
  if(slope<0)near=Math.max(near,gap/slope)
  else far=Math.min(far,gap/slope)
  return near<=far
 }
 if(!inside(0,1,0,body.halfHeight)||!inside(0,-1,0,body.halfHeight))return false
 for(let i=0;i<body.rim.length;i++){
  const [x,z]=body.rim[i],[u,v]=body.rim[(i+1)%body.rim.length]
  if(!inside(z-v,0,u-x,(z-v)*x+(u-x)*z))return false
 }
 return true
}
function projectHand(p,i){
 // Ray to the receiving plane in the very same pose used for the CSS & GL passes.
 const f=frames[i],R=scene.R
 if(!f)return [NaN,NaN]
 const n=transform(R,...f.z)
 const origin=focal+apothem
 const ray=pointerRay(p),den=dot(n,ray)
 if(Math.abs(den)<.1)return [NaN,NaN]
 const t=(f.height-origin*n[2])/den
 const hit=[ray[0]*t,ray[1]*t,origin-focal*t]
 return [(dot(hit,transform(R,...f.x))-f.cx)/f.scale+f.ox,(dot(hit,transform(R,...f.y))-f.cy)/f.scale+f.oy]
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
 hand={kind:'pair',start:pair(),q,scale:s.scale,yaw:dock.yaw}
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
 if(e.button!==0||contacts.has(e.pointerId)||!scene||dock.busy||e.target.closest('.station'))return
 dock.stopHold()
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
 const g=hand={kind:sliding?'seek':'press',start,q,key,yaw:dock.yaw}
 // cancelGesture and move() disarm this on drag, a second finger, blur,
 // pointer cancellation or release. No permanent target covers the model.
 if(target===area&&!dock.parked&&!hitsCase(start)){
  g.timer=setTimeout(()=>{
   if(hand===g&&g.kind==='press'&&contacts.size===1&&foreground&&visible&&!document.hidden)dock.land()
  },510)
 }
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
const turnSpeed=()=>body.id===0?60:body.id===1?83:126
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
  if(dock.parked){
   dock.spin(hand.yaw+(fingers.x-hand.start.x)*90/dragSpan)
   return
  }
  s.scale=clamp(hand.scale*fingers.length/hand.start.length,.75,maxScale)
  q=unit(Q(Z(wrap(fingers.angle-hand.start.angle)),turnQ(hand.q,(fingers.x-hand.start.x)*turnSpeed()/dragSpan,(fingers.y-hand.start.y)*71/dragSpan)))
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
 if(dock.parked)dock.spin(hand.yaw+dx*turnSpeed()/dragSpan)
 else q=turnQ(hand.q,dx*turnSpeed()/dragSpan,dy*71/dragSpan)
}
area.addEventListener('pointermove',move)
function release(e){
 if(!contacts.has(e.pointerId))return
 const done=e.type==='pointerup'
 if(done)move(e)
 const last=hand
 budgetAfter=performance.now()+450
 if(last?.flip&&done)flips.end(last)
 contacts.delete(e.pointerId)
 if(last?.kind==='dial'&&done){memory.end(false);hand=null}
 cancelGesture(done)
 if(contacts.size>1){beginPair();return}
 if(contacts.size){
  if(done&&last?.kind==='pair'){drawDevice();flips.select(s.face);persist()}
  hand={kind:'rest'}
  return
 }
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
function drop(){cancelGesture();contacts.clear();dock.stopHold()}
window.addEventListener('blur',drop)
area.addEventListener('contextmenu',e=>e.preventDefault())
area.addEventListener('click',e=>{if(!e.detail)dispatch(e.target.closest('button'))})
root.addEventListener('keydown',e=>{
 if(dock.busy||e.target.closest('input,textarea')||e.altKey||e.ctrlKey||e.metaKey)return
 if(!['ArrowLeft','ArrowRight','ArrowUp','ArrowDown','+','=','-','q','e'].includes(e.key))return
 e.preventDefault()
 const inc=e.shiftKey?3:15
 if(dock.parked){
  if(e.key==='ArrowLeft'||e.key==='ArrowRight'){
   dock.spin(dock.yaw+(e.key==='ArrowLeft'?inc:-inc))
   drawDevice();flips.select(s.face);persist();wake()
  }
  return
 }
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
 if(!e.shiftKey||e.ctrlKey||e.metaKey||dock.parked||dock.busy)return
 e.preventDefault()
 s.scale=clamp(s.scale*Math.exp(-(e.deltaY||e.deltaX)*.0015),.75,maxScale)
 clearTimeout(zoomTimer);zoomTimer=setTimeout(persist,200)
},{passive:false})
seek.addEventListener('input',()=>{s.elapsed=Number(seek.value);syncTime(true)})
seek.addEventListener('change',()=>commitSeek(seek.valueAsNumber))

// Keep interactive layers at the browser's native resolution. Only scale the metal shader.
let resolution=1, slow=0, stable=0,budgetAfter=0
function frameBudget(dt){
 // Resizing canvas clears its drawing buffer. Keep its dimensions fixed from
 // pointer down through release, and throughout any housing or panel animation.
 if(reduced.matches||!gpu||dt<=0||dock.parked||dock.busy)return
 slow=dt>.024?slow+1:Math.max(0,slow-1)
 stable=dt<.019?stable+1:0
 if(hand||flips.rotating()||performance.now()<budgetAfter)return
 // Three exact levels avoid an extra resize caused by rounding 1 - .18 - .18.
 if(slow>24&&resolution>.64){
  resolution=resolution===1?.82:.64
  slow=stable=0;budgetAfter=performance.now()+3000;renderNotice('down');lastPose=''
 }else if(stable>300&&resolution<1){
  resolution=resolution===.64?.82:1
  slow=stable=0;budgetAfter=performance.now()+6000;renderNotice('up');lastPose=''
 }
}
function drawDevice(){
 if(w<=0||h<=0)return
 // On the platter, rotation and geometry change only in response to input.
 // The timecode, tape transport and media are updated separately below.
 if(dock.parked&&!dock.busy&&lastPose)return
 const amp=reduced.matches?0:quiet*(1-dock.orient)
 const wave=Math.sin(phase)
 const drift=Q(Z(amp*1.15*Math.sin(phase*.68)),Q(X(amp*1.4*Math.sin(phase*.8)),Y(amp*design.sway*Math.sin(phase*.5))))
 const R=mat(dock.pose(Q(drift,q)))
 // Position the camera around the spindle. The visible corners of a square
 // move up and down as they approach the lens, but the axle must not follow.
 const [left,right,top,bottom]=orbitBounds(R)
 const hiding=dock.hideProgress
 const freeH=dock.active?mix(dock.cy-dock.width*.145,h-12,hiding):h-12
 const freeBase=hiding?mix(base,cameraBase(h-16),hiding):base
 const freeScale=s.scale*Math.min(freeBase,(w-18)/(right-left),Math.max(75,freeH-14)/(bottom-top))
 const seatedScale=Math.min(dock.width*.82/(right-left),Math.max(60,dock.floor+dock.width*.086-18)/(bottom-top),dock.width/(body.id===2?498:665))
 const scale=mix(freeScale,seatedScale,clamp(dock.step,0,1))*(1-.20*dock.sink)
 const x=-.5*(left+right)*scale+amp*2.6*Math.sin(phase*.44)
 const flightY=freeH*.5-h*.5-.5*(top+bottom)*scale+amp*design.travel*wave
 const contactY=dock.floor-h*.5+(.086*dock.width)-bottom*scale
 const y=mix(flightY,contactY,dock.step)+dock.sink*((bottom-top)*scale+dock.width*.15)
 const tr=[...R,x,y,scale].join(',')
 if(lastPose===tr)return
 lastPose=tr
 scene={R,x,y,scale}
 gpu?.draw(R,scale,x,y,w,h)
 projectFittings(R,x,y,scale)
 if(!dock.visible){
  shadow.style.opacity=.84+amp*.15*wave
  shadow.style.transform='translateX(-50%) scale('+(1+amp*.07*wave)+')'
 }
 const eye=[R[2],R[5],R[8]]
 const light=frames.map(f=>f?dot(f.z,eye):-2)
 let best=0
 for(let i=0;i<8;i++){
  const lit=light[i],plane=allFaces[i]
  if(lit>light[best])best=i
  const shown=!!frames[i]&&lit>frames[i].height/(focal+apothem)
  if(plane.shown!==shown){
   plane.shown=shown
   plane.style.visibility=shown?'visible':'hidden'
   plane.setAttribute('aria-hidden',String(!shown));plane.inert=!shown
   if(i===6||i===7)lastMedia=-500
  }
  if(shown)projectSheet(plane,frames[i],R,x,y,scale)
  if(i>=6)continue
  const shade=clamp(.5-.29*(lit+light[(i+1)%6]),0,.68).toFixed(2)
  if(body.id===0&&!gpu&&spines[i].tone!==shade){spines[i].tone=shade;spines[i].overlay.style.opacity=shade}
  if(!shown)continue
  // The phosphor is part of the opaque screen itself. Shade its cover glass
  // only, so skipping a lighting layer can never expose a grey backing plate.
  const tone=(.28*(1-ease((lit-.10)/.90))).toFixed(3)
  if(plane.tone!==tone){plane.overlay.style.opacity=tone;plane.tone=tone}
 }
 // Hysteresis is only for focus. The geometric silhouette is always exact.
 if(allFaces[s.face].shown&&light[best]-light[s.face]<.035)best=s.face
 if(best!==s.face){s.face=best;root.dataset.side=best;flips.select(best);announce()}
}
function frame(t){
 anim=0
 if(!root.isConnected){deskScreen.dispose();memory.dispose();return}
 if(!foreground||!visible||document.hidden)return
 const dt=clamp((t-then)*.001,0,.25)
 then=t
 frameBudget(dt)
 dock.tick(t)
 if(s.playing&&hand?.kind!=='seek'){
  s.elapsed=Math.min(s.elapsed+dt,songs[s.index][2]||Infinity)
  syncTime()
  if(body.id!==2&&!reduced.matches&&walls[1].shown&&!flips.active(1)){
   rot=(rot+dt*19)%360
   disc.style.transform='rotate('+rot+'deg)'
  }
 }
 phase+=Math.min(dt,.055)*.865
 quiet+=((s.soft?.4:1)-quiet)*(1-Math.exp(-4*dt))
 drawDevice()
 dock.style()
 if(reels)reels()
 if(t-lastMedia>=105){
  lastMedia=t
  deskScreen.update(!!caps[0].shown&&!flips.active(6),reduced.matches)
  if(caps[1].shown&&!flips.active(7))memory.update()
  flips.tick()
 }
 if(!hand&&!dock.busy&&(reduced.matches||dock.parked&&!s.playing)){
  // A paused, docked player needs no continuous frame loop. The next input,
  // native update or clock tick wakes the display, including in reduced motion.
  return
 }
 anim=requestAnimationFrame(frame)
}
function wake(){
 if(!foreground||!visible||document.hidden){drop();dock.stepToEnd();deskScreen.update(false,true);cancelAnimationFrame(anim);anim=0;return}
 if(!anim){then=performance.now();lastMedia=-500;anim=requestAnimationFrame(frame)}
}

function reduceChanged(){root.dataset.reduce=String(reduced.matches);if(reduced.matches)dock.stepToEnd();finishPanel.update();lastPose='';wake()}
function receive(packet){
 const split=packet.indexOf('|'),key=packet.slice(0,split),value=JSON.parse(packet.slice(split+1))
 if(/^flip[0-7]$/.test(key))flips.show(value)
 switch(key){
  case 'visible':
   foreground=value
   lastPose=''
   wake()
   // A swap can settle after Android has stopped consuming face messages.
   // Re-announce the active stack so Back targets the visible screen.
   if(foreground)flips.resume()
   break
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
 if(reduced.matches||dock.parked)wake()
}
boot();buildBody(0);resize();refreshFinish();dock.refresh();drawDevice()
new ResizeObserver(()=>{resize();wake()}).observe(area)
new IntersectionObserver(entries=>{visible=entries[0].isIntersecting;wake()}).observe(root)
document.addEventListener('visibilitychange',()=>{lastPose='';wake()})
motionPreference.addListener(reduceChanged)
area.addEventListener('pointerdown',wake)
area.addEventListener('pointerup',wake)
window.addEventListener('pagehide',()=>{drop();deskScreen.dispose();memory.dispose();port?.close()})
// The desk clock must tick even with no song and all animation suspended.
setInterval(()=>{if((reduced.matches||dock.parked)&&foreground&&visible&&!document.hidden)wake()},10000)
window.addEventListener('message',event=>{
 if(port||event.data!=='hex'||event.ports.length!==1)return
 port=event.ports[0]
 port.onmessage=e=>receive(e.data)
 send('ready')
 if(!gpu)renderNotice('fallback')
 flips.select(s.face,true)
})
