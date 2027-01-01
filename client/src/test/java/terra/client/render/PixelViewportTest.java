package terra.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PixelViewportTest {
    @Test
    void usesLargestIntegerScaleAndCenters() {
        assertEquals(new PixelViewport(0, 0, 2), PixelViewport.fit(1280, 720));
        assertEquals(new PixelViewport(0, 0, 3), PixelViewport.fit(1920, 1080));
        assertEquals(new PixelViewport(0, 60, 3), PixelViewport.fit(1920, 1200));
        assertEquals(new PixelViewport(43, 24, 2), PixelViewport.fit(1366, 768));
        assertEquals(1, PixelViewport.fit(300, 200).scale());
    }

    @Test
    void mousePointsToImagePixelDespiteBlackBars() {
        PixelViewport viewport = PixelViewport.fit(1920, 1200);
        assertEquals(0, viewport.imageX(0));
        assertEquals(320, viewport.imageX(960));
        assertEquals(359, Math.floor(viewport.imageY(60, 1200)));
        assertEquals(0, Math.floor(viewport.imageY(1139, 1200)));
    }

    @Test
    void cameraFollowsAndStaysInsideMap() {
        assertEquals(new CameraView(480, 320), CameraView.follow(800, 500, 1536, 1024));
        assertEquals(new CameraView(0, 0), CameraView.follow(10, 10, 1536, 1024));
        assertEquals(new CameraView(896, 664), CameraView.follow(1530, 1020, 1536, 1024));
        assertEquals(new CameraView(-160, -80), CameraView.follow(10, 10, 320, 200));
    }
}
