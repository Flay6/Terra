package terra.shared.net;

/** Adresse eines Servers, wie sie der Spieler eintippt: IP oder Name, dahinter wahlweise der Port. */
public record ServerAddress(String host, int port) {
    public static final int DEFAULT_PORT = 47800;

    /** Versteht {@code 192.168.0.5}, {@code 192.168.0.5:47800}, {@code ::1} und {@code [::1]:47800}. */
    public static ServerAddress parse(String text) {
        String trimmed = text.strip();
        String host = trimmed;
        String port = null;
        int lastColon = trimmed.lastIndexOf(':');
        if (trimmed.startsWith("[")) {
            int end = trimmed.indexOf(']');
            if (end < 0 || end + 1 < trimmed.length() && trimmed.charAt(end + 1) != ':') {
                throw new IllegalArgumentException("Ungültige Adresse: " + text);
            }
            host = trimmed.substring(1, end);
            port = end + 1 < trimmed.length() ? trimmed.substring(end + 2) : null;
        } else if (lastColon >= 0 && trimmed.indexOf(':') == lastColon) {
            host = trimmed.substring(0, lastColon);
            port = trimmed.substring(lastColon + 1);
        }
        if (host.isEmpty() || host.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalArgumentException("Ungültige Adresse: " + text);
        }
        return new ServerAddress(host, port == null ? DEFAULT_PORT : parsePort(port));
    }

    public static int parsePort(String text) {
        try {
            int port = Integer.parseInt(text);
            if (port >= 1 && port <= 65535) {
                return port;
            }
        } catch (NumberFormatException e) {
            // Gleiche Meldung wie bei einer Zahl außerhalb des Bereichs.
        }
        throw new IllegalArgumentException("Port muss zwischen 1 und 65535 liegen: " + text);
    }

    @Override
    public String toString() {
        return (host.contains(":") ? "[" + host + "]" : host) + ":" + port;
    }
}
