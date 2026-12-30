package terra.client.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Disposable;

import terra.client.render.PixelViewport;

/** Textzeilen über dem Spielbild. */
public final class Overlay implements Disposable {
    private static final int MARGIN = 6;
    private static final int LINE_HEIGHT = 16;

    private final BitmapFont font = new BitmapFont();

    public Overlay() {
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

    private void draw(Batch batch, String text, int x, int y, int align) {
        font.setColor(Color.BLACK);
        font.draw(batch, text, x + 1, y - 1, PixelViewport.WIDTH, align, false);
        font.setColor(Color.WHITE);
        font.draw(batch, text, x, y, PixelViewport.WIDTH, align, false);
    }

    @Override
    public void dispose() {
        font.dispose();
    }
}
