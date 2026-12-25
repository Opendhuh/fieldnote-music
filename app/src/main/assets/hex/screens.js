const head=i=>'<div class="panehead"><b>'+names[i]+'</b><span>'+pad(i+1)+' / 06</span></div>'
const title=(text,suffix='')=>'<div class="screenname">'+text+'<small>'+suffix+'</small></div>'
const row=(name,sub,action,prefix='',suffix=icon('arrow',18),cls='')=>{
 const inside=(prefix?'<b>'+prefix+'</b>':'')+'<span>'+name+(sub?'<small>'+sub+'</small>':'')+'</span>'+suffix
 return action?btn(action,'item '+cls,inside,name):'<div class="item">'+inside+'</div>'
}
function ur(heart){
 let out='<svg viewBox="0 0 90 60" aria-hidden="true">'
 for(let i=0;i<18;i++){
  const f=i*.02
  out+='<g transform="translate('+(32+i*1.28)+',30) scale('+(1-f)+')" fill="none" stroke="currentColor" stroke-width="1.6">'
  out+=heart?'<path d="M0 25-22 1C-34-16-15-33 0-15 15-33 34-16 22 1Z"/>':'<circle r="26"/>'
  out+='</g>'
 }
 return out+'</svg>'
}
let dial='<svg viewBox="0 0 226 174" aria-hidden="true" stroke="currentColor" fill="none">'
for(let i=0;i<72;i++){
 dial+='<path transform="rotate('+i*5+' 113 87)" d="M113 6v'+(i%6===0?6:2)+'" stroke-width="'+(i%6===0?1.3:.8)+'" opacity="'+(i%6===0?1:.55)+'"/>'
}
dial+='<path d="M2 22h12M8 16v12M212 152h12M218 146v12M192 33v69l-28 23" stroke-width="1.4"/><path d="M159 126l8-7 5 6-8 7Z" fill="currentColor"/><circle cx="192" cy="33" r="6" fill="currentColor"/><circle cx="192" cy="33" r="2" stroke="#efac72"/></svg>'
views[1].innerHTML='<div class="panehead">'+btn('PLAYER','open','<b>PLAYBACK</b><small class="play-state">02 / 06</small>','完整播放页')+'<span class="playhead">'+btn('MENU','','⋮','歌曲操作')+'</span></div><button type="button" class="record" data-do="PLAYER" aria-label="打开完整播放页"><div class="disk"><div class="disc-label"></div></div>'+dial+'</button><div class="titleline"><div>'+btn('PLAYER','song','','播放详情')+btn('ARTIST','artist','','歌手详情')+'</div>'+btn('like','icon','','收藏')+'</div><div class="bar"><span><i style="left:0"></i><i style="left:50%"></i><i style="left:100%"></i></span><input type="range" min="0" max="1" value="0" step="1" aria-label="播放进度"></div><div class="time"><span></span><span></span></div><div class="transport">'+btn('prev','icon',icon('prev',26,true),'上一首')+btn('play','icon mainkey','','播放')+btn('next','icon',icon('next',26,true),'下一首')+'</div>'
const seek=get('.bar input'),now=get('.time span'),progress=get('.bar span'),disc=get('.disc-label')
let lastTime=-1
function syncTime(force=false){
 const t=Math.floor(s.elapsed)
 if(t===lastTime&&!force)return
 lastTime=t
 seek.max=songs[s.index][2]
 seek.value=t
 now.textContent=clock(t)
 progress.style.setProperty('--done',t*100/Math.max(1,Number(seek.max))+'%')
 seek.setAttribute('aria-valuetext',clock(t))
}
const full=(name,title,suffix='')=>'<div class="screenname">'+btn(name,'open',title+'<small>'+suffix+' ↗</small>',title+' · 打开完整界面')+'</div>'
const subkey=(name,title)=>btn(name,'full-key',title+' ↗',title)
let recent=[],showRecent=false
let libraryData={accounts:[],favorites:0,local:0}
let order={total:0,rows:[],offset:0},days=[],notes=[],notePage=-1
function library(){
 if(showRecent){
  const entries=recent.map(r=>cueRow(r,r.time)).join('')
  views[0].innerHTML=head(0)+'<div class="screenname">最近播放'+btn('libback','icon',icon('back'),'返回曲库')+'</div>'+
   '<div class="listgrow">'+(entries||row('从曲库选歌','暂无播放记录','LIBRARY'))+'</div>'
  return
 }
 const data=libraryData
 const cards=btn('DAILY','tile',ur(false)+'每日推荐<small>'+(data.daily?'读取中…':'DAILY / NCM')+'</small>','每日推荐')+
  btn('PULSE','tile',ur(true)+'心动模式<small>'+(data.pulse?'生成中…':'PULSE')+'</small>','心动模式')
 views[0].innerHTML=head(0)+full('LIBRARY','曲库总览','全部')+'<div class="tiles">'+cards+'</div>'+
  '<div class="sub">'+subkey('recent','最近播放')+subkey('SEARCH','搜索')+'</div>'+
  row('我喜欢的音乐',data.favorites+' 首','FAVORITES',icon('heart',20,true))+
  row('本地音乐',data.local+' 首','LOCAL',icon('list',20))+
  row('播放队列',order.total+' 首','QUEUE',icon('brand',20))
}
function player(data){
 const changed=data.id!==s.index
 if(changed&&(hand?.kind==='seek'||hand?.kind==='dial'))drop()
 const redraw=changed||data.playing!==s.playing||data.liked!==s.liked||data.loading!==s.loading||data.error!==s.error
 const length=data.duration*.001
 const durationChanged=length!==songs[s.index][2]
 s.index=data.id
 songs={[s.index]:[data.title,data.artist,length]}
 s.playing=data.playing
 s.liked=data.liked
 s.error=data.error
 s.loading=data.loading
 s.canSeek=!!(s.index&&length>0&&!data.loading&&!data.error)
 s.lyric=data.lyric
 if(s.loop!==data.loop){s.loop=data.loop;finishPanel.update()}
 const realPosition=clamp(data.position*.001,0,length||Infinity)
 if(hand?.kind==='seek')hand.originalTime=realPosition
 else s.elapsed=realPosition
 seek.disabled=!s.canSeek
 syncTime(changed||durationChanged)
 if(durationChanged||changed||!get('.time span:last-child').textContent)get('.time span:last-child').textContent=clock(length)
 if(!redraw)return
 get('.song').textContent=data.title
 get('.artist').textContent=data.artist
 get('.play-state').textContent=data.error?'重试':data.loading?'加载中':data.source||'02 / 06'
 const like=get('[data-do=like]'),p=get('[data-do=play]')
 like.innerHTML=icon('heart',23,data.liked)
 like.setAttribute('aria-pressed',data.liked)
 like.disabled=!data.id
 get('[data-do=MENU]').disabled=!data.id
 p.innerHTML=icon(s.playing?'pause':'play',25,true)
 p.setAttribute('aria-label',s.playing?'暂停':'播放')
 if(changed){queue();announce()}
}
function queue(){
 const rows=order.rows.map((r,i)=>row(escapeHtml(r.title),escapeHtml(r.artist),'song'+r.id,
  r.id===s.index?icon('brand',19):pad(order.offset+i+1),
  '<em>'+clock(r.duration/1000)+'</em>',r.id===s.index?'is':'')).join('')
 views[2].innerHTML=head(2)+full('QUEUE','播放队列',pad(order.total)+' 首')+
  '<div class="listgrow">'+(rows||row('从曲库选歌','添加歌曲 · 开始播放','LIBRARY',icon('list',20)))+'</div>'
}
function accounts(){
 const sources=libraryData.accounts
 const logo='<svg width="101" height="61" viewBox="0 0 110 62" fill="none" stroke="currentColor" stroke-width="1.8"><circle cx="6" cy="6" r="4"/><circle cx="6" cy="31" r="4"/><circle cx="6" cy="56" r="4"/><path d="M12 6C38 6 38 31 65 31H12m0 25c26 0 26-25 53-25"/><path d="M74 23v16M81 13v36M88 5v52M95 17v28M102 22v18" stroke-width="3"/></svg>'
 views[4].innerHTML=head(4)+full('ACCOUNTS','音源与账号','管理')+
  '<div class="hero"><span>'+pad(sources.filter(r=>r.saved).length)+'</span>'+logo+'</div>'+
  '<div class="sub">已保存凭证'+subkey('DIAGNOSTICS','日志')+'</div><div class="listgrow">'+
  sources.map(r=>row(escapeHtml(r.name),escapeHtml(r.tag)+' / '+(r.saved?'已保存':'未登录'),'ACCOUNTS',icon('user',19))).join('')+'</div>'
}
function cueRow(r,stamp){
 return row(escapeHtml(r.title),escapeHtml(r.artist),'cue'+r.key,icon('play',15,true),'<em>'+escapeHtml(stamp)+'</em>')
}
function calendar(){
 if(notePage>=0){
  const pages=Math.max(1,Math.ceil(notes.length/5))
  notePage=Math.min(notePage,pages-1)
  const lines=notes.slice(notePage*5,notePage*5+5).map(r=>cueRow(r,clock(r.pos))).join('')
  views[3].innerHTML=head(3)+'<div class="screenname">记忆切片'+btn('journalback','icon',icon('back'),'返回日历')+'</div>'+
    (lines||'<div class="sub">长按底面刻盘中心，记下此刻</div>')+
    '<div class="note-nav">'+btn('earlier','','←','上一页')+(notePage+1)+' / '+pages+btn('later','','→','下一页')+'</div>'
  get('[data-do=earlier]').disabled=!notePage;get('[data-do=later]').disabled=notePage>=pages-1
  return
 }
 const today=days[s.day]
 if(!today)return
 const grid=days.map(({date,counts},k)=>{
  const dots=counts.map(n=>'<i style="opacity:'+(n>=4?1:n>=2?.65:n?.38:.085)+'"></i>').join('')
  return btn('day'+k,'day'+(k===s.day?' is':''),dots+escapeHtml(date.slice(-2)),date+' · '+counts.reduce((a,b)=>a+b,0)+' 次')
 }).join('')
 views[3].innerHTML=head(3)+'<div class="screenname">'+btn('CALENDAR','', '听歌日历','完整听歌日历')+
  btn('notes','journal','切片 '+pad(notes.length)+icon('arrow',16),'回听切片')+
  '</div><div class="cal"><div class="axis"><span>00</span><span>06</span><span>12</span><span>18</span><span>23</span></div><div class="map">'+grid+'</div></div>'+
  '<div class="sub">'+subkey('CALENDAR',escapeHtml(today.date.slice(5))+' 全天')+subkey('DIARY','写日记')+'</div>'+
  (today.rows.map(r=>cueRow(r,r.time)).join('')||row('这天还没有听歌记录','','CALENDAR'))
}
function command(t){
 if(t==='play'||t==='next'||t==='prev')send(t)
 else if(t==='recent'||t==='libback'){showRecent=t==='recent';library()}
 else if(t==='like')send('like',s.index)
 else if(t.startsWith('song'))send('entry',t.slice(4))
 else if(t.startsWith('day')){s.day=Number(t.slice(3));calendar()}
 else if(t==='notes'){notePage=0;calendar()}
 else if(t==='journalback'){notePage=-1;calendar()}
 else if(t==='earlier'||t==='later'){notePage+=t==='later'?1:-1;calendar()}
 else if(t.startsWith('cue'))send('recall',t.slice(3))
 else if(t==='CALENDAR'||t==='DIARY')openPage(t+':'+days[s.day].date)
 else if(t==='ARTIST'&&!s.index)openPage('LIBRARY')
 else openPage(t)
}
function bookmark(index,t){send('mark',index+':'+Math.round(t*1000))}
function commitSeek(t){
 if(!s.canSeek)return
 s.elapsed=clamp(t,0,songs[s.index][2])
 syncTime(true)
 send('seek',s.index+':'+Math.round(s.elapsed*1000))
}
