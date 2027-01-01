package terra.shared.net;

import java.util.concurrent.ThreadFactory;

import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;

/**
 * Rahmen um die Spielnachrichten.
 * <ul>
 * <li>TCP: Länge (2 Byte), Art (1 Byte), Inhalt</li>
 * <li>UDP: Sitzungsnummer (8 Byte), Art (1 Byte), Inhalt</li>
 * </ul>
 */
final class Wire {
    /** Server teilt die geheime Sitzungsnummer mit, ohne die er keine UDP-Pakete annimmt. */
    static final byte TCP_TOKEN = 0;
    static final byte TCP_RELIABLE = 1;
    /** Ersatzweg, solange UDP nicht durchkommt. */
    static final byte TCP_UNRELIABLE = 2;
    static final byte TCP_PING = 3;
    static final byte TCP_PONG = 4;

    /** Client fragt, ob UDP durchkommt. */
    static final byte UDP_PROBE = 0;
    /** Wie {@link #UDP_PROBE}, der Client hat aber schon Antworten erhalten: beide Richtungen gehen. */
    static final byte UDP_PROBE_READY = 1;
    static final byte UDP_ACK = 2;
    static final byte UDP_DATA = 3;

    static final int LENGTH_BYTES = 2;
    private static final int MAX_FRAME_BYTES = LENGTH_BYTES + 1 + MessageCodec.MAX_MESSAGE_BYTES;

    private Wire() {
    }

    /** Ein einziger Thread je Client oder Host, deshalb braucht der Zustand keine Sperren. */
    static EventLoopGroup newGroup(String threadName) {
        ThreadFactory threads = task -> {
            Thread thread = new Thread(task, threadName);
            thread.setDaemon(true);
            return thread;
        };
        return new MultiThreadIoEventLoopGroup(1, threads, NioIoHandler.newFactory());
    }

    /** Zu lange Pakete führen zu einer Ausnahme und damit zur Trennung. */
    static void addFrameDecoder(ChannelPipeline pipeline) {
        pipeline.addLast(new LengthFieldBasedFrameDecoder(MAX_FRAME_BYTES, 0, LENGTH_BYTES, 0, LENGTH_BYTES));
    }

    static byte[] remainingBytes(ByteBuf in) {
        byte[] bytes = new byte[in.readableBytes()];
        in.readBytes(bytes);
        return bytes;
    }
}
