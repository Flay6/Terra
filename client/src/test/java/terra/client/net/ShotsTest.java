package terra.client.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import terra.shared.data.AttackConfig;
import terra.shared.data.GameData;
import terra.shared.entity.PlayerState;
import terra.shared.entity.ProjectileState;
import terra.shared.world.TileMap;
import terra.shared.world.TileType;

class ShotsTest {
    private static final GameData DATA = GameData.load();
    private static final AttackConfig BOW = DATA.weapons().get(1).attack();
    private static final int ARROW = DATA.projectileIndex("arrow");
    private static final int SPORE = DATA.projectileIndex("spore");

    private final TileMap map = meadow();
    private final PlayerState self = PlayerState.spawn(200, 200, DATA.player());
    private final Shots shots = new Shots(DATA);

    @Test
    void ownShotFliesAtOnceAndIsNotDoubledByTheServer() {
        shots.release(BOW, self, 50);
        assertEquals(1, shots.visible(50, 100).size());
        float before = shots.visible(60, 110).getFirst().x();
        shots.update(Map.of(7, new ProjectileState(ARROW, 200, 200, 0, 100, 2, 50)), 2, 60, 110);
        assertEquals(1, shots.visible(60, 110).size());
        assertEquals(before, shots.visible(60, 110).getFirst().x());

        shots.update(Map.of(), 2, 70, 120);
        assertTrue(shots.visible(70, 120).isEmpty());
        assertEquals(1, shots.drainImpacts().size());
        assertTrue(shots.drainImpacts().isEmpty());
    }

    @Test
    void unconfirmedShotDisappears() {
        shots.release(BOW, self, 50);
        tick(50 + 200, 300);
        assertTrue(shots.visible(250, 300).isEmpty());
    }

    /** Ein fremdes Geschoss startet sichtbar beim Schützen und ist kurz darauf dort, wo es trifft. */
    @Test
    void hostileShotCatchesUp() {
        ProjectileState spore = new ProjectileState(SPORE, 400, 400, 0, 100, ProjectileState.ENEMY, 0);
        shots.update(Map.of(1, spore), 0, 0, 110);
        assertEquals(400, shots.visible(0, 110).getFirst().x(), 0.01f);
        float expected = spore.xAt(DATA.projectiles().get(SPORE), 30);
        assertEquals(expected, shots.visible(0, 130).getFirst().x(), 0.01f);
    }

    @Test
    void hostileShotEndsAtOwnFigure() {
        ProjectileState spore = new ProjectileState(SPORE, 150, 200, 0, 100, ProjectileState.ENEMY, 0);
        shots.update(Map.of(1, spore), 0, 0, 100);
        for (int i = 0; i < 60; i++) {
            tick(i, 100 + i);
        }
        assertTrue(shots.visible(60, 160).isEmpty());
        assertEquals(1, shots.drainImpacts().size());
    }

    private void tick(double ownSequence, double serverTick) {
        shots.tick(map, ownSequence, serverTick, self, false, List.of());
    }

    private static TileMap meadow() {
        TileType[] tiles = new TileType[50 * 50];
        Arrays.fill(tiles, TileType.GRASS);
        return new TileMap(50, 50, tiles, 1, 1);
    }
}
