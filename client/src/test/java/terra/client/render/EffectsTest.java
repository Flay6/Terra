package terra.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.badlogic.gdx.graphics.Color;

/** Wind, Gras, Partikel, Sonnenstand und Grafikstufen ohne Grafikkarte. */
class EffectsTest {
    @Test
    void windStaysInRangeAndBlowsInGusts() {
        float strongest = 0;
        float weakest = 1;
        for (int i = 0; i < 5000; i++) {
            float gust = Wind.gust(i * 3.7f % 1500, i * 7.1f % 1000, i * 0.05f);
            float sway = Wind.sway(i, i * 2f, i * 0.05f, gust);
            assertTrue(gust >= 0 && gust <= 1, "Böe " + gust);
            assertTrue(sway > -0.6f && sway < 1.6f, "Ausschlag " + sway);
            strongest = Math.max(strongest, gust);
            weakest = Math.min(weakest, gust);
        }
        assertTrue(strongest > 0.8f && weakest < 0.01f);
    }

    @Test
    void grassBendsAwayFromFigureAndRecovers() {
        Trample trample = new Trample(400, 400);
        trample.press(List.of(figure(200, 200)), 1);
        assertTrue(trample.bendAt(207, 200, 1) > 1);
        assertTrue(trample.bendAt(193, 200, 1) < -1);
        assertEquals(0, trample.bendAt(260, 200, 1));
        assertEquals(0, trample.bendAt(207, 200, 4));
    }

    @Test
    void trampleAcceptsFiguresAtMapEdge() {
        Trample trample = new Trample(400, 400);
        trample.press(List.of(figure(0, 0),
                figure(399, 399)), 0);
        assertTrue(Math.abs(trample.bendAt(-5, -5, 0)) < 10);
    }

    @Test
    void particlesFollowCameraAndTimeOfDay() {
        Particles particles = new Particles(1);
        for (int i = 0; i < 600; i++) {
            CameraView camera = new CameraView(i * 2, 300 - i);
            particles.update(camera, i / 60f, 1 / 60f, 0, true);
            particles.forEachVisible(particle -> {
                assertTrue(Math.abs(particle.x - camera.left() - 320) <= 345 && Math.abs(particle.y
                        - camera.bottom() - 180) <= 205);
                assertFalse(particle.kind == Particles.Kind.FIREFLY);
            });
        }
        Set<Particles.Kind> night = EnumSet.noneOf(Particles.Kind.class);
        particles.update(new CameraView(0, 0), 11, 1 / 60f, 1, true);
        particles.forEachVisible(particle -> night.add(particle.kind));
        assertEquals(EnumSet.of(Particles.Kind.LEAF, Particles.Kind.FIREFLY), night);
    }

    @Test
    void shadowsAlwaysFallTowardsViewer() {
        for (double hour = 0; hour < 24; hour += 0.1) {
            SunDirection sun = SunDirection.at(hour);
            assertTrue(sun.y() <= -0.4f && Math.abs(sun.x()) <= 1.36f, "Um " + hour);
        }
        assertTrue(SunDirection.at(8).x() > 0.5f);
        assertTrue(SunDirection.at(18).x() < -0.5f);
    }

    @Test
    void qualityPresetsEffectsAndEachCanBeToggled() {
        GraphicsSettings settings = new GraphicsSettings(Quality.LOW);
        assertFalse(settings.isOn(Effect.BLOOM));
        for (Effect effect : Effect.values()) {
            boolean before = settings.isOn(effect);
            settings.toggle(effect);
            assertEquals(!before, settings.isOn(effect));
        }
        settings.setQuality(Quality.HIGH);
        for (Effect effect : Effect.values()) {
            assertTrue(settings.isOn(effect));
        }
        assertTrue(Quality.LOW.plantDensity() < Quality.MEDIUM.plantDensity());
    }

    @Test
    void burstsFadeAndNeverGrowBeyondTheirPool() {
        Bursts bursts = new Bursts();
        for (int i = 0; i < 100; i++) {
            bursts.emit(10, 10, Color.WHITE, 60, 100, 0.5f);
        }
        AtomicInteger active = new AtomicInteger();
        bursts.forEachActive(spark -> active.incrementAndGet());
        assertEquals(Bursts.CAPACITY, active.get());
        for (int i = 0; i < 40; i++) {
            bursts.update(1 / 60f);
        }
        bursts.forEachActive(spark -> active.incrementAndGet());
        assertEquals(Bursts.CAPACITY, active.get());
    }

    @Test
    void shakenCameraStaysInsideMap() {
        CameraView corner = CameraView.follow(0, 0, 2000, 1000);
        assertEquals(new CameraView(0, 0), corner.shifted(-3, -3, 2000, 1000));
        assertEquals(new CameraView(103, 98), new CameraView(100, 100).shifted(3, -2, 2000, 1000));
    }

    private static Figure figure(int x, int y) {
        return new Figure(x, y, SpriteSheet.PLAYER_1, 0, 0, 0, 0, null);
    }
}
