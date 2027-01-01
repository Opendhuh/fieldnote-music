layout(location=0) in vec4 local;
layout(location=1) in vec4 data;
layout(location=2) in vec4 drift;
layout(location=3) in vec4 crop;
layout(location=4) in vec2 freq;
uniform vec2 uTilt;
uniform float uLayerCount;
uniform float uShatterSingle;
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
  // Parallax depth tiers: distant shards drift 1x WRAP per 48s, foreground shards drift 2x WRAP (exact seamless loop).
  float speed=step(.58,data.z)+1.;
  float base=mod(data.x+(uClock.x+.5)*WRAP*speed,WRAP)-WRAP*.5;
  vec2 center=vec2(base+float(gl_InstanceID-1)*WRAP,data.y);
  vec2 breath=vec2(sin(phase*freq.x+drift.x),cos(phase*freq.y+drift.y));
  breath+=.45*vec2(cos(3.*phase+drift.y),sin(3.*phase+drift.x));
  center+=breath*drift.z+uTilt*(.35+data.z*1.15);
  center+=uClock.z*.015*vec2(sin(drift.x),cos(drift.y))*(.35+data.z*.95);
  float angle=sin(phase+drift.y)*drift.w+uClock.z*.024*sin(drift.x);
  mat2 rot=mat2(cos(angle),sin(angle),-sin(angle),cos(angle));
  // Physical angle and artwork stay undistorted at different aspect ratios.
  float aspect=uClock.y;
  vec2 metric=vec2(aspect,1.);
  vec2 rotated=rot*(local.xy*metric);
  world=center+rotated/metric*(1.+.012*sin(phase+drift.x));
  float fit=mix(1.,.48/aspect,smoothstep(.5,1.7,aspect));
  // Subtle optical tilt encoded in crop.w keeps fractured artwork lively while preserving readability.
  float uvAng=crop.w;
  mat2 uvRot=mat2(cos(uvAng),-sin(uvAng),sin(uvAng),cos(uvAng));
  vec2 uvLocal=uvRot*(local.xy*vec2(aspect,-1.));
  vec2 multiUv=vec2(.50)+crop.xy+uvLocal*crop.z*fit+breath*.008;
  // Single-image shatter mode: each shard slices its spatial patch out of one continuous photograph.
  vec2 anchor=vec2(fract(data.x/WRAP+.5),clamp(.5-data.y*.46,.08,.92));
  vec2 singleUv=anchor+uvLocal*.46*fit+breath*.006;
  uv=mix(multiUv,singleUv,step(.5,uShatterSingle));
  edge=local.z;
  vec2 n=rot*normalize(vec2(cos(local.w),sin(local.w))/metric);
  facet=vec4(n,data.z,drift.x);
  tile=mod(data.w,uLayerCount);
  // Slot zero is the listener's current cover. Leave its subject near centre in multi-cover mode.
  if(tile<.5 && uShatterSingle<.5)uv-=crop.xy*.72;
  gl_Position=vec4(world,0.,1.);
}
