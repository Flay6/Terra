package terra.server.combat;

import java.util.HashSet;
import java.util.Set;

import terra.server.entity.ServerPlayer;
import terra.shared.data.AttackConfig;
import terra.shared.data.ProjectileConfig;
import terra.shared.entity.ProjectileState;

/** Fliegendes Geschoss. Die Objekte werden wiederverwendet, {@link #launch} setzt jeden Wert neu. */
final class Projectile {
    private final Set<Integer> hitEnemies = new HashSet<>();
    private int id;
    private ProjectileConfig config;
    private ProjectileState state;
    /** {@code null} bei Geschossen von Gegnern. */
    private ServerPlayer shooter;
    private AttackConfig attack;
    private double damage;
    private int lag;
    private int age;

    /** @param lag so viele Ticks in der Vergangenheit hat der Schütze die Gegner gesehen */
    void launch(int newId, ProjectileConfig newConfig, ProjectileState newState, ServerPlayer newShooter,
                AttackConfig newAttack, double newDamage, int newLag) {
        hitEnemies.clear();
        id = newId;
        config = newConfig;
        state = newState;
        shooter = newShooter;
        attack = newAttack;
        damage = newDamage;
        lag = newLag;
        age = 0;
    }

    int id() {
        return id;
    }

    ProjectileConfig config() {
        return config;
    }

    ProjectileState state() {
        return state;
    }

    ServerPlayer shooter() {
        return shooter;
    }

    AttackConfig attack() {
        return attack;
    }

    double damage() {
        return damage;
    }

    int lag() {
        return lag;
    }

    float x() {
        return state.xAt(config, age);
    }

    float y() {
        return state.yAt(config, age);
    }

    /** Fliegt einen Tick weiter und meldet, ob die Flugweite noch reicht. */
    boolean advance() {
        age++;
        return age <= config.lifeTicks();
    }

    /** Liefert {@code false}, wenn dieser Gegner schon getroffen wurde. */
    boolean markHit(int enemyId) {
        return hitEnemies.add(enemyId);
    }
}
