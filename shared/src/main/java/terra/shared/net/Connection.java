package terra.shared.net;

/**
 * Eine Seite einer Verbindung. Aufrufe blockieren nie. Dahinter steckt eine Warteschlange im
 * Speicher ({@link MemoryConnection}) oder das Netzwerk ({@link NetworkConnection}).
 */
public interface Connection {
    enum Delivery {
        /** Kommt an und bleibt in Reihenfolge: Anmeldung, Ereignisse. */
        RELIABLE,
        /** Darf verloren gehen: Eingaben, Zustandsupdates. */
        UNRELIABLE
    }

    /** Weg der unzuverlässigen Nachrichten. */
    enum Path {
        LOCAL,
        UDP,
        /** UDP kommt nicht durch, alles läuft über TCP. */
        TCP
    }

    /** Angaben zur Verbindungsqualität. */
    record Link(Path path, int pingMillis) {
    }

    void send(byte[] message, Delivery delivery);

    /** Nächste empfangene Nachricht oder {@code null}. Liefert auch nach dem Schließen noch den Rest. */
    byte[] poll();

    boolean isOpen();

    void close();

    Link link();
}
