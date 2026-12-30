package terra.shared.net;

/** Eine empfangene Nachricht verletzt das Netzwerkformat. */
public final class ProtocolException extends Exception {
    private static final long serialVersionUID = 1L;

    public ProtocolException(String message) {
        super(message);
    }
}
