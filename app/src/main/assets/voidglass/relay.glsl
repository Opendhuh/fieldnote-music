// All passes share normalized time. Progress XY and envelope ZW vary once
// per vertex, independent of the number of pixels covered by the curtain.
uniform vec4 uClock; // 48 s phase [0,1), aspect, kick, flash
flat out vec4 sweep;
vec4 relay(){
  const float DUR=.78;
  float cyc=fract(uClock.x*3.0);
  vec2 u=vec2(cyc,fract(cyc+.5));
  vec2 p=clamp(u/DUR,0.,1.);
  vec2 env=step(u,vec2(DUR))*pow(max(vec2(0.),sin(p*3.14159265359)),vec2(.52));
  return vec4(p,env);
}
