package terra.shared.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import terra.shared.core.SplitMix64;
import terra.shared.entity.Direction;
import terra.shared.entity.PlayerState;

class MessageCodecTest {
    private static final PlayerState STATE = new PlayerState(12.5f, -3.25f, Direction.LEFT, true);
    private static final List<Message.FromClient> FROM_CLIENT =
            List.of(new Message.Hello(7), new Message.Input(Integer.MAX_VALUE, 15));
    private static final List<Message.FromServer> FROM_SERVER = List.of(
            new Message.Welcome(3, Long.MIN_VALUE, -5, STATE),
            new Message.Snapshot(9, 8, List.of()),
            new Message.Snapshot(9, 8, Collections.nCopies(4, new Message.PlayerEntry(2, STATE))),
            new Message.Disconnect(DisconnectReason.SERVER_ERROR));

    @Test
    void roundTrip() throws ProtocolException {
        for (Message.FromClient message : FROM_CLIENT) {
            assertEquals(message, MessageCodec.decodeFromClient(MessageCodec.encode(message)));
        }
        for (Message.FromServer message : FROM_SERVER) {
            assertEquals(message, MessageCodec.decodeFromServer(MessageCodec.encode(message)));
        }
    }

    @Test
    void rejectsTruncatedAndExtendedMessages() {
        for (Message.FromClient message : FROM_CLIENT) {
            byte[] bytes = MessageCodec.encode(message);
            for (int length = 0; length < bytes.length; length++) {
                rejectFromClient(Arrays.copyOf(bytes, length));
            }
            rejectFromClient(Arrays.copyOf(bytes, bytes.length + 1));
        }
        for (Message.FromServer message : FROM_SERVER) {
            byte[] bytes = MessageCodec.encode(message);
            for (int length = 0; length < bytes.length; length++) {
                rejectFromServer(Arrays.copyOf(bytes, length));
            }
            rejectFromServer(Arrays.copyOf(bytes, bytes.length + 1));
        }
    }

    @Test
    void rejectsWrongDirection() {
        FROM_SERVER.forEach(message -> rejectFromClient(MessageCodec.encode(message)));
        FROM_CLIENT.forEach(message -> rejectFromServer(MessageCodec.encode(message)));
    }

    @Test
    void rejectsInvalidInputValues() {
        rejectFromClient(MessageCodec.encode(new Message.Input(0, 0)));
        rejectFromClient(MessageCodec.encode(new Message.Input(-1, 0)));
        rejectFromClient(MessageCodec.encode(new Message.Input(1, 16)));
        rejectFromClient(MessageCodec.encode(new Message.Input(1, -1)));
        rejectFromClient(new byte[MessageCodec.MAX_MESSAGE_BYTES + 1]);
        rejectFromClient(new byte[] {99});
    }

    @Test
    void rejectsInvalidServerValues() {
        rejectFromServer(MessageCodec.encode(new Message.Welcome(1, 1, 1,
                new PlayerState(Float.NaN, 0, Direction.UP, false))));
        rejectFromServer(MessageCodec.encode(new Message.Snapshot(1, 1,
                Collections.nCopies(5, new Message.PlayerEntry(1, STATE)))));
        rejectFromServer(new byte[] {66, 100});
    }

    /** Beliebige Bytes dürfen nur eine gültige Nachricht oder eine ProtocolException ergeben. */
    @Test
    void randomBytesNeverCrash() {
        SplitMix64 random = new SplitMix64(99);
        byte[] types = {1, 2, 64, 65, 66};
        int rejected = 0;
        for (int i = 0; i < 50_000; i++) {
            ByteBuffer buffer = ByteBuffer.allocate(48);
            while (buffer.hasRemaining()) {
                buffer.putLong(random.nextLong());
            }
            byte[] bytes = Arrays.copyOf(buffer.array(), random.nextInt(1, 48));
            bytes[0] = types[random.nextInt(types.length)];
            try {
                if (i % 2 == 0) {
                    MessageCodec.decodeFromClient(bytes);
                } else {
                    MessageCodec.decodeFromServer(bytes);
                }
            } catch (ProtocolException e) {
                rejected++;
            }
        }
        assertTrue(rejected > 40_000);
    }

    private static void rejectFromClient(byte[] bytes) {
        assertThrows(ProtocolException.class, () -> MessageCodec.decodeFromClient(bytes));
    }

    private static void rejectFromServer(byte[] bytes) {
        assertThrows(ProtocolException.class, () -> MessageCodec.decodeFromServer(bytes));
    }
}
