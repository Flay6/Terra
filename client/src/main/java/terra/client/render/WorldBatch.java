package terra.client.render;

import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Mesh;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.VertexAttribute;
import com.badlogic.gdx.graphics.VertexAttributes.Usage;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.utils.Disposable;

/**
 * Sammelt Sprites eines Atlas und zeichnet sie in einem Aufruf. Anders als der SpriteBatch aus libGDX
 * trägt jede Ecke Angaben für Wind, Höhe und Schatten, und die oberen Ecken lassen sich verschieben.
 */
final class WorldBatch implements Disposable {
    private static final int MAX_SPRITES = 4000;
    private static final int VERTEX_SIZE = 8;

    private final Mesh mesh;
    private final float[] vertices = new float[MAX_SPRITES * 4 * VERTEX_SIZE];
    private int used;
    private ShaderProgram shader;
    private int drawCalls;

    WorldBatch() {
        mesh = new Mesh(false, MAX_SPRITES * 4, MAX_SPRITES * 6,
                new VertexAttribute(Usage.Position, 2, ShaderProgram.POSITION_ATTRIBUTE),
                new VertexAttribute(Usage.TextureCoordinates, 2, ShaderProgram.TEXCOORD_ATTRIBUTE + "0"),
                new VertexAttribute(Usage.Generic, 4, "a_info"));
        short[] indices = new short[MAX_SPRITES * 6];
        for (int i = 0; i < MAX_SPRITES; i++) {
            int first = i * 4;
            int[] corners = {first, first + 1, first + 2, first + 2, first + 3, first};
            for (int j = 0; j < corners.length; j++) {
                indices[i * 6 + j] = (short) corners[j];
            }
        }
        mesh.setIndices(indices);
    }

    /** Der Shader muss schon aktiv und mit allen Werten versorgt sein. */
    void begin(ShaderProgram newShader, Texture atlas) {
        shader = newShader;
        drawCalls = 0;
        ScreenPass.bind(newShader, "u_texture", atlas, 0);
    }

    /**
     * Zeichnet ein stehendes Sprite.
     *
     * @param bend    Verschiebung der Oberkante nach rechts in Pixeln
     * @param flutter Unruhe der Blätter in Pixeln, nimmt nach unten ab
     * @param mask    ein Bit je Figur, um die herum das Sprite durchsichtig wird
     * @param glow    Aufhellung der Spitze, zum Beispiel in einer Böe
     * @param bottom  Höhe der Unterkante über dem Boden, siehe world.frag
     * @param top     Höhe der Oberkante über dem Boden
     */
    void draw(TextureRegion region, float x, float y, float bend, float flutter, int mask, float glow,
              float bottom, float top) {
        int width = region.getRegionWidth();
        int height = region.getRegionHeight();
        reserve();
        vertex(x, y, region.getU(), region.getV2(), -0.6f * flutter, mask, 0, bottom);
        vertex(x + width, y, region.getU2(), region.getV2(), -0.6f * flutter, mask, 0, bottom);
        vertex(x + width + bend, y + height, region.getU2(), region.getV(), flutter, mask, glow, top);
        vertex(x + bend, y + height, region.getU(), region.getV(), flutter, mask, glow, top);
    }

    /**
     * Zeichnet eine Figur oder etwas in ihrer Hand, gedreht um die Mitte.
     *
     * @param degrees gegen den Uhrzeigersinn
     * @param flash   0 bis 1, Anteil von Weiß
     */
    void drawTurned(TextureRegion region, float centerX, float centerY, float degrees, float flash, float heightAbove) {
        float halfWidth = region.getRegionWidth() / 2f;
        float halfHeight = region.getRegionHeight() / 2f;
        double angle = Math.toRadians(degrees);
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        float rightX = cos * halfWidth;
        float rightY = sin * halfWidth;
        float upX = -sin * halfHeight;
        float upY = cos * halfHeight;
        float white = flash > 0 ? 2 + flash : 0;
        reserve();
        vertex(centerX - rightX - upX, centerY - rightY - upY, region.getU(), region.getV2(), 0, 0, white, heightAbove);
        vertex(centerX + rightX - upX, centerY + rightY - upY, region.getU2(), region.getV2(), 0, 0, white, heightAbove);
        vertex(centerX + rightX + upX, centerY + rightY + upY, region.getU2(), region.getV(), 0, 0, white, heightAbove);
        vertex(centerX - rightX + upX, centerY - rightY + upY, region.getU(), region.getV(), 0, 0, white, heightAbove);
    }

    /** Legt die Form eines Sprites als Schatten auf den Boden, der Fußpunkt bleibt stehen. */
    void drawShadow(TextureRegion region, float x, float y, SunDirection sun, float bend) {
        int width = region.getRegionWidth();
        int height = region.getRegionHeight();
        float endX = height * sun.x() + bend;
        float endY = height * sun.y();
        reserve();
        vertex(x, y, region.getU(), region.getV2(), 1, 0, 0, 0);
        vertex(x + width, y, region.getU2(), region.getV2(), 1, 0, 0, 0);
        vertex(x + width + endX, y + endY, region.getU2(), region.getV(), 1, 0, 0, 0);
        vertex(x + endX, y + endY, region.getU(), region.getV(), 1, 0, 0, 0);
    }

    /** Flacher Kontaktschatten um einen Fußpunkt. */
    void drawContact(TextureRegion blob, float centerX, float centerY, float width, float height) {
        float x = centerX - width / 2;
        float y = centerY - height / 2;
        reserve();
        vertex(x, y, blob.getU(), blob.getV2(), 0, 1, 0, 0);
        vertex(x + width, y, blob.getU2(), blob.getV2(), 0, 1, 0, 0);
        vertex(x + width, y + height, blob.getU2(), blob.getV(), 0, 1, 0, 0);
        vertex(x, y + height, blob.getU(), blob.getV(), 0, 1, 0, 0);
    }

    /** Zeichnet alles Gesammelte und meldet die Zahl der Zeichenaufrufe seit {@link #begin}. */
    int end() {
        flush();
        return drawCalls;
    }

    private void reserve() {
        if (used == vertices.length) {
            flush();
        }
    }

    private void vertex(float x, float y, float u, float v, float a, float b, float c, float d) {
        vertices[used] = x;
        vertices[used + 1] = y;
        vertices[used + 2] = u;
        vertices[used + 3] = v;
        vertices[used + 4] = a;
        vertices[used + 5] = b;
        vertices[used + 6] = c;
        vertices[used + 7] = d;
        used += VERTEX_SIZE;
    }

    private void flush() {
        if (used > 0) {
            mesh.setVertices(vertices, 0, used);
            mesh.render(shader, GL20.GL_TRIANGLES, 0, used / VERTEX_SIZE / 4 * 6);
            used = 0;
            drawCalls++;
        }
    }

    @Override
    public void dispose() {
        mesh.dispose();
    }
}
