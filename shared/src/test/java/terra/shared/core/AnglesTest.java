package terra.shared.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AnglesTest {
    @Test
    void everyAngleSurvivesConversion() {
        for (int angle = 0; angle < Angles.STEPS; angle++) {
            assertEquals(angle, Angles.of(Angles.cos(angle), Angles.sin(angle)));
        }
        assertEquals(0, Angles.of(0, 0));
        assertEquals(Angles.STEPS / 4, Angles.of(0, 5));
    }

    @Test
    void distanceTakesShortWay() {
        assertEquals(0, Angles.degreesBetween(7, 7));
        assertEquals(180, Angles.degreesBetween(0, Angles.STEPS / 2));
        assertEquals(Angles.toDegrees(20), Angles.degreesBetween(10, Angles.STEPS - 10));
    }

    @Test
    void rangeIsChecked() {
        assertTrue(Angles.isValid(0) && Angles.isValid(Angles.STEPS - 1));
        assertFalse(Angles.isValid(-1) || Angles.isValid(Angles.STEPS));
    }
}
