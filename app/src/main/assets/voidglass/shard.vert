layout(location=0) in vec4 local;
layout(location=1) in vec4 data;
layout(location=2) in vec4 drift;
layout(location=3) in vec4 crop;
layout(location=4) in vec2 freq;
uniform vec2 uTilt;
uniform float uLayerCount;
out vec2 uv;
out vec2 world;
out float edge;
flat out vec4 facet;
flat out float tile;
const float PI2=6.28318530718;
const float WRAP=2.76;
void main(){
  sweep=relay();
  float phase=uClock.x*PI2;
  float base=mod(data.x+(uClock.x+.5)*WRAP,WRAP)-WRAP*.5;
  vec2 center=vec2(base+float(gl_InstanceID-1)*WRAP,data.y);
  vec2 breath=vec2(sin(phase*freq.x+drift.x),cos(phase*freq.y+drift.y));
  breath+=.45*vec2(cos(3.*phase+drift.y),sin(3.*phase+drift.x));
  center+=breath*drift.z+uTilt*data.z;
  center+=uClock.z*.012*vec2(sin(drift.x),cos(drift.y))*(.45+data.z*.75);
  float angle=sin(phase+drift.y)*drift.w+uClock.z*.018*sin(drift.x);
  mat2 rot=mat2(cos(angle),sin(angle),-sin(angle),cos(angle));
  // Physical angle and artwork stay undistorted at different aspect ratios.
  float aspect=uClock.y;
  vec2 metric=vec2(aspect,1.);
  vec2 rotated=rot*(local.xy*metric);
  world=center+rotated/metric*(1.+.009*sin(phase+drift.x));
  float fit=mix(1.,.48/aspect,smoothstep(.5,1.7,aspect));
  uv=vec2(.50)+crop.xy+local.xy*vec2(aspect,-1.)*crop.z*fit+breath*.008;
  edge=local.z;
  vec2 n=rot*normalize(vec2(cos(local.w),sin(local.w))/metric);
  facet=vec4(n,data.z,drift.x);
  tile=mod(data.w,uLayerCount);
  // Slot zero is the listener's current cover. Leave its subject near centre.
  if(tile<.5)uv-=crop.xy*.72;
  gl_Position=vec4(world,0.,1.);
}
