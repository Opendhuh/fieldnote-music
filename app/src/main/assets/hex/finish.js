function makeFinish(el){
  const palette=['#bcc2ca','#ff491d','#c5f500','#25262a','#f2efe8','#244cac','#bda787']
  const names=['铝银','橘红','酸绿','曜黑','瓷白','钴蓝','香槟钛']
  const coatings=['拉丝','阳极氧化','喷砂','微纹喷涂','高光漆','镜面']
  const find=q=>el.querySelector(q)
  const key=(id,cls,body,label)=>'<button type="button" data-finish="'+id+'" class="cursor-interaction '+cls+'" aria-label="'+label+'">'+body+'</button>'
  const options=(id,name,side)=>key(id,'item','<span>'+name+'<small></small></span>'+side,name)
  const panel=(heading,id,action)=>'<div class="screenname">'+heading+key(id,'hf-page',action+icon('arrow',16),action)+'</div>'
  const label=(caption,id)=>'<div class="hf-meta"><strong>'+caption+'</strong><span class="'+id+'"></span></div>'
  const sw=palette.map((hex,i)=>key('shell'+i,'hf-color','<i style="--chip:'+hex+'">'+icon('check',21)+'</i>',names[i]+' '+hex)).join('')
  const materials=coatings.map((title,i)=>key('finish'+i,'hf-finish','<i></i>'+title,title)).join('')
  el.classList.add('hxfinish')
  el.innerHTML=head(5)+
    '<div class="hf-home">'+panel('机身定制','more','更多')+
    label('外壳颜色','hf-hex')+'<div class="hf-chips">'+sw+
    key('custom','hf-color hf-custom','<i><b>+</b></i>','自选机身颜色')+
    '</div>'+
    label('表面处理','hf-number')+'<div class="hf-coats">'+materials+'</div></div>'+
    '<div class="hf-etc" hidden>'+panel('更多设置','back','机身')+
    key('native','hero','<span>HEX</span>'+icon('arrow',26),'打开完整设置')+key('native','full-key','完整设置 · 切换框架 ↗','打开完整设置')+
    '<div class="listgrow">'+options('soft','轻柔悬浮','<i class="sw"></i>')+
    options('tint','面板色温',icon('star',23))+options('random','播放顺序','<i class="sw"></i>')+'</div></div>'
  const colors=Array.from(el.querySelectorAll('.hf-color'))
  const samples=Array.from(el.querySelectorAll('.hf-finish'))
  const byId=id=>find('[data-finish="'+id+'"]')
  function sync(){
    const hex=s.shell.toLowerCase(),index=palette.indexOf(hex)
    el.style.setProperty('--sample',hex)
    find('.hf-hex').textContent=(names[index]||'自选')+'  '+hex.toUpperCase()
    find('.hf-number').textContent=pad(s.finish+1)+' / 06'
    colors.forEach((b,i)=>b.setAttribute('aria-pressed',String(i===(index<0?7:index))))
    samples.forEach((b,i)=>b.setAttribute('aria-pressed',String(i===s.finish)))
    for(const id of ['soft','random']){
      const active=id==='soft'?s.soft||reduced.matches:s.loop==='SHUFFLE'
      byId(id).setAttribute('aria-pressed',String(active))
      byId(id).classList.toggle('on',active)
    }
    byId('soft').disabled=reduced.matches
    byId('soft').querySelector('small').textContent=reduced.matches?'跟随系统减少动态':'减小漂移幅度'
    byId('tint').querySelector('small').textContent=swatches[s.color]
    byId('random').querySelector('small').textContent=({LIST:'列表循环',SINGLE:'单曲循环',SHUFFLE:'随机播放'})[s.loop]
  }
  function apply(save){
    sync()
    refreshFinish();wake()
    if(save)persist()
  }
  function tap(id){
    if(id==='more'||id==='back'){
      const next=id==='more'
      const focused=byId(id)===document.activeElement
      find('.hf-home').hidden=next
      find('.hf-etc').hidden=!next
      if(focused)byId(next?'back':'more').focus({preventScroll:true})
      return
    }
    if(id==='native'){openPage('SETTINGS');return}
    if(id==='custom'){send('color',s.shell);return}
    if(/^shell[0-6]$/.test(id))s.shell=palette[Number(id.slice(5))]
    else if(/^finish[0-5]$/.test(id))s.finish=Number(id.slice(6))
    else if(id==='soft'&&!reduced.matches)s.soft=!s.soft
    else if(id==='tint')s.color=(s.color+1)%swatches.length
    else if(id==='random'){send('loop');return}
    else return
    apply(true)
  }
  sync()
  return {tap,update:sync}
}
