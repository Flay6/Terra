#ifdef GL_ES
precision highp float;
#endif
uniform sampler2D u_texture;
varying vec2 v_uv;
varying vec4 v_info;

void main() {
    if (texture2D(u_texture, v_uv).a < 0.5) {
        discard;
    }
    gl_FragColor = vec4(v_info.xy, 0.0, 1.0);
}
