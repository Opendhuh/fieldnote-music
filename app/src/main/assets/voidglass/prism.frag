uniform highp sampler2D uScene;
uniform float uFlash;
in vec2 pt;
out vec4 color;
// Cylindrical & faceted vertical glass rib refraction offset (returns vec3: dx, dy, ribIntensity)
vec3 prismLensPass(float x,float y,float p,float dir){
  float basePos=dir>0.?mix(-.32,1.32,p):mix(1.32,-.32,p);
  // 5 staggered vertical glass panes in front of the scene
  float d0=x-basePos;
  float d1=x-(basePos+dir*(.095+.055*(p-.5)));
  float d2=x-(basePos-dir*(.088+.068*(p-.5)));
  float d3=x-(basePos+dir*(.205-.045*(p-.5)));
  float d4=x-(basePos-dir*(.195+.040*(p-.5)));
  // Optical lens slope: -u * exp(-u^2) bends light smoothly across each rib, plus stepped pane jump
  float s0=-(d0/.062)*bell(d0/.062) + tanh(d0*26.)*bell(d0/.14)*.55;
  float s1=-(d1/.032)*bell(d1/.032) + tanh(d1*38.)*bell(d1/.075)*.50;
  float s2=-(d2/.026)*bell(d2/.026) - tanh(d2*42.)*bell(d2/.065)*.45;
  float s3=-(d3/.030)*bell(d3/.030);
  float s4=-(d4/.036)*bell(d4/.036);
  float dx=(s0*.034 + s1*.026 + s2*.024 + s3*.016 + s4*.015);
  // Subtle vertical anamorphic stretch along the rib edges
  float rib=bell(d0/.055)*.55+bell(d1/.028)*.48+bell(d2/.022)*.48+bell(d3/.024)*.32+bell(d4/.030)*.28;
  float dy=(y-.5)*rib*.028;
  return vec3(dx,dy,rib);
}

void main(){
  vec3 lensL=sweep.z>0.?prismLensPass(pt.x,pt.y,sweep.x,1.)*sweep.z:vec3(0.);
  vec3 lensR=sweep.w>0.?prismLensPass(pt.x,pt.y,sweep.y,-1.)*sweep.w:vec3(0.);
  vec2 disp=vec2(lensL.x+lensR.x,lensL.y+lensR.y);
  float rib=clamp(lensL.z+lensR.z,0.,1.6);
  // Chromatic dispersion across the refracted floating glass shards
  vec2 uvG=clamp(pt+disp,0.001,0.999);
  // A continuous signed slope avoids flipping R/B at the rib's centre.
  float slope=disp.x*inversesqrt(disp.x*disp.x+.00000225);
  vec2 caShift=vec2(disp.x*.28+slope*rib*(.0028+.002*uFlash),0.);
  vec2 uvR=clamp(uvG+caShift,0.001,0.999);
  vec2 uvB=clamp(uvG-caShift,0.001,0.999);
  vec3 refracted=vec3(
    texture(uScene,uvR).r,
    texture(uScene,uvG).g,
    texture(uScene,uvB).b
  );
  // Thick-crystal internal reflection ghost echo (subtle horizontally shifted double-image behind glass)
  vec2 ghostUV=clamp(pt-disp*1.45+vec2(0.,(pt.y-.5)*rib*.018),0.001,0.999);
  vec3 ghost=texture(uScene,ghostUV).rgb;
  vec3 c=mix(refracted,max(refracted,ghost*1.12),clamp(rib*.42,0.,.46));
  // Foreground sweeping vertical prism light curtain & blinding glass-edge specular hairlines
  float crossing;
  vec2 fgLight=veils(pt,disp.x*.35,crossing);
  vec3 fgFilm=film(fgLight);
  c=screenBlend(c,fgFilm*(.56+.18*rib+.12*uFlash));
  // The crossing starts violet, then catches pearl-white light at the rib.
  // This tint is local, peaks at 12%, and never reaches the HUD.
  float glint=smoothstep(.06,.78,rib);
  vec3 transfer=mix(vec3(185,172,237),vec3(238,240,248),glint)/255.;
  c=mix(c,transfer,crossing*(.05+.07*glint));
  // Crisp dark-edge refraction shadow right beside bright prism ribs to sell physical glass thickness
  float glassEdge=clamp(abs(disp.x)*18.,0.,1.);
  c*=1.-glassEdge*.16*(1.-clamp(rib,0.,1.));
  color=vec4(c,1.);
}
