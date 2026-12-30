package terra.shared.net;

import java.io.IOException;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;

/** Findet die eigene Adresse im lokalen Netz, die Mitspieler eintippen müssen. */
public final class LocalAddresses {
    private LocalAddresses() {
    }

    /**
     * Fragt das Betriebssystem, über welche Karte es nach außen senden würde. Dabei wird nichts
     * gesendet, das Ziel ist eine reservierte Beispieladresse. Ohne Netzwerk bleibt 127.0.0.1.
     */
    public static String find() {
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.connect(new InetSocketAddress("192.0.2.1", 9));
            InetAddress address = socket.getLocalAddress();
            if (!address.isAnyLocalAddress()) {
                return address.getHostAddress();
            }
        } catch (IOException | RuntimeException e) {
            // Kein Netzwerk vorhanden.
        }
        return "127.0.0.1";
    }
}
