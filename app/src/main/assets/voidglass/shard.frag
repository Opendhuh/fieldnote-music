uniform highp sampler2DArray uImages;
uniform vec4 uClock;
uniform float uDpr;
in vec2 uv;
in vec2 world;
in float edge;
flat in vec4 facet;
flat in float tile;
out vec4 color;
void main(){
  float phase=uClock.x*6.28318530718;
  float depth=facet.z;
  float px=edge/max(1e-5,length(vec2(dFdx(edge),dFdy(edge)))*uDpr);
  float rim=1.-smoothstep(.06,1.35,px);
  float bevel=1.-smoothstep(.4,6.2,px);
  vec2 normal=facet.xy;
  vec2 localN=normal*vec2(1.,-1.);
  vec2 st=uv+localN*(.041*bevel);
  st=1.-abs(mod(st,2.)-1.);
  float lp=phase*3.0;
  vec2 P=world*.5+.5;
  float pitch=sin(facet.w);
  // Staggered shard-by-shard optical light field
  vec2 lightField=veils(P,.052*pitch+.018*normal.x*bevel);
  float fieldEnergy=lightField.x+lightField.y;
  vec3 blue=vec3(.118,.659,1.);
  vec3 fire=vec3(1.,.353,.078);
  float staticSide=smoothstep(-.42,.42,world.x+.06*normal.x);
  float dynSide=lightField.y/max(1e-4,fieldEnergy);
  // Dynamic color temperature follows whichever sweeping curtain hits the shard
  float side=mix(staticSide,dynSide,clamp(fieldEnergy*1.35,0.,.94));
  vec3 light=mix(blue,fire,side);
  vec3 coreHot=mix(vec3(.91,.98,1.),vec3(1.,.90,.82),side);
  float hot=max(0.,dot(normal,mix(vec2(-.88,.47),vec2(.88,-.47),side)));
  float catches=fieldEnergy*(.55+.65*hot);
  // vertical prism glass refraction: horizontal micro-slice offset + vertical filament chromatic split
  float prismShift=(lightField.x-lightField.y)*.024;
  vec2 stRef=1.-abs(mod(st+vec2(prismShift,0.),2.)-1.);
  vec2 ca=localN*bevel*(.0048+.0042*clamp(catches,0.,1.4)+.0022*uClock.w)+vec2(.0018*smoothstep(.18,1.35,fieldEnergy),0.);
  // Derivatives must precede the non-uniform bevel branch.
  vec2 dx=dFdx(stRef),dy=dFdy(stRef);
  vec3 image=textureGrad(uImages,vec3(stRef,tile),dx,dy).rgb;
  if(bevel>0. || fieldEnergy>.18){
    image.r=textureGrad(uImages,vec3(clamp(stRef+ca,0.,1.),tile),dx,dy).r;
    image.b=textureGrad(uImages,vec3(clamp(stRef-ca,0.,1.),tile),dx,dy).b;
  }
  float pL=sweep.x,pR=sweep.y;
  float sL=mix(-1.45,1.45,pL),sR=mix(1.45,-1.45,pR);
  float refL=max(0.,sin(pL*3.14159265))*exp(-abs(world.x-sL+.08*pitch)*9.5);
  float refR=max(0.,sin(pR*3.14159265))*exp(-abs(world.x-sR+.08*pitch)*9.5);
  float reflection=refL+refR;
  float arc=.5+.5*cos(lp+facet.w+world.y*2.6);
  float strength=.22+.52*hot+.22*arc+.55*reflection+uClock.w*.85;
  float activeArt=1.-step(.1,tile);
  float brightness=dot(image,vec3(.2126,.7152,.0722));
  vec3 rays=film(lightField);
  // Moody obsidian base when unlit, blooming dramatically when light curtains pass
  float depthLift=.42+.58*depth;
  vec3 c=mix(image,vec3(brightness),.34-.10*depth)*(.20+.28*depth+.11*activeArt);
  c*=mix(vec3(.78,.91,1.),vec3(1.,.88,.76),staticSide);
  c+=light*(.014+.034*depth)*(.35+.65*hot);
  c=screenBlend(c,rays*(.32+.28*depth+.11*pitch));
  c+=mix(light,coreHot,.65)*reflection*(.065+.13*depth)*(.35+.65*clamp(fieldEnergy,0.,1.2));
  float spec=bell((px-1.8)/.78);
  // Overexposed white-hot facet bevel & razor rim highlight as wave glides across
  c+=mix(light,coreHot,clamp(.35+.55*catches,0.,1.))*((.022+.035*arc+.14*uClock.w+.60*catches)*bevel*depthLift);
  c+=mix(light,coreHot,clamp(.08+.32*reflection+.52*catches,0.,1.))*rim*(.42*strength+catches*3.2)*depthLift;
  c+=mix(light,coreHot,.45)*(.07+.94*catches)*spec*depthLift;
  c+=light*(.024+.54*catches)*exp(-px*.085)*depthLift;
  // Only the polygon edges need antialiasing on our single-sample color target.
  float coverage=smoothstep(-.32,.72,px*uDpr);
  color=vec4(c,coverage*min(1.,.48+.44*depth+.24*rim*depthLift+.06*activeArt));
}
