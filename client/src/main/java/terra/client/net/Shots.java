package terra.client.net;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import terra.shared.combat.HitTest;
import terra.shared.data.AttackConfig;
import terra.shared.data.GameData;
import terra.shared.data.ProjectileConfig;
import terra.shared.entity.PlayerState;
import terra.shared.entity.ProjectileState;
import terra.shared.world.TileMap;

/**
 * Geschosse auf dem Bildschirm. Eigene fliegen sofort los, ohne auf den Server zu warten, und verschwinden,
 * sobald sie sichtbar etwas berühren. Ob sie treffen und wie stark, entscheidet trotzdem nur der Server.
 */
public final class Shots {
    /** Geschoss, so wie es jetzt zu zeichnen ist. {@code age} sind Ticks seit dem Schuss. */
    public record Shot(ProjectileConfig config, float x, float y, int aim, float age, boolean hostile) {
    }

    /** Ende eines Geschosses. */
    public record Impact(ProjectileConfig config, float x, float y, boolean hostile) {
    }

    private static final class Flight {
        private final ProjectileState state;
        private final ProjectileConfig config;
        private final boolean own;
        /** So alt war ein fremdes Geschoss, als es hier bekannt wurde. */
        private final float late;
        private boolean confirmed;
        /** Hier schon eingeschlagen, der Server hat das Ende aber noch nicht gemeldet. */
        private boolean spent;

        private Flight(ProjectileState state, ProjectileConfig config, boolean own, float late) {
            this.state = state;
            this.config = config;
            this.own = own;
            this.late = late;
        }

        /** Fremde Geschosse starten sichtbar beim Schützen und holen den Rückstand schnell auf. */
        private float age(double ownSequence, double serverTick) {
            if (own) {
                return (float) Math.max(0, ownSequence - state.sequence());
            }
            float age = (float) Math.max(0, serverTick - state.spawnTick());
            return Math.max(0, age - late * Math.clamp(1 - (age - late) / CATCH_UP_TICKS, 0, 1));
        }

        private float x(float age) {
            return state.xAt(config, age);
        }

        private float y(float age) {
            return state.yAt(config, age);
        }
    }

    private static final float CATCH_UP_TICKS = 12;
    /** Älter entdeckt heißt: Es kam von außerhalb des Bildes herein. */
    private static final float MAX_LATE_TICKS = 30;
    /** So lange darf die Bestätigung eines eigenen Schusses dauern. */
    private static final int CONFIRM_TICKS = 90;

    private final GameData data;
    private final Map<Integer, Flight> confirmed = new HashMap<>();
    private final Map<Integer, Flight> predicted = new HashMap<>();
    private final List<Impact> impacts = new ArrayList<>();

    Shots(GameData data) {
        this.data = data;
    }

    /** Die eigene Figur hat gerade geschossen. */
    void release(AttackConfig attack, PlayerState shooter, int sequence) {
        if (attack.isMelee()) {
            return;
        }
        int type = data.projectileIndex(attack.projectile());
        ProjectileState state = new ProjectileState(type, shooter.x(), shooter.y(), shooter.aim(), 0, 0, sequence);
        predicted.put(sequence, new Flight(state, data.projectiles().get(type), true, 0));
    }

    /** Gleicht mit dem Stand des Servers ab. */
    void update(Map<Integer, ProjectileState> current, int ownSlot, double ownSequence, double serverTick) {
        for (Iterator<Map.Entry<Integer, Flight>> iterator = confirmed.entrySet().iterator(); iterator.hasNext(); ) {
            Map.Entry<Integer, Flight> entry = iterator.next();
            if (!current.containsKey(entry.getKey())) {
                end(entry.getValue(), ownSequence, serverTick);
                predicted.remove(entry.getValue().state.sequence(), entry.getValue());
                iterator.remove();
            }
        }
        current.forEach((id, state) -> {
            if (!confirmed.containsKey(id)) {
                confirmed.put(id, newFlight(state, state.owner() == ownSlot, serverTick));
            }
        });
    }

    private Flight newFlight(ProjectileState state, boolean own, double serverTick) {
        Flight flight = own ? predicted.get(state.sequence()) : null;
        if (flight == null) {
            float late = (float) Math.max(0, serverTick - state.spawnTick());
            flight = new Flight(state, data.projectiles().get(state.type()), own, late > MAX_LATE_TICKS ? 0 : late);
        }
        flight.confirmed = true;
        return flight;
    }

    /** Beendet, was sichtbar etwas berührt. */
    void tick(TileMap map, double ownSequence, double serverTick, PlayerState self, boolean selfProtected,
              List<GameClient.RemoteEnemy> enemies) {
        predicted.values().removeIf(flight -> !flight.confirmed
                && ownSequence - flight.state.sequence() > CONFIRM_TICKS);
        List<Flight> all = new ArrayList<>(confirmed.values());
        predicted.values().stream().filter(flight -> !flight.confirmed).forEach(all::add);
        for (Flight flight : all) {
            float age = flight.age(ownSequence, serverTick);
            float x = flight.x(age);
            float y = flight.y(age);
            boolean stopped = age > flight.config.lifeTicks() || map.blocksShotAt(x, y);
            if (flight.state.isHostile()) {
                stopped |= !selfProtected && !self.isDowned() && HitTest.circles(x, y, self.x(), self.y(),
                        flight.config.radius() + data.player().bodyRadius());
            } else if (flight.own && !flight.config.pierces()) {
                stopped |= enemies.stream().anyMatch(enemy -> HitTest.circles(x, y, enemy.state().x(),
                        enemy.state().y(), flight.config.radius()
                                + data.enemies().get(enemy.state().type()).bodyRadius()));
            }
            if (stopped) {
                end(flight, ownSequence, serverTick);
            }
        }
    }

    List<Shot> visible(double ownSequence, double serverTick) {
        List<Shot> result = new ArrayList<>();
        confirmed.values().forEach(flight -> addVisible(result, flight, ownSequence, serverTick));
        predicted.values().stream().filter(flight -> !flight.confirmed)
                .forEach(flight -> addVisible(result, flight, ownSequence, serverTick));
        return result;
    }

    List<Impact> drainImpacts() {
        List<Impact> result = List.copyOf(impacts);
        impacts.clear();
        return result;
    }

    private static void addVisible(List<Shot> result, Flight flight, double ownSequence, double serverTick) {
        if (!flight.spent) {
            float age = flight.age(ownSequence, serverTick);
            result.add(new Shot(flight.config, flight.x(age), flight.y(age), flight.state.aim(), age,
                    flight.state.isHostile()));
        }
    }

    private void end(Flight flight, double ownSequence, double serverTick) {
        if (!flight.spent) {
            flight.spent = true;
            float age = flight.age(ownSequence, serverTick);
            impacts.add(new Impact(flight.config, flight.x(age), flight.y(age), flight.state.isHostile()));
        }
    }
}
