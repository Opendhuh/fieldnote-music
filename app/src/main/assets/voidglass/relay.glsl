// All passes share normalized time. Progress XY and envelope ZW vary once
// per vertex, independent of the number of pixels covered by the curtain.
uniform vec4 uClock; // 48 s phase [0,1), aspect, kick, flash
flat out vec4 sweep;
flat out float sweepPhase;
vec4 relay(){
  const float TAU=6.28318530718;
  const float DUR_L=.76;
  const float DUR_R=.80;
  float t=uClock.x;
  sweepPhase=t;
  // Coprime 3:2 cadence with gentle non-uniform warp so cold/warm curtains meet unpredictably yet close at 48s.
  float uL=fract(t*3.0+.095*sin(t*TAU+.40)+.045*cos(t*2.0*TAU-.80));
  float uR=fract(t*2.0+.17+.110*sin(t*TAU-1.35)+.035*sin(t*3.0*TAU+.70));
  float linL=clamp(uL/DUR_L,0.,1.);
  float linR=clamp(uR/DUR_R,0.,1.);
  // Subtle organic ease-in-out glide rather than mechanical constant speed.
  float pL=mix(linL,smoothstep(0.,1.,linL),.32);
  float pR=mix(linR,smoothstep(0.,1.,linR),.42);
  float envL=step(uL,DUR_L)*pow(max(0.,sin(linL*3.14159265359)),.55);
  float envR=step(uR,DUR_R)*pow(max(0.,sin(linR*3.14159265359)),.55);
  return vec4(pL,pR,envL,envR);
}
