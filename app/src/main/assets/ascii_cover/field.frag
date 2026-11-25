#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif

uniform sampler2D uCover; // Prefiltered to one RGB sample per character cell.
uniform vec2 uGrid;       // Columns, rows; texture row 0 represents image top.
uniform float uPhase;     // 0..2*pi over a seamless 24-second cycle.
uniform float uMotion;    // 0..1, including the optional smoothed audio input.

float luma(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

void main() {
    vec2 uv = gl_FragCoord.xy / uGrid;
    // Spatial coordinates in units of picture width, independent of aspect.
    vec2 p = vec2(uv.x, uv.y * 1.40 * uGrid.y / uGrid.x);
    float swell = sin(12.0*p.x - 6.0*p.y - 3.0*uPhase
                      + 0.85*sin(4.0*p.y + uPhase));
    float ripple = sin(24.0*p.x + 8.0*p.y - 5.0*uPhase);
    float lift = sin(7.0*p.x + 9.0*p.y - 2.0*uPhase);
    float shortSide = min(uGrid.x, 1.40*uGrid.y);
    // Offset in character cells. Keep the grid and its ink positions anchored.
    vec2 offset = shortSide * uMotion *
        vec2(0.014*swell + 0.004*ripple, 0.006*lift + 0.003*swell);
    vec2 stepUV = 1.0 / uGrid;
    vec2 st = uv + offset * stepUV;
    vec3 color = texture2D(uCover, st).rgb;
    float y = luma(color);
    float dx = luma(texture2D(uCover, st + vec2(stepUV.x, 0.0)).rgb)
             - luma(texture2D(uCover, st - vec2(stepUV.x, 0.0)).rgb);
    float dy = (luma(texture2D(uCover, st + vec2(0.0, stepUV.y)).rgb)
              - luma(texture2D(uCover, st - vec2(0.0, stepUV.y)).rgb)) / 1.40;

    // Atlas 0..8: space, dot, minus, colon, plus, o, star, #, @.
    float glyph = floor(clamp(y, 0.0, 1.0)*8.0 + 0.5);
    if (length(vec2(dx, dy)) > 0.085) {
        // Stroke follows the edge tangent. dy grows toward the image bottom.
        if (abs(dx) > 2.414*abs(dy)) glyph = 10.0;       // |
        else if (abs(dy) > 2.414*abs(dx)) glyph = 2.0;   // -
        else glyph = dx*dy > 0.0 ? 9.0 : 11.0;           // / or backslash
    }
    // A widely spaced alpha code remains distinct even at mediump precision.
    gl_FragColor = vec4(color, glyph / 15.0);
}
