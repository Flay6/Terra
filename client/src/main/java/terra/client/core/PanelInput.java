package terra.client.core;

import com.badlogic.gdx.Input.Buttons;
import com.badlogic.gdx.InputAdapter;

import terra.client.ui.BasePanel;

/** Leitet die Maus an das Fenster eines Gebäudes weiter. Die Tasten fragt das Spiel selbst ab. */
final class PanelInput extends InputAdapter {
    private final BasePanel panel;

    PanelInput(BasePanel panel) {
        this.panel = panel;
    }

    @Override
    public boolean mouseMoved(int screenX, int screenY) {
        return panel.selectAt(MenuInput.toPixelY(screenY));
    }

    @Override
    public boolean touchDown(int screenX, int screenY, int pointer, int button) {
        if (button == Buttons.LEFT && panel.selectAt(MenuInput.toPixelY(screenY))) {
            panel.activate();
        }
        return true;
    }
}
