in vec2 pt;
out vec4 color;
void main(){
  vec2 light=veils(pt,0.);
  vec3 c=vec3(3.,5.,8.)/255.;
  // Deep atmospheric backdrop behind the floating shards
  c=screenBlend(c,film(light)*.34);
  color=vec4(c,1.);
}
