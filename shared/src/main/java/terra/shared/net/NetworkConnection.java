package terra.shared.net;

import java.net.InetSocketAddress;
import java.util.ArrayDeque;
import java.util.concurrent.TimeUnit;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.EventLoop;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.socket.DatagramChannel;
import io.netty.channel.socket.DatagramPacket;
import io.netty.channel.socket.SocketChannel;
import io.netty.util.concurrent.ScheduledFuture;

/**
 * Verbindung über das Netzwerk: TCP für zuverlässige Nachrichten, UDP für den Rest. Kommt UDP nicht
 * durch, übernimmt TCP; sobald es wieder geht, wird zurückgewechselt. Alles außer den Methoden aus
 * {@link Connection} läuft im Netzwerk-Thread.
 */
final class NetworkConnection extends SimpleChannelInboundHandler<ByteBuf> implements Connection {
    private static final long HEARTBEAT_MILLIS = 250;
    private static final int HEARTBEATS_PER_PING = 4;
    private static final long UDP_SILENCE_NANOS = TimeUnit.MILLISECONDS.toNanos(1500);
    private static final long TIMEOUT_NANOS = TimeUnit.SECONDS.toNanos(10);
    private static final long CLOSE_TIMEOUT_MILLIS = 1000;

    private final EventLoop loop;
    private final Runnable onClosed;
    private final Inbox inbox = new Inbox();
    /** Vor dem Verbindungsaufbau gesendete Nachrichten. */
    private final ArrayDeque<byte[]> pending = new ArrayDeque<>();
    private final boolean clientSide;
    private volatile boolean open = true;
    private volatile Path path = Path.TCP;
    private volatile int pingMillis;

    private SocketChannel tcp;
    private Channel udp;
    private InetSocketAddress udpPeer;
    private long token;
    private ScheduledFuture<?> heartbeat;
    private int heartbeats;
    private long lastReceived;
    private long lastUdpReceived;
    private boolean finished;

    NetworkConnection(EventLoop loop, boolean clientSide, Runnable onClosed) {
        this.loop = loop;
        this.clientSide = clientSide;
        this.onClosed = onClosed;
    }

    @Override
    public void send(byte[] message, Delivery delivery) {
        if (open) {
            loop.execute(() -> write(message, delivery));
        }
    }

    @Override
    public byte[] poll() {
        return inbox.poll();
    }

    @Override
    public boolean isOpen() {
        return open;
    }

    /**
     * Schließt erst die eigene Senderichtung. So kommt die letzte Nachricht an, auch wenn die
     * Gegenseite noch Daten schickt; ein sofortiges Schließen könnte sie verwerfen.
     */
    @Override
    public void close() {
        if (!open) {
            return;
        }
        open = false;
        loop.execute(() -> {
            if (tcp == null || !tcp.isActive()) {
                finish();
                return;
            }
            tcp.writeAndFlush(Unpooled.EMPTY_BUFFER).addListener(done -> tcp.shutdownOutput());
            loop.schedule(this::finish, CLOSE_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS);
        });
    }

    @Override
    public Link link() {
        return new Link(path, pingMillis);
    }

    /** Sitzungsnummer und UDP-Kanal, auf dem Server vor {@link #channelActive} gesetzt. */
    void useUdp(Channel channel, long sessionToken) {
        udp = channel;
        token = sessionToken;
    }

    @Override
    public void channelActive(ChannelHandlerContext context) {
        if (finished) {
            context.close();
            return;
        }
        tcp = (SocketChannel) context.channel();
        lastReceived = System.nanoTime();
        if (!clientSide) {
            tcp.writeAndFlush(frame(Wire.TCP_TOKEN, Long.BYTES).writeLong(token));
        }
        for (byte[] message : pending) {
            write(message, Delivery.RELIABLE);
        }
        pending.clear();
        heartbeat = loop.scheduleAtFixedRate(this::beat, 0, HEARTBEAT_MILLIS, TimeUnit.MILLISECONDS);
    }

    @Override
    protected void channelRead0(ChannelHandlerContext context, ByteBuf frame) {
        lastReceived = System.nanoTime();
        if (!frame.isReadable()) {
            finish();
            return;
        }
        byte kind = frame.readByte();
        switch (kind) {
            case Wire.TCP_RELIABLE -> receive(frame, Delivery.RELIABLE);
            case Wire.TCP_UNRELIABLE -> {
                // Weicht der Client aus, folgt der Server sofort. Umgekehrt entscheidet der Client selbst,
                // sonst würden sich beide beim Umschalten gegenseitig zurückwerfen.
                if (!clientSide) {
                    path = Path.TCP;
                }
                receive(frame, Delivery.UNRELIABLE);
            }
            case Wire.TCP_PING, Wire.TCP_PONG, Wire.TCP_TOKEN -> {
                if (frame.readableBytes() != Long.BYTES || kind == Wire.TCP_TOKEN && (!clientSide || udp != null)) {
                    finish();
                    return;
                }
                receiveControl(kind, frame.readLong());
            }
            default -> finish();
        }
    }

    private void receiveControl(byte kind, long value) {
        switch (kind) {
            case Wire.TCP_PING -> tcp.writeAndFlush(frame(Wire.TCP_PONG, Long.BYTES).writeLong(value));
            case Wire.TCP_PONG -> pingMillis = Math.clamp(
                    TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - value), 0, 60_000);
            default -> token = value;
        }
        if (kind == Wire.TCP_TOKEN) {
            NetworkClient.openUdp(loop, this, tcp.remoteAddress());
        }
    }

    @Override
    public void channelInactive(ChannelHandlerContext context) {
        finish();
    }

    /** Übertragungsfehler und ungültige Rahmen beenden nur diese Verbindung. */
    @Override
    public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {
        finish();
    }

    /** Der eigene UDP-Kanal des Clients ist bereit. */
    void udpOpened(DatagramChannel channel) {
        if (finished) {
            channel.close();
            return;
        }
        udp = channel;
        udpPeer = channel.remoteAddress();
        probe();
    }

    /** Paket mit passender Sitzungsnummer, der Lesezeiger steht hinter ihr. */
    void receiveUdp(ByteBuf packet, InetSocketAddress sender) {
        if (finished || !packet.isReadable()) {
            return;
        }
        // Nur vom selben Rechner wie TCP, damit niemand den Datenstrom auf Dritte umlenken kann.
        if (tcp == null || !sender.getAddress().equals(tcp.remoteAddress().getAddress())) {
            return;
        }
        byte kind = packet.readByte();
        boolean allowed = clientSide ? kind == Wire.UDP_ACK || kind == Wire.UDP_DATA
                : kind == Wire.UDP_PROBE || kind == Wire.UDP_PROBE_READY || kind == Wire.UDP_DATA;
        if (!allowed) {
            return;
        }
        long now = System.nanoTime();
        lastReceived = now;
        if (!clientSide) {
            udpPeer = sender;
        }
        if (kind != Wire.UDP_PROBE) {
            lastUdpReceived = now;
            path = Path.UDP;
        }
        if (kind == Wire.UDP_DATA) {
            receive(packet, Delivery.UNRELIABLE);
        } else if (!clientSide) {
            sendUdp(packet(Wire.UDP_ACK, 0));
        }
    }

    boolean hasToken(long candidate) {
        return token == candidate;
    }

    /** Endgültiges Ende, mehrfacher Aufruf ist erlaubt. */
    void finish() {
        if (finished) {
            return;
        }
        finished = true;
        open = false;
        pending.clear();
        if (heartbeat != null) {
            heartbeat.cancel(false);
        }
        if (tcp != null) {
            tcp.close();
        }
        if (clientSide && udp != null) {
            udp.close();
        }
        onClosed.run();
    }

    private void receive(ByteBuf in, Delivery delivery) {
        if (!open) {
            return;
        }
        int length = in.readableBytes();
        if (length == 0 || length > MessageCodec.MAX_MESSAGE_BYTES
                || !inbox.add(Wire.remainingBytes(in), delivery)) {
            finish();
        }
    }

    private void write(byte[] message, Delivery delivery) {
        if (finished) {
            return;
        }
        if (tcp == null) {
            if (delivery == Delivery.RELIABLE) {
                pending.add(message);
            }
            return;
        }
        if (delivery == Delivery.UNRELIABLE) {
            if (path == Path.UDP) {
                sendUdp(packet(Wire.UDP_DATA, message.length).writeBytes(message));
            } else if (tcp.isWritable()) {
                tcp.writeAndFlush(frame(Wire.TCP_UNRELIABLE, message.length).writeBytes(message));
            }
        } else if (tcp.isWritable()) {
            tcp.writeAndFlush(frame(Wire.TCP_RELIABLE, message.length).writeBytes(message));
        } else {
            // Die Gegenseite nimmt seit Langem nichts mehr ab, der Speicher soll nicht volllaufen.
            finish();
        }
    }

    private void beat() {
        long now = System.nanoTime();
        if (now - lastReceived > TIMEOUT_NANOS) {
            finish();
            return;
        }
        if (path == Path.UDP && now - lastUdpReceived > UDP_SILENCE_NANOS) {
            path = Path.TCP;
        }
        if (clientSide && udp != null) {
            probe();
        }
        if (heartbeats++ % HEARTBEATS_PER_PING == 0 && tcp.isWritable()) {
            tcp.writeAndFlush(frame(Wire.TCP_PING, Long.BYTES).writeLong(now));
        }
    }

    private void probe() {
        sendUdp(packet(path == Path.UDP ? Wire.UDP_PROBE_READY : Wire.UDP_PROBE, 0));
    }

    private void sendUdp(ByteBuf content) {
        udp.writeAndFlush(new DatagramPacket(content, udpPeer));
    }

    private ByteBuf packet(byte kind, int contentBytes) {
        return udp.alloc().buffer(Long.BYTES + 1 + contentBytes).writeLong(token).writeByte(kind);
    }

    private ByteBuf frame(byte kind, int contentBytes) {
        return tcp.alloc().buffer(Wire.LENGTH_BYTES + 1 + contentBytes).writeShort(1 + contentBytes).writeByte(kind);
    }
}
