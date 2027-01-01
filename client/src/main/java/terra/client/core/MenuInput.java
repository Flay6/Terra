package terra.client.core;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input.Keys;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.graphics.glutils.HdpiUtils;

import terra.client.render.PixelViewport;
import terra.client.ui.MainMenu;

/** Leitet Tastatur und Maus an das Startmenü weiter. */
final class MenuInput extends InputAdapter {
    private final MainMenu menu;
    private final Runnable onActivate;

    MenuInput(MainMenu menu, Runnable onActivate) {
        this.menu = menu;
        this.onActivate = onActivate;
    }

    @Override
    public boolean keyDown(int key) {
        switch (key) {
            case Keys.UP -> menu.move(-1);
            case Keys.DOWN, Keys.TAB -> menu.move(1);
            case Keys.ENTER, Keys.NUMPAD_ENTER -> onActivate.run();
            case Keys.V -> {
                if (Gdx.input.isKeyPressed(Keys.CONTROL_LEFT) || Gdx.input.isKeyPressed(Keys.CONTROL_RIGHT)) {
                    String clipboard = Gdx.app.getClipboard().getContents();
                    menu.type(clipboard == null ? "" : clipboard);
                }
            }
            case Keys.ESCAPE -> Gdx.app.exit();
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
        if (menu.selectAt(toPixelY(screenY))) {
            onActivate.run();
        }
        return true;
    }

    private static int toPixelY(int screenY) {
        int height = Gdx.graphics.getBackBufferHeight();
        PixelViewport viewport = PixelViewport.fit(Gdx.graphics.getBackBufferWidth(), height);
        return Math.floorDiv(height - 1 - HdpiUtils.toBackBufferY(screenY) - viewport.y(), viewport.scale());
    }
}
