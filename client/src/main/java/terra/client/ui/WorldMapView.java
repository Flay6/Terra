package terra.client.ui;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

import terra.client.render.PixelViewport;
import terra.shared.world.MapNode;
import terra.shared.world.MapProgress;
import terra.shared.world.WorldMap;

/** Ausschnitt, Maßstab und Auswahl auf der Weltkarte, ohne Grafik und damit testbar. */
final class WorldMapView {
    /** Platz der Karte im Bild, darüber steht die Levelleiste und darunter die Beschreibung. */
    static final int BOTTOM = 72;
    static final int TOP = PixelViewport.HEIGHT - 18;
    private static final int MIDDLE_X = PixelViewport.WIDTH / 2;
    private static final int MIDDLE_Y = (BOTTOM + TOP) / 2;
    /** Pixel je Level. */
    private static final int[] ZOOMS = {20, 30, 44, 72};
    private static final int START_ZOOM = 2;
    /** Ab diesem Maßstab passen die großen Zeichen nebeneinander. */
    private static final double LARGE_ICONS_FROM = 0.34;
    private static final int LARGE_REACH = 13;
    private static final int SMALL_REACH = 8;
    /** So weit darf die oberste oder unterste Spur vom Rand entfernt sein. */
    private static final int MARGIN = 30;
    private static final int BASE_MARGIN = 60;
    private static final float GLIDE_SPEED = 12;
    private static final int OUTER_LANE = MapNode.LANES / 2 * WorldMap.LANE_SPACING;

    private final WorldMap map;
    private int zoom = START_ZOOM;
    private double scale = targetScale();
    private double centerX;
    private double centerY;
    /** Dorthin gleitet die Mitte von selbst. */
    private double targetX;
    private double targetY;
    /** Bildpunkt und Stelle der Karte, die beim Zoomen unter dem Mauszeiger bleibt. */
    private boolean anchored;
    private int anchorPixelX;
    private int anchorPixelY;
    private double anchorX;
    private double anchorY;
    private MapNode selected;

    WorldMapView(WorldMap map, MapNode start) {
        this.map = map;
        this.selected = start;
        showSelected();
        centerX = targetX;
        centerY = targetY;
    }

    MapNode selected() {
        return selected;
    }

    void select(MapNode node) {
        selected = node;
    }

    boolean hasLargeIcons() {
        return scale >= LARGE_ICONS_FROM;
    }

    /** Pixel je Einheit der Karte. */
    double scale() {
        return scale;
    }

    /** Alle Punkte benutzen denselben gerundeten Ursprung, sonst zittern sie beim Verschieben gegeneinander. */
    int pixelX(double x) {
        return (int) (MIDDLE_X + Math.round(x * scale) - Math.round(centerX * scale));
    }

    int pixelY(double y) {
        return (int) (MIDDLE_Y + Math.round(y * scale) - Math.round(centerY * scale));
    }

    double mapX(int pixelX) {
        return centerX + (pixelX - MIDDLE_X) / scale;
    }

    double mapY(int pixelY) {
        return centerY + (pixelY - MIDDLE_Y) / scale;
    }

    int firstLevel() {
        return Math.max(1, (int) Math.floor(mapX(0) / WorldMap.LEVEL_SPACING) - 1);
    }

    int lastLevel() {
        return Math.min(WorldMap.MAX_LEVEL, (int) Math.ceil(mapX(PixelViewport.WIDTH) / WorldMap.LEVEL_SPACING) + 1);
    }

    static boolean isOnMap(int pixelY) {
        return pixelY >= BOTTOM && pixelY < TOP;
    }

    /** Knoten an dieser Stelle im Bild oder {@code null}. */
    MapNode nodeAt(int pixelX, int pixelY) {
        if (!isOnMap(pixelY)) {
            return null;
        }
        int level = (int) Math.round(mapX(pixelX) / WorldMap.LEVEL_SPACING);
        int reach = hasLargeIcons() ? LARGE_REACH : SMALL_REACH;
        return Stream.of(map.nodes(level - 1), map.nodes(level), map.nodes(level + 1)).flatMap(List::stream)
                .filter(node -> distance(node, pixelX, pixelY) <= reach)
                .min(Comparator.comparingDouble(node -> distance(node, pixelX, pixelY))).orElse(null);
    }

    private double distance(MapNode node, int pixelX, int pixelY) {
        return Math.hypot(pixelX(node.x()) - pixelX, pixelY(node.y()) - pixelY);
    }

    /** Verschiebt den Ausschnitt so, dass die Karte um so viele Pixel mitwandert. */
    void pan(float pixelsX, float pixelsY) {
        anchored = false;
        centerX -= pixelsX / scale;
        centerY -= pixelsY / scale;
        clamp();
        targetX = centerX;
        targetY = centerY;
    }

    /** Ändert den Maßstab um eine Stufe, die Stelle unter dem Zeiger bleibt dabei liegen. */
    void zoom(int step, int pixelX, int pixelY) {
        anchorX = mapX(pixelX);
        anchorY = mapY(pixelY);
        anchorPixelX = pixelX;
        anchorPixelY = pixelY;
        anchored = true;
        zoom = Math.clamp((long) zoom + step, 0, ZOOMS.length - 1);
    }

    /** Ändert den Maßstab um die Bildmitte. */
    void zoom(int step) {
        zoom(step, MIDDLE_X, MIDDLE_Y);
    }

    void showSelected() {
        anchored = false;
        targetX = selected.x();
        targetY = 0;
    }

    /**
     * Wählt einen benachbarten Knoten: {@code levels} 1 und -1 folgen den Wegen, {@code lanes} 1 und -1 wechseln
     * auf demselben Level nach oben und unten.
     */
    void moveSelection(int levels, int lanes) {
        List<MapNode> choices = levels == 0 ? map.nodes(selected.level()) : map.neighbors(selected);
        MapNode old = selected;
        choices.stream().filter(node -> node.level() == old.level() + levels)
                .filter(node -> lanes == 0 || Integer.signum(node.lane() - old.lane()) == lanes)
                .min(Comparator.comparingInt(node -> Math.abs(node.lane() - old.lane())))
                .ifPresent(node -> {
                    selected = node;
                    showSelected();
                });
    }

    void update(float delta) {
        float step = 1 - (float) Math.exp(-GLIDE_SPEED * delta);
        scale += (targetScale() - scale) * step;
        if (Math.abs(targetScale() - scale) < 0.001) {
            scale = targetScale();
        }
        if (anchored) {
            centerX = anchorX - (anchorPixelX - MIDDLE_X) / scale;
            centerY = anchorY - (anchorPixelY - MIDDLE_Y) / scale;
            anchored = scale != targetScale();
            clamp();
            targetX = centerX;
            targetY = centerY;
        } else {
            centerX += (targetX - centerX) * step;
            centerY += (targetY - centerY) * step;
            clamp();
        }
    }

    /** Zurück geht es bis zur Basis, voraus ohne spürbares Ende. */
    private void clamp() {
        double min = (MIDDLE_X - BASE_MARGIN) / scale;
        centerX = Math.clamp(centerX, min, Math.max(min, (double) WorldMap.MAX_LEVEL * WorldMap.LEVEL_SPACING));
        double reach = Math.max(0, OUTER_LANE - ((TOP - BOTTOM) / 2.0 - MARGIN) / scale);
        centerY = Math.clamp(centerY, -reach, reach);
    }

    private double targetScale() {
        return (double) ZOOMS[zoom] / WorldMap.LEVEL_SPACING;
    }

    /** Ausgangspunkt beim Öffnen: ein Knoten, auf den gerade jemand zeigt, sonst das nächste offene Ziel. */
    static MapNode start(WorldMap map, MapProgress progress, List<Integer> pinged) {
        return pinged.isEmpty() ? progress.suggestion(map) : map.node(pinged.getLast());
    }
}
