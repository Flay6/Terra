package terra.client.render;

/**
 * Sichtbarer Kartenausschnitt, auf ganze Pixel gerundet. Die Kamera folgt der Figur und bleibt
 * innerhalb der Karte.
 */
public record CameraView(int left, int bottom) {
    public static CameraView follow(int targetX, int targetY, int mapWidth, int mapHeight) {
        return new CameraView(
                axis(targetX, PixelViewport.WIDTH, mapWidth),
                axis(targetY, PixelViewport.HEIGHT, mapHeight));
    }

    /** Für das Kamerawackeln verschoben, der Rand der Karte bleibt außerhalb des Bildes. */
    public CameraView shifted(int dx, int dy, int mapWidth, int mapHeight) {
        return follow(left + dx + PixelViewport.WIDTH / 2, bottom + dy + PixelViewport.HEIGHT / 2, mapWidth, mapHeight);
    }

    private static int axis(int target, int view, int map) {
        if (map <= view) {
            return (map - view) / 2;
        }
        return Math.clamp(target - view / 2, 0, map - view);
    }
}
