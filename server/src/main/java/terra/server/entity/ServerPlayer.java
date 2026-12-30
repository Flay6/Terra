package terra.server.entity;

import java.util.ArrayDeque;

import terra.shared.entity.PlayerMovement;
import terra.shared.entity.PlayerState;
import terra.shared.net.Message;

/**
 * Maßgeblicher Zustand eines Spielers. Pro Tick wird im Schnitt eine Eingabe verrechnet. Verspätete
 * Eingaben dürfen in kleinem Umfang nachgeholt werden, schneller laufen kann ein Client damit nicht.
 */
public final class ServerPlayer {
    static final int MAX_CATCH_UP_INPUTS = 15;
    static final int MAX_WAITING_INPUTS = 60;

    private final int id;
    private final ArrayDeque<Message.Input> waiting = new ArrayDeque<>();
    private PlayerState state;
    private int lastReceivedSequence;
    private int lastProcessedSequence;
    private int allowance;

    public ServerPlayer(int id, PlayerState state) {
        this.id = id;
        this.state = state;
    }

    public int id() {
        return id;
    }

    public PlayerState state() {
        return state;
    }

    public int lastProcessedSequence() {
        return lastProcessedSequence;
    }

    /** Doppelte und veraltete Eingaben werden ignoriert. */
    public void receive(Message.Input input) {
        if (input.sequence() <= lastReceivedSequence) {
            return;
        }
        lastReceivedSequence = input.sequence();
        if (waiting.size() == MAX_WAITING_INPUTS) {
            waiting.remove();
        }
        waiting.add(input);
    }

    public void tick(PlayerMovement movement) {
        allowance = Math.min(allowance + 1, MAX_CATCH_UP_INPUTS);
        while (allowance > 0 && !waiting.isEmpty()) {
            Message.Input input = waiting.remove();
            state = movement.step(state, input.buttons());
            lastProcessedSequence = input.sequence();
            allowance--;
        }
    }
}
