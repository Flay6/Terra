package terra.server.entity;

import java.util.ArrayDeque;

import terra.shared.entity.PlayerMovement;
import terra.shared.entity.PlayerState;
import terra.shared.net.Message;

/**
 * Maßgeblicher Zustand eines Spielers. Pro Tick wird normalerweise genau eine Eingabe verrechnet,
 * damit die Figur auch bei schwankendem Ping für die anderen gleichmäßig läuft. Verspätete Eingaben
 * dürfen in kleinem Umfang nachgeholt werden, schneller laufen kann ein Client damit nicht.
 */
public final class ServerPlayer {
    static final int MAX_CATCH_UP_INPUTS = 15;
    static final int MAX_WAITING_INPUTS = 60;
    /** Darüber wird sofort aufgeholt. */
    static final int MAX_BUFFERED_INPUTS = 10;
    /** So lange muss ein Vorrat ungenutzt bleiben, bis er um eine Eingabe schrumpft. */
    static final int BUFFER_CHECK_TICKS = 60;
    /** 1 % Spielraum, falls die Uhr des Clients etwas schneller geht als die des Servers. */
    static final int CLOCK_DRIFT_TICKS = 100;

    private final int id;
    private final int slot;
    private final String name;
    private final ArrayDeque<Message.Input> waiting = new ArrayDeque<>();
    private PlayerState state;
    private int lastReceivedSequence;
    private int lastProcessedSequence;
    private int allowance;
    private int ticks;
    private int smallestBuffer = Integer.MAX_VALUE;

    public ServerPlayer(int id, int slot, String name, PlayerState state) {
        this.id = id;
        this.slot = slot;
        this.name = name;
        this.state = state;
    }

    public int id() {
        return id;
    }

    /** Platz 0 bis 3, bestimmt Farbe und Startpunkt. */
    public int slot() {
        return slot;
    }

    public String name() {
        return name;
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
        ticks++;
        allowance = Math.min(allowance + (ticks % CLOCK_DRIFT_TICKS == 0 ? 2 : 1), MAX_CATCH_UP_INPUTS);
        int due = Math.max(1, waiting.size() - MAX_BUFFERED_INPUTS);
        if (ticks % BUFFER_CHECK_TICKS == 0) {
            if (smallestBuffer != Integer.MAX_VALUE && smallestBuffer > 1) {
                due++;
            }
            smallestBuffer = Integer.MAX_VALUE;
        }
        while (due > 0 && allowance > 0 && !waiting.isEmpty()) {
            Message.Input input = waiting.remove();
            state = movement.step(state, input.buttons());
            lastProcessedSequence = input.sequence();
            allowance--;
            due--;
        }
        smallestBuffer = Math.min(smallestBuffer, waiting.size());
    }
}
