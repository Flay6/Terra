package terra.shared.combat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import terra.shared.core.Angles;

class HitTestTest {
    @Test
    void sectorHitsOnlyInFront() {
        assertTrue(HitTest.sector(0, 0, 0, 30, 90, 25, 0, 5));
        assertTrue(HitTest.sector(0, 0, 0, 30, 90, 34, 0, 5));
        assertFalse(HitTest.sector(0, 0, 0, 30, 90, 36, 0, 5));
        assertFalse(HitTest.sector(0, 0, 0, 30, 90, -25, 0, 5));
        assertTrue(HitTest.sector(0, 0, 0, 30, 360, -25, 0, 5));
    }

    /** Der Körper muss den Rand nur streifen: 45 Grad halber Winkel plus knapp 12 Grad Körperbreite. */
    @Test
    void grazingTheEdgeCounts() {
        assertTrue(HitTest.sector(0, 0, 0, 30, 90, point(55, true), point(55, false), 5));
        assertFalse(HitTest.sector(0, 0, 0, 30, 90, point(60, true), point(60, false), 5));
    }

    @Test
    void worksAcrossTheZeroAngle() {
        int aim = Angles.STEPS - 50;
        assertTrue(HitTest.sector(0, 0, aim, 30, 40, 25, 3, 2));
    }

    private static float point(double degrees, boolean x) {
        return (float) (25 * (x ? Math.cos(Math.toRadians(degrees)) : Math.sin(Math.toRadians(degrees))));
    }
}
