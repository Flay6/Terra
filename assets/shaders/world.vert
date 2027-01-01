attribute vec2 a_position;
attribute vec2 a_texCoord0;
// Sprites: Blattunruhe, Figurenmaske für Sichtlöcher, Böenschimmer oder Aufblitzen, Höhe über dem Boden.
// Schatten: Stärke des Sonnenschattens, Stärke des Kontaktschattens.
attribute vec4 a_info;
uniform vec2 u_camera;
uniform vec2 u_size;
varying vec2 v_uv;
varying vec2 v_world;
varying vec4 v_info;

void main() {
    v_uv = a_texCoord0;
    v_world = a_position;
    v_info = a_info;
    gl_Position = vec4((a_position - u_camera) / u_size * 2.0 - 1.0, 0.0, 1.0);
}
