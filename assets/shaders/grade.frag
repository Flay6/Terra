#ifdef GL_ES
precision highp float;
#endif
uniform sampler2D u_scene;
uniform sampler2D u_bloom;
uniform float u_bloomStrength;
uniform vec3 u_tint;
uniform float u_saturation;
uniform float u_contrast;
uniform float u_vignette;
varying vec2 v_uv;

void main() {
    vec3 color = texture2D(u_scene, v_uv).rgb;
    vec3 glow = texture2D(u_bloom, v_uv).rgb * u_bloomStrength;
    color = color + glow * (1.0 - color * 0.6);
    float gray = dot(color, vec3(0.299, 0.587, 0.114));
    color = mix(vec3(gray), color, u_saturation) * u_tint;
    color = (color - 0.42) * u_contrast + 0.42;
    vec2 offset = (v_uv - 0.5) * vec2(1.15, 1.0);
    color *= 1.0 - u_vignette * smoothstep(0.35, 0.95, length(offset) * 1.35);
    gl_FragColor = vec4(color, 1.0);
}
