package terra.server.combat;

import java.util.ArrayList;
import java.util.List;

import terra.server.entity.Enemy;

/** Gegner, die zusammengehören: Wird einer getroffen, greifen alle an. */
public class EnemyGroup {
    private final List<Enemy> enemies = new ArrayList<>();

    final List<Enemy> enemies() {
        return enemies;
    }

    public final boolean isDefeated() {
        return enemies.isEmpty();
    }

    /** @param pauseTicks so lange bleibt ein Lager auf der Karte leer */
    void remove(Enemy enemy, int tick, int pauseTicks) {
        enemies.remove(enemy);
    }
}
