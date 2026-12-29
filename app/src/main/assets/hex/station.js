'use strict'
// A single scene, WebGL context and message port survive every dock operation.
// The landing pose is temporary; the free-flight quaternion stays untouched.
const ease=t=>{t=clamp(t,0,1);return t*t*(3-2*t)}
const mix=(a,b,t)=>a+(b-a)*t
function orient(a,b,t){
 let d=dot(a,b)+a[3]*b[3]
 if(d<0){d=-d;b=b.map(x=>-x)}
 if(d>.9995)return unit(a.map((v,i)=>mix(v,b[i],t)))
 const theta=Math.acos(d),k=Math.sin(theta)
 return a.map((v,i)=>(v*Math.sin((1-t)*theta)+b[i]*Math.sin(t*theta))/k)
}
function makeStation(){
 const node=get('.station'),lift=get('.lift')
 const lamps=Array.from({length:60},(_,i)=>{
  const angle=(i*6-90)*rad
  const line=(rx,ry)=>[250+rx*Math.cos(angle),85+ry*Math.sin(angle)]
  return '<path d="M'+line(199,65)+'L'+line(i%5?205:211,i%5?68:70)+'" opacity="'+(i%5?.36:.82)+'"/>'
 }).join('')
 let pins=''
 for(const x of [66,250,434]){
  pins+='<g transform="translate('+x+' '+(x===250?39:95)+')"><ellipse rx="16" ry="6" fill="#000"/><ellipse rx="14" ry="5" cy="-3" fill="url(#fn-silver)"/><ellipse cy="-5" rx="9" ry="3" fill="#252833"/><ellipse cy="-6" rx="5" ry="1.6" fill="var(--hot)"/></g>'
 }
 node.innerHTML='<div class="foot"></div><div class="base-band"></div>'+
   '<svg class="platter" viewBox="0 0 500 178" aria-hidden="true">'+
    '<defs><linearGradient id="fn-silver"><stop stop-color="#495057"/><stop offset=".15" stop-color="#f1f3f6"/><stop offset=".41" stop-color="#7f858b"/><stop offset=".74" stop-color="#343940"/><stop offset=".96" stop-color="#bac1c5"/><stop offset="1" stop-color="#4c4e54"/></linearGradient>'+
    '<linearGradient id="fn-graphite" x2=".82" y2=".63"><stop stop-color="#35363c"/><stop offset=".22" stop-color="#7c828b"/><stop offset=".48" stop-color="#292d31"/><stop offset=".76" stop-color="#191b20"/><stop offset="1" stop-color="#535862"/></linearGradient>'+
    '<radialGradient id="fn-mat"><stop stop-color="#30333a"/><stop offset=".78" stop-color="#15171a"/><stop offset="1" stop-color="#05070a"/></radialGradient></defs>'+
    '<ellipse cx="250" cy="91" rx="250" ry="85" fill="#121416"/>'+
    '<ellipse cx="250" cy="88" rx="250" ry="85" fill="url(#fn-silver)"/>'+
    '<ellipse cx="250" cy="85" rx="249" ry="84" fill="url(#fn-graphite)"/>'+
    '<ellipse cx="250" cy="85" rx="236" ry="77" fill="#111419" stroke="#06090a" stroke-width="3"/>'+
    '<ellipse cx="250" cy="85" rx="228" ry="74" fill="none" stroke="var(--hot)" opacity=".25" stroke-width="6"/>'+
    '<ellipse class="coil" cx="250" cy="85" rx="228" ry="74" fill="none" stroke="var(--hot)" stroke-width="3"/>'+
    '<ellipse cx="250" cy="85" rx="218" ry="72" fill="url(#fn-graphite)" stroke="#b0b7c055"/>'+
    '<g stroke="#fcfdff" stroke-width="1.6">'+lamps+'</g>'+
    '<ellipse cx="250" cy="85" rx="191" ry="60" fill="url(#fn-mat)" stroke="#9c9ea375"/>'+
    Array.from({length:8},(_,i)=>'<ellipse cx="250" cy="85" rx="'+(81+13*i)+'" ry="'+(25+4*i)+'" stroke="'+(i%2?'#030505':'#50545a')+'" opacity=".62" stroke-width="1.3" fill="none"/>').join('')+
    '<g class="latches">'+pins+'</g>'+
    '<ellipse cx="250" cy="85" rx="71" ry="23" fill="url(#fn-graphite)" stroke="#666972"/>'+
    '<ellipse cx="250" cy="85" rx="61" ry="20" fill="#0e1014" stroke="#06070a"/>'+
    '<g transform="translate(218 76) scale(2.65 .8)" stroke="var(--hot)" fill="none" stroke-width="2.5" stroke-linecap="round"><path d="'+icons.brand+'"/></g>'+
    '<path d="M236 165h28l-14 -9z" fill="#eaeceb"/>'+
    '<ellipse class="hatch" cx="250" cy="85" rx="201" ry="64" fill="#06070a"/>'+
    '<ellipse class="shade-case" cx="250" cy="85" rx="200" ry="62" fill="#000"/>'+
   '</svg>'+
   '<div class="seat-keys">'+
    '<button data-station="down" aria-label="长按召回播放器"><i></i><b></b><span>长按停靠</span><em>⌄</em></button>'+
    '<button data-station="prev" aria-label="上一款机身">‹</button>'+
    '<button data-station="coat" aria-label="循环表面工艺"><b></b><small></small></button>'+
    '<button data-station="paint" aria-label="循环机身颜色"><i></i></button>'+
    '<button data-station="up" aria-label="发射播放器">↑ 发射</button>'+
    '<button data-station="next" aria-label="下一款机身">›</button>'+
   '</div>'
 const led=node.querySelector('.coil'),shadowPad=node.querySelector('.shade-case')
 const down=node.querySelector('[data-station=down]'),coat=node.querySelector('[data-station=coat]')
 const hatch=node.querySelector('.hatch')
 const names=['拉丝','氧化','喷砂','喷涂','高光','镜面']
 let event=null,held=null,reframe=0,mask=''
 const state={
  visible:true,parked:false,yaw:0,step:0,orient:0,sink:0,charge:0,width:0,cy:0,
  get busy(){return !!event},
  get active(){return this.visible&&this.width>0},
  // The pad and its entire switch strip share one reveal. The camera uses
  // the same progress, so there's no layout jump at either end of the lift.
  get hideProgress(){
   if(!this.visible)return 1
   if(event?.kind==='launch')return ease((1-this.orient)*1.1)
   if(event?.summon)return 1-ease(this.orient*1.2)
   return 0
  },
  get mode(){return event?.kind||(this.parked?'ready':'air')},
  measure,pose,tick,stepToEnd,spin,swap,launch,land,show,refresh,style,restore,data,stopHold
 }
 function measure(){
  const size=Math.min(w*.9,Math.max(280,h*.57),548)
  const height=clamp(size*.138,46,60)
  const gap=clamp(h*.065,12,66)
  state.width=size
  state.cy=h-gap-size*.176-height
  // A small camera rise frames the docked device and keeps the release key
  // within reach. Reserve clearance for the tallest cassette body.
  reframe=Math.min(h*.153,Math.max(0,state.cy-size*1.28-26))
  state.floor=state.cy-state.step*reframe
  node.style.cssText='width:'+size+'px;top:'+(state.cy-.17*size)+'px;height:'+(size*.34+height)+'px;--key-h:'+height+'px'
  // Screen-space cut-away lip used only during a hardware exchange.
  const arc=[]
  for(let i=0;i<=28;i++){
   const a=i/28*Math.PI
   arc.push((w*.5+size*.415*Math.cos(a))+'px '+(state.cy-reframe+size*.131*Math.sin(a))+'px')
  }
  mask='polygon(0 0,100% 0,100% '+(state.cy-reframe)+'px,'+arc.join(',')+',0 '+(state.cy-reframe)+'px)'
  framePad()
  if(state.busy&&event.kind==='swap')lift.style.clipPath=mask
 }
 function framePad(){
  const dy=state.step*reframe,hidden=state.hideProgress
  state.floor=state.cy-dy
  node.style.transform='translate3d(-50%,'+(hidden*state.width*.19-dy)+'px,0)'
  node.style.opacity=hidden?1-hidden:''
  shadow.style.opacity=hidden*.84
  shadow.style.display=hidden?'':'none'
 }
 function style(){
  if(!state.visible)return
  // This is a playback indicator, not an estimate of decoded audio energy.
  const level=(reduced.matches||!s.playing) ? .54 : .55+.17*Math.sin(phase*2.8)
  const light=Math.min(1,level+.52*state.charge)
  const next=light.toFixed(2)
  if(led.style.opacity!==next)led.style.opacity=next
  const air=(1-state.step)*(reduced.matches?0:Math.sin(phase))
  const size=(.78+.19*state.step+.023*air).toFixed(3)
  if(shadowPad.dataset.scale!==size){
   shadowPad.dataset.scale=size
   shadowPad.setAttribute('transform','translate(250 85) scale('+size+') translate(-250 -85)')
   shadowPad.style.opacity=clamp(.16+.52*state.step+.032*air,0,.75).toFixed(3)
  }
  if(state.busy||!led.style.strokeWidth){
   led.style.strokeWidth=3+state.charge*3
   hatch.style.opacity=ease((state.sink-.04)*1.9)
  }
 }
 function refresh(){
  const ready=state.parked
  node.hidden=!state.visible
  node.inert=!state.visible||state.busy
  node.dataset.mode=state.mode
  node.dataset.ready=String(ready)
  node.setAttribute('aria-busy',String(state.busy))
  down.querySelector('b').textContent=body.name+'  /  0'+(body.id+1)
  coat.querySelector('b').textContent=body.name
  coat.querySelector('small').textContent=names[s.finish]
  coat.setAttribute('aria-label',body.name+' · '+names[s.finish]+'，点按更换表面工艺')
  shadowPad.dataset.scale=""
  hatch.style.opacity=0
  led.style.strokeWidth=3
  flips?.refreshHardware()
 }
 function data(){
  rememberShell()
  return {model:body.id,visible:state.visible,parked:state.parked,
    yaw:state.yaw,profiles,banks}
 }
 function restore(saved){
  if(!saved){rememberShell();return}
  state.visible=saved.visible
  state.parked=saved.parked
  state.step=state.orient=state.parked?1:0
  state.yaw=saved.yaw
  for(let i=0;i<3;i++){
   profiles[i]=saved.profiles[i].slice()
   banks[i]=saved.banks[i].slice()
  }
  buildBody(saved.model)
  useProfile(saved.model)
  refresh();resize()
 }
 function show(on){
  if(event)return
  if(!on&&state.parked){launch();return}
  state.visible=on
  refresh();resize();drawDevice();persist();wake()
 }
 function pose(free){
  return state.orient===0?free:orient(free,Q(X(-16),Y(state.yaw)),state.orient)
 }
 function spin(angle){
  state.yaw=wrap(angle)
  // A deliberate turn on the platter also sets the next launch direction.
  // If untouched, q always remains the last free-flight pose, even on restart.
  q=Q(X(-16),Y(state.yaw))
  lastPose=''
 }
 function start(kind,duration,extra={}){
  stopHold()
  drop()
  event={kind,duration,start:performance.now(),...extra}
  if(kind==='swap')lift.style.clipPath=mask
  refresh()
  if(reduced.matches)stepToEnd()
  wake()
 }
 function land(){
  if(state.parked||event||!scene)return
  const R=scene.R
  state.yaw=wrap(Math.atan2(-R[2],R[8])/rad)
  if(body.id===2)state.yaw=wrap(Math.round(state.yaw/180)*180-19)
  const summon=!state.visible
  state.visible=true
  start('land',1320,{summon})
  if(summon&&event)resize()
 }
 function launch(){
  if(!state.parked||event)return
  start('launch',985)
 }
 function swap(direction){
  if(!state.parked||event)return
  start('swap',1190,{target:mod(body.id+direction,3)})
 }
 function tick(now){
  if(!event)return
  const u=reduced.matches?1:clamp((now-event.start)/event.duration,0,1)
  const kind=event.kind
  if(kind==='land'){
   state.orient=ease((u-.08)/.42)
   state.step=ease((u-.25)/.69)
   state.charge=Math.sin(Math.PI*u)**.55
  }else if(kind==='launch'){
   state.step=1-ease((u-.13)/.54)-.06*Math.sin(Math.PI*clamp((u-.67)/.33,0,1))**2
   state.orient=1-ease((u-.28)/.72)
   state.charge=ease(u/.15)*(1-ease((u-.18)/.6))
  }else{
   state.sink=u<.5?ease(u/.45):1-ease((u-.55)/.45)
   state.charge=Math.sin(Math.PI*u)
   if(u>=.5&&body.id!==event.target){
    rememberShell()
    buildBody(event.target)
    useProfile(body.id)
    state.yaw=body.id===2?-19:-18
    q=Q(X(-16),Y(state.yaw))
    s.scale=1
    resize()
    refresh()
   }
  }
  framePad()
  lastPose=''
  if(u>=1){
   state.parked=kind!=='launch'
   if(kind==='launch')state.visible=false
   event=null
   lift.style.clipPath=''
   state.step=state.orient=state.parked?1:0
   state.charge=state.sink=0
   refresh()
   resize()
   drawDevice()
   if(reels)reels()
   persist()
   if(!reduced.matches&&foreground&&!document.hidden)send('seat',s.face)
  }
 }
 function stepToEnd(){
  if(event)tick(event.start+event.duration+1)
 }
 function stopHold(){
  if(held)clearTimeout(held.timer)
  held=null
  node.classList.remove('holding')
 }
 function press(id){
  if(event)return
  if(id==='prev'||id==='next')swap(id==='next'?1:-1)
  else if(id==='up')launch()
  else if(id==='down')land()
  else if(state.parked){
   if(id==='paint')finishPanel.paintNext()
   if(id==='coat')finishPanel.tap('finish'+mod(s.finish+1))
  }
 }
 node.addEventListener('pointerdown',e=>{
  if(e.button||event||contacts.size||held){stopHold();return}
  node.setPointerCapture(e.pointerId)
  const key=e.target.closest('[data-station]')?.dataset.station
  held={id:e.pointerId,x:e.clientX,y:e.clientY,key}
  if(!state.parked){
   node.classList.add('holding')
   held.timer=setTimeout(land,510)
  }
 })
 node.addEventListener('pointermove',e=>{
  if(held?.id!==e.pointerId)return
  const dx=e.clientX-held.x,dy=e.clientY-held.y
  if(Math.abs(dy)>26||(!state.parked&&Math.abs(dx)>12))stopHold()
 })
 node.addEventListener('pointerup',e=>{
  if(held?.id!==e.pointerId)return
  const dx=e.clientX-held.x,key=held.key
  stopHold()
  if(!state.parked)return
  if(Math.abs(dx)>36)swap(dx>0?-1:1)
  else if(key&&Math.abs(dx)<13)press(key)
 })
 for(const name of ['pointercancel','lostpointercapture'])node.addEventListener(name,e=>{
  if(held?.id===e.pointerId)stopHold()
 })
 node.addEventListener('click',e=>{
  if(!e.detail)press(e.target.closest('[data-station]')?.dataset.station)
 })
 return state
}
