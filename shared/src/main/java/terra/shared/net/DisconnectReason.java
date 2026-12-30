package terra.shared.net;

/** Trennungsgründe. Die Reihenfolge ist Teil des Netzwerkformats, neue Werte nur hinten anfügen. */
public enum DisconnectReason {
    WRONG_VERSION,
    INVALID_MESSAGE,
    SERVER_CLOSED,
    SERVER_ERROR,
    SERVER_FULL
}
