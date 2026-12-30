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

    private static int axis(int target, int view, int map) {
        if (map <= view) {
            return (map - view) / 2;
        }
        return Math.clamp(target - view / 2, 0, map - view);
    }
}
