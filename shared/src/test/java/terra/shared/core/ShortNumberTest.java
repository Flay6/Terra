package terra.shared.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ShortNumberTest {
    @Test
    void shortensLargeValues() {
        assertEquals("0", ShortNumber.format(0));
        assertEquals("950", ShortNumber.format(950.4));
        assertEquals("1,0K", ShortNumber.format(999.6));
        assertEquals("1,2K", ShortNumber.format(1234));
        assertEquals("1,0M", ShortNumber.format(999_970));
        assertEquals("3,4M", ShortNumber.format(3_400_000));
        assertEquals("7,5T", ShortNumber.format(7.5e12));
        assertEquals("1,0e+20", ShortNumber.format(1e20));
    }
}
