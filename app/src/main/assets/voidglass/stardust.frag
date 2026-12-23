// Only the tiny sprite footprints are shaded. They receive the same relay as
// the prism and are composited beneath the album facets and the glass postpass.
in vec2 local;
flat in vec4 grain;
flat in vec2 sky;
out vec4 color;
void main(){
  float crossing;
  vec2 power=veils(sky,0.,crossing);
  float total=power.x+power.y;
  float hot=smoothstep(.06,1.28,total);
  vec3 temperature=mix(vec3(.23,.76,1.),vec3(1.,.59,.26),power.y/max(.001,total));
  temperature=mix(temperature,vec3(.89,.83,1.),crossing);
  vec3 ivory=mix(vec3(.68,.82,1.),vec3(1.,.87,.67),grain.z);
  vec3 tint=mix(ivory,temperature,.74*hot);
  float strength;
  if (grain.x>1.5) {
    // Asymmetrical kite or triangular sliver with one narrow silver edge.
    float along=local.y;
    float side=(local.x+.13*along)/(.23+.32*grain.w);
    float lengthwise=along*1.27;
    float a=abs(side)+lengthwise;
    float b=grain.w>.50?abs(side*.83)-lengthwise:-lengthwise*1.52;
    float d=max(a,b)-1.;
    float aa=max(.045,.59*fwidth(d));
    float body=1.-smoothstep(-aa,aa,d);
    float rim=1.-smoothstep(0.,1.45*aa,abs(d));
    float sheen=mix(.26,.94,smoothstep(-.35,.25,side+.43*along));
    strength=body*(.28+.34*sheen)+rim*(.26+.66*sheen);
    tint=mix(tint,vec3(.91,.96,1.),rim*.48);
  } else {
    float r2=dot(local,local);
    float farStar=1.-step(.5,grain.x);
    strength=exp(-r2*10.)+.15*farStar*exp(-r2*3.8);
    if (farStar>.5 && grain.y>.73) {
      strength+=.32*exp(-min(abs(local.x),abs(local.y))*13.-r2*2.8);
    }
  }
  float light=grain.x==1.?.68+hot*1.19:.90+hot*.51;
  color=vec4(tint*grain.y*strength*light,0.);
}
