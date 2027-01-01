package terra.shared.base;

import java.util.Locale;

/** Rohstoffe im gemeinsamen Lager. Die Reihenfolge ist Teil des Netzwerkformats. */
public enum Resource {
    WOOD,
    STONE,
    ORE,
    /** Kern eines Bosses, nur für die oberen Ausbaustufen. */
    CORE;

    /** Kennung in Spielständen und Texten. */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Kerne gibt es nur bei Bossen, der Händler führt sie nicht. */
    public boolean isTradable() {
        return this != CORE;
    }
}
