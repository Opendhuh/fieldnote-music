out vec2 pt;
void main(){
  sweep=relay();
  pt=vec2((gl_VertexID<<1)&2,gl_VertexID&2);
  gl_Position=vec4(pt*2.-1.,0.,1.);
}
