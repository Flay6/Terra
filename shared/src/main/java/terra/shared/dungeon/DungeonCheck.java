package terra.shared.dungeon;

import java.util.HashSet;
import java.util.Set;

import terra.shared.world.Pathfinder;
import terra.shared.world.Pathfinder.Tile;
import terra.shared.world.Reachability;
import terra.shared.world.TileMap;
import terra.shared.world.TileType;

/** Prüft, ob ein Dungeon schaffbar ist, indem er ihn mit geschlossenen Toren Raum für Raum durchspielt. */
final class DungeonCheck {
    private DungeonCheck() {
    }

    static boolean isPlayable(Dungeon dungeon) {
        TileMap map = dungeon.map().copy();
        Set<Room> finished = new HashSet<>();
        boolean progress = true;
        boolean[] reached = reach(map);
        while (progress) {
            progress = false;
            for (Room room : dungeon.rooms()) {
                if (!finished.contains(room) && canFinish(room, map, reached)) {
                    finished.add(room);
                    room.gates().forEach(gate -> map.set(gate.x(), gate.y(), TileType.PATH));
                    progress = true;
                }
            }
            reached = reach(map);
        }
        if (finished.size() != dungeon.rooms().size()) {
            return false;
        }
        for (int i = 0; i < reached.length; i++) {
            if (!reached[i] && !map.isSolid(i % map.width(), i / map.width())) {
                return false;
            }
        }
        Tile exit = dungeon.goal().objects().getFirst();
        return !new Pathfinder(map).find(map.spawnTileX(), map.spawnTileY(), exit.x(), exit.y() - 1,
                Integer.MAX_VALUE).isEmpty();
    }

    /** Die Mitte ist erreichbar und alles Benutzbare steht neben einem erreichbaren Tile. */
    private static boolean canFinish(Room room, TileMap map, boolean[] reached) {
        if (!reached[room.centerY() * map.width() + room.centerX()]) {
            return false;
        }
        return room.objects().stream().allMatch(object -> reached[(object.y() - 1) * map.width() + object.x()]);
    }

    private static boolean[] reach(TileMap map) {
        return Reachability.from(map.spawnTileX(), map.spawnTileY(), map.width(), map.height(),
                i -> map.isSolid(i % map.width(), i / map.width()));
    }
}
