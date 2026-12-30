package terra.shared.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class FixedTimestepTest {
    @Test
    void ticksDoNotDependOnFrameRate() {
        FixedTimestep slow = new FixedTimestep(100, 1000);
        FixedTimestep fast = new FixedTimestep(100, 1000);
        int slowTicks = 0;
        int fastTicks = 0;
        for (int i = 0; i < 10; i++) {
            slowTicks += slow.advance(700);
        }
        for (int i = 0; i < 1000; i++) {
            fastTicks += fast.advance(7);
        }
        assertEquals(70, slowTicks);
        assertEquals(70, fastTicks);
    }

    @Test
    void longPauseIsNotCaughtUp() {
        FixedTimestep timestep = new FixedTimestep(100, 5);
        assertEquals(5, timestep.advance(1_000_000));
        assertEquals(0, timestep.advance(99));
        assertEquals(1, timestep.advance(1));
    }

    @Test
    void alphaIsShareOfCurrentTick() {
        FixedTimestep timestep = new FixedTimestep(100, 5);
        timestep.advance(125);
        assertEquals(0.25f, timestep.alpha());
        assertEquals(75, timestep.nanosUntilNextTick());
    }
}
