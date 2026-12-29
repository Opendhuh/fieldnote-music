'use strict'
const root=document.getElementById('fn-hex01')
const get=s=>root.querySelector(s),all=s=>Array.from(root.querySelectorAll(s))
const solid=get('.solid'),area=get('.arena'),shadow=get('.contact')
const labels=['曲库','播放','队列','日历','账号','设置'],names=['LIBRARY','PLAYBACK','QUEUE','JOURNAL','SOURCES','SETTINGS']
const icons={
 brand:'M3 9v6M7.5 5v14M12 2v20M16.5 5v14M21 9v6',
 cube:'M12 2 21 7v10l-9 5-9-5V7Z M3 7l9 5 9-5M12 12v10',
 heart:'M12 20.5 3.7 12C-1.3 6.2 6.1-.4 12 6.1 17.9-.4 25.3 6.2 20.3 12Z',
 play:'M6 3v18l15-9Z',pause:'M5 4h5v16H5zM14 4h5v16h-5z',next:'M5 4v16l11-8Zm11 0h3v16h-3z',prev:'M19 4v16L8 12ZM5 4h3v16H5z',
 arrow:'M9 6l6 6-6 6',star:'M12 3v18M3 12h18M5 5l14 14M19 5 5 19',clock:'M21 12a9 9 0 1 1-18 0 9 9 0 1 1 18 0M12 6v6l4 2',
 check:'M4 12l5 5L20 6', back:'M19 12H5m6-6-6 6 6 6',list:'M3 6h18M3 12h13M3 18h7',user:'M16 7a4 4 0 1 1-8 0 4 4 0 1 1 8 0M4 21v-2a8 6 0 0 1 16 0v2Z'
}
function icon(k,w=22,filled=false){
 return '<svg width="'+w+'" height="'+w+'" viewBox="0 0 24 24" aria-hidden="true"><path d="'+icons[k]+'" fill="'+(filled?'currentColor':'none')+'" stroke="currentColor" stroke-width="'+(filled?0:k==='brand'?2.45:1.8)+'" stroke-linejoin="round" stroke-linecap="'+(k==='brand'?'square':'round')+'"/></svg>'
}
const btn=(task,cls,content,aria)=>'<button type="button" data-do="'+task+'" class="cursor-interaction '+cls+'" aria-label="'+aria+'">'+content+'</button>'
const pad=n=>String(n).padStart(2,'0'),clock=t=>pad(Math.floor(t/60))+':'+pad(Math.floor(t%60))
const mod=(n,k=6)=>((n%k)+k)%k,clamp=(n,a,b)=>Math.min(b,Math.max(a,n)),motionPreference=matchMedia('(prefers-reduced-motion: reduce)')

let nativeReduced=false,port=null,foreground=false
const reduced={get matches(){return nativeReduced||motionPreference.matches}}
const s={face:1,shell:'#ff491d',finish:1,scale:1,index:0,playing:false,elapsed:0,day:6,loop:'LIST',color:0,soft:false,lyric:''}
let songs={0:['选择曲目','打开曲库',0]}
function send(cmd,arg=''){port?.postMessage(cmd+'|'+arg)}
let targetFace=null
function openPage(name){send('panel',(targetFace??s.face)+':'+name)}
// Never concatenate untrusted music or diary text into executable markup.
function escapeHtml(text){
 return String(text).replace(/[&<>"']/g,c=>'&#'+c.charCodeAt(0)+';')
}
const design={travel:9,sway:2.5,background:'#151619',accent:'#ff6c22'}
const swatches=['琥珀橙','冰薄荷','暖银白']
let seed=6403
function random(){seed=seed*16807%2147483647;return seed/2147483647}
const tex=document.createElement('canvas')
tex.width=128;tex.height=256
const cx=tex.getContext('2d')
for(let y=0;y<256;y++){
 for(let k=0;k<8;k++){
  cx.fillStyle='rgba(37,31,29,'+(random()*.072)+')'
  cx.fillRect(k*16,y,17,1)
 }
}
root.style.setProperty('--grain','url('+tex.toDataURL()+')')
const skinVertex=`precision highp float;
attribute vec3 pos;
attribute vec3 nor;
attribute vec3 info;
uniform mat3 rot;
uniform vec4 lens;
uniform vec2 camera;
varying vec3 P,N,I;
void main() {
 P=rot*pos;
 N=rot*nor;
 I=info;
 float w=1.0+(camera.y-P.z)/camera.x;
 gl_Position=vec4(lens.xy*P.xy+lens.zw*w,-P.z*.00135,w);
}`,skinFragment=`precision highp float;
varying vec3 P,N,I;
uniform mat3 rot;
uniform vec2 camera;
uniform vec3 alloy,accent;
uniform int finish;
uniform int form;
float sat(float a){return clamp(a,0.,1.);}
float noise2(vec2 x){
 vec3 a=fract(x.xyx*vec3(.1031,.103,.0973));
 a+=dot(a,a.yzx+33.33);
 return fract((a.x+a.y)*a.z)-.5;
}
float rounded(vec2 p, vec2 b, float r) {
 vec2 q=abs(p)-b+r;
 return length(max(q,0.))+min(max(q.x,q.y),0.)-r;
}
// Filter analytic machining marks by the projected pixel footprint. The fallback
// shader uses a conservative constant on WebViews without standard derivatives.
float footprint(float v){
#ifdef AA
 return max(.92,fwidth(v));
#else
 return 1.7;
#endif
}
float line(float d,float edge){
 float px=footprint(d);
 float feather=.59*px;
 return (1.-smoothstep(edge-feather,edge+feather,abs(d)))*min(1.,(edge+.4)*1.45/px);
}
float brushed(vec2 p) {
 vec2 i=floor(p), f=fract(p);
 f=f*f*(3.-2.*f);
 return mix(mix(noise2(i),noise2(i+vec2(1,0)),f.x),
            mix(noise2(i+vec2(0,1)),noise2(i+1.),f.x),f.y);
}
// Reflect the moving chassis against a fixed studio of broad, graduated softboxes.
vec3 rig(vec3 R,float blur){
 float x=R.x+.21*R.y,y=R.y-.12*R.x;
 float left=1.-smoothstep(.095,.12+blur,abs(x+.54));
 float ceiling=1.-smoothstep(.16,.20+blur,abs(y+.66));
 float strip=1.-smoothstep(.021,.082+blur*.48,abs(x-.52));
 float right=1.-smoothstep(.06,.15+blur,abs(x-.84));
 float floorLight=smoothstep(.22,.87,y);
 vec3 val=vec3(.11,.126,.16)+vec3(.15,.163,.18)*(.5-.5*y);
 val+=vec3(.72,.79,.89)*left*(.6-.38*y);
 val+=vec3(.91,.91,.92)*ceiling*(.8+.3*x);
 val+=vec3(1.,.925,.83)*(strip*.64+right*.54)*(.75+.24*y);
 val+=vec3(.53,.37,.28)*floorLight;
 return val;
}
void main(){
 vec3 n=normalize(N);
 vec3 view=normalize(vec3(0.,0.,camera.x+camera.y)-P);
 vec2 uv=I.xy;
 float m=I.z;
 float front=clamp(dot(n,view),0.,1.);
 float rim=pow(1.-front,3.);
 vec3 r=reflect(-view,n);
 vec3 light=normalize(vec3(-.5,-.9,.65));
 float bright=.57+.29*dot(n,light)+.16*dot(n,normalize(vec3(.76,-.28,.52)));
 float ux=footprint(uv.x),uy=footprint(uv.y);
 float scatter=brushed(uv*.58)*(1.-smoothstep(1.4,3.6,max(ux,uy)));
 float grain=brushed(vec2(uv.x*.026,uv.y*.74))*(1.-smoothstep(1.1,3.1,uy));
 float satin=.18;
 if(finish==1)satin=.29;
 if(finish==2)satin=.49;
 if(finish==3)satin=.42;
 if(finish==4)satin=.11;
 if(finish==5)satin=.135;
 vec3 env=rig(r,satin);
 vec3 base=alloy;
 vec3 col;
 if(finish==0){
   col=base*(.44*bright+.70*env)+env*.15+grain*.079+scatter*.028;
 }else if(finish==1){
   col=base*(.59*bright+.48*env)+env*.086+scatter*.036;
 }else if(finish==2){
   col=base*(.88*bright+.15*env)+env*.06+scatter*.125;
 }else if(finish==3){
   col=base*(bright*1.04+.055*env)+env*.038+scatter*.066+.032*brushed(uv*.31)*(1.-smoothstep(2.,5.,max(ux,uy)));
 }else if(finish==4){
   col=base*(bright*1.08+.07*env)+pow(env,vec3(2.15))*.24+scatter*.008;
 }else{
   col=mix(base,vec3(1.),.23)*env*1.29+base*.06;
 }
 col+=rim*vec3(.22,.24,.27);
 if(form!=0 && m<2.5) {
   // The radio and cassette use a broad fascia and a continuous wrap-around
   // brushed bumper. Only the hexagon has a seam at every second facet.
   if(m>1.5){
     vec2 halfSize=form==1?vec2(242.,242.):vec2(229.,77.);
     float rail=rounded(uv,halfSize-16.,form==1?24.:11.);
     col-=.18*line(rail,.95);
     col+=.14*line(rail+1.6,.85);
   }else{
     float seam=abs(uv.y)-(form==1?211.:283.);
     col-=.12*line(seam,.76);
     col+=.14*line(seam-1.5,.74);
   }
 }else if(m>2.5){ // turned edge and seal
   if(m>4.5)col=vec3(.038,.041,.052)+env*.062;
   else if(m>3.5)col=alloy*.25+vec3(.03)+env*.09;
   else col=rig(r,.125)*mix(base,vec3(.96),.78)+vec3(.11);
 }else if(m>1.5){ // end plates
   if(m>2.1){
    float radius=length(uv);
    col*=.61+.39*smoothstep(221.,240.,radius);
    col=mix(col,vec3(.02,.023,.028),line(radius-225.,2.1));
    col+=line(radius-229.,.94)*.37;
   }
   float d=max(abs(uv.y),dot(abs(uv),vec2(.8660254,.5)));
   col*=.86+.14*smoothstep(239.,256.,d);
   col-=line(d-261.,.85)*.115;
   col+=line(d-262.4,.6)*.16;
 }else if(m>.5){ // precision black rubber corner rail, lit segments, knurled grip
   float x=abs(uv.x),y=uv.y;
   float d=rounded(uv-vec2(0.,-4.),vec2(9.,214.),7.);
   col=mix(col,vec3(.036,.04,.051)+env*.075,1.-smoothstep(-.4,.4,d));
   col+=line(d-1.,.8)*.19;
   col-=line(d+1.,.9)*.15;
   float led=rounded(uv-vec2(0.,-158.),vec2(2.75,48.),2.7);
   col+=accent*exp(-max(led,0.)*.32)*.42;
   col=mix(col,mix(accent,vec3(1.),.4),1.-smoothstep(-.8,.8,led));
   if(x<5.5&&y>109.&&y<192.)col+=.083+.092*cos((y-109.)*1.34)*(1.-smoothstep(1.15,2.7,uy));
   col+=.07*line(x-6.5,.5)*(1.-step(0.,d));
 }else{
   float d=rounded(uv+vec2(0.,13.5),vec2(133.6,204.5),16.);
   col*=.67+.33*smoothstep(0.,5.,d);
   col+=line(d-1.,.88)*.20;
   col*=1.-.24*line(d,.8);
   col+=line(uv.y-218.,.65)*.18;
   col*=1.-.22*line(uv.y-217.,.56);
 }
 gl_FragColor=vec4(clamp(col,0.,1.),1.);
}`
const focal=1460, radius=316, apothem=radius*Math.sqrt(3)/2, rad=Math.PI/180
const rgb=hex=>[1,3,5].map(i=>parseInt(hex.slice(i,i+2),16)/255)
const xyz=(a,x,z)=>[x*Math.cos(a)+z*Math.sin(a),z*Math.cos(a)-x*Math.sin(a)]
const hexRim=[]
for(let i=0;i<6;i++){
 for(const x of [-141,141])hexRim.push(xyz(i*60*rad,x,apothem))
}
const shellCanvas=get('.caseGL')
let gpu=null
function renderNotice(event){
 // Only bounded event identifiers cross into the diagnostics log.
 send('graphics',event)
}
function makeMetal(){
 const gl=shellCanvas.getContext('webgl',{alpha:true,antialias:true,depth:true,powerPreference:'low-power',preserveDrawingBuffer:false})
 if(!gl)return null
 const program=gl.createProgram()
 function compile(type,source){
  const sh=gl.createShader(type)
  gl.shaderSource(sh,source)
  gl.compileShader(sh)
  if(!gl.getShaderParameter(sh,gl.COMPILE_STATUS))throw Error(gl.getShaderInfoLog(sh))
  gl.attachShader(program,sh);gl.deleteShader(sh)
 }
 compile(gl.VERTEX_SHADER,skinVertex)
 const derivatives=gl.getExtension('OES_standard_derivatives')
 compile(gl.FRAGMENT_SHADER,(derivatives?'#extension GL_OES_standard_derivatives : enable\n#define AA\n':'')+skinFragment)
 gl.linkProgram(program)
 if(!gl.getProgramParameter(program,gl.LINK_STATUS))throw Error(gl.getProgramInfoLog(program))
 gl.useProgram(program)
 let uploaded=null,count=0
 const buffer=gl.createBuffer()
 gl.bindBuffer(gl.ARRAY_BUFFER,buffer)
 function upload(body){
  const rim=body.rim
  // Extrude the stepped profile along the current rim. Separate normals
  // on each shoulder catch edge light without moving the logical screens.
  const mesh=[]
  const bands=[
   [-250,7,3],[-249.5,5.2,3],[-247,1.6,3],[-245,0,0],
   [-239,0,3],[-238.2,.9,5],[-236.6,.9,3],[-235.8,0,0],
   [224,0,3],[225.2,1.2,5],[228,1.2,4],[229.4,0,0],
   [239,0,5],[240,0,0],[245,0,3],[247,1.6,3],[249.5,5.2,3],[250,7,3]
  ]
  const inset=body.id===2?208:body.depth
  const stretch=body.halfHeight/250
  for(let f=0;f<rim.length;f++){
   const a=rim[f],b=rim[(f+1)%rim.length]
   const length=Math.hypot(b[0]-a[0],b[1]-a[1])
   const sin=(a[1]-b[1])/length,cos=(b[0]-a[0])/length
   const ap=a[0]*sin+a[1]*cos,half=length*.5
   for(let k=0;k<bands.length-1;k++){
    const [y0,r0,tag]=bands[k],[y1,r1]=bands[k+1]
    const slope=(r1-r0)*ap/(inset*(y1-y0)*stretch)
    const normal=[sin,slope,cos]
    const vertex=(p,h,d,u)=>[p[0]*(1-d/inset),h*stretch,p[1]*(1-d/inset),...normal,u,h*stretch,tag||(body.id===0?f%2:0)]
    const a0=vertex(a,y0,r0,-half),b0=vertex(b,y0,r0,half),a1=vertex(a,y1,r1,-half),b1=vertex(b,y1,r1,half)
    mesh.push(...a0,...b0,...b1,...a0,...b1,...a1)
   }
   for(let sign of [-1,1]){
    for(const point of [[0,0],a,b]){
     const [x,z]=point.map(c=>c*(1-7/inset))
     mesh.push(x,body.halfHeight*sign,z,0,sign,0,x,z,sign>0?2.2:2)
    }
   }
  }
  gl.bufferData(gl.ARRAY_BUFFER,new Float32Array(mesh),gl.STATIC_DRAW)
  gl.uniform1i(u.form,body.id)
  count=mesh.length/9
  uploaded=body
 }
 ;['pos','nor','info'].forEach((k,i)=>{
  const id=gl.getAttribLocation(program,k)
  gl.enableVertexAttribArray(id)
  gl.vertexAttribPointer(id,3,gl.FLOAT,false,36,i*12)
 })
 const u={}
 for(const name of ['rot','lens','camera','alloy','accent','finish','form'])u[name]=gl.getUniformLocation(program,name)
 gl.enable(gl.DEPTH_TEST)
 gl.clearColor(0,0,0,0)
 gl.uniform2f(u.camera,focal,apothem)
 return {
  material(){gl.uniform3fv(u.alloy,rgb(s.shell));gl.uniform3fv(u.accent,rgb(panelHex()));gl.uniform1i(u.finish,s.finish)},
  draw(R,z,x,y,w,h){
   if(uploaded!==body)upload(body)
   const d=Math.min(devicePixelRatio||1,2.4,1640/Math.max(w,h))*resolution
   const W=Math.max(1,Math.round(w*d)),H=Math.max(1,Math.round(h*d))
   if(shellCanvas.width!==W||shellCanvas.height!==H){
    if(shellCanvas.width!==W)shellCanvas.width=W
    if(shellCanvas.height!==H)shellCanvas.height=H
    gl.viewport(0,0,W,H)
   }
   gl.clear(gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT)
   gl.uniformMatrix3fv(u.rot,false,R)
   gl.uniform4f(u.lens,2*z/w,-2*z/h,2*x/w,-2*y/h)
   gl.drawArrays(gl.TRIANGLES,0,count)
  }
 }
}
function boot(){
 try{gpu=makeMetal();gpu?.material()}catch(error){gpu=null;console.warn('HEX · fallback',error)}
 root.classList.toggle('machined',!!gpu)
 if(!gpu)renderNotice('fallback')
 lastPose=''
}
shellCanvas.addEventListener('webglcontextlost',e=>{
 e.preventDefault();gpu=null;root.classList.remove('machined');fallbackChanged();lastPose='';renderNotice('lost')
})
shellCanvas.addEventListener('webglcontextrestored',()=>{boot();fallbackChanged();if(gpu)renderNotice('restored');wake()})
function panelHex(){return [design.accent,'#83d3bc','#e0d6c2'][s.color]}
function refreshFinish(){
 const l=rgb(s.shell),isDark=l[0]*.26+l[1]*.64+l[2]*.1<.39
 root.style.setProperty('--ink',isDark?'#f1eee8':'#161819')
 root.style.setProperty('--metal',s.shell)
 root.style.setProperty('--hot',panelHex())
 root.style.setProperty('--stage',design.background)
 root.dataset.tint=s.color
 root.dataset.finish=s.finish
 root.dataset.shell=s.shell
 gpu?.material()
 lastPose=''
}
for(let i=0;i<6;i++){
 const face=document.createElement('div')
 face.className='plane wall'
 face.dataset.face=i
 face.setAttribute('aria-label',labels[i])
 face.style.transform='rotateY('+(60*(i-1))+'deg) translateZ('+apothem+'px)'
 face.innerHTML='<div class="trim" aria-hidden="true"><i class="fast"></i><span>FN — H6 &nbsp; / &nbsp; '+pad(i+1)+'</span><i class="fast"></i></div><div class="panel"><div class="glow"></div><div class="view"></div></div><div class="plate" aria-hidden="true"><b>'+icon('brand',15)+'FIELDNOTE</b><i></i><span>H–06</span></div>'
 solid.appendChild(face)
 const spine=document.createElement('div')
 spine.className='plane spine'
 spine.setAttribute('aria-hidden','true')
 spine.style.transform='rotateY('+(60*(i-1)+30)+'deg) translateZ(307.5px)'
 spine.innerHTML='<i></i><b></b>'
 solid.appendChild(spine)
}
const caps=[]
for(const dir of [1,-1]){
 const lid=document.createElement('div')
 lid.className='plane cap '+(dir>0?'hxdesk':'hxdial')
 lid.setAttribute('aria-label',dir>0?'桌搭屏':'记忆刻盘')
 lid.style.transform='rotateX('+(90*dir)+'deg) translateZ(250px)'
 lid.dataset.face=caps.length+6
 const backup=document.createElement('div')
 backup.className='plane cap-rim'
 backup.setAttribute('aria-hidden','true')
 backup.style.transform='rotateX('+(90*dir)+'deg) translateZ(249.95px)'
 solid.append(backup,lid);caps.push(lid)
}
function screws(){
 for(const lid of caps){
  for(let i=0;i<6;i++){
   const bolt=document.createElement('i'),a=60*i*rad
   bolt.className='fast'
   bolt.style.left=292.5+285*Math.cos(a)+'px'
   bolt.style.top=252.5+285*Math.sin(a)+'px'
   lid.appendChild(bolt)
  }
 }
 caps[1].insertAdjacentHTML('beforeend','<div class="inscription serial">FN—HEX &nbsp; 01 / 2026</div><div class="inscription model">FIELDNOTE &nbsp; • &nbsp; 0608</div>')
}
const walls=all('.wall'),views=all('.view'),spines=all('.spine')
const glows=all('.glow')
for(const plane of [...walls,...spines]){
 const dim=document.createElement('div')
 dim.className='shade'
 plane.appendChild(dim)
 plane.overlay=dim
}
