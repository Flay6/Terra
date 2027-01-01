#ifdef GL_ES
precision highp float;
#endif
uniform sampler2D u_texture;
varying vec2 v_uv;

void main() {
    vec3 color = texture2D(u_texture, v_uv).rgb;
    float peak = max(color.r, max(color.g, color.b));
    gl_FragColor = vec4(color * smoothstep(0.72, 1.05, peak), 1.0);
}
