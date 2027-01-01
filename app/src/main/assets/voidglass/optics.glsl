flat in vec4 sweep;
flat in float sweepPhase;
float bell(float z){return exp(-z*z);}
// Multi-harmonic organic drift (exact 48s integer loop, looks non-periodic to the eye).
float pillarDrift(float f1,float f2,float f3,float s1,float s2,float s3){
  float a=sweepPhase*6.28318530718;
  return (.52*sin(a*f1+s1)+.31*sin(a*f2+s2)+.17*cos(a*f3+s3));
}
// Shared 5-rib positions relative to curtain center so light pillars and prism refraction drift in lockstep.
void prismRibs(float p,float dir,out float basePos,out float o0,out float o1,out float o2,out float o3,out float o4){
  basePos=dir>0.?mix(-.34,1.34,p):mix(1.34,-.34,p);
  float s=dir>0.?0.:2.37;
  o0=pillarDrift(5.,11.,17.,0.4+s,1.9+s,3.1+s)*.024;
  o1=dir*(.095+.048*(p-.5))+pillarDrift(7.,13.,19.,1.3+s,4.2+s,0.7+s)*.046;
  o2=-dir*(.088+.056*(p-.5))+pillarDrift(6.,14.,23.,2.8+s,0.6+s,5.1+s)*.048;
  o3=dir*(.205-.040*(p-.5))+pillarDrift(4.,9.,16.,4.5+s,2.4+s,1.8+s)*.058;
  o4=-dir*(.195+.036*(p-.5))+pillarDrift(5.,12.,21.,5.6+s,3.7+s,2.9+s)*.056;
}
// Wide vertical prism light wall: broad atmospheric curtain + staggered multi-parallax vertical glass ribs
float prismBundle(float x,float y,float p,float dir,float facetShift){
  float basePos,o0,o1,o2,o3,o4;
  prismRibs(p,dir,basePos,o0,o1,o2,o3,o4);
  float s=dir>0.?0.:2.37;
  float d0=x-(basePos+o0+facetShift);
  float d1=x-(basePos+o1+facetShift*.85);
  float d2=x-(basePos+o2+facetShift*1.15);
  float d3=x-(basePos+o3+facetShift*.72);
  float d4=x-(basePos+o4+facetShift*1.22);
  // Independent micro-wandering for the sharp luminous hairlines inside the curtain
  float r0=pillarDrift(8.,15.,22.,0.9+s,3.3+s,5.4+s)*.022;
  float r1=pillarDrift(6.,17.,25.,2.1+s,4.8+s,1.2+s)*.026;
  float r2=pillarDrift(9.,13.,20.,3.9+s,1.5+s,4.4+s)*.025;
  // Gentle independent breathing intensity per pillar
  float w1=.84+.26*pillarDrift(3.,7.,11.,1.1+s,2.7+s,4.0+s);
  float w2=.84+.26*pillarDrift(4.,9.,13.,2.6+s,0.8+s,5.2+s);
  float w3=.82+.28*pillarDrift(3.,8.,15.,4.1+s,3.4+s,1.9+s);
  float w4=.82+.28*pillarDrift(5.,10.,14.,5.3+s,1.6+s,3.8+s);
  float vCore=.68+.32*bell((y-.50+dir*.12*(p-.5))/.65);
  float vStreak=.72+.28*bell((y-.47-dir*.18*(p-.5))/.55);
  float vHair=.60+.40*bell((y-.55+dir*.16*(p-.5))/.46);
  // Broad luminous cinema curtain (fills 45-60% of frame width) + vertical fluted-glass ribs & razor cores
  float vol=bell((x-(basePos+facetShift))/.34)*.54+bell(d0/.16)*.46+bell(d0/.068)*.34;
  float slits=bell(d1/.026)*.42*w1+bell(d2/.018)*.44*w2+bell(d3/.022)*.34*w3+bell(d4/.032)*.30*w4;
  float razor=bell((d0-.014*dir+r0)/.0055)*.54*w1+bell((d1+.010*dir+r1)/.0045)*.46*w2+bell((d2-.008*dir+r2)/.0042)*.38*w3;
  return vol*vCore+slits*vStreak+razor*vHair;
}
vec2 veils(vec2 pt,float facetShift,out float crossing){
  float envL=sweep.z,envR=sweep.w;
  float L=envL>0.?prismBundle(pt.x,pt.y,sweep.x,1.,facetShift)*envL:0.;
  float R=envR>0.?prismBundle(pt.x,pt.y,sweep.y,-1.,facetShift)*envR:0.;
  // Only moving bundles overlap. Static anchors must never create a third beam.
  crossing=smoothstep(.045,.40,min(L,R));
  // Rich ambient side light walls so the screen never falls into flat empty black
  float edgeL=(bell((pt.x-.06)/.25)*.30+bell((pt.x-.085)/.018)*.20)*(.38+.62*envL);
  float edgeR=(bell((pt.x-.94)/.25)*.30+bell((pt.x-.915)/.018)*.20)*(.38+.62*envR);
  return vec2(L+edgeL,R+edgeR);
}
vec2 veils(vec2 pt,float facetShift){
  float unused;
  return veils(pt,facetShift,unused);
}
// Scene-linear intensities may exceed one only in the narrow, hot cores.
// Keeping the shoulder smooth preserves the cover below the broad wall.
vec3 grade(float x,vec3 toe,vec3 mid,vec3 hot,vec3 white){
  vec3 c=toe*min(x/.42,1.);
  c=mix(c,mid,smoothstep(.29,1.08,x));
  c=mix(c,hot*1.095,smoothstep(1.04,1.69,x));
  return mix(c,white*1.46,smoothstep(1.61,2.13,x));
}
vec3 film(vec2 v){
  vec3 cold=grade(v.x,vec3(13,56,107),vec3(30,168,255),vec3(173,230,255),vec3(232,250,255));
  vec3 warm=grade(v.y,vec3(158,36,5),vec3(255,90,20),vec3(255,214,133),vec3(255,230,208));
  return (cold+warm)/255.;
}
vec3 screenBlend(vec3 base,vec3 l){return base+(1.-base)*clamp(l,0.,1.);}
