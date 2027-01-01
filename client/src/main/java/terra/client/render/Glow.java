package terra.client.render;

import com.badlogic.gdx.graphics.Color;

/**
 * Selbst leuchtendes Bild, das vor der ganzen Landschaft steht: Geschoss oder Schwerthieb.
 *
 * @param x           Bildmitte
 * @param lightRadius Umkreis, den es beleuchtet, 0 = keiner
 */
public record Glow(SpriteSheet sheet, int column, float x, float y, float degrees, float scale, Color tint,
                   Color light, float lightRadius) {
}
