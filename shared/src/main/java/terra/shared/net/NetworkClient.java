package terra.shared.net;

import java.net.InetSocketAddress;
import java.util.concurrent.TimeUnit;

import io.netty.bootstrap.Bootstrap;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoop;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.socket.DatagramChannel;
import io.netty.channel.socket.DatagramPacket;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioDatagramChannel;
import io.netty.channel.socket.nio.NioSocketChannel;

/** Baut Verbindungen zu einem Server auf. */
public final class NetworkClient {
    private static final int CONNECT_TIMEOUT_MILLIS = 5000;

    private NetworkClient() {
    }

    /**
     * Kehrt sofort zurück. Nachrichten dürfen gleich gesendet werden; ist der Server nicht
     * erreichbar, schließt sich die Verbindung von selbst.
     */
    public static Connection connect(ServerAddress address) {
        EventLoopGroup group = Wire.newGroup("terra-net-client");
        EventLoop loop = group.next();
        NetworkConnection connection = new NetworkConnection(loop, true,
                () -> group.shutdownGracefully(0, 1, TimeUnit.SECONDS));
        ChannelFuture connecting = new Bootstrap()
                .group(loop)
                .channel(NioSocketChannel.class)
                .option(ChannelOption.TCP_NODELAY, true)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, CONNECT_TIMEOUT_MILLIS)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel channel) {
                        Wire.addFrameDecoder(channel.pipeline());
                        channel.pipeline().addLast(connection);
                    }
                })
                .connect(address.host(), address.port());
        connecting.addListener(done -> {
            if (!done.isSuccess()) {
                loop.execute(connection::finish);
            }
        });
        return connection;
    }

    /** Scheitert das, bleibt es bei TCP. */
    static void openUdp(EventLoop loop, NetworkConnection connection, InetSocketAddress server) {
        ChannelFuture opening = new Bootstrap()
                .group(loop)
                .channel(NioDatagramChannel.class)
                .handler(new SimpleChannelInboundHandler<DatagramPacket>() {
                    @Override
                    protected void channelRead0(ChannelHandlerContext context, DatagramPacket packet) {
                        if (packet.content().readableBytes() > Long.BYTES
                                && connection.hasToken(packet.content().readLong())) {
                            connection.receiveUdp(packet.content(), packet.sender());
                        }
                    }

                    /** „Port nicht erreichbar" kommt bei UDP als Ausnahme an, die Proben laufen weiter. */
                    @Override
                    public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {
                        System.getLogger(NetworkClient.class.getName())
                                .log(System.Logger.Level.DEBUG, "UDP-Fehler", cause);
                    }
                })
                .connect(server);
        opening.addListener(done -> {
            if (done.isSuccess()) {
                connection.udpOpened((DatagramChannel) opening.channel());
            }
        });
    }
}
