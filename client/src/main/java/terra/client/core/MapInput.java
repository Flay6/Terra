package terra.client.core;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input.Buttons;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.graphics.glutils.HdpiUtils;

import terra.client.render.PixelViewport;
import terra.client.ui.WorldMapScreen;

/** Leitet die Maus an die Weltkarte weiter: klicken, ziehen, zoomen und zeigen. */
final class MapInput extends InputAdapter {
    /** Erst ab so vielen Pixeln gilt eine Bewegung mit gedrückter Taste als Ziehen und nicht mehr als Klick. */
    private static final float DRAG_START = 3;

    private final WorldMapScreen map;
    private boolean pressed;
    private boolean dragging;
    private float lastX;
    private float lastY;

    MapInput(WorldMapScreen map) {
        this.map = map;
    }

    @Override
    public boolean mouseMoved(int screenX, int screenY) {
        map.hover((int) pixelX(screenX), (int) pixelY(screenY));
        return true;
    }

    @Override
    public boolean touchDown(int screenX, int screenY, int pointer, int button) {
        float x = pixelX(screenX);
        float y = pixelY(screenY);
        if (button == Buttons.LEFT) {
            pressed = true;
            dragging = false;
            lastX = x;
            lastY = y;
        } else if (button == Buttons.RIGHT) {
            map.ping((int) x, (int) y);
        }
        return true;
    }

    @Override
    public boolean touchDragged(int screenX, int screenY, int pointer) {
        float x = pixelX(screenX);
        float y = pixelY(screenY);
        dragging |= Math.hypot(x - lastX, y - lastY) >= DRAG_START;
        if (pressed && dragging) {
            map.pan(x - lastX, y - lastY);
            lastX = x;
            lastY = y;
        }
        return true;
    }

    @Override
    public boolean touchUp(int screenX, int screenY, int pointer, int button) {
        if (button == Buttons.LEFT && pressed) {
            pressed = false;
            if (!dragging) {
                map.click((int) pixelX(screenX), (int) pixelY(screenY));
            }
        }
        return true;
    }

    @Override
    public boolean scrolled(float amountX, float amountY) {
        // Schnelles Drehen meldet manches Mausrad als einen großen Schritt, ein Touchpad als viele kleine.
        int steps = Math.abs(amountY) < 1 ? (int) Math.signum(amountY) : Math.round(amountY);
        map.zoom(-steps, (int) pixelX(Gdx.input.getX()), (int) pixelY(Gdx.input.getY()));
        return true;
    }

    private static PixelViewport viewport() {
        return PixelViewport.fit(Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
    }

    private static float pixelX(int screenX) {
        return viewport().imageX(HdpiUtils.toBackBufferX(screenX));
    }

    private static float pixelY(int screenY) {
        return viewport().imageY(HdpiUtils.toBackBufferY(screenY), Gdx.graphics.getBackBufferHeight());
    }
}
