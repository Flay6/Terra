package terra.client.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import terra.client.render.PixelViewport;
import terra.shared.data.GameData;
import terra.shared.world.MapNode;
import terra.shared.world.MapProgress;
import terra.shared.world.WorldMap;

class WorldMapViewTest {
    private final WorldMap map = new WorldMap(42, GameData.load().worldMap());

    @Test
    void everyVisibleNodeCanBeClickedAtEveryZoom() {
        for (int zoom = -2; zoom <= 1; zoom++) {
            WorldMapView view = viewAt(50);
            view.zoom(zoom);
            settle(view);
            int found = 0;
            for (int level = view.firstLevel(); level <= view.lastLevel(); level++) {
                for (MapNode node : map.nodes(level)) {
                    int x = view.pixelX(node.x());
                    int y = view.pixelY(node.y());
                    if (x >= 0 && x < PixelViewport.WIDTH && WorldMapView.isOnMap(y)) {
                        assertEquals(node, view.nodeAt(x, y));
                        found++;
                    }
                }
            }
            assertTrue(found > 20, "Nur " + found + " Knoten im Bild");
        }
    }

    @Test
    void pointUnderTheMouseStaysWhileZooming() {
        WorldMapView view = viewAt(50);
        double before = view.mapX(500);
        view.zoom(1, 500, 200);
        for (int i = 0; i < 120; i++) {
            view.update(1 / 60f);
            assertEquals(before, view.mapX(500), 0.01);
        }
        assertEquals(0.72, view.scale(), 1e-9);
    }

    @Test
    void panningFollowsTheMouseAndStopsAtTheBase() {
        WorldMapView view = viewAt(50);
        int before = view.pixelX(5000);
        view.pan(-40, 0);
        assertEquals(before - 40, view.pixelX(5000), 1);
        view.pan(1e9f, 0);
        int base = view.pixelX(0);
        assertTrue(base > 0 && base < PixelViewport.WIDTH / 2, "Basis bei " + base);
        assertEquals(1, view.firstLevel());
    }

    /** Auch am äußersten Ende rechnet die Ansicht noch genau genug. */
    @Test
    void worksAtTheLastLevel() {
        WorldMapView view = viewAt(WorldMap.MAX_LEVEL);
        view.pan(-1e9f, 0);
        assertEquals(WorldMap.MAX_LEVEL, view.lastLevel());
        MapNode node = map.nodes(WorldMap.MAX_LEVEL).getFirst();
        assertEquals(node, view.nodeAt(view.pixelX(node.x()), view.pixelY(node.y())));
        view.moveSelection(1, 0);
        assertEquals(WorldMap.MAX_LEVEL, view.selected().level());
    }

    @Test
    void arrowKeysFollowThePaths() {
        WorldMapView view = viewAt(1);
        for (int level = 2; level < 40; level++) {
            MapNode before = view.selected();
            view.moveSelection(1, 0);
            assertEquals(level, view.selected().level());
            assertTrue(before.next().contains(view.selected().id()));
        }
        int lane = view.selected().lane();
        view.moveSelection(0, 1);
        view.moveSelection(0, -1);
        view.moveSelection(0, -1);
        assertTrue(view.selected().lane() <= lane);
        view.moveSelection(-1, 0);
        assertEquals(38, view.selected().level());
    }

    @Test
    void clicksOutsideTheMapHitNothing() {
        WorldMapView view = viewAt(50);
        assertNull(view.nodeAt(320, 10));
        assertNull(view.nodeAt(320, PixelViewport.HEIGHT - 2));
    }

    @Test
    void opensAtPingOrNextGoal() {
        MapProgress progress = new MapProgress(1);
        progress.complete(map.nodes(4).getFirst().id());
        assertEquals(5, WorldMapView.start(map, progress, List.of()).level());
        MapNode pinged = map.nodes(33).getLast();
        assertEquals(pinged, WorldMapView.start(map, progress, List.of(map.nodes(2).getFirst().id(), pinged.id())));
    }

    private WorldMapView viewAt(int level) {
        return new WorldMapView(map, map.nodes(level).getFirst());
    }

    private static void settle(WorldMapView view) {
        for (int i = 0; i < 240; i++) {
            view.update(1 / 60f);
        }
    }
}
