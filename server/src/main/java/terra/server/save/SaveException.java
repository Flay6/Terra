package terra.server.save;

/** Ein Spielstand lässt sich nicht öffnen. Die Dateien bleiben dann unverändert liegen. */
public final class SaveException extends Exception {
    private static final long serialVersionUID = 1;

    public enum Problem {
        /** Ein anderes Spiel oder ein Server hat die Welt gerade offen. */
        IN_USE,
        /** Mit einer neueren Version des Spiels gespeichert. */
        NEWER_VERSION,
        /** Weder die Datei noch ihre Sicherung ist lesbar. */
        BROKEN,
        /** Kein Zugriff auf den Ordner. */
        NO_ACCESS
    }

    private final Problem problem;

    public SaveException(Problem problem, String message, Throwable cause) {
        super(message, cause);
        this.problem = problem;
    }

    public Problem problem() {
        return problem;
    }
}
