#ifdef GL_ES
precision highp float;
#endif
// Rot: Bodenbild der Karte. Deckung unter 0,75 ist Wasser und wächst mit der Tiefe.
uniform sampler2D u_ground;
uniform sampler2D u_noise;
uniform vec2 u_camera;
uniform vec2 u_size;
uniform vec2 u_mapSize;
uniform float u_time;
varying vec2 v_uv;

void main() {
    vec2 pixel = floor(u_camera + v_uv * u_size);
    vec4 ground = texture2D(u_ground, (pixel + 0.5) / u_mapSize);
    vec3 color = ground.rgb;
    if (pixel.x < 0.0 || pixel.y < 0.0 || pixel.x >= u_mapSize.x || pixel.y >= u_mapSize.y) {
        color = vec3(0.09, 0.19, 0.17);
    } else if (ground.a < 0.75) {
        float depth = ground.a / 0.59;
        float drift = u_time * 0.011;
        float ripple = texture2D(u_noise, pixel / vec2(190.0, 74.0) + vec2(drift, drift * 0.6)).r
                + texture2D(u_noise, pixel / vec2(120.0, 52.0) - vec2(drift * 0.8, drift)).g;
        color = mix(color * 1.22, color * 0.82, depth);
        color *= 0.88 + 0.24 * step(0.98, ripple);
        float crest = abs(ripple - 1.12);
        if (crest < 0.016 && depth > 0.15) {
            color = mix(color, vec3(0.78, 0.95, 0.92), 0.6);
        }
        float foam = 0.10 + 0.05 * sin(u_time * 1.4 + ripple * 9.0);
        if (depth < foam) {
            color = mix(color, vec3(0.86, 0.95, 0.88), 0.55);
        }
    }
    gl_FragColor = vec4(color, 0.0);
}
