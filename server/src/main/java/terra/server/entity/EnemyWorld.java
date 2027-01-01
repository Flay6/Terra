package terra.server.entity;

import java.util.List;

import terra.shared.core.SplitMix64;
import terra.shared.world.Pathfinder;
import terra.shared.world.TileMap;

/** Was ein Gegner von der Welt wissen und in ihr tun kann. */
public interface EnemyWorld {
    int currentTick();

    TileMap map();

    Pathfinder pathfinder();

    SplitMix64 random();

    List<ServerPlayer> players();

    /** Schlag in Blickrichtung, trifft alle Spieler in Reichweite. */
    void strike(Enemy enemy);

    /** Schuss in Blickrichtung. */
    void shoot(Enemy enemy);
}
