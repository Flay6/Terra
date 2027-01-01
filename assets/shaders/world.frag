#ifdef GL_ES
precision highp float;
#endif
// Die Deckung des Ergebnisses ist keine Transparenz, sondern die Höhe über dem Boden:
// 0 am Boden, bis 0,9 in den Kronen, 1 leuchtet von selbst.
uniform sampler2D u_texture;
uniform vec2 u_texel;
uniform float u_time;
uniform vec3 u_figures[20];
varying vec2 v_uv;
varying vec2 v_world;
varying vec4 v_info;

float dither(vec2 pixel) {
    vec2 cell = mod(floor(pixel), 4.0);
    vec2 low = mod(cell, 2.0);
    vec2 high = floor(cell / 2.0);
    float fine = mod(low.x * 2.0 + low.y * 3.0, 4.0);
    float coarse = mod(high.x * 2.0 + high.y * 3.0, 4.0);
    return (fine * 4.0 + coarse + 0.5) / 16.0;
}

// Um Figuren, die hinter einer Krone stehen, lösen sich die Blätter in ein Punktmuster auf.
float visibility() {
    float mask = floor(v_info.y + 0.5);
    float result = 1.0;
    if (mask < 0.5) {
        return result;
    }
    for (int i = 0; i < 20; i++) {
        if (mod(mask, 2.0) > 0.5) {
            result = min(result, smoothstep(17.0, 36.0, distance(v_world, u_figures[i].xy)));
        }
        mask = floor(mask / 2.0);
    }
    return result;
}

void main() {
    vec2 uv = v_uv;
    if (v_info.x > 0.0) {
        vec2 cell = floor(v_world / vec2(6.0, 5.0));
        float phase = fract(sin(dot(cell, vec2(12.9898, 78.233))) * 43758.5453) * 6.2832;
        vec2 shift = vec2(sin(u_time * 2.7 + phase), cos(u_time * 2.1 + phase * 1.7)) * v_info.x;
        uv += floor(shift + 0.5) * u_texel;
    }
    vec4 color = texture2D(u_texture, uv);
    if (color.a < 0.5 || visibility() < dither(v_world)) {
        discard;
    }
    // Ab 2 ist der Wert kein Schimmer, sondern das weiße Aufblitzen nach einem Treffer.
    vec3 shaded = v_info.z < 1.5 ? color.rgb * (1.0 + v_info.z) : mix(color.rgb, vec3(1.0), v_info.z - 2.0);
    gl_FragColor = vec4(shaded, v_info.w);
}
