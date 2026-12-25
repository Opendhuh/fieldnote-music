function makeDesk(el){
 const modes={desk:'时钟',photo:'相片',video:'视频',ascii:'字符画',cover:'封面'}
 const button=(id,title,body)=>'<button type="button" class="cursor-interaction" data-desk="'+id+'" aria-label="'+title+'">'+body+'</button>'
 const glyph=path=>'<svg width="32" height="32" aria-hidden="true" viewBox="0 0 24 24"><path stroke="currentColor" fill="none" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" d="'+path+'"/></svg>'
 const menu=Object.entries(modes).map(([key,label])=>button(key,label,key.toUpperCase()+'<span>'+label+'</span>')).join('')
 const buttons=button('mode','切换桌搭模式','<b>DESK</b>'+glyph('M6 9l6 6 6-6'))+
  button('load','选择本地图片或视频',glyph('M13 4H5Q3 4 3 6V18Q3 20 5 20H19Q21 20 21 18V11M3 17L10 10 20 20M19 2V8M16 5H22'))+
  button('hide','隐藏桌搭信息',glyph('M2 12Q12 -3 22 12Q12 27 2 12M15 12A3 3 0 1 1 9 12 3 3 0 1 1 15 12'))
 const footer='<div class="hdfooter">'+button('full','全屏桌搭','全屏桌搭 ↗')+button('close','返回顶屏','返回')+'</div>'
 el.insertAdjacentHTML('beforeend','<div class="hdframe"><canvas width="1200" height="1040"></canvas><div class="hdosd"><div class="hddate"></div><time></time><div class="hdtune"></div><div class="hdtune hdlyric"></div><div class="hdmeter"><span></span></div><div class="hdkeys">'+buttons+'</div></div><div class="hdopts" hidden>'+menu+footer+'</div><div class="hdnote" role="status"></div></div>')
 const $=query=>el.querySelector('.hdframe '+query)
 const frame=el.querySelector('.hdframe'),hud=$('.hdosd'),options=$('.hdopts'),note=$('.hdnote')
 const tune=$('.hdtune'),line=$('.hdlyric')
 $('.hdfooter').style.cssText='display:flex;align-items:center;justify-content:space-between'
 $('[data-desk=full]').style.cssText='height:46px;color:#ffb979'
 line.style.cssText='top:324px;font-size:21px;color:#ffdfbc'
 hud.insertAdjacentHTML('afterend',button('show','恢复桌搭信息',''))
 const show=$('[data-desk=show]'),canvas=$('canvas'),g=canvas.getContext('2d'),meter=$('.hdmeter span')
 show.hidden=true
 let mode='desk',paths={},current='',photo,video,visible=false,quiet=false,closed=false,timer=0,lastSong='',lastDate='',playing=false
 const paint=document.createElement('canvas')
 paint.width=1200;paint.height=1040
 // Synthesize the landscape once. Ridge profiles get finer detail at nearer depths.
 function alpine(){
  const c=paint.getContext('2d')
  c.scale(2,2)
  let x0=913
  const rnd=()=>((x0=x0*16807%2147483647)/2147483647)
  const fill=(brush,y=0,h=520)=>{c.fillStyle=brush;c.fillRect(0,y,600,h)}
  const grad=(q,...stops)=>{stops.forEach((s,i)=>q.addColorStop(i/(stops.length-1),s));return q}
  fill(grad(c.createLinearGradient(0,24,0,323),'#111a2d','#433449','#97413b','#ff8c40','#ffc063'))
  fill(grad(c.createRadialGradient(300,259,3,300,259,193),'#fff9b7','#ffaf4fab','#ff853800'))
  for(let i=0;i<150;i++)fill('rgba(255,202,125,'+rnd()*.06+')',191+rnd()*96,rnd()*2)
  for(let i=0;i<82;i++){
   c.fillStyle='#fff8d790'
   c.fillRect(rnd()*600,rnd()*150,rnd()*1.7,1.4)
  }
  c.fillStyle='#fff7be';c.beginPath();c.arc(300,266,47,0,Math.PI*2);c.fill()
  function ridge(z){
   let y=0
   const f=Array.from({length:9},()=>rnd()*100)
   const colors=['#e9874c','#c35838','#893e32','#552b30','#271d27','#0e1320']
   c.fillStyle=grad(c.createLinearGradient(0,215+z*20,0,325+z*21),colors[z],z<3?'#ffb061':'#251928')
   c.beginPath();c.moveTo(0,520)
   for(let x=0;x<=600;x+=.5){
    const edge=Math.abs(x-300)/280
    y=278+z*15-edge*(70+z*12)+Math.sin(x*.022+z*12)*(6+edge*30)
    for(let k=0;k<f.length;k++)y+=Math.cos(f[k]+x*.041*2**k)*(8+edge*12)/(1.88**k)
    c.lineTo(x,y-rnd()*(.8+z*.5))
   }
   c.lineTo(600,520);c.fill()
  }
  for(let z=0;z<4;z++)ridge(z)
  fill(grad(c.createLinearGradient(0,316,0,400),'#ffab61','#9c4730','#160f1d'),316,204)
  for(let i=0;i<620;i++){
   const y=rnd()*84,x=300+(rnd()-.5)*(70+y*.95)
   c.fillStyle='rgba(255,222,137,'+rnd()*.79+')';c.fillRect(x-14,316+y,rnd()*28,.35+rnd()*1.4)
  }
  ridge(4);ridge(5)
  const pix=c.getImageData(0,0,1200,1040)
  for(let i=0;i<pix.data.length;i+=4){
   const n=(rnd()-.5)*9
   for(let k=0;k<3;k++)pix.data[i+k]+=n
  }
  c.putImageData(pix,0,0)
 }
 alpine()
 function cover(){
  const hue=[7,202,265,155,34,342][Math.abs(s.index)%6]||7
  const grad=g.createRadialGradient(280,285,20,300,260,336)
  grad.addColorStop(0,'hsl('+hue+' 96% 62%)');grad.addColorStop(1,'#0c101d')
  g.fillStyle=grad;g.fillRect(0,0,600,520);g.strokeStyle='#ffeccba3';g.lineWidth=1.35
  for(let k=0;k<75;k++){
   g.beginPath();g.ellipse(300,260,253-k*2,95+k*.55,k*.034+s.index,0,Math.PI*2);g.stroke()
  }
  g.fillStyle='#13141b';g.beginPath();g.arc(300,260,62,0,Math.PI*2);g.fill()
  g.fillStyle='#ffe9c9';g.font='600 54px monospace';g.textAlign='center';g.fillText(String(s.index+1).padStart(2,'0'),300,277)
 }
 function ascii(){
  const tmp=document.createElement('canvas'),w=85,h=52
  tmp.width=w;tmp.height=h
  const a=tmp.getContext('2d'),img=photo||paint
  const x0=img.naturalWidth||img.width,y0=img.naturalHeight||img.height,k=Math.max(w/x0,h/y0)
  const iw=x0*k,ih=y0*k
  a.drawImage(img,(w-iw)/2,(h-ih)/2,iw,ih)
  const px=a.getImageData(0,0,w,h).data,keys=' .:-=+*#%@'
  g.fillStyle='#100e14';g.fillRect(0,0,600,520)
  g.font='bold 11.7px monospace'
  for(let y=0;y<h;y++)for(let x=0;x<w;x++){
   const i=(y*w+x)*4,l=(px[i]*.32+px[i+1]*.59+px[i+2]*.09)/256
   g.fillStyle='rgba(255,180,110,'+(.23+l*.77)+')'
   g.fillText(keys[Math.floor(l*10)],x*600/w,y*10+9)
  }
 }
 function draw(){
  const useImage=photo&&mode!=='ascii'
  canvas.hidden=!!(useImage||video&&video.readyState>=2)
  if(photo)photo.hidden=!useImage
  if(video)video.hidden=video.readyState<2
  if(!canvas.hidden){
   g.save();g.scale(2,2)
   if(mode==='ascii')ascii()
   else if(mode==='cover')cover()
   else g.drawImage(paint,0,0,600,520)
   g.restore()
  }
  frame.classList.toggle('hdmedia',mode!=='desk'||!!photo)
  $('.hdkeys b').textContent=mode.toUpperCase()
  for(const btn of options.querySelectorAll('button'))btn.setAttribute('aria-pressed',String(btn.dataset.desk===mode))
 }
 function toast(msg){
  clearTimeout(timer);note.textContent=msg
  timer=setTimeout(()=>{note.textContent=''},2700)
 }
 function unload(){
  if(video){
   video.onerror=video.onloadeddata=null
   video.pause();video.removeAttribute('src');video.load();video.remove()
   video=null;playing=false
  }
  if(photo){photo.remove();photo=null}
  current=''
 }
 function sync(){
  if(!video||closed)return
  const run=visible&&!quiet&&!document.hidden
  if(playing===run)return
  playing=run
  if(!run){video.pause();return}
  const v=video
  v.play().catch(err=>{
   if(v!==video||!playing||err.name==='AbortError')return
   toast('视频未播放，点 VIDEO 重试')
  })
 }
 // The native host supplies same-origin media capabilities, never provider URLs.
 function showMedia(){
  const source=mode==='ascii'?paths.photo||paths.desk:paths[mode]
  const next=typeof source==='string'&&/^[/]media[/][0-9a-f-]{36}$/.test(source)?source:''
  if(current===next){draw();sync();return}
  unload()
  current=next
  draw()
  if(!next)return
  const isVideo=mode==='video'
  const v=document.createElement(isVideo?'video':'img')
  v.hidden=true;v.setAttribute('aria-hidden','true')
  v.onerror=()=>{
   if(closed||current!==next)return
   unload()
   if(mode==='video'||mode==='photo'){
    mode='desk';send('mediaMode',mode)
    toast('素材不可用，请重新选择')
   }
   draw()
  }
  if(isVideo){
   video=v;v.defaultMuted=true;v.muted=true;v.loop=true;v.playsInline=true;v.preload='auto'
   v.disablePictureInPicture=true
   v.onloadeddata=()=>{if(video===v)draw()}
   hud.before(v);v.src=next;sync()
  }else{
   v.alt=''
   v.onload=()=>{
    if(closed||current!==next)return
    photo=v;hud.before(v);draw()
   }
   v.src=next
  }
 }
 function media(data){
  if(closed||!data)return
  const chosen=Object.prototype.hasOwnProperty.call(modes,data.mode)?data.mode:mode
  const key=chosen==='ascii'?'photo':chosen
  const dirty=chosen!==mode||paths[key]!==data[key]||chosen==='ascii'&&paths.desk!==data.desk
  paths=data;mode=chosen
  if(dirty)showMedia()
 }
 function tap(id){
  if(id==='mode'){options.hidden=!options.hidden;return}
  options.hidden=true
  if(id==='hide'||id==='show'){hud.hidden=id==='hide';show.hidden=!hud.hidden;return}
  if(id==='full'){send('desk');return}
  if(id==='load'||(id==='photo'||id==='video')&&!paths[id]){
   send('pick',id==='load'?'any':id)
  }else if(Object.prototype.hasOwnProperty.call(modes,id)){
   if(mode==='video'&&id===mode)unload()
   mode=id;send('mediaMode',mode);showMedia()
   if(mode==='video'&&quiet)toast('低动态模式，显示静帧')
  }
 }
 function update(shown,reducedMotion){
  visible=shown;quiet=reducedMotion
  sync()
  if(!shown||closed)return
  const d=new Date(),key=Math.floor(d.getTime()/60000)
  if(key!==lastDate){
   lastDate=key
   const f=v=>String(v).padStart(2,'0')
   $('time').textContent=f(d.getHours())+':'+f(d.getMinutes())
   $('.hddate').textContent=['SUN','MON','TUE','WED','THU','FRI','SAT'][d.getDay()]+'  /  '+f(d.getMonth()+1)+'  '+f(d.getDate())
  }
  const song=songs[s.index]||['选择曲目','打开曲库',0]
  const title=[song[0],song[1]].filter(Boolean).join('  ·  ')
  if(lastSong!==title){
   lastSong=title;tune.textContent=title
   if(mode==='cover'&&!photo)draw()
  }
  if(line.textContent!==(s.lyric||'')){
   line.textContent=s.lyric||''
   tune.style.top=s.lyric?'288px':'316px'
  }
  meter.style.transform='scaleX('+(song[2]>0?Math.min(1,Math.max(0,s.elapsed/song[2])):0)+')'
 }
 function dispose(){
  closed=true;clearTimeout(timer)
  document.removeEventListener('visibilitychange',sync)
  unload()
 }
 document.addEventListener('visibilitychange',sync)
 draw()
 return {tap,update,dispose,media}
}
