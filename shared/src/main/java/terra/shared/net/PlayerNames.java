package terra.shared.net;

import java.util.Set;
import java.util.regex.Pattern;

/** Regeln für Spielernamen. */
public final class PlayerNames {
    public static final int MAX_LENGTH = 16;
    public static final String DEFAULT = "Spieler";

    /** Buchstaben, Ziffern und . _ - sowie Leerzeichen, die aber nicht am Rand. */
    private static final Pattern VALID =
            Pattern.compile("[\\p{L}\\p{N}._-]([\\p{L}\\p{N} ._-]{0,14}[\\p{L}\\p{N}._-])?");

    private PlayerNames() {
    }

    public static boolean isValid(String name) {
        return name.length() <= MAX_LENGTH && VALID.matcher(name).matches();
    }

    /** Hängt eine Nummer an, falls der Name schon vergeben ist. */
    public static String unique(String wanted, Set<String> taken) {
        String name = wanted;
        for (int number = 2; taken.contains(name); number++) {
            String suffix = "-" + number;
            name = wanted.substring(0, Math.min(wanted.length(), MAX_LENGTH - suffix.length())) + suffix;
        }
        return name;
    }
}
