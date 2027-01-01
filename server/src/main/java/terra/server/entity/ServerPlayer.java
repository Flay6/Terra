package terra.server.entity;

import java.util.ArrayDeque;

import terra.shared.base.Resources;
import terra.shared.core.GameConstants;
import terra.shared.data.PlayerConfig;
import terra.shared.entity.InputButtons;
import terra.shared.entity.PlayerAction;
import terra.shared.entity.PlayerInput;
import terra.shared.entity.PlayerMovement;
import terra.shared.entity.PlayerState;
import terra.shared.entity.PlayerStats;
import terra.shared.net.Message;

/**
 * Maßgeblicher Zustand eines Spielers. Pro Tick wird normalerweise genau eine Eingabe verrechnet,
 * damit die Figur auch bei schwankendem Ping für die anderen gleichmäßig läuft. Verspätete Eingaben
 * dürfen in kleinem Umfang nachgeholt werden, schneller laufen kann ein Client damit nicht.
 */
public final class ServerPlayer {
    /** Wird aufgerufen, sobald ein Angriff zuschlägt oder schießt. */
    public interface ReleaseListener {
        void released(ServerPlayer player, Message.Input input);
    }

    static final int MAX_CATCH_UP_INPUTS = 15;
    static final int MAX_WAITING_INPUTS = 60;
    /** Darüber wird sofort aufgeholt. */
    static final int MAX_BUFFERED_INPUTS = 10;
    /** So lange muss ein Vorrat ungenutzt bleiben, bis er um eine Eingabe schrumpft. */
    static final int BUFFER_CHECK_TICKS = 60;
    /** 1 % Spielraum, falls die Uhr des Clients etwas schneller geht als die des Servers. */
    static final int CLOCK_DRIFT_TICKS = 100;
    /** Schutz nach dem Aufstehen und am Startpunkt. */
    private static final int RISE_PROTECTION_TICKS = 90;

    private final int id;
    private final int slot;
    private final String name;
    private final ArrayDeque<Message.Input> waiting = new ArrayDeque<>();
    private PlayerState start;
    private PlayerState state;
    private PlayerStats stats;
    private long gold;
    private int potions;
    private int nextPotionTick;
    private boolean interacting;
    /** Seit dem letzten Abruf neu gedrückt. */
    private boolean usePressed;
    private int lastHurtTick;
    private int protectedUntilTick;
    private int downTicks;
    private int reviveTicks;
    private int lastReceivedSequence;
    private int lastProcessedSequence;
    private int allowance;
    private int ticks;
    private int smallestBuffer = Integer.MAX_VALUE;

    public ServerPlayer(int id, int slot, String name, PlayerState state, PlayerStats stats) {
        this.id = id;
        this.slot = slot;
        this.name = name;
        this.start = state;
        this.state = state;
        this.stats = stats;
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

    public PlayerStats stats() {
        return stats;
    }

    public void setStats(PlayerStats newStats) {
        stats = newStats;
    }

    public long gold() {
        return gold;
    }

    public void addGold(long amount) {
        gold = Math.clamp(gold + amount, 0, Resources.MAX);
    }

    public int potions() {
        return potions;
    }

    public void addPotion() {
        potions++;
    }

    /** Übernimmt den gespeicherten Besitz. */
    public void restore(long savedGold, int savedPotions) {
        gold = savedGold;
        potions = savedPotions;
    }

    /** Heilt einen Anteil des vollen Lebens. Unverletzt oder kurz nach dem letzten Trank passiert nichts. */
    public void drinkPotion(double share, int tick, int pauseTicks) {
        if (potions > 0 && !state.isOut() && state.health() < stats.health() && tick >= nextPotionTick) {
            potions--;
            nextPotionTick = tick + pauseTicks;
            state = state.withHealth((float) Math.min(stats.health(), state.health() + share * stats.health()));
        }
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

    /** Neuer Ort: neuer Startpunkt, und die Eingaben beginnen wieder bei 1. */
    public void enter(PlayerState newState) {
        start = newState;
        state = newState;
        waiting.clear();
        lastReceivedSequence = 0;
        lastProcessedSequence = 0;
        smallestBuffer = Integer.MAX_VALUE;
        interacting = false;
        usePressed = false;
        downTicks = 0;
        reviveTicks = 0;
    }

    /** Hat der Spieler seit dem letzten Aufruf die Taste zum Benutzen gedrückt? */
    public boolean takeUse() {
        boolean pressed = usePressed;
        usePressed = false;
        return pressed && !state.isOut();
    }

    /** Füllt Leben, Ausdauer und Mana auf. */
    public void refresh(PlayerConfig config) {
        if (!state.isOut()) {
            state = state.withHealth(stats.health()).withResources(config.stamina(), config.mana());
        }
    }

    /** Nicht rechtzeitig wiederbelebt: nur noch Zuschauer. */
    public void die() {
        state = state.acting(PlayerAction.DEAD, 0, state.aim()).withRevival(0);
    }

    /** Hält der Spieler die Taste zum Helfen gedrückt, ohne etwas anderes zu tun? */
    public boolean isInteracting() {
        return interacting && state.action() == PlayerAction.NONE;
    }

    public boolean isProtected(int tick) {
        return tick < protectedUntilTick;
    }

    /** Zieht Leben ab und meldet, ob der Spieler dadurch kampfunfähig ist. */
    public boolean hurt(double damage, int tick, int protectionTicks) {
        lastHurtTick = tick;
        protectedUntilTick = tick + protectionTicks;
        float rest = (float) Math.max(0, state.health() - damage);
        state = state.withHealth(rest);
        if (rest > 0) {
            return false;
        }
        downTicks = 0;
        reviveTicks = 0;
        state = state.movedTo(state.x(), state.y(), state.facing(), false).acting(PlayerAction.DOWNED, 0, state.aim());
        return true;
    }

    public void healSlowly(int tick, PlayerConfig config) {
        if (state.isOut() || state.health() >= stats.health()
                || tick - lastHurtTick < GameConstants.ticks(config.recovery().healDelaySeconds())) {
            return;
        }
        float healed = state.health() + config.recovery().healPerSecond() * GameConstants.TICK_SECONDS;
        state = state.withHealth(Math.min(stats.health(), healed));
    }

    /**
     * Ein Tick am Boden.
     *
     * @param helped ob gerade jemand hilft, sonst beginnt die Wiederbelebung von vorn
     * @return ob die Zeit zum Wiederbeleben abgelaufen ist
     */
    public boolean tickDown(boolean helped, int tick, PlayerConfig config) {
        PlayerConfig.Recovery recovery = config.recovery();
        downTicks++;
        reviveTicks = helped ? reviveTicks + 1 : 0;
        int needed = GameConstants.ticks(recovery.reviveSeconds());
        if (reviveTicks >= needed) {
            standUp(state.withHealth(stats.health() * recovery.reviveHealth()), tick);
            return false;
        }
        state = state.acting(PlayerAction.DOWNED, downTicks, state.aim()).withRevival(reviveTicks * 100 / needed);
        return downTicks >= GameConstants.ticks(recovery.downSeconds());
    }

    /** Zurück zum Startpunkt, unverletzt und mit der bisherigen Waffe. */
    public void respawn(int tick) {
        standUp(start.holding(state.weapon()).withHealth(stats.health()), tick);
    }

    private void standUp(PlayerState risen, int tick) {
        state = risen.acting(PlayerAction.NONE, 0, risen.aim()).withRevival(0);
        protectedUntilTick = tick + RISE_PROTECTION_TICKS;
        lastHurtTick = tick;
    }

    public void tick(PlayerMovement movement, ReleaseListener listener) {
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
            PlayerInput keys = input.keys();
            state = movement.step(state, keys);
            usePressed |= keys.has(InputButtons.INTERACT) && !interacting;
            interacting = keys.has(InputButtons.INTERACT);
            lastProcessedSequence = input.sequence();
            if (movement.isRelease(state)) {
                listener.released(this, input);
            }
            allowance--;
            due--;
        }
        smallestBuffer = Math.min(smallestBuffer, waiting.size());
    }
}
