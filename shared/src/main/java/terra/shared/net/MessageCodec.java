package terra.shared.net;

import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import terra.shared.entity.Direction;
import terra.shared.entity.InputButtons;
import terra.shared.entity.PlayerState;

/** Eigenes Binärformat. Beim Lesen wird jeder Wert geprüft, überzählige Bytes gelten als Fehler. */
public final class MessageCodec {
    public static final int PROTOCOL_VERSION = 1;
    public static final int MAX_MESSAGE_BYTES = 1200;
    public static final int MAX_PLAYERS = 4;

    private static final byte HELLO = 1;
    private static final byte INPUT = 2;
    private static final byte WELCOME = 64;
    private static final byte SNAPSHOT = 65;
    private static final byte DISCONNECT = 66;

    private MessageCodec() {
    }

    public static byte[] encode(Message message) {
        ByteBuffer out = ByteBuffer.allocate(MAX_MESSAGE_BYTES);
        switch (message) {
            case Message.Hello hello -> out.put(HELLO).putInt(hello.protocolVersion());
            case Message.Input input -> out.put(INPUT).putInt(input.sequence()).put((byte) input.buttons());
            case Message.Welcome welcome -> {
                out.put(WELCOME).putInt(welcome.playerId()).putLong(welcome.worldSeed())
                        .putInt(welcome.mapChecksum());
                writeState(out, welcome.state());
            }
            case Message.Snapshot snapshot -> {
                out.put(SNAPSHOT).putInt(snapshot.tick()).putInt(snapshot.lastInputSequence())
                        .put((byte) snapshot.players().size());
                for (Message.PlayerEntry entry : snapshot.players()) {
                    out.putInt(entry.playerId());
                    writeState(out, entry.state());
                }
            }
            case Message.Disconnect disconnect -> out.put(DISCONNECT).put((byte) disconnect.reason().ordinal());
        }
        return Arrays.copyOf(out.array(), out.position());
    }

    /** Liest auf dem Server eine Nachricht eines Clients. */
    public static Message.FromClient decodeFromClient(byte[] bytes) throws ProtocolException {
        if (decode(bytes) instanceof Message.FromClient message) {
            return message;
        }
        throw new ProtocolException("Nachricht darf nur vom Server kommen");
    }

    /** Liest auf dem Client eine Nachricht des Servers. */
    public static Message.FromServer decodeFromServer(byte[] bytes) throws ProtocolException {
        if (decode(bytes) instanceof Message.FromServer message) {
            return message;
        }
        throw new ProtocolException("Nachricht darf nur vom Client kommen");
    }

    private static Message decode(byte[] bytes) throws ProtocolException {
        if (bytes.length == 0 || bytes.length > MAX_MESSAGE_BYTES) {
            throw new ProtocolException("Ungültige Länge: " + bytes.length);
        }
        ByteBuffer in = ByteBuffer.wrap(bytes);
        try {
            byte type = in.get();
            Message message = switch (type) {
                case HELLO -> new Message.Hello(in.getInt());
                case INPUT -> readInput(in);
                case WELCOME -> new Message.Welcome(in.getInt(), in.getLong(), in.getInt(), readState(in));
                case SNAPSHOT -> readSnapshot(in);
                case DISCONNECT -> new Message.Disconnect(readEnum(in, DisconnectReason.values()));
                default -> throw new ProtocolException("Unbekannter Nachrichtentyp: " + type);
            };
            if (in.hasRemaining()) {
                throw new ProtocolException("Überzählige Bytes: " + in.remaining());
            }
            return message;
        } catch (BufferUnderflowException e) {
            throw new ProtocolException("Nachricht ist zu kurz");
        }
    }

    private static Message.Input readInput(ByteBuffer in) throws ProtocolException {
        int sequence = in.getInt();
        int buttons = in.get();
        if (sequence <= 0) {
            throw new ProtocolException("Ungültige Eingabenummer: " + sequence);
        }
        if (!InputButtons.isValid(buttons)) {
            throw new ProtocolException("Ungültige Tasten: " + buttons);
        }
        return new Message.Input(sequence, buttons);
    }

    private static Message.Snapshot readSnapshot(ByteBuffer in) throws ProtocolException {
        int tick = in.getInt();
        int lastInputSequence = in.getInt();
        int count = in.get();
        if (count < 0 || count > MAX_PLAYERS) {
            throw new ProtocolException("Ungültige Spielerzahl: " + count);
        }
        List<Message.PlayerEntry> players = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            players.add(new Message.PlayerEntry(in.getInt(), readState(in)));
        }
        return new Message.Snapshot(tick, lastInputSequence, players);
    }

    private static void writeState(ByteBuffer out, PlayerState state) {
        out.putFloat(state.x()).putFloat(state.y())
                .put((byte) state.facing().ordinal()).put((byte) (state.moving() ? 1 : 0));
    }

    private static PlayerState readState(ByteBuffer in) throws ProtocolException {
        float x = in.getFloat();
        float y = in.getFloat();
        if (!Float.isFinite(x) || !Float.isFinite(y)) {
            throw new ProtocolException("Ungültige Position");
        }
        Direction facing = readEnum(in, Direction.values());
        byte moving = in.get();
        if (moving != 0 && moving != 1) {
            throw new ProtocolException("Ungültiger Wahrheitswert: " + moving);
        }
        return new PlayerState(x, y, facing, moving == 1);
    }

    private static <E> E readEnum(ByteBuffer in, E[] values) throws ProtocolException {
        int index = in.get();
        if (index < 0 || index >= values.length) {
            throw new ProtocolException("Ungültiger Aufzählungswert: " + index);
        }
        return values[index];
    }
}
