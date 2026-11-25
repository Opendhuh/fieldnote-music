#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif

uniform sampler2D uField;
uniform sampler2D uAtlas; // 12 horizontal slots, 8x10 pixels each.
uniform vec2 uGrid;
uniform vec2 uScreen;
uniform float uPaper;     // Fraction of local cover color visible between strokes.
uniform float uExposure;  // Whole background layer only.

void main() {
    vec2 topPixel = vec2(gl_FragCoord.x, uScreen.y - gl_FragCoord.y);
    vec2 cell = topPixel * (uGrid / uScreen);
    vec4 sampleCell = texture2D(uField, (floor(cell) + 0.5) / uGrid);
    float id = floor(sampleCell.a * 15.0 + 0.5);
    // Each slot has blank borders, so linear sampling softens the ink only.
    vec2 atlasUV = vec2((id + fract(cell.x)) / 12.0, fract(cell.y));
    float ink = texture2D(uAtlas, atlasUV).r;
    vec3 paper = sampleCell.rgb * uPaper;
    vec3 stroke = min(vec3(1.0), sampleCell.rgb * 1.32 + 0.045);
    gl_FragColor = vec4(clamp(mix(paper, stroke, ink) * uExposure, 0.0, 1.0), 1.0);
}
