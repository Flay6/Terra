package terra.shared.net;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

import terra.shared.entity.EnemyState;
import terra.shared.entity.PlayerState;
import terra.shared.entity.ProjectileState;

/** Alles Bewegliche zu einem Server-Tick, so wie ein bestimmter Client es sieht. */
public record WorldState(Map<Integer, PlayerState> players, Map<Integer, EnemyState> enemies,
                         Map<Integer, ProjectileState> projectiles) {
    public static final WorldState EMPTY = new WorldState(Map.of(), Map.of(), Map.of());

    public WorldState {
        players = Collections.unmodifiableMap(new TreeMap<>(players));
        enemies = Collections.unmodifiableMap(new TreeMap<>(enemies));
        projectiles = Collections.unmodifiableMap(new TreeMap<>(projectiles));
    }
}
