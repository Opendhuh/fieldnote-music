// 33 instances per group. Trimming the tail thins all three layers without
// re-seeding or moving the surviving points. No CPU positions or per-frame VBO.
precision highp int;
uniform vec3 uField; // offscreen width and height in pixels, pixels per dp
uniform vec2 uTilt;
out vec2 local;
flat out vec4 grain; // family, luminance, random tint, compact/elongated shape
flat out vec2 sky;
const float TAU=6.28318530718;
float sample01(inout uint state) {
  state=state*747796405u+2891336453u;
  uint word=((state>>((state>>28u)+4u))^state)*277803737u;
  return float((word>>22u)^word)*(1./4294967296.);
}
void main() {
  sweep=relay();
  uint seed=uint(gl_InstanceID)+30839u;
  int slot=gl_InstanceID%33;
  bool star=slot<8, chip=slot==8;
  float x=sample01(seed);
  float y=sample01(seed);
  float spread=sample01(seed);
  float hue=sample01(seed);
  float size=sample01(seed);
  float glow=sample01(seed);
  float phase=sample01(seed)*TAU;
  float angle=sample01(seed)*TAU;
  float clockAngle=uClock.x*TAU;
  vec2 center=vec2(x,y);
  if (!star && !chip) {
    // Concentrate dust around the edges of two broken, eccentric arcs. A broad
    // tail of sparse grains gives way to gaps of undisturbed black.
    float v=2.*y-1.;
    float taper=abs(v-.14);
    float arc=.19+.52*v*v+.052*v;
    float delta=(spread-.5)*(.056+.65*x*x+.10*taper);
    arc+=delta+.018*cos(19.*y)+.011*sin(35.*y);
    if (slot>=26) arc=.94-.38*(v-.25)*(v-.25)+delta*1.3;
    if (slot>=31) arc=x;
    center=uClock.y>1.?vec2(y,arc):vec2(arc,y);
  }
  float depth=star?.065:(chip?.64:.23);
  vec2 drift=vec2(sin(clockAngle+phase),cos(clockAngle+angle))+
      .24*vec2(cos(2.*clockAngle+angle),sin(3.*clockAngle+phase));
  center+=depth*(.045*drift+.45*uTilt);
  float impulse=1.-smoothstep(.06,.40,distance(center,vec2(.47,.54)));
  center+=.008*uClock.z*depth*impulse*vec2(sin(phase),cos(phase));
  sky=center;
  // Use a soft footprint for subpixel grains to avoid sparkle aliasing.
  float diameter=star?.5+size*size:(chip?2.+5.*size:.32+.64*size*size);
  float pixels=diameter*uField.z;
  float halfExtent=chip?max(1.65,.64*pixels):max(1.95,2.15*pixels);
  if (star && glow>.91) halfExtent*=1.44;
  float energy=star?.30+.76*glow*glow:(chip?.44+.44*glow:.19+.57*glow*glow);
  if (!chip) energy*=clamp(pixels,.68,1.);
  energy*=1.+uClock.w*impulse*.64;
  grain=vec4(star?0.:(chip?2.:1.),energy,hue,spread);
  vec2 corner=vec2(gl_VertexID&1,gl_VertexID>>1)*2.-1.;
  local=corner;
  if (chip) {
    float spin=angle+(hue>.5?1.:-1.)*clockAngle+.26*sin(2.*clockAngle+phase);
    corner=mat2(cos(spin),sin(spin),-sin(spin),cos(spin))*corner;
  }
  gl_Position=vec4(center*2.-1.+corner*halfExtent*2./uField.xy,0.,1.);
}
