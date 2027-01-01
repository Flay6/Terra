package terra.client.ui;

/** Liste mit Einträgen, die sich mit Tastatur und Maus gleich bedienen lässt. */
public interface Menu {
    void move(int step);

    /** Wählt den Eintrag an dieser Höhe (y nach oben, Pixel des internen Bildes) und meldet, ob dort einer steht. */
    boolean selectAt(int y);

    /** Getippter oder eingefügter Text. */
    default void type(String text) {
        // Nur Menüs mit Eingabefeldern nehmen Text an.
    }

    default void backspace() {
        // Siehe type.
    }
}
