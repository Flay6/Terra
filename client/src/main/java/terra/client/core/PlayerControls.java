package terra.client.core;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input.Buttons;
import com.badlogic.gdx.Input.Keys;
import com.badlogic.gdx.graphics.glutils.HdpiUtils;

import terra.client.render.CameraView;
import terra.client.render.PixelViewport;
import terra.shared.core.Angles;
import terra.shared.entity.InputButtons;
import terra.shared.entity.PlayerInput;
import terra.shared.entity.PlayerState;

/** Übersetzt Tastatur und Maus in Eingaben. Gemeint sind Tastenpositionen der US-Belegung. */
final class PlayerControls {
    /** Gezielt wird von der Brust der Figur aus, dort starten auch die Geschosse sichtbar. */
    private static final int AIM_HEIGHT = 10;

    private final ActionBuffer actions = new ActionBuffer();
    private final int weaponCount;
    private int weapon;
    private int aim;
    private boolean useTapped;
    private boolean started;

    PlayerControls(int weaponCount) {
        this.weaponCount = weaponCount;
    }

    /** Übernimmt die Waffe, mit der die gespeicherte Figur das Spiel betritt. */
    void startWith(int startWeapon) {
        if (!started) {
            started = true;
            weapon = startWeapon;
        }
    }

    /** Einmal je Bild, damit auch kurze Tastendrücke zwischen zwei Ticks zählen. */
    void readKeys() {
        if (Gdx.input.isButtonJustPressed(Buttons.LEFT)) {
            actions.press(InputButtons.ATTACK);
        }
        if (Gdx.input.isButtonJustPressed(Buttons.RIGHT)) {
            actions.press(InputButtons.SPECIAL);
        }
        if (Gdx.input.isKeyJustPressed(Keys.SPACE)) {
            actions.press(InputButtons.DODGE);
        }
        if (Gdx.input.isKeyJustPressed(Keys.E)) {
            useTapped = true;
        }
        if (Gdx.input.isKeyJustPressed(Keys.Q)) {
            weapon = (weapon + 1) % weaponCount;
        }
    }

    /** Zielt von der eigenen Figur auf den Mauszeiger. */
    void aimFrom(CameraView camera, int playerX, int playerY) {
        int height = Gdx.graphics.getBackBufferHeight();
        PixelViewport viewport = PixelViewport.fit(Gdx.graphics.getBackBufferWidth(), height);
        float mouseX = viewport.imageX(HdpiUtils.toBackBufferX(Gdx.input.getX()));
        float mouseY = viewport.imageY(HdpiUtils.toBackBufferY(Gdx.input.getY()), height);
        aim = Angles.of(camera.left() + mouseX - playerX, camera.bottom() + mouseY - playerY - AIM_HEIGHT);
    }

    /** Eingabe für den nächsten Tick. */
    PlayerInput next(PlayerState state) {
        int buttons = actions.next(state);
        buttons |= held(Keys.W, InputButtons.UP) | held(Keys.S, InputButtons.DOWN)
                | held(Keys.A, InputButtons.LEFT) | held(Keys.D, InputButtons.RIGHT)
                | held(Keys.E, InputButtons.INTERACT);
        if (useTapped) {
            buttons |= InputButtons.INTERACT;
            useTapped = false;
        }
        if (Gdx.input.isButtonPressed(Buttons.LEFT)) {
            buttons |= InputButtons.ATTACK;
        }
        return new PlayerInput(buttons, aim, weapon, 0);
    }

    /** Steht still, zum Beispiel vor der Weltkarte. Angefangene Tastendrücke verfallen. */
    PlayerInput idle() {
        useTapped = false;
        actions.clear();
        return new PlayerInput(0, aim, weapon, 0);
    }

    private static int held(int key, int button) {
        return Gdx.input.isKeyPressed(key) ? button : 0;
    }
}
