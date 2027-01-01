#ifdef GL_ES
precision highp float;
#endif
// Sichtbare Strahlen und Dunst in der Luft, wird zum Bild addiert.
uniform sampler2D u_light;
uniform sampler2D u_noise;
uniform vec2 u_camera;
uniform vec2 u_size;
uniform vec2 u_sunDirection;
uniform vec3 u_sun;
uniform float u_rays;
uniform float u_fog;
uniform float u_time;
varying vec2 v_uv;

void main() {
    vec2 pixel = floor(u_camera + v_uv * u_size);
    vec2 along = normalize(u_sunDirection);
    float across = dot(pixel, vec2(-along.y, along.x));
    float downward = dot(pixel, along);
    float wide = texture2D(u_noise, vec2(across / 620.0 + u_time * 0.0016, downward / 5200.0)).g;
    float thin = texture2D(u_noise, vec2(across / 150.0 - u_time * 0.0042, downward / 3600.0 + 0.37)).r;
    float shaft = smoothstep(0.44, 0.66, wide) * (0.45 + 0.75 * smoothstep(0.35, 0.7, thin));
    float mist = texture2D(u_noise, pixel / vec2(700.0, 420.0) + vec2(u_time * 0.006, -u_time * 0.002)).r;
    float lit = smoothstep(0.2, 0.75, dot(texture2D(u_light, v_uv).rgb, vec3(0.333)));
    float strength = shaft * (0.16 + 0.22 * u_fog * mist) * u_rays * (0.45 + 0.55 * lit);
    vec3 haze = (u_sun + 0.25) * vec3(0.55, 0.62, 0.66) * smoothstep(0.45, 0.8, mist) * u_fog * 0.07;
    gl_FragColor = vec4(u_sun * strength + haze, 1.0);
}
