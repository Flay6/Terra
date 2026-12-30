package terra.shared.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SplitMix64Test {
    @Test
    void matchesPublishedReferenceValues() {
        SplitMix64 random = new SplitMix64(1234567);
        assertEquals(6457827717110365317L, random.nextLong());
        assertEquals(3203168211198807973L, random.nextLong());
    }

    @Test
    void valuesStayInRangeAndReachBothEnds() {
        SplitMix64 random = new SplitMix64(5);
        boolean min = false;
        boolean max = false;
        for (int i = 0; i < 1000; i++) {
            int value = random.nextInt(-2, 3);
            assertTrue(value >= -2 && value <= 3);
            min |= value == -2;
            max |= value == 3;
        }
        assertTrue(min && max);
    }

    @Test
    void streamsAreIndependent() {
        assertNotEquals(SplitMix64.stream(1, 1).nextLong(), SplitMix64.stream(1, 2).nextLong());
        assertEquals(SplitMix64.stream(1, 1).nextLong(), SplitMix64.stream(1, 1).nextLong());
    }
}
