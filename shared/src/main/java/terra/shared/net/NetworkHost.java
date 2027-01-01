package terra.shared.net;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.security.SecureRandom;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import io.netty.bootstrap.Bootstrap;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.socket.DatagramPacket;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioDatagramChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;

/** Nimmt Verbindungen über TCP und UDP auf derselben Portnummer an. */
public final class NetworkHost implements AutoCloseable {
    /** Mehr als die Spielerzahl, damit auch ein überzähliger Spieler die Absage „Server voll" bekommt. */
    private static final int MAX_CONNECTIONS = 16;
    private static final long CLOSE_TIMEOUT_NANOS = TimeUnit.MILLISECONDS.toNanos(1500);

    private static final int FREE_PORT_ATTEMPTS = 10;

    private final SecureRandom random = new SecureRandom();
    private final Map<Long, NetworkConnection> connections = new ConcurrentHashMap<>();
    private final EventLoopGroup group = Wire.newGroup("terra-net-server");
    private final Consumer<Connection> onConnection;
    private Channel tcp;
    private Channel udp;

    private NetworkHost(Consumer<Connection> onConnection) {
        this.onConnection = onConnection;
    }

    /**
     * Öffnet den Port, bei 0 einen freien.
     *
     * @param onConnection wird im Netzwerk-Thread für jede neue Verbindung aufgerufen
     * @throws IOException wenn der Port belegt oder nicht erlaubt ist
     */
    public static NetworkHost open(int port, Consumer<Connection> onConnection) throws IOException {
        // Ein für UDP freier Port kann für TCP belegt sein. Bei freier Wahl hilft dann ein neuer Versuch.
        for (int attempt = 1; port == 0 && attempt < FREE_PORT_ATTEMPTS; attempt++) {
            try {
                return bind(port, onConnection);
            } catch (IOException e) {
                // Nächster Versuch mit einem anderen Port.
            }
        }
        return bind(port, onConnection);
    }

    private static NetworkHost bind(int port, Consumer<Connection> onConnection) throws IOException {
        NetworkHost host = new NetworkHost(onConnection);
        try {
            // Erst UDP, damit beim ersten angenommenen Client schon alles bereit ist.
            host.udp = finished(host.udpBootstrap().bind(port));
            host.tcp = finished(host.tcpBootstrap().bind(host.port()));
            return host;
        } catch (IOException e) {
            host.close();
            throw e;
        }
    }

    public int port() {
        return ((InetSocketAddress) udp.localAddress()).getPort();
    }

    /** Wartet kurz, damit Abschiedsnachrichten noch ankommen. */
    @Override
    public void close() {
        if (tcp != null) {
            tcp.close().awaitUninterruptibly();
        }
        connections.values().forEach(NetworkConnection::close);
        long deadline = System.nanoTime() + CLOSE_TIMEOUT_NANOS;
        try {
            while (!connections.isEmpty() && System.nanoTime() < deadline) {
                Thread.sleep(5);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (udp != null) {
            udp.close();
        }
        group.shutdownGracefully(0, 1, TimeUnit.SECONDS);
    }

    private static Channel finished(ChannelFuture binding) throws IOException {
        binding.awaitUninterruptibly();
        if (!binding.isSuccess()) {
            throw new IOException("Port lässt sich nicht öffnen", binding.cause());
        }
        return binding.channel();
    }

    private ServerBootstrap tcpBootstrap() {
        return new ServerBootstrap()
                .group(group)
                .channel(NioServerSocketChannel.class)
                .childOption(ChannelOption.TCP_NODELAY, true)
                .childHandler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel channel) {
                        accept(channel);
                    }
                });
    }

    private void accept(SocketChannel channel) {
        if (connections.size() >= MAX_CONNECTIONS) {
            channel.close();
            return;
        }
        long token;
        do {
            token = random.nextLong();
        } while (connections.containsKey(token));
        long sessionToken = token;
        NetworkConnection connection = new NetworkConnection(channel.eventLoop(), false,
                () -> connections.remove(sessionToken));
        connection.useUdp(udp, sessionToken);
        connections.put(sessionToken, connection);
        Wire.addFrameDecoder(channel.pipeline());
        channel.pipeline().addLast(connection);
        onConnection.accept(connection);
    }

    private Bootstrap udpBootstrap() {
        return new Bootstrap()
                .group(group)
                .channel(NioDatagramChannel.class)
                .handler(new SimpleChannelInboundHandler<DatagramPacket>() {
                    @Override
                    protected void channelRead0(ChannelHandlerContext context, DatagramPacket packet) {
                        if (packet.content().readableBytes() <= Long.BYTES) {
                            return;
                        }
                        NetworkConnection connection = connections.get(packet.content().readLong());
                        if (connection != null) {
                            connection.receiveUdp(packet.content(), packet.sender());
                        }
                    }

                    /** Ein nicht mehr erreichbarer Client darf den gemeinsamen Kanal nicht stören. */
                    @Override
                    public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {
                        System.getLogger(NetworkHost.class.getName())
                                .log(System.Logger.Level.DEBUG, "UDP-Fehler", cause);
                    }
                });
    }
}
