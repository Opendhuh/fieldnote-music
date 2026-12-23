flat in vec4 sweep;
float bell(float z){return exp(-z*z);}
// Wide vertical prism light wall: broad atmospheric curtain + staggered multi-parallax vertical glass ribs
float prismBundle(float x,float y,float p,float dir,float facetShift){
  float basePos=dir>0.?mix(-.32,1.32,p):mix(1.32,-.32,p);
  float d0=x-(basePos+facetShift);
  float d1=x-(basePos+dir*(.095+.055*(p-.5))+facetShift*.85);
  float d2=x-(basePos-dir*(.088+.068*(p-.5))+facetShift*1.15);
  float d3=x-(basePos+dir*(.205-.045*(p-.5))+facetShift*.72);
  float d4=x-(basePos-dir*(.195+.040*(p-.5))+facetShift*1.22);
  float vCore=.68+.32*bell((y-.50+dir*.12*(p-.5))/.65);
  float vStreak=.72+.28*bell((y-.47-dir*.18*(p-.5))/.55);
  float vHair=.60+.40*bell((y-.55+dir*.16*(p-.5))/.46);
  // Broad luminous cinema curtain (fills 45-60% of frame width) + vertical fluted-glass ribs & razor cores
  float vol=bell(d0/.34)*.54+bell(d0/.16)*.46+bell(d0/.068)*.34;
  float slits=bell(d1/.026)*.42+bell(d2/.018)*.44+bell(d3/.022)*.34+bell(d4/.032)*.30;
  float razor=bell((d0-.014*dir)/.0055)*.54+bell((d1+.010*dir)/.0045)*.46+bell((d2-.008*dir)/.0042)*.38;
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
