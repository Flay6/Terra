package terra.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import terra.shared.entity.Direction;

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
        trample.press(List.of(new Figure(200, 200, Direction.DOWN, true, 0, "A")), 1);
        assertTrue(trample.bendAt(207, 200, 1) > 1);
        assertTrue(trample.bendAt(193, 200, 1) < -1);
        assertEquals(0, trample.bendAt(260, 200, 1));
        assertEquals(0, trample.bendAt(207, 200, 4));
    }

    @Test
    void trampleAcceptsFiguresAtMapEdge() {
        Trample trample = new Trample(400, 400);
        trample.press(List.of(new Figure(0, 0, Direction.UP, true, 0, "A"),
                new Figure(399, 399, Direction.UP, true, 1, "B")), 0);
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
}
