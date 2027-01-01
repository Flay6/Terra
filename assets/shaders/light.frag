#ifdef GL_ES
precision highp float;
#endif
// Lichtkarte. Gespeichert wird die halbe Helligkeit, damit Werte bis 2 hineinpassen.
uniform sampler2D u_world;
uniform sampler2D u_shadow;
uniform sampler2D u_noise;
uniform vec2 u_camera;
uniform vec2 u_size;
uniform vec2 u_sunDirection;
uniform vec3 u_ambient;
uniform vec3 u_sun;
uniform float u_rays;
uniform float u_clouds;
uniform float u_time;
varying vec2 v_uv;

void main() {
    vec2 pixel = floor(u_camera + v_uv * u_size);
    float height = texture2D(u_world, v_uv).a;
    vec2 shadow = texture2D(u_shadow, v_uv).rg;

    // Zwischen den Blättern fallen kleine, wandernde Lichtflecken durch den Schatten.
    vec2 leafDrift = vec2(sin(u_time * 0.5), cos(u_time * 0.37)) * 0.012;
    float leaves = texture2D(u_noise, pixel / vec2(150.0, 110.0) + leafDrift).b;
    float gaps = smoothstep(0.56, 0.7, leaves) * 0.6;
    float shade = shadow.r * (1.0 - gaps) * (1.0 - 0.8 * smoothstep(0.08, 0.6, height));

    float cloudNoise = texture2D(u_noise, pixel / vec2(1500.0, 1050.0) - vec2(u_time * 0.006, u_time * 0.0025)).r;
    float clouds = smoothstep(0.50, 0.66, cloudNoise) * 0.62 * u_clouds;

    vec2 along = normalize(u_sunDirection);
    float across = dot(pixel, vec2(-along.y, along.x));
    float downward = dot(pixel, along);
    float beam = texture2D(u_noise, vec2(across / 620.0 + u_time * 0.0016, downward / 5200.0)).g;
    float shaft = smoothstep(0.42, 0.58, beam);

    float sun = (1.0 - shade) * (1.0 - clouds) * mix(1.0, mix(0.26, 1.14, shaft), min(1.0, u_rays));
    vec3 light = u_ambient * (1.0 - 0.42 * shadow.g * (1.0 - height)) + u_sun * sun;
    gl_FragColor = vec4(light * (1.0 + 0.08 * height) * 0.5, 1.0);
}
