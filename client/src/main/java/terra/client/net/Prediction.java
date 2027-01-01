package terra.client.net;

import java.util.ArrayDeque;
import java.util.List;

import terra.shared.entity.PlayerInput;
import terra.shared.entity.PlayerMovement;
import terra.shared.entity.PlayerState;
import terra.shared.net.Message;
import terra.shared.net.MessageCodec;

/**
 * Bewegt die eigene Figur sofort und gleicht sie mit dem Server ab. Weicht der Server ab, gilt sein
 * Zustand; unbestätigte Eingaben werden darauf erneut angewendet, der sichtbare Sprung wird geglättet.
 */
public final class Prediction {
    private static final int MAX_UNCONFIRMED = MessageCodec.MAX_INPUTS;
    private static final float SNAP_DISTANCE = 32;
    private static final float OFFSET_DECAY = 0.85f;
    private static final float OFFSET_END = 0.05f;

    private final PlayerMovement movement;
    private final ArrayDeque<Message.Input> unconfirmed = new ArrayDeque<>();
    private PlayerState previous;
    private PlayerState current;
    private float offsetX;
    private float offsetY;
    private int nextSequence = 1;
    private int corrections;

    public Prediction(PlayerMovement movement, PlayerState start) {
        this.movement = movement;
        this.previous = start;
        this.current = start;
    }

    /** Rechnet einen Tick voraus. */
    public void tick(PlayerInput keys) {
        Message.Input input = new Message.Input(nextSequence++, keys);
        if (unconfirmed.size() == MAX_UNCONFIRMED) {
            unconfirmed.remove();
        }
        unconfirmed.add(input);
        previous = current;
        current = movement.step(current, keys);
        offsetX = decay(offsetX);
        offsetY = decay(offsetY);
    }

    /** Eingaben, die der Server noch nicht verrechnet hat, älteste zuerst. */
    public List<Message.Input> unconfirmed() {
        return List.copyOf(unconfirmed);
    }

    public void reconcile(PlayerState confirmed, int lastProcessedSequence) {
        while (!unconfirmed.isEmpty() && unconfirmed.peek().sequence() <= lastProcessedSequence) {
            unconfirmed.remove();
        }
        PlayerState corrected = confirmed;
        for (Message.Input input : unconfirmed) {
            corrected = movement.step(corrected, input.keys());
        }
        float dx = corrected.x() - current.x();
        float dy = corrected.y() - current.y();
        if (dx != 0 || dy != 0) {
            corrections++;
            previous = previous.movedTo(previous.x() + dx, previous.y() + dy,
                    previous.facing(), previous.moving());
            offsetX -= dx;
            offsetY -= dy;
            if (Math.hypot(offsetX, offsetY) > SNAP_DISTANCE) {
                offsetX = 0;
                offsetY = 0;
            }
        }
        current = corrected;
    }

    /** Nummer der letzten Eingabe, 0 vor der ersten. */
    public int lastSequence() {
        return nextSequence - 1;
    }

    public PlayerState state() {
        return current;
    }

    /** Position zum Zeichnen, {@code alpha} ist der Anteil des angefangenen Ticks. */
    public float renderX(float alpha) {
        return previous.x() + (current.x() - previous.x()) * alpha + offsetX;
    }

    public float renderY(float alpha) {
        return previous.y() + (current.y() - previous.y()) * alpha + offsetY;
    }

    /** Zahl der Abweichungen vom Server seit dem Start. Im Singleplayer sollte sie 0 bleiben. */
    public int corrections() {
        return corrections;
    }

    private static float decay(float offset) {
        float next = offset * OFFSET_DECAY;
        return Math.abs(next) < OFFSET_END ? 0 : next;
    }
}
