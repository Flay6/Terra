package terra.client.render;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;

/**
 * Ankündigung eines Angriffs auf dem Boden. Die Füllung wächst, bis der Angriff trifft.
 *
 * @param degrees  Richtung
 * @param reach    Reichweite oder Länge der Schusslinie in Pixeln
 * @param arc      Winkel in Grad, 0 für eine Schusslinie
 * @param progress 0 bis 1
 */
public record Mark(float x, float y, float degrees, float reach, float arc, float progress) {
    private static final Color AREA = new Color(0.95f, 0.16f, 0.12f, 0.2f);
    private static final Color FILL = new Color(1, 0.3f, 0.15f, 0.34f);
    private static final Color EDGE = new Color(1, 0.55f, 0.35f, 0.95f);
    private static final int SEGMENTS = 24;
    private static final float DASH = 7;
    private static final float GAP = 5;

    void fill(ShapeRenderer shapes) {
        if (arc == 0) {
            shapes.setColor(EDGE);
            double angle = Math.toRadians(degrees);
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);
            float end = reach * (0.35f + 0.65f * progress);
            for (float from = 12; from < end; from += DASH + GAP) {
                float to = Math.min(end, from + DASH);
                shapes.rectLine(x + cos * from, y + sin * from, x + cos * to, y + sin * to, 2);
            }
            return;
        }
        shapes.setColor(AREA);
        shapes.arc(x, y, reach, degrees - arc / 2, arc, SEGMENTS);
        shapes.setColor(FILL);
        shapes.arc(x, y, reach * progress, degrees - arc / 2, arc, SEGMENTS);
    }

    void outline(ShapeRenderer shapes) {
        if (arc > 0) {
            shapes.setColor(EDGE);
            shapes.arc(x, y, reach, degrees - arc / 2, arc, SEGMENTS);
        }
    }
}
