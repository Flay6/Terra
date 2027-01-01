package terra.shared.net;

/** Trennungsgründe. Die Reihenfolge ist Teil des Netzwerkformats, neue Werte nur hinten anfügen. */
public enum DisconnectReason {
    WRONG_VERSION,
    INVALID_MESSAGE,
    SERVER_CLOSED,
    SERVER_ERROR,
    SERVER_FULL,
    WRONG_DATA,
    TOO_MANY_MESSAGES,
    LOGIN_TIMEOUT,
    /** Diese Figur spielt schon mit, zum Beispiel aus einem zweiten Fenster. */
    ALREADY_ONLINE,
    /** Der Schlüssel passt nicht zur gespeicherten Figur. */
    WRONG_IDENTITY,
    /** Die gespeicherte Figur ist nicht lesbar. */
    SAVE_BROKEN
}
