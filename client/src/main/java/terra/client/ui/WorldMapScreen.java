package terra.client.ui;

import java.util.Locale;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Batch;

import terra.client.net.GameClient;
import terra.client.render.MapArt;
import terra.client.render.PixelViewport;
import terra.client.render.SpriteSheet;
import terra.shared.core.SplitMix64;
import terra.shared.data.WorldMapConfig;
import terra.shared.entity.PlayerState;
import terra.shared.world.MapNode;
import terra.shared.world.MapProgress;
import terra.shared.world.MapProgress.Status;
import terra.shared.world.WorldMap;

/** Die Weltkarte: Ziel aussuchen, der Gruppe etwas zeigen und am Portal aufbrechen. */
public final class WorldMapScreen {
    private static final Color SHADE = new Color(0.03f, 0.07f, 0.1f, 0.5f);
    private static final Color PANEL = new Color(0.05f, 0.11f, 0.13f, 1);
    private static final Color PANEL_EDGE = new Color(0.5f, 0.42f, 0.24f, 1);
    private static final Color PATH_SHADOW = new Color(0.05f, 0.1f, 0.12f, 0.75f);
    private static final Color PATH_LOCKED = new Color(0.55f, 0.58f, 0.58f, 1);
    private static final Color PATH_OPEN = new Color(1, 0.97f, 0.84f, 1);
    private static final Color PATH_DONE = new Color(0.97f, 0.76f, 0.29f, 1);
    private static final Color BUTTON = new Color(0.16f, 0.44f, 0.35f, 1);
    private static final Color BUTTON_OFF = new Color(0.17f, 0.21f, 0.23f, 1);
    private static final Color MUTED = new Color(0.66f, 0.72f, 0.72f, 1);
    private static final Color[] PLAYERS = {new Color(1, 0.45f, 0.38f, 1), new Color(0.42f, 0.7f, 1, 1),
        new Color(1, 0.82f, 0.32f, 1), new Color(0.8f, 0.55f, 1, 1)};
    private static final int BUTTON_WIDTH = 150;
    private static final int BUTTON_HEIGHT = 22;
    private static final int BUTTON_LEFT = PixelViewport.WIDTH - BUTTON_WIDTH - 8;
    private static final int BUTTON_BOTTOM = WorldMapView.BOTTOM - BUTTON_HEIGHT - 7;
    private static final int TEXT_LEFT = 10;
    private static final int LINE = 16;
    private static final int PATH_STEP = 6;
    /** Breite, über die das gesperrte Land dunkler wird. */
    private static final int SHADE_WIDTH = 120;
    /** Kantenlänge eines Feldes mit höchstens einem Ding, in Einheiten der Karte. */
    private static final int DECOR_CELL = 45;
    /** Ungefähr ein Ding je so vielen Pixeln im Quadrat, bei jedem Maßstab. */
    private static final double DECOR_AREA = 1900;
    private static final int DECOR_CLEARANCE = 21;
    private static final int[] LABEL_STEPS = {1, 2, 5, 10, 20, 50, 100};

    private final WorldMapConfig config;
    private final MapArt art;
    private GameClient client;
    private WorldMapView view;
    private MapNode hovered;
    private int visit;
    private float health;
    private float time;
    private boolean open;

    public WorldMapScreen(WorldMapConfig config, MapArt art) {
        this.config = config;
        this.art = art;
    }

    public boolean isOpen() {
        return open;
    }

    /** Öffnet die Karte beim nächsten Ziel oder dort, wohin gerade jemand zeigt. Nur in der Basis möglich. */
    public void open(GameClient newClient) {
        if (newClient.dungeon() != null || newClient.prediction().state().isOut()) {
            return;
        }
        client = newClient;
        view = new WorldMapView(client.worldMap(), WorldMapView.start(client.worldMap(), client.mapProgress(),
                client.pings().stream().map(GameClient.MapPing::node).toList()));
        hovered = null;
        visit = client.visit();
        health = client.prediction().state().health();
        open = true;
    }

    public void close() {
        open = false;
    }

    /** Die Karte schließt sich nach einem Ortswechsel und wenn die Figur angegriffen wird. */
    public void update(float delta) {
        time += delta;
        if (!open) {
            return;
        }
        PlayerState self = client.prediction().state();
        if (client.status() != GameClient.Status.PLAYING || client.visit() != visit || self.isOut() || self.health() < health) {
            close();
            return;
        }
        health = self.health();
        view.update(delta);
    }

    public void pan(float pixelsX, float pixelsY) {
        view.pan(pixelsX, pixelsY);
    }

    public void zoom(int step) {
        view.zoom(step);
    }

    public void zoom(int step, int x, int y) {
        view.zoom(step, x, y);
    }

    public void moveSelection(int levels, int lanes) {
        view.moveSelection(levels, lanes);
    }

    /** Springt zurück zum nächsten offenen Ziel. */
    public void showSuggestion() {
        view.select(client.mapProgress().suggestion(client.worldMap()));
        view.showSelected();
    }

    /** Wählt einen Levelbereich für Messungen und Bilder. */
    public void show(int level, int zoomSteps) {
        view.select(client.worldMap().nodes(level).getFirst());
        view.showSelected();
        view.zoom(zoomSteps);
        view.showSelected();
    }

    public void hover(int x, int y) {
        hovered = view.nodeAt(x, y);
    }

    /** Ein Klick wählt aus, ein zweiter auf denselben Knoten bricht auf. */
    public void click(int x, int y) {
        if (isOnButton(x, y)) {
            start();
            return;
        }
        MapNode node = view.nodeAt(x, y);
        if (node == null) {
            return;
        }
        if (node.equals(view.selected())) {
            start();
        } else {
            view.select(node);
        }
    }

    /** Zeigt der Gruppe einen Knoten. */
    public void ping(int x, int y) {
        MapNode node = view.nodeAt(x, y);
        if (node != null) {
            view.select(node);
            client.pingNode(node.id());
        }
    }

    /** Bricht zum gewählten Knoten auf, im Koop fragt der Server vorher alle. */
    public void start() {
        if (obstacle() == null) {
            client.requestDungeon(view.selected().id());
        }
    }

    /** Warum es gerade nicht losgehen kann, oder {@code null}. */
    private String obstacle() {
        if (client.mapProgress().status(client.worldMap(), view.selected()) == Status.LOCKED) {
            return "locked";
        }
        if (client.progress().activeNode() != MapNode.BASE) {
            return "busy";
        }
        if (client.readyCheck().isRunning()) {
            return "vote";
        }
        return client.isAtPortal() ? null : "far";
    }

    private static boolean isOnButton(int x, int y) {
        return x >= BUTTON_LEFT && x < BUTTON_LEFT + BUTTON_WIDTH && y >= BUTTON_BOTTOM
                && y < BUTTON_BOTTOM + BUTTON_HEIGHT;
    }

    public void draw(Overlay overlay, Batch batch, Texts texts) {
        drawLand(batch);
        drawDecor(batch);
        drawLockedShade(overlay, batch);
        drawPaths(overlay, batch);
        drawNodes(overlay, batch, texts);
        drawRuler(overlay, batch, texts);
        drawDescription(overlay, batch, texts);
    }

    private static int artOf(String biome) {
        return Math.max(0, MapArt.BIOMES.indexOf(biome));
    }

    private void drawLand(Batch batch) {
        int originX = view.pixelX(0);
        int originY = view.pixelY(0);
        int left = 0;
        int level = view.firstLevel();
        while (left < PixelViewport.WIDTH) {
            int lastOfBiome = ((level - 1) / config.levelsPerBiome() + 1) * config.levelsPerBiome();
            int right = Math.clamp(view.pixelX((lastOfBiome + 0.5) * WorldMap.LEVEL_SPACING), left,
                    PixelViewport.WIDTH);
            int biome = artOf(config.biome(level));
            art.fillTerrain(batch, biome, left, WorldMapView.BOTTOM, right, WorldMapView.TOP, originX, originY);
            level = lastOfBiome + 1;
            left = right;
        }
        for (int border = (view.firstLevel() - 1) / config.levelsPerBiome(); ; border++) {
            int before = border * config.levelsPerBiome();
            int x = view.pixelX((before + 0.5) * WorldMap.LEVEL_SPACING);
            if (x - MapArt.EDGE_WIDTH >= PixelViewport.WIDTH) {
                return;
            }
            if (before > 0) {
                art.drawEdge(batch, artOf(config.biome(before + 1)), x, WorldMapView.BOTTOM, WorldMapView.TOP, originY);
            }
        }
    }

    /** Streut Bäume, Felsen und anderes nach dem Welt-Seed, von hinten nach vorn. */
    private void drawDecor(Batch batch) {
        double cellPixels = DECOR_CELL * view.scale();
        int share = (int) Math.min(1000, cellPixels * cellPixels / DECOR_AREA * 1000);
        long firstColumn = (long) Math.floor(view.mapX(-20) / DECOR_CELL);
        long lastColumn = (long) Math.floor(view.mapX(PixelViewport.WIDTH + 20) / DECOR_CELL);
        long firstRow = (long) Math.floor(view.mapY(WorldMapView.BOTTOM - 24) / DECOR_CELL);
        for (long row = (long) Math.floor(view.mapY(WorldMapView.TOP) / DECOR_CELL); row >= firstRow; row--) {
            for (long column = firstColumn; column <= lastColumn; column++) {
                long hash = SplitMix64.mix(client.worldSeed() ^ SplitMix64.mix(column * 73_856_093L ^ row << 40));
                if (Long.remainderUnsigned(hash, 1000) >= share) {
                    continue;
                }
                double x = (column + (hash >>> 10 & 255) / 256.0) * DECOR_CELL;
                double y = (row + (hash >>> 18 & 255) / 256.0) * DECOR_CELL;
                int pixelX = view.pixelX(x);
                int pixelY = view.pixelY(y);
                if (isNearNode(x, pixelX, pixelY + 9)) {
                    continue;
                }
                int level = Math.clamp(Math.round(x / WorldMap.LEVEL_SPACING), 1, WorldMap.MAX_LEVEL);
                art.drawStanding(batch, SpriteSheet.MAP_DECOR, (int) (hash >>> 26 & 3), artOf(config.biome(level)),
                        pixelX, pixelY);
            }
        }
    }

    private boolean isNearNode(double x, int pixelX, int pixelY) {
        if (Math.hypot(view.pixelX(0) - pixelX, view.pixelY(0) - pixelY) < DECOR_CLEARANCE + 6) {
            return true;
        }
        int level = (int) Math.round(x / WorldMap.LEVEL_SPACING);
        for (int near = level - 1; near <= level + 1; near++) {
            for (MapNode node : client.worldMap().nodes(near)) {
                if (Math.hypot(view.pixelX(node.x()) - pixelX, view.pixelY(node.y()) - pixelY) < DECOR_CLEARANCE) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Alles hinter dem letzten offenen Level liegt im Schatten. */
    private void drawLockedShade(Overlay overlay, Batch batch) {
        int start = view.pixelX((client.mapProgress().highestOpenLevel() + 0.5) * WorldMap.LEVEL_SPACING);
        int height = WorldMapView.TOP - WorldMapView.BOTTOM;
        Color color = new Color(SHADE);
        for (int x = Math.max(0, start); x < Math.min(PixelViewport.WIDTH, start + SHADE_WIDTH); x++) {
            color.a = SHADE.a * (x - start) / SHADE_WIDTH;
            overlay.fill(batch, x, WorldMapView.BOTTOM, 1, height, color);
        }
        int full = Math.clamp((long) start + SHADE_WIDTH, 0, PixelViewport.WIDTH);
        overlay.fill(batch, full, WorldMapView.BOTTOM, PixelViewport.WIDTH - full, height, SHADE);
    }

    private void drawPaths(Overlay overlay, Batch batch) {
        WorldMap map = client.worldMap();
        MapProgress progress = client.mapProgress();
        if (view.firstLevel() == 1) {
            for (MapNode node : map.nodes(1)) {
                boolean done = progress.status(map, node) == Status.COMPLETED;
                drawPath(overlay, batch, 0, 0, node.x(), node.y(), done ? PATH_DONE : PATH_OPEN);
            }
        }
        for (int level = view.firstLevel(); level <= view.lastLevel(); level++) {
            for (MapNode node : map.nodes(level)) {
                boolean done = progress.status(map, node) == Status.COMPLETED;
                for (int id : node.next()) {
                    MapNode next = map.node(id);
                    boolean nextDone = progress.status(map, next) == Status.COMPLETED;
                    drawPath(overlay, batch, node.x(), node.y(), next.x(), next.y(),
                            done && nextDone ? PATH_DONE : done || nextDone ? PATH_OPEN : PATH_LOCKED);
                }
            }
        }
    }

    /** Gepunkteter Weg, der an beiden Enden waagerecht ausläuft. */
    private void drawPath(Overlay overlay, Batch batch, int fromX, int fromY, int toX, int toY, Color color) {
        int x1 = view.pixelX(fromX);
        int y1 = view.pixelY(fromY);
        int x2 = view.pixelX(toX);
        int y2 = view.pixelY(toY);
        if (x2 < 0 || x1 > PixelViewport.WIDTH) {
            return;
        }
        int dots = Math.max(2, (int) Math.round(Math.hypot(x2 - x1, y2 - y1) / PATH_STEP));
        for (int i = 1; i < dots; i++) {
            float t = (float) i / dots;
            int x = Math.round(x1 + (x2 - x1) * t);
            int y = Math.round(y1 + (y2 - y1) * t * t * (3 - 2 * t));
            overlay.fill(batch, x - 1, y - 2, 3, 3, PATH_SHADOW);
            overlay.fill(batch, x - 1, y - 1, 2, 2, color);
        }
    }

    private void drawNodes(Overlay overlay, Batch batch, Texts texts) {
        WorldMap map = client.worldMap();
        boolean large = view.hasLargeIcons();
        SpriteSheet sheet = large ? SpriteSheet.MAP_NODE : SpriteSheet.MAP_NODE_SMALL;
        int raise = large ? 11 : 5;
        art.drawCentered(batch, SpriteSheet.MAP_BASE, 0, 0, view.pixelX(0), view.pixelY(0));
        for (int level = view.firstLevel(); level <= view.lastLevel(); level++) {
            for (MapNode node : map.nodes(level)) {
                Status status = client.mapProgress().status(map, node);
                int row = switch (status) {
                    case OPEN -> 0;
                    case COMPLETED -> 1;
                    case LOCKED -> 2;
                };
                // Offene Ziele wippen leicht, damit sie sofort auffallen.
                int bounce = status == Status.OPEN && Math.sin(time * 4 + node.lane()) > 0.4 ? 1 : 0;
                art.drawCentered(batch, sheet, node.type().ordinal(), row, view.pixelX(node.x()),
                        view.pixelY(node.y()) + bounce);
            }
        }
        MapNode selected = view.selected();
        art.drawCentered(batch, SpriteSheet.MAP_SELECTION, 0, 0, view.pixelX(selected.x()), view.pixelY(selected.y()));
        MapNode active = map.node(client.progress().activeNode());
        if (active != null) {
            art.drawStanding(batch, SpriteSheet.MAP_FLAG, 0, 0, view.pixelX(active.x()),
                    view.pixelY(active.y()) + raise - 2);
        }
        if (hovered != null && !hovered.equals(selected)) {
            overlay.drawNumber(batch, texts.get("node." + NodeTexts.key(hovered.type())), view.pixelX(hovered.x()),
                    view.pixelY(hovered.y()) + raise + 17, Color.WHITE);
        }
        for (GameClient.MapPing ping : client.pings()) {
            MapNode node = map.node(ping.node());
            int x = view.pixelX(node.x());
            int y = view.pixelY(node.y()) + raise + (int) Math.round(Math.abs(Math.sin(time * 5)) * 5);
            Color color = colorOf(ping.player().slot());
            art.drawTinted(batch, SpriteSheet.MAP_PING, x, y, color);
            overlay.drawNumber(batch, ping.player().name(), x, y + 34, color);
        }
    }

    public static Color colorOf(int slot) {
        return PLAYERS[slot];
    }

    /** Level am oberen Rand und die Namen der Biome unten, oben stünden sie über Markierungen. */
    private void drawRuler(Overlay overlay, Batch batch, Texts texts) {
        overlay.fill(batch, 0, WorldMapView.TOP, PixelViewport.WIDTH, PixelViewport.HEIGHT - WorldMapView.TOP, PANEL);
        overlay.fill(batch, 0, WorldMapView.TOP, PixelViewport.WIDTH, 1, PANEL_EDGE);
        double spacing = WorldMap.LEVEL_SPACING * view.scale();
        int labelWidth = Integer.toString(view.lastLevel()).length() * 8 + 12;
        int step = LABEL_STEPS[0];
        for (int i = 1; i < LABEL_STEPS.length && step * spacing < labelWidth; i++) {
            step = LABEL_STEPS[i];
        }
        int highest = client.mapProgress().highestOpenLevel();
        for (int level = view.firstLevel(); level <= view.lastLevel(); level++) {
            int x = view.pixelX((double) level * WorldMap.LEVEL_SPACING);
            if (level % step == 0) {
                overlay.drawNumber(batch, Integer.toString(level), x, PixelViewport.HEIGHT - 3,
                        config.isBossLevel(level) ? Color.GOLD : level <= highest ? Color.WHITE : MUTED);
            }
            boolean first = level % config.levelsPerBiome() == 1 || level == view.firstLevel();
            if (first) {
                drawBiomeName(overlay, batch, texts, level);
            }
        }
    }

    /** Der Name steht am Anfang des Bioms und bleibt beim Verschieben am Rand hängen. */
    private void drawBiomeName(Overlay overlay, Batch batch, Texts texts, int level) {
        int index = (level - 1) / config.levelsPerBiome();
        int start = view.pixelX((index * config.levelsPerBiome() + 0.5) * WorldMap.LEVEL_SPACING);
        int end = view.pixelX(((index + 1) * config.levelsPerBiome() + 0.5) * WorldMap.LEVEL_SPACING);
        int x = Math.min(Math.max(start, 0) + 8, end - 110);
        overlay.drawText(batch, texts.get("biome." + config.biome(level)), x, WorldMapView.BOTTOM + 16, Color.GOLD);
    }

    private void drawDescription(Overlay overlay, Batch batch, Texts texts) {
        overlay.fill(batch, 0, 0, PixelViewport.WIDTH, WorldMapView.BOTTOM, PANEL);
        overlay.fill(batch, 0, WorldMapView.BOTTOM - 1, PixelViewport.WIDTH, 1, PANEL_EDGE);
        MapNode node = view.selected();
        Status status = client.mapProgress().status(client.worldMap(), node);
        int top = WorldMapView.BOTTOM - 6;
        overlay.drawText(batch, NodeTexts.name(texts, config, node), TEXT_LEFT, top, Color.GOLD);
        overlay.drawText(batch, texts.get("map.status." + status.name().toLowerCase(Locale.ROOT)), TEXT_LEFT,
                top - LINE, Color.WHITE);
        overlay.drawText(batch, texts.get("node." + NodeTexts.key(node.type()) + ".info"), TEXT_LEFT, top - 2 * LINE,
                Color.WHITE);
        overlay.drawText(batch, texts.get("hint.map"), TEXT_LEFT, top - 3 * LINE, MUTED);
        String obstacle = obstacle();
        overlay.fill(batch, BUTTON_LEFT - 1, BUTTON_BOTTOM - 1, BUTTON_WIDTH + 2, BUTTON_HEIGHT + 2, PANEL_EDGE);
        overlay.fill(batch, BUTTON_LEFT, BUTTON_BOTTOM, BUTTON_WIDTH, BUTTON_HEIGHT,
                obstacle == null ? BUTTON : BUTTON_OFF);
        overlay.drawNumber(batch, texts.get(obstacle == null ? "map.start" : "map.start." + obstacle),
                BUTTON_LEFT + BUTTON_WIDTH / 2, BUTTON_BOTTOM + 17, obstacle == null ? Color.WHITE : MUTED);
    }
}
