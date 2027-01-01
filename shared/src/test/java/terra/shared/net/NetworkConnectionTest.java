package terra.shared.net;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.DataInputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import terra.shared.net.Connection.Delivery;
import terra.shared.net.Connection.Path;

/** Echte TCP- und UDP-Verbindungen auf diesem Rechner. */
class NetworkConnectionTest {
    private final BlockingQueue<Connection> accepted = new LinkedBlockingQueue<>();
    private NetworkHost host;

    @BeforeEach
    void open() throws IOException {
        host = NetworkHost.open(0, accepted::add);
    }

    @AfterEach
    void close() {
        host.close();
    }

    @Test
    void switchesToUdpAndTransfersBothKinds() throws InterruptedException {
        Connection client = connect();
        client.send(new byte[] {1}, Delivery.RELIABLE);
        Connection server = nextAccepted();
        assertArrayEquals(new byte[] {1}, receive(server));
        await(() -> client.link().path() == Path.UDP && server.link().path() == Path.UDP);
        for (byte i = 0; i < 20; i++) {
            client.send(new byte[] {i}, Delivery.UNRELIABLE);
            assertArrayEquals(new byte[] {i}, receive(server));
            server.send(new byte[] {i, i}, i % 2 == 0 ? Delivery.UNRELIABLE : Delivery.RELIABLE);
            assertArrayEquals(new byte[] {i, i}, receive(client));
        }
        assertEquals(Path.UDP, client.link().path());
    }

    /** Ein Client ohne UDP: Alles muss in beide Richtungen über TCP gehen. */
    @Test
    void worksWithoutUdp() throws IOException, InterruptedException {
        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), host.port())) {
            socket.setSoTimeout(5000);
            DataInputStream in = new DataInputStream(socket.getInputStream());
            Connection server = nextAccepted();
            assertEquals(Wire.TCP_TOKEN, readFrame(in).get());
            socket.getOutputStream().write(new byte[] {0, 2, Wire.TCP_UNRELIABLE, 42});
            assertArrayEquals(new byte[] {42}, receive(server));
            assertEquals(Path.TCP, server.link().path());
            server.send(new byte[] {43}, Delivery.UNRELIABLE);
            ByteBuffer frame;
            do {
                frame = readFrame(in);
            } while (frame.get(0) == Wire.TCP_PING);
            assertEquals(ByteBuffer.wrap(new byte[] {Wire.TCP_UNRELIABLE, 43}), frame);
        }
    }

    @Test
    void lastMessageArrivesAlthoughClientKeepsSending() throws InterruptedException {
        for (int round = 0; round < 20; round++) {
            Connection client = connect();
            Connection server = nextAccepted();
            for (int i = 0; i < 50; i++) {
                client.send(new byte[500], Delivery.RELIABLE);
            }
            server.send(new byte[] {7}, Delivery.RELIABLE);
            server.close();
            assertArrayEquals(new byte[] {7}, receive(client));
            await(() -> !client.isOpen());
        }
    }

    @Test
    void unreachableServerClosesConnection() throws IOException {
        int freePort;
        try (NetworkHost other = NetworkHost.open(0, accepted::add)) {
            freePort = other.port();
        }
        Connection client = NetworkClient.connect(new ServerAddress("127.0.0.1", freePort));
        await(() -> !client.isOpen());
    }

    @Test
    void usedPortIsReported() {
        assertThrows(IOException.class, () -> NetworkHost.open(host.port(), accepted::add));
    }

    @Test
    void oversizedAndUnknownFramesDisconnect() throws IOException, InterruptedException {
        byte[][] attacks = {{(byte) 0xff, (byte) 0xff, 1}, {0, 1, 99}, {0, 0}, {0, 2, Wire.TCP_PING, 1},
            {0, 9, Wire.TCP_TOKEN, 0, 0, 0, 0, 0, 0, 0, 0}, {0, 1, Wire.TCP_RELIABLE}};
        for (byte[] attack : attacks) {
            try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), host.port())) {
                Connection server = nextAccepted();
                socket.getOutputStream().write(attack);
                await(() -> !server.isOpen());
            }
        }
    }

    @Test
    void udpWithoutValidTokenIsIgnored() throws IOException, InterruptedException {
        Connection client = connect();
        Connection server = nextAccepted();
        await(() -> server.link().path() == Path.UDP);
        try (DatagramSocket attacker = new DatagramSocket()) {
            for (int length = 0; length < 40; length++) {
                byte[] garbage = new byte[length];
                attacker.send(new DatagramPacket(garbage, length, InetAddress.getLoopbackAddress(), host.port()));
            }
        }
        client.send(new byte[] {5}, Delivery.UNRELIABLE);
        assertArrayEquals(new byte[] {5}, receive(server));
        assertTrue(server.isOpen());
    }

    @Test
    void closingHostClosesClients() throws InterruptedException {
        Connection client = connect();
        nextAccepted();
        host.close();
        await(() -> !client.isOpen());
        assertFalse(client.isOpen());
    }

    private Connection connect() {
        return NetworkClient.connect(new ServerAddress("127.0.0.1", host.port()));
    }

    private Connection nextAccepted() throws InterruptedException {
        Connection connection = accepted.poll(5, TimeUnit.SECONDS);
        assertTrue(connection != null, "keine Verbindung angekommen");
        return connection;
    }

    private static ByteBuffer readFrame(DataInputStream in) throws IOException {
        byte[] frame = new byte[in.readUnsignedShort()];
        in.readFully(frame);
        return ByteBuffer.wrap(frame);
    }

    private static byte[] receive(Connection connection) {
        byte[][] result = new byte[1][];
        await(() -> (result[0] = connection.poll()) != null);
        return result[0];
    }

    private static void await(BooleanSupplier condition) {
        long deadline = System.nanoTime() + 8_000_000_000L;
        while (!condition.getAsBoolean()) {
            assertTrue(System.nanoTime() < deadline, "Zeit abgelaufen");
            try {
                Thread.sleep(1);
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
