#ifdef GL_ES
precision highp float;
#endif
uniform sampler2D u_texture;
uniform vec2 u_step;
varying vec2 v_uv;

void main() {
    vec4 sum = texture2D(u_texture, v_uv) * 0.227;
    sum += (texture2D(u_texture, v_uv + u_step * 1.385) + texture2D(u_texture, v_uv - u_step * 1.385)) * 0.3162;
    sum += (texture2D(u_texture, v_uv + u_step * 3.231) + texture2D(u_texture, v_uv - u_step * 3.231)) * 0.0703;
    gl_FragColor = sum;
}
