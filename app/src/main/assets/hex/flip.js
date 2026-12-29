'use strict'
// One pivot per physical screen. The outer CSS/WebGL transform is owned exclusively
// by motion.js. A deck packet never adjusts q, the camera, the zoom or the music.
function makeFlips(){
 const node=(tag,cls,text)=>{
  const el=document.createElement(tag)
  el.className=cls
  if(text!=null)el.textContent=text
  return el
 }
 const button=(cls,label,action)=>{
  const el=node('button',cls,label)
  el.type='button'
  if(action!=null)el.dataset.action=action
  return el
 }
 const panels=allFaces.map((face,i)=>{
  const front=face.querySelector(i<6?'.panel':i===6?'.hdframe':'.md-watch')
  const slot=node('div','fx-slot'),axis=node('div','fx-axis')
  front.before(slot)
  slot.append(node('div','fx-well'),axis)
  axis.append(front,node('div','fx-ribbon'),node('div','fx-ribbon far'))
  front.classList.add('fx-sheet')
  return {face,i,slot,axis,front,current:front,id:0,depth:0,history:[],speed:0}
 })
 let chosen=-1
 function select(i,force=false){
  if(i===chosen&&!force)return
  if(chosen>=0&&chosen!==i){
   const input=document.activeElement
   if(input&&panels[chosen].slot.contains(input))input.blur()
  }
  chosen=i
  send('face',i)
 }
 function paintHardware(page){
  const values={pad:dock.visible?'已显示':'已隐藏',dock:dock.parked?'发射':'停靠',soft:reduced.matches?'跟随系统':s.soft?'已开启':'已关闭',tint:swatches[s.color],
   random:({LIST:'列表循环',SINGLE:'单曲循环',SHUFFLE:'随机播放'})[s.loop]}
  for(const el of page.querySelectorAll('[data-gear]')){
   const label=values[el.dataset.gear]
   if(!label)continue
   el.disabled=el.dataset.gear==='soft'&&reduced.matches||el.dataset.gear==='dock'&&!dock.visible
   if(el.lastChild.textContent!==label)el.lastChild.textContent=label
  }
 }
 function swatch(parent){
  const rgb=Array.from(parent.querySelectorAll('[data-rgb]'))
  const sw=parent.querySelector('.fx-swatch')
  const hex='#'+rgb.map(e=>Number(e.dataset.value).toString(16).padStart(2,'0')).join('')
  sw.textContent=hex.toUpperCase()
  sw.style.background=hex
  sw.style.color=rgb.reduce((v,k,i)=>v+[.3,.59,.11][i]*Number(k.dataset.value),0)>128?'#141516':'#fff'
  for(const el of rgb){
   el.lastChild.textContent=pad(el.dataset.value)
   el.style.setProperty('--ratio',el.dataset.value/255)
   el.setAttribute('aria-valuenow',el.dataset.value)
  }
  return hex
 }
 function inject(parent,r){
  const title=r.t||''
  const wrap=node('div','fx-line')
  switch(r.k){
   case 'controls':{
    for(const [id,name] of [['pad','磁悬浮底座'],['dock','机身升降'],['soft','轻柔悬浮'],['tint','面板色温'],['random','播放顺序']]){
     const key=button('fx-hardware',name)
     key.dataset.gear=id;key.append(node('span','fx-end'))
     parent.append(key)
    }
    paintHardware(parent)
    return
   }
   case 'rgb':{
    parent.append(node('div','fx-swatch'))
    for(const [i,name] of ['R','G','B'].entries()){
     const key=button('fx-seek fx-rgb','')
     key.dataset.rgb=i
     key.dataset.value=parseInt(s.shell.slice(i*2+1,i*2+3),16)
     key.setAttribute('role','slider');key.setAttribute('aria-label',name)
     key.setAttribute('aria-valuemin','0');key.setAttribute('aria-valuemax','255')
     key.append(node('span','',name),node('i',''),node('span',''))
     parent.append(key)
    }
    const apply=button('fx-key lit fx-apply','应用颜色')
    apply.dataset.gear='apply';parent.append(apply);swatch(parent)
    return
   }

   case 'section':
   case 'text':parent.append(node('div','fx-'+r.k,title));return
   case 'keys':
    wrap.classList.add('fx-keys')
    for(const key of r.keys)wrap.append(button('fx-key'+(key.on?' lit':''),key.t,key.a))
    break
   case 'input':{
    wrap.classList.add('fx-input')
    const field=node(r.multi?'textarea':'input','fx-field')
    field.placeholder=title;field.setAttribute('aria-label',title)
    field.value=r.value
    field.dataset.initial=r.value;field.dataset.field=r.id
    field.maxLength=32768;field.autocomplete='off';field.spellcheck=false
    const confirm=button('fx-submit',r.submit,r.a)
    field.addEventListener('keydown',e=>{
     if(e.key==='Enter'&&!e.isComposing&&!r.multi){e.preventDefault();tap(confirm)}
    })
    wrap.append(field,confirm)
    break
   }
   case 'grid':{
    wrap.classList.add('fx-grid')
    const axis=node('span','fx-hours')
    for(const hour of ['00','06','12','18','23'])axis.append(node('small','',hour))
    wrap.append(axis)
    r.days.forEach((d,i)=>{
     const col=button('fx-day'+(i===r.selected?' lit':''),'',d.a)
     col.setAttribute('aria-label',d.t+' · '+d.counts.reduce((x,y)=>x+y,0)+' 次')
     for(const count of d.counts){
      const mark=node('i','')
      mark.style.opacity=count>=4?1:count>=2?.64:count?.36:.075
      col.append(mark)
     }
     if(d.t.includes('◆'))col.append(node('em','','◆'))
     if(i===0||i===r.days.length-1||(i%5===0&&r.days.length-i>4))
      col.append(node('b','',d.t.slice(0,5)))
     wrap.append(col)
    })
    break
   }
   case 'seek':{
    const ruler=button('fx-seek','')
    ruler.dataset.seek=r.entry
    ruler.setAttribute('aria-label','拖动调整进度')
    ruler.append(node('span',''),node('i',''),node('span',''))
    parent.append(ruler);return
   }
   case 'lyric':{
    const line=button('fx-lyric'+(r.on?' lit':''),title,r.a)
    line.dataset.ms=r.ms
    parent.append(line);return
   }
   case 'song':
   case 'row':{
    if(r.on)wrap.classList.add('lit')
    const key=r.a==null?node('div','fx-row'):button('fx-row','',r.a)
    const copy=node('span','fx-copy')
    copy.append(node('b','',title))
    if(r.d)copy.append(node('small','',r.d))
    if(r.k==='song'){
     if(r.entry!=null)wrap.dataset.entry=r.entry
     copy.classList.add('track')
     if(r.src)copy.prepend(node('em','',r.src))
    }
    key.append(copy)
    if(r.e)key.append(node('span','fx-end',r.e))
    else if(r.a!=null&&r.menu==null)key.append(node('span','fx-arrow','›'))
    wrap.append(key)
    if(r.menu!=null){
     const more=button('fx-menu','⋮',r.menu)
     more.setAttribute('aria-label',title+'的操作')
     wrap.append(more)
    }
    break
   }
   default:return
  }
  parent.append(wrap)
 }
 function build(v){
  const page=node('div','fx-sheet fx-page'),header=node('div','fx-header')
  const back=button('fx-back','')
  back.setAttribute('aria-label','返回上一层');back.innerHTML=icon('back',23)
  const label=node('div','fx-title')
  label.append(node('small','',v.sub||'FIELDNOTE'),node('b','',v.title))
  header.append(back,label,node('div','fx-level'))
  header.lastChild.textContent='L'+pad(v.depth)
  const list=node('div','fx-scroll')
  list.tabIndex=-1
  for(const row of v.rows)inject(list,row)
  page.append(header,list)
  page.scroll=list
  page.lines=Array.from(page.querySelectorAll('.fx-lyric'))
  page.seek=page.querySelector('[data-seek]')
  page.packet=v
  return page
 }
 function stop(p){
  cancelAnimationFrame(p.coast);p.coast=0
 }
 function syncScroll(p){
  const current=p.current,scroll=current.scroll
  if(!p.id||!scroll)return
  const slot=p.history[p.depth-1]
  slot.offset=scroll.scrollTop
  for(const el of current.querySelectorAll('.fx-field')){
   slot.inputs.set(el.dataset.field,{text:el.value,initial:el.dataset.initial})
  }
 }
 function show(v){
  const p=panels[v.face]
  if(!p||(!p.id&&!v.id))return
  if(p.animation){
   // Cached metadata can arrive almost immediately. Never cut a moving display
   // short for a status refresh. Apply only its newest revision when it seats.
   if(v.id===p.id){p.pending=v;return}
   p.pending=null;p.animation.finish()
  }
  if(hand?.flip===p)drop()
  stop(p)
  const old=p.current
  const same=p.id===v.id,reverse=v.depth<p.depth
  const animate=!same&&p.face.shown&&foreground&&!reduced.matches&&p.axis.animate
  syncScroll(p)
  p.history.length=v.depth
  const next=v.id?build(v):p.front
  let slot
  if(v.id){
   slot=p.history[v.depth-1]
   if(slot?.id!==v.id){
    slot=p.history[v.depth-1]={id:v.id,inputs:new Map(),key:v.scroll,offset:0}
   }
   if(slot.key!==v.scroll){slot.key=v.scroll;slot.offset=0}
   for(const field of next.querySelectorAll('.fx-field')){
    const cached=slot.inputs.get(field.dataset.field)
    if(cached&&cached.initial===field.dataset.initial)field.value=cached.text
   }
   p.axis.append(next)
  }
  const focused=old.querySelector('.fx-field:focus')
  if(focused&&!same)focused.blur()
  next.hidden=false
  if(!same)p.manualUntil=0
  p.current=next;p.depth=v.depth;p.id=v.id
  if(v.id){
   next.scroll.scrollTop=slot.offset
   if(same&&focused){
    const field=Array.from(next.querySelectorAll('.fx-field')).find(f=>f.dataset.field===focused.dataset.field)
    if(field){field.focus({preventScroll:true});field.setSelectionRange(focused.selectionStart,focused.selectionEnd)}
   }
  }
  if(p.i===6){lastMedia=-500;deskScreen.update(!!caps[0].shown&&!p.id,reduced.matches)}
  function settle(){
   if(old===p.front)old.hidden=true
   else old.remove()
   old.style.transform=''
   next.style.transform=''
   p.slot.classList.remove('rotating')
   p.animation=null
   if(p.pending){const data=p.pending;p.pending=null;show(data);return}
   update(p)
  }
  if(!animate){settle();return}
  p.slot.classList.add('rotating')
  const sign=reverse?-1:1
  next.style.transform='rotateY('+(-180*sign)+'deg)'
  // Rise off the seat, turn on the spindle, then settle flush. The connector
  // and cut edges belong to the moving panel, not to the static chassis.
  const turn=(angle,z)=>'translateZ('+z+'px) rotateY('+(sign*angle)+'deg)'
  const anim=p.axis.animate([
   {transform:turn(0,0),offset:0},{transform:turn(0,10),offset:.18,easing:'cubic-bezier(.42,0,.58,1)'},
   {transform:turn(180,10),offset:.82},{transform:turn(180,0),offset:1}
  ],{duration:440,fill:'both'})
  p.animation={finish(){anim.onfinish=null;anim.cancel();settle()}}
  const active=p.animation
  anim.onfinish=()=>{
   if(active!==p.animation)return
   active.finish()
   if(p.face.shown&&foreground&&p.i===chosen&&!reduced.matches)send('seat',p.i)
  }
 }
 function tap(key){
  const page=key.closest('.fx-page'),v=page.packet
  const p=panels[v.face]
  if(p.animation||page!==p.current)return
  if(key.classList.contains('fx-back')){send('prevPage',v.face+':'+v.id);return}
  if(key.dataset.gear==='apply'){
   s.shell=swatch(page.scroll);finishPanel.update();refreshFinish();persist();wake()
   send('prevPage',v.face+':'+v.id);return
  }
  if(key.dataset.gear==='pad'){dock.show(!dock.visible);paintHardware(page);return}
  if(key.dataset.gear==='dock'){if(dock.parked)dock.launch();else dock.land();return}
  if(key.dataset.gear){finishPanel.tap(key.dataset.gear);paintHardware(page);return}
  if(key.dataset.action==null)return
  const field=key.parentNode.querySelector('.fx-field')
  if(field){
   if(field.value.length>32768){field.setCustomValidity('内容过长，请缩短后再保存');field.reportValidity();return}
   field.setCustomValidity('');field.blur()
  }
  send('action',v.id+':'+v.rev+':'+key.dataset.action+':'+(field?.value||''))
 }
 function position(ruler,amount){
  const total=songs[s.index][2]||0
  const elapsed=clock(amount),end=clock(total)
  if(ruler.firstChild.textContent!==elapsed)ruler.firstChild.textContent=elapsed
  if(ruler.lastChild.textContent!==end)ruler.lastChild.textContent=end
  ruler.style.setProperty('--ratio',clamp(amount/Math.max(total,1),0,1))
 }
 function update(p){
  if(!p.id||p.animation||!p.face.shown)return
  const page=p.current
  if(p.i===5)paintHardware(page)
  if(page.seek&&hand?.ruler!==page.seek)position(page.seek,s.elapsed)
  if(page.lines.length&&performance.now()>(p.manualUntil||0)){
   const lines=page.lines
   let a=0,b=lines.length
   while(a<b){
    const m=(a+b)>>>1
    if(Number(lines[m].dataset.ms)<=s.elapsed*1000+300)a=m+1
    else b=m
   }
   if(page.line===a-1)return
   page.line=a-1
   const target=lines[page.line]
   page.querySelector('.fx-lyric.lit')?.classList.remove('lit')
   if(target){
    target.classList.add('lit')
    const top=target.offsetTop-page.scroll.clientHeight*.45
    page.scroll.scrollTo({top,behavior:reduced.matches?'auto':'smooth'})
   }
  }
 }
 function tick(){
  for(const p of panels)if(p.id)update(p)
 }
 // Measure motion in the local coordinates of the tilted display. A vertical
 // drag belongs to the list, a lateral drag is handed to the orbit controller.
 function begin(g,i,target){
  const p=panels[i]
  if(!p||(!p.id&&!p.animation))return false
  if(p.animation){g.kind='rest';return true}
  if(!target.closest('.fx-page'))return false
  g.flip=p;stop(p)
  const list=g.list=p.current.scroll
  g.startLocal=projectHand(g.start,i)
  g.last=g.startLocal[1];g.fromScroll=list.scrollTop
  g.time=performance.now();g.speed=0
  const field=target.closest('.fx-field')
  if(field){g.kind='rest';field.focus({preventScroll:true});return true}
  const ruler=target.closest('.fx-seek')
  if(ruler){
   g.isRgb=ruler.hasAttribute('data-rgb')
   if(!g.isRgb&&(!s.canSeek||ruler.dataset.seek!==String(s.index))){g.kind='rest';return true}
   g.kind='fineSeek';g.ruler=ruler;g.original=s.index
   const a=ruler.querySelector('i')
   const rect=a.getBoundingClientRect()
   const mid=projectHand({x:rect.x+rect.width/2,y:rect.y+rect.height/2},i)[0]
   g.range=[mid-a.offsetWidth*.5,a.offsetWidth]
  }
  const track=target.closest('[data-entry].fx-line')
  if(track&&!target.closest('.fx-menu')){
   g.timer=setTimeout(()=>{
    if(hand!==g||g.kind!=='press'||!track.isConnected)return
    g.kind='lift';g.track=track
    g.tracks=Array.from(list.querySelectorAll('.fx-line[data-entry]'))
    g.from=g.to=g.tracks.indexOf(track)
    track.classList.add('lift')
   },450)
  }
  g.key?.classList.add('held')
  return true
 }
 function move(g,point,done){
  const p=g.flip,[x,y]=projectHand(point,p.i)
  if(!Number.isFinite(x+y))return true
  const dx=x-g.startLocal[0],dy=y-g.startLocal[1]
  if(g.kind==='lift'){
   const dest=g.track.offsetTop+dy+g.list.scrollTop-g.fromScroll
   let best=Infinity
   g.tracks.forEach((el,i)=>{
    const d=Math.abs(el.offsetTop-dest)
    if(d<best){best=d;g.to=i}
   })
   g.tracks.forEach((el,i)=>el.classList.toggle('over',i===g.to))
   g.track.style.transform='translateY('+(dest-g.track.offsetTop)+'px)'
   if(!done){
    const offset=dest-g.list.scrollTop
    if(offset<8)g.list.scrollTop-=6
    else if(offset>g.list.clientHeight-60)g.list.scrollTop+=6
   }
   return true
  }
  if(g.kind==='fineSeek'){
   if(!g.locked&&Math.abs(dy)>Math.max(9,Math.abs(dx)*1.25)){
    g.kind='press';g.ruler=null;g.key=null
   }else{
    if(Math.abs(dx)>7)g.locked=true
    if(g.isRgb){
     g.ruler.dataset.value=Math.round(clamp((x-g.range[0])/g.range[1],0,1)*255)
     swatch(g.list);return true
    }
    g.position=clamp((x-g.range[0])/g.range[1],0,1)*songs[s.index][2]
    position(g.ruler,g.position)
    return true
   }
  }
  if(g.kind==='press'){
   if(Math.hypot(point.x-g.start.x,point.y-g.start.y)<6)return true
   clearTimeout(g.timer);g.key?.classList.remove('held')
   if(Math.abs(dy)<Math.abs(dx)*.94||g.list.scrollHeight<=g.list.clientHeight){
    g.flip=null
    return false
   }
   g.kind='scroll';p.manualUntil=performance.now()+4500;p.current.line=null
  }
  if(g.kind==='scroll'){
   const t=performance.now(),dt=t-g.time
   if(dt>0&&(!done||y!==g.last)){
    g.speed=clamp((g.last-y)/Math.max(8,dt),-2.5,2.5)*.74+g.speed*.26
    g.last=y;g.time=t
   }
   g.list.scrollTop=g.fromScroll-dy
  }
  return true
 }
 function end(g){
  const p=g.flip
  if(g.kind==='lift'&&g.from!==g.to)send('move',g.track.dataset.entry+':'+g.tracks[g.to].dataset.entry)
  if(g.kind==='fineSeek'&&s.index===g.original&&Number.isFinite(g.position))commitSeek(g.position)
  if(g.kind!=='scroll'||reduced.matches||performance.now()-g.time>85||Math.abs(g.speed)<.14)return
  let speed=g.speed,t=performance.now()
  function glide(now){
   if(!foreground||!p.face.shown||reduced.matches||p.current.scroll!==g.list)return
   const dt=clamp(now-t,1,40)
   t=now
   const prev=g.list.scrollTop
   g.list.scrollTop+=speed*dt
   speed*=Math.exp(-dt/165)
   if(Math.abs(speed)>.055&&prev!==g.list.scrollTop)p.coast=requestAnimationFrame(glide)
  }
  p.coast=requestAnimationFrame(glide)
 }
 function cancel(g){
  if(g.track){
   g.track.style.transform=''
   g.tracks.forEach(el=>el.classList.remove('over','lift'))
  }
  if(g.ruler&&!g.isRgb)position(g.ruler,s.elapsed)
 }
 area.addEventListener('wheel',e=>{
  if(e.shiftKey||e.ctrlKey||e.metaKey)return
  const list=e.target.closest('.fx-scroll')
  if(list){e.preventDefault();list.scrollTop+=e.deltaY}
 },{passive:false})
 function refreshColors(){
  for(const p of panels){
   if(!p.current.querySelector('.fx-swatch'))continue
   const channels=p.current.querySelectorAll('[data-rgb]')
   channels.forEach((el,i)=>el.dataset.value=parseInt(s.shell.slice(i*2+1,i*2+3),16))
   swatch(p.current)
  }
 }
 function resume(){
  select(panels[chosen]?.face.shown?chosen:s.face,true)
 }
 return {show,begin,move,end,cancel,select,tap,tick,refreshColors,resume,rotating:()=>panels.some(p=>p.animation),refreshHardware:()=>{
  for(const p of panels)if(p.id)paintHardware(p.current)
 },active:i=>!!panels[i].id}
}
