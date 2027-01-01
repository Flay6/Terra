package terra.shared.core;

import java.util.Locale;

/** Kürzt große Zahlen für die Anzeige: 950, 1,2K, 3,4M. */
public final class ShortNumber {
    private static final String[] UNITS = {"", "K", "M", "B", "T"};

    private ShortNumber() {
    }

    public static String format(double value) {
        int unit = 0;
        double rest = value;
        // 999,95 würde gerundet als 1000,0 erscheinen, deshalb vorher zur nächsten Einheit wechseln.
        while (Math.abs(rest) >= (unit == 0 ? 999.5 : 999.95) && unit < UNITS.length - 1) {
            rest /= 1000;
            unit++;
        }
        if (Math.abs(rest) >= 999.95) {
            return String.format(Locale.GERMAN, "%.1e", value);
        }
        return unit == 0 ? Long.toString(Math.round(rest)) : String.format(Locale.GERMAN, "%.1f%s", rest, UNITS[unit]);
    }
}
