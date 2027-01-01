package terra.client.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Disposable;

import terra.client.render.PixelViewport;

/** Textzeilen über dem Spielbild. */
public final class Overlay implements Disposable {
    private static final int MARGIN = 6;
    private static final int LINE_HEIGHT = 16;
    private static final int NAME_WIDTH = 200;

    private static final Color PANEL = new Color(0.04f, 0.1f, 0.11f, 0.78f);

    private final BitmapFont font = new BitmapFont();
    private final Texture dot;

    public Overlay() {
        Pixmap pixel = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pixel.drawPixel(0, 0, 0xffffffff);
        dot = new Texture(pixel);
        pixel.dispose();
        font.setUseIntegerPositions(true);
    }

    public void drawTopLeft(Batch batch, String... lines) {
        for (int i = 0; i < lines.length; i++) {
            draw(batch, lines[i], MARGIN, PixelViewport.HEIGHT - MARGIN - i * LINE_HEIGHT, Align.left);
        }
    }

    public void drawBottom(Batch batch, String line) {
        draw(batch, line, 0, MARGIN + LINE_HEIGHT, Align.center);
    }

    public void drawCenter(Batch batch, String... lines) {
        int top = PixelViewport.HEIGHT / 2 + lines.length * LINE_HEIGHT / 2;
        for (int i = 0; i < lines.length; i++) {
            draw(batch, lines[i], 0, top - i * LINE_HEIGHT, Align.center);
        }
    }

    /** Zentrierte Zeile, {@code y} ist die Oberkante. */
    public void drawLine(Batch batch, String text, int y, Color color) {
        draw(batch, text, 0, y, PixelViewport.WIDTH, Align.center, color);
    }

    /** Halb durchsichtige dunkle Fläche als Hintergrund für Text. */
    public void drawPanel(Batch batch, int x, int y, int width, int height) {
        batch.setColor(PANEL);
        batch.draw(dot, x, y, width, height);
        batch.setColor(Color.WHITE);
    }

    /** Linksbündiger Text, {@code y} ist die Oberkante. */
    public void drawText(Batch batch, String text, int x, int y, Color color) {
        draw(batch, text, x, y, PixelViewport.WIDTH - x, Align.left, color);
    }

    /** Name über einer Figur, {@code x} ist die Mitte, {@code y} die Oberkante der Figur. */
    public void drawName(Batch batch, String name, int x, int y) {
        draw(batch, name, x - NAME_WIDTH / 2, y + LINE_HEIGHT, NAME_WIDTH, Align.center, Color.WHITE);
    }

    private void draw(Batch batch, String text, int x, int y, int align) {
        draw(batch, text, x, y, PixelViewport.WIDTH, align, Color.WHITE);
    }

    private void draw(Batch batch, String text, int x, int y, int width, int align, Color color) {
        font.setColor(Color.BLACK);
        font.draw(batch, text, x + 1, y - 1, width, align, false);
        font.setColor(color);
        font.draw(batch, text, x, y, width, align, false);
    }

    @Override
    public void dispose() {
        font.dispose();
        dot.dispose();
    }
}
