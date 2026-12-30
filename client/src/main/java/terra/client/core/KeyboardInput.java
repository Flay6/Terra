package terra.client.core;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input.Keys;

import terra.shared.entity.InputButtons;

/** Übersetzt die Tastatur in Bewegungstasten. Gemeint sind Tastenpositionen der US-Belegung. */
final class KeyboardInput {
    private KeyboardInput() {
    }

    static int movementButtons() {
        int buttons = 0;
        if (Gdx.input.isKeyPressed(Keys.W)) {
            buttons |= InputButtons.UP;
        }
        if (Gdx.input.isKeyPressed(Keys.S)) {
            buttons |= InputButtons.DOWN;
        }
        if (Gdx.input.isKeyPressed(Keys.A)) {
            buttons |= InputButtons.LEFT;
        }
        if (Gdx.input.isKeyPressed(Keys.D)) {
            buttons |= InputButtons.RIGHT;
        }
        return buttons;
    }
}
