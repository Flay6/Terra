package terra.client.render;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.ScreenUtils;

/** Bild mit 640x360 Pixeln, das am Ende ohne Weichzeichnen ganzzahlig vergrößert wird. */
public final class PixelScreen implements Disposable {
    private final FrameBuffer frame = new FrameBuffer(Pixmap.Format.RGB888,
            PixelViewport.WIDTH, PixelViewport.HEIGHT, false);
    private final Matrix4 windowProjection = new Matrix4();

    public PixelScreen() {
        frame.getColorBufferTexture().setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
    }

    public void begin() {
        frame.begin();
        ScreenUtils.clear(0.07f, 0.13f, 0.14f, 1);
    }

    public void end() {
        frame.end();
    }

    public void drawToWindow(SpriteBatch batch) {
        int width = Gdx.graphics.getBackBufferWidth();
        int height = Gdx.graphics.getBackBufferHeight();
        PixelViewport viewport = PixelViewport.fit(width, height);
        Gdx.gl.glViewport(0, 0, width, height);
        ScreenUtils.clear(0, 0, 0, 1);
        batch.setProjectionMatrix(windowProjection.setToOrtho2D(0, 0, width, height));
        batch.disableBlending();
        batch.begin();
        // Framebuffer stehen in OpenGL auf dem Kopf, daher die umgekehrte v-Achse.
        batch.draw(frame.getColorBufferTexture(), viewport.x(), viewport.y(),
                PixelViewport.WIDTH * viewport.scale(), PixelViewport.HEIGHT * viewport.scale(), 0, 0, 1, 1);
        batch.end();
        batch.enableBlending();
    }

    @Override
    public void dispose() {
        frame.dispose();
    }
}
