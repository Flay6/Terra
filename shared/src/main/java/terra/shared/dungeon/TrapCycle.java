package terra.shared.dungeon;

import terra.shared.data.DungeonConfig;
import terra.shared.world.TileType;

/** Ablauf der Stacheln. Er folgt allein aus dem Server-Tick und muss darum nicht übertragen werden. */
public final class TrapCycle {
    public enum Phase {
        REST,
        WARN,
        ACTIVE
    }

    private TrapCycle() {
    }

    public static Phase phase(DungeonConfig config, TileType type, int tick) {
        int shifted = type == TileType.SPIKES_B ? tick + config.trapCycleTicks() / 2 : tick;
        int left = config.trapCycleTicks() - Math.floorMod(shifted, config.trapCycleTicks());
        if (left <= config.trapActiveTicks()) {
            return Phase.ACTIVE;
        }
        return left <= config.trapActiveTicks() + config.trapWarnTicks() ? Phase.WARN : Phase.REST;
    }
}
