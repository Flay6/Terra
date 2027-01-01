#ifdef GL_ES
precision highp float;
#endif
uniform sampler2D u_world;
uniform sampler2D u_light;
varying vec2 v_uv;

void main() {
    vec4 world = texture2D(u_world, v_uv);
    vec3 light = texture2D(u_light, v_uv).rgb * 2.0;
    vec3 lit = world.a > 0.97 ? world.rgb * 1.15 : world.rgb * light;
    gl_FragColor = vec4(lit, 1.0);
}
