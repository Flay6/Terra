package terra.server.core;

import java.io.IOException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;

import terra.shared.core.FixedTimestep;
import terra.shared.core.GameConstants;
import terra.shared.data.GameData;
import terra.shared.net.Connection;
import terra.shared.net.DisconnectReason;
import terra.shared.net.MemoryConnection;
import terra.shared.net.NetworkHost;

/**
 * Lässt einen {@link GameServer} mit 60 Ticks/s in einem eigenen Thread laufen: für Singleplayer ohne
 * offenen Port, beim Hosten und als eigener Prozess zusätzlich mit Netzwerk.
 */
public final class LocalServer implements AutoCloseable {
    private static final Logger LOG = System.getLogger(LocalServer.class.getName());
    private static final int MAX_CATCH_UP_TICKS = 10;
    /** Reicht auch für das letzte Speichern auf einer langsamen Platte. */
    private static final long STOP_TIMEOUT_MILLIS = 25_000;

    private final GameServer server;
    private final Thread thread;
    private final NetworkHost network;
    private volatile boolean running = true;

    private LocalServer(GameServer server, NetworkHost network) {
        this.server = server;
        this.network = network;
        this.thread = new Thread(this::run, "terra-server");
        this.thread.setDaemon(true);
    }

    public static LocalServer start(long worldSeed, GameData data, int freeLevel) {
        return start(new GameServer(worldSeed, data, freeLevel));
    }

    public static LocalServer start(GameServer server) {
        LocalServer local = new LocalServer(server, null);
        local.thread.start();
        return local;
    }

    /**
     * Startet den Server mit offenem Port für Mitspieler, bei 0 mit einem freien.
     *
     * @throws IOException wenn der Port belegt oder nicht erlaubt ist
     */
    public static LocalServer host(long worldSeed, GameData data, int freeLevel, int port) throws IOException {
        return host(new GameServer(worldSeed, data, freeLevel), port);
    }

    /** Wie oben. Öffnet der Port nicht, ist die Welt danach wieder geschlossen. */
    public static LocalServer host(GameServer server, int port) throws IOException {
        NetworkHost network;
        try {
            network = NetworkHost.open(port, server::accept);
        } catch (IOException e) {
            server.stop(DisconnectReason.SERVER_ERROR);
            throw e;
        }
        LocalServer local = new LocalServer(server, network);
        local.thread.start();
        return local;
    }

    /** Offener Port oder 0 ohne Netzwerk. */
    public int port() {
        return network == null ? 0 : network.port();
    }

    public boolean isRunning() {
        return thread.isAlive();
    }

    /** Öffnet eine Verbindung im Speicher und liefert die Seite des Clients. */
    public Connection connect() {
        MemoryConnection.Pair pair = MemoryConnection.createPair();
        server.accept(pair.server());
        return pair.client();
    }

    @Override
    public void close() {
        running = false;
        try {
            thread.join(STOP_TIMEOUT_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (thread.isAlive()) {
            LOG.log(Level.WARNING, "Server-Thread wurde nicht rechtzeitig beendet");
        }
    }

    private void run() {
        DisconnectReason reason = DisconnectReason.SERVER_CLOSED;
        try {
            loop();
        } catch (RuntimeException e) {
            LOG.log(Level.ERROR, "Server wurde durch einen Fehler beendet", e);
            reason = DisconnectReason.SERVER_ERROR;
        }
        try {
            server.stop(reason);
        } catch (RuntimeException e) {
            LOG.log(Level.ERROR, "Server ließ sich nicht sauber beenden", e);
        }
        if (network != null) {
            network.close();
        }
    }

    private void loop() {
        FixedTimestep timestep = new FixedTimestep(GameConstants.TICK_NANOS, MAX_CATCH_UP_TICKS);
        long last = System.nanoTime();
        while (running) {
            long now = System.nanoTime();
            int due = timestep.advance(now - last);
            last = now;
            for (int i = 0; i < due; i++) {
                server.tick();
            }
            try {
                // Kurze Schlafzeiten in ganzen Millisekunden sind auch unter Windows genau genug.
                Thread.sleep(Math.max(1, timestep.nanosUntilNextTick() / 1_000_000));
            } catch (InterruptedException e) {
                running = false;
            }
        }
    }
}
