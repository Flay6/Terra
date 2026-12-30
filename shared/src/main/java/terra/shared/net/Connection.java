package terra.shared.net;

/**
 * Eine Seite einer Verbindung. Aufrufe blockieren nie. Im Singleplayer steckt dahinter eine
 * Warteschlange im Speicher, ab Meilenstein 2 zusätzlich das Netzwerk.
 */
public interface Connection {
    enum Delivery {
        /** Kommt an und bleibt in Reihenfolge: Anmeldung, Ereignisse. */
        RELIABLE,
        /** Darf verloren gehen: Eingaben, Zustandsupdates. */
        UNRELIABLE
    }

    void send(byte[] message, Delivery delivery);

    /** Nächste empfangene Nachricht oder {@code null}. Liefert auch nach dem Schließen noch den Rest. */
    byte[] poll();

    boolean isOpen();

    void close();
}
