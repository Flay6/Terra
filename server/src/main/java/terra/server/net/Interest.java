package terra.server.net;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToDoubleFunction;

import terra.shared.core.GameConstants;
import terra.shared.entity.PlayerState;
import terra.shared.world.TileMap;

/** Was ein Spieler sehen kann. Nur das bekommt sein Client gesendet. */
public final class Interest {
    /** Rand um das Bild, damit nichts erst im sichtbaren Bereich auftaucht. */
    private static final float MARGIN = 64;

    private final float centerX;
    private final float centerY;

    /** Die Kamera bleibt am Kartenrand stehen, dort sieht der Spieler weiter als sonst. */
    public Interest(PlayerState player, TileMap map) {
        centerX = center(player.x(), GameConstants.VIEW_WIDTH / 2f, map.pixelWidth());
        centerY = center(player.y(), GameConstants.VIEW_HEIGHT / 2f, map.pixelHeight());
    }

    public boolean contains(float x, float y) {
        return Math.abs(x - centerX) <= GameConstants.VIEW_WIDTH / 2f + MARGIN
                && Math.abs(y - centerY) <= GameConstants.VIEW_HEIGHT / 2f + MARGIN;
    }

    /** Höchstens {@code limit} sichtbare Dinge, die nächsten zum Spieler zuerst. */
    public static <T> List<T> nearest(List<T> visible, int limit, ToDoubleFunction<T> distance) {
        if (visible.size() <= limit) {
            return visible;
        }
        List<T> sorted = new ArrayList<>(visible);
        sorted.sort(Comparator.comparingDouble(distance));
        return sorted.subList(0, limit);
    }

    private static float center(float position, float half, int mapSize) {
        return mapSize <= 2 * half ? mapSize / 2f : Math.clamp(position, half, mapSize - half);
    }
}
