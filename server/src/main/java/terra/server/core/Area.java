package terra.server.core;

import java.util.List;

import terra.server.combat.Battle;
import terra.server.dungeon.DungeonRun;
import terra.server.entity.ServerPlayer;
import terra.shared.data.GameData;
import terra.shared.dungeon.Dungeon;
import terra.shared.dungeon.DungeonGenerator;
import terra.shared.entity.PlayerMovement;
import terra.shared.entity.PlayerState;
import terra.shared.world.TestMapGenerator;
import terra.shared.world.TileMap;

/** Ein Ort mit eigener Karte, eigenen Gegnern und den Spielern, die gerade dort sind. */
final class Area {
    /** Versatz der Startpunkte je Platz in Pixeln, damit niemand im anderen steht. */
    private static final int[][] SPAWN_OFFSETS = {{0, 0}, {24, 0}, {-24, 0}, {0, -24}};

    private final int level;
    private final TileMap map;
    private final int startChecksum;
    private final PlayerMovement movement;
    private final Battle battle;
    /** {@code null} in der Basis. */
    private final DungeonRun run;

    private Area(int level, TileMap map, int startChecksum, PlayerMovement movement, Battle battle, DungeonRun run) {
        this.level = level;
        this.map = map;
        this.startChecksum = startChecksum;
        this.movement = movement;
        this.battle = battle;
        this.run = run;
    }

    static Area base(long worldSeed, GameData data) {
        TileMap map = TestMapGenerator.generate(worldSeed);
        PlayerMovement movement = new PlayerMovement(map, data);
        return new Area(0, map, map.checksum(), movement, new Battle(map, data, movement, worldSeed), null);
    }

    /** Bis zur Weltkarte ist die Nummer des Knotens einfach das Level. */
    static Area dungeon(long worldSeed, int level, GameData data, int players, int tick) {
        Dungeon dungeon = DungeonGenerator.generate(worldSeed, level, level, data.dungeon());
        int checksum = dungeon.map().checksum();
        PlayerMovement movement = new PlayerMovement(dungeon.map(), data);
        long seed = DungeonGenerator.seedOf(worldSeed, level);
        Battle battle = Battle.inDungeon(dungeon.map(), data, movement, seed, level);
        battle.begin(tick, List.of());
        return new Area(level, dungeon.map(), checksum, movement, battle,
                new DungeonRun(dungeon, battle, data, players, seed, tick));
    }

    /** Level des Dungeons oder 0 für die Basis. */
    int level() {
        return level;
    }

    TileMap map() {
        return map;
    }

    /** Prüfsumme der unveränderten Karte, so wie der Client sie erzeugt. */
    int startChecksum() {
        return startChecksum;
    }

    Battle battle() {
        return battle;
    }

    DungeonRun run() {
        return run;
    }

    PlayerState spawn(int slot, int weapon, GameData data) {
        return PlayerState.spawn(map.spawnX() + SPAWN_OFFSETS[slot][0], map.spawnY() + SPAWN_OFFSETS[slot][1],
                data.player()).holding(weapon);
    }

    void tick(int tick, List<ServerPlayer> players) {
        battle.begin(tick, players);
        players.forEach(player -> player.tick(movement, battle::release));
        battle.tick();
        if (run != null) {
            run.tick(tick, players);
        }
    }
}
