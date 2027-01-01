package terra.client.core;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input.Buttons;
import com.badlogic.gdx.Input.Keys;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.graphics.glutils.HdpiUtils;

import terra.client.render.PixelViewport;
import terra.client.ui.Menu;

/** Leitet Tastatur und Maus an ein Menü außerhalb des Spiels weiter. */
final class MenuInput extends InputAdapter {
    private final Menu menu;
    private final Runnable onActivate;
    private final Runnable onBack;
    private final Runnable onDelete;

    MenuInput(Menu menu, Runnable onActivate, Runnable onBack, Runnable onDelete) {
        this.menu = menu;
        this.onActivate = onActivate;
        this.onBack = onBack;
        this.onDelete = onDelete;
    }

    @Override
    public boolean keyDown(int key) {
        switch (key) {
            case Keys.UP -> menu.move(-1);
            case Keys.DOWN, Keys.TAB -> menu.move(1);
            case Keys.ENTER, Keys.NUMPAD_ENTER -> onActivate.run();
            case Keys.FORWARD_DEL -> onDelete.run();
            case Keys.V -> {
                if (Gdx.input.isKeyPressed(Keys.CONTROL_LEFT) || Gdx.input.isKeyPressed(Keys.CONTROL_RIGHT)) {
                    String clipboard = Gdx.app.getClipboard().getContents();
                    menu.type(clipboard == null ? "" : clipboard);
                }
            }
            case Keys.ESCAPE -> onBack.run();
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean keyTyped(char character) {
        if (character == '\b') {
            menu.backspace();
        } else if (!Character.isISOControl(character)) {
            menu.type(String.valueOf(character));
        }
        return true;
    }

    @Override
    public boolean mouseMoved(int screenX, int screenY) {
        return menu.selectAt(toPixelY(screenY));
    }

    @Override
    public boolean touchDown(int screenX, int screenY, int pointer, int button) {
        if (button == Buttons.LEFT && menu.selectAt(toPixelY(screenY))) {
            onActivate.run();
        }
        return true;
    }

    static int toPixelY(int screenY) {
        int height = Gdx.graphics.getBackBufferHeight();
        PixelViewport viewport = PixelViewport.fit(Gdx.graphics.getBackBufferWidth(), height);
        return Math.floorDiv(height - 1 - HdpiUtils.toBackBufferY(screenY) - viewport.y(), viewport.scale());
    }
}
