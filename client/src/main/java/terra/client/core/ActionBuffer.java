package terra.client.core;

import java.util.Arrays;

import terra.shared.entity.InputButtons;
import terra.shared.entity.PlayerAction;
import terra.shared.entity.PlayerState;

/**
 * Merkt sich kurz angetippte Aktionen. Wer etwas zu früh drückt, zum Beispiel während eines Hiebs, bekommt
 * die Aktion dadurch trotzdem, sobald sie möglich ist.
 */
final class ActionBuffer {
    static final int BUFFER_TICKS = 12;
    private static final int[] BUTTONS = {InputButtons.ATTACK, InputButtons.SPECIAL, InputButtons.DODGE};
    private static final PlayerAction[] ACTIONS = {PlayerAction.ATTACK, PlayerAction.SPECIAL, PlayerAction.DODGE};

    private final int[] ticksLeft = new int[BUTTONS.length];

    /** @param button eine der Tasten für Angriff, Spezialangriff oder Ausweichrolle */
    void press(int button) {
        for (int i = 0; i < BUTTONS.length; i++) {
            if (BUTTONS[i] == button) {
                ticksLeft[i] = BUFFER_TICKS;
            }
        }
    }

    void clear() {
        Arrays.fill(ticksLeft, 0);
    }

    /** Tasten für den nächsten Tick. {@code state} ist der Stand nach dem vorigen. */
    int next(PlayerState state) {
        int buttons = 0;
        for (int i = 0; i < BUTTONS.length; i++) {
            if (ticksLeft[i] == 0) {
                continue;
            }
            boolean begun = ticksLeft[i] < BUFFER_TICKS && state.action() == ACTIONS[i] && state.actionTick() == 0;
            if (begun) {
                ticksLeft[i] = 0;
            } else {
                ticksLeft[i]--;
                buttons |= BUTTONS[i];
            }
        }
        return buttons;
    }
}
