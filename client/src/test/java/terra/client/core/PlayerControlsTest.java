package terra.client.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Input.Keys;

import terra.shared.data.GameData;
import terra.shared.entity.InputButtons;
import terra.shared.entity.PlayerState;

class PlayerControlsTest {
    private static final GameData DATA = GameData.load();

    private final Set<Integer> held = new HashSet<>();
    private final Set<Integer> justPressed = new HashSet<>();
    private final PlayerControls controls = new PlayerControls(DATA.weapons().size());
    private final PlayerState state = PlayerState.spawn(0, 0, DATA.player());

    @BeforeEach
    void fakeKeyboard() {
        Gdx.input = (Input) Proxy.newProxyInstance(Input.class.getClassLoader(), new Class<?>[] {Input.class},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "isKeyPressed" -> held.contains((Integer) arguments[0]);
                    case "isKeyJustPressed" -> justPressed.contains((Integer) arguments[0]);
                    default -> false;
                });
    }

    @AfterEach
    void removeKeyboard() {
        Gdx.input = null;
    }

    /** Die Taste ist schon wieder losgelassen, bevor der nächste Tick sie abfragt. */
    @Test
    void quickTapOfUseKeyCountsOnce() {
        justPressed.add(Keys.E);
        controls.readKeys();
        justPressed.clear();
        controls.readKeys();
        assertTrue(isUsing());
        assertFalse(isUsing());
    }

    @Test
    void heldUseKeyStaysPressed() {
        justPressed.add(Keys.E);
        held.add(Keys.E);
        controls.readKeys();
        assertTrue(isUsing());
        assertTrue(isUsing());
        held.clear();
        assertFalse(isUsing());
    }

    private boolean isUsing() {
        return (controls.next(state).buttons() & InputButtons.INTERACT) != 0;
    }
}
