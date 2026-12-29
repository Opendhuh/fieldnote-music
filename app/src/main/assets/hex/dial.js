// All input points are in the bottom face's 600 × 520 local coordinate space.
function makeDial(el){
  const circle=2*Math.PI, degrees=180/Math.PI
  const ringTicks=[]
  for(let i=0;i<120;i++){
    const major=i%10===0, minor=i%2===0
    const y=major?-168:minor?-174:-178
    ringTicks.push('<g transform="rotate('+i*3+')"><path d="M0 -184V'+y+'" stroke-width="'+(major?2.7:minor?1.6:1)+'"/>')
    if(major)ringTicks.push('<text y="-149" stroke="none">'+String(i/2).padStart(2,'0')+'</text>')
    ringTicks.push('</g>')
  }
  el.innerHTML=
    '<div class="md-watch">'+
      '<div class="md-flutes"></div><div class="md-lustre"></div><div class="md-machined"></div>'+
      '<svg class="md-gauge" aria-hidden="true" viewBox="-222 -222 444 444" text-anchor="middle" stroke="#22252a" fill="#191d20">'+ringTicks.join('')+'</svg>'+
      '<div class="md-zero"></div>'+
      '<div class="md-glass">'+
        '<svg class="md-arc" viewBox="-138 -138 276 276" fill="none" stroke-width="4" aria-hidden="true">'+
          '<g transform="rotate(132)"><circle r="125" stroke="#434749" pathLength="360" stroke-dasharray="276 360"/>'+
          '<circle class="md-fill" r="125" stroke="currentColor" pathLength="360"/>'+
          '<g class="md-dot"><path d="M121 -4H129V4H121Z" fill="currentColor"/></g></g>'+
        '</svg>'+
        '<div class="md-track"></div><div class="md-performer"></div>'+
        '<button type="button" class="md-key cursor-interaction" data-dial="play" aria-label="播放" aria-keyshortcuts="Shift+Enter">'+
          '<span class="md-stamp"><span class="md-symbol"></span><span class="md-time"></span></span>'+
          '<span class="md-meta"><span class="md-state"></span><span class="md-length"></span></span>'+
        '</button>'+
        '<div class="md-hint" role="status"></div><button type="button" data-do="NOTES" class="md-sign" aria-label="记忆切片">切片  /  MEMO ↗</button>'+
        '<input type="range" min="0" max="1" step="1" value="0" aria-label="回听刻盘，左右箭头调整秒数">'+
      '</div>'+
    '</div>'
  const find=name=>el.querySelector('.md-'+name)
  const dial=find('watch'),knurl=find('flutes'),scale=find('gauge'),key=find('key'),range=el.querySelector('input')
  const fill=find('fill'),pointer=find('dot'),name=find('track'),artist=find('performer')
  const digits=find('time'),symbol=find('symbol'),state=find('state'),length=find('length'),hint=find('hint')
  let grip=null, wheel=0, timer=0, prevIcon='', prevAngle=null
  function put(node,value){if(node.textContent!==value)node.textContent=value}
  function turn(deg){
    if(deg===prevAngle)return
    prevAngle=deg
    knurl.style.transform=scale.style.transform='rotate('+deg+'deg)'
  }
  function mark(){
    bookmark(s.index,s.elapsed)
  }
  function release(){
    clearTimeout(timer)
    timer=0
    grip=null
    dial.removeAttribute('data-press')
  }
  function update(){
    if(grip&&grip.index!==s.index)release()
    const [song,by,duration]=songs[s.index],preview=grip?.kind==='ring'
    const shown=preview?grip.pos:s.elapsed
    const deg=Math.min(276,Math.max(0,containedTime(shown, duration)/Math.max(1,duration)*276))
    const glyph=preview?'clock':s.playing?'pause':'play'
    if(prevIcon!==glyph){
      symbol.innerHTML=icon(glyph,29,glyph==='play'||glyph==='pause')
      prevIcon=glyph
    }
    put(name,song)
    put(artist,by)
    put(digits,clock(shown))
    put(state,preview?'预览':s.playing?'播放中':'已暂停')
    put(length,clock(duration))
    const diff=preview?Math.round(grip.pos-grip.start):0
    put(hint,preview?(diff>0?'+':diff<0?'−':'')+Math.abs(diff)+' 秒 · 松手定位':
       grip?.kind==='press'?'按住标记此刻':'长按记入日记')
    const label=(s.playing?'暂停':'播放')+'，长按或 Shift 加回车记入日记'
    if(key.getAttribute('aria-label')!==label)key.setAttribute('aria-label',label)
    if(range.max!==String(duration))range.max=duration
    if(range.valueAsNumber!==Math.floor(shown)){
      range.value=Math.floor(shown)
      range.setAttribute('aria-valuetext',clock(shown))
    }
    const arc=deg.toFixed(2)
    if(pointer.dataset.angle!==arc){
      fill.setAttribute('stroke-dasharray',arc+' 360')
      pointer.setAttribute('transform','rotate('+arc+')')
      pointer.dataset.angle=arc
    }
    turn(wheel+(preview?grip.delta*degrees:0))
  }
  function containedTime(value,duration){return Math.max(0,Math.min(duration,value))}
  function begin(x,y){
    if(grip)release()
    const u=x-300,v=y-260,r=Math.hypot(u,v)
    if(!Number.isFinite(r)||r>222)return false
    if(r>=134){
      if(!s.canSeek)return false
      grip={kind:'ring',index:s.index,start:s.elapsed,pos:s.elapsed,last:Math.atan2(v,u),delta:0}
    }else if(r<=91){
      grip={kind:'press',index:s.index,x,y}
      timer=setTimeout(()=>{
        if(!grip||grip.kind!=='press'||grip.index!==s.index||!el.isConnected)return
        grip.kind='marked'
        dial.dataset.press='marked'
        mark()
        update()
      },570)
    }else return false
    dial.dataset.press=grip.kind
    update()
    return grip.kind
  }
  function move(x,y){
    if(!grip)return
    if(grip.index!==s.index||!Number.isFinite(x+y)){release();update();return}
    if(grip.kind==='press'&&Math.hypot(x-grip.x,y-grip.y)>30){
      release()
      update()
    }else if(grip.kind==='ring'){
      const u=x-300,v=y-260
      // Crossing the spindle must never turn into a sudden half-revolution.
      if(Math.hypot(u,v)<54){grip.last=null;return}
      const angle=Math.atan2(v,u)
      if(grip.last!==null){
        const d=angle-grip.last
        grip.delta+=Math.atan2(Math.sin(d),Math.cos(d))
      }
      grip.last=angle
      // A second per large subdivision; accumulate sub-second motion across turns.
      grip.pos=containedTime(grip.start+grip.delta*60/circle,songs[grip.index][2])
      update()
    }
  }
  function end(cancelled=false){
    const held=grip
    release()
    if(!cancelled&&held?.index===s.index){
      if(held.kind==='press')command('play')
      if(held.kind==='ring'&&Math.abs(held.delta)>.045){
        wheel=(wheel+held.delta*degrees)%360
        commitSeek(Math.round(held.pos))
      }
    }
    update()
  }
  key.addEventListener('keydown',e=>{
    if(e.shiftKey&&e.key==='Enter'){
      e.preventDefault()
      e.stopPropagation()
      if(!e.repeat){mark();update()}
    }
  })
  range.addEventListener('keydown',e=>e.stopPropagation())
  range.addEventListener('change',()=>{commitSeek(range.valueAsNumber);update()})
  update()
  return {begin,move,end,update,dispose:release}
}
