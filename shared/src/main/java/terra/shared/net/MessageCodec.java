package terra.shared.net;

import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import terra.shared.entity.Direction;
import terra.shared.entity.InputButtons;
import terra.shared.entity.PlayerState;

/** Eigenes Binärformat. Beim Lesen wird jeder Wert geprüft, überzählige Bytes gelten als Fehler. */
public final class MessageCodec {
    public static final int PROTOCOL_VERSION = 2;
    public static final int MAX_MESSAGE_BYTES = 1180;
    public static final int MAX_PLAYERS = 4;
    public static final int MAX_INPUTS = 60;
    private static final int MAX_NAME_BYTES = 64;

    private static final byte HELLO = 1;
    private static final byte INPUTS = 2;
    private static final byte WELCOME = 64;
    private static final byte SNAPSHOT = 65;
    private static final byte DISCONNECT = 66;
    private static final byte PLAYER_JOINED = 67;
    private static final byte PLAYER_LEFT = 68;

    private MessageCodec() {
    }

    public static byte[] encode(Message message) {
        ByteBuffer out = ByteBuffer.allocate(MAX_MESSAGE_BYTES);
        switch (message) {
            case Message.Hello hello -> {
                out.put(HELLO).putInt(hello.protocolVersion()).putInt(hello.dataChecksum());
                writeName(out, hello.name());
            }
            case Message.Inputs inputs -> {
                out.put(INPUTS).putInt(inputs.snapshotTick()).put((byte) inputs.inputs().size());
                out.putInt(inputs.inputs().isEmpty() ? 0 : inputs.inputs().getFirst().sequence());
                inputs.inputs().forEach(input -> out.put((byte) input.buttons()));
            }
            case Message.Welcome welcome -> {
                out.put(WELCOME).putInt(welcome.playerId()).putLong(welcome.worldSeed())
                        .putInt(welcome.mapChecksum());
                writeState(out, welcome.state());
            }
            case Message.PlayerJoined joined -> {
                out.put(PLAYER_JOINED).putInt(joined.playerId()).put((byte) joined.slot());
                writeName(out, joined.name());
            }
            case Message.PlayerLeft left -> out.put(PLAYER_LEFT).putInt(left.playerId());
            case Message.Snapshot snapshot -> {
                out.put(SNAPSHOT).putInt(snapshot.tick()).putInt(snapshot.baseTick())
                        .putInt(snapshot.lastInputSequence()).put((byte) snapshot.changed().size());
                for (Message.PlayerEntry entry : snapshot.changed()) {
                    out.putInt(entry.playerId());
                    writeState(out, entry.state());
                }
                out.put((byte) snapshot.removed().size());
                snapshot.removed().forEach(out::putInt);
            }
            case Message.Disconnect disconnect -> out.put(DISCONNECT).put((byte) disconnect.reason().ordinal());
        }
        return Arrays.copyOf(out.array(), out.position());
    }

    /** Der Übertragungsweg hängt nur vom Nachrichtentyp ab. */
    public static Connection.Delivery deliveryOf(byte[] encoded) {
        return encoded[0] == INPUTS || encoded[0] == SNAPSHOT
                ? Connection.Delivery.UNRELIABLE : Connection.Delivery.RELIABLE;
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
                case HELLO -> readHello(in);
                case INPUTS -> readInputs(in);
                case WELCOME -> new Message.Welcome(in.getInt(), in.getLong(), in.getInt(), readState(in));
                case SNAPSHOT -> readSnapshot(in);
                case PLAYER_JOINED -> readPlayerJoined(in);
                case PLAYER_LEFT -> new Message.PlayerLeft(in.getInt());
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

    /** Andere Versionen dürfen nach der Versionsnummer beliebige Felder haben, sie bekommen eine klare Absage. */
    private static Message.Hello readHello(ByteBuffer in) throws ProtocolException {
        int version = in.getInt();
        if (version != PROTOCOL_VERSION) {
            in.position(in.limit());
            return new Message.Hello(version, 0, "");
        }
        return new Message.Hello(version, in.getInt(), readName(in));
    }

    private static Message.Inputs readInputs(ByteBuffer in) throws ProtocolException {
        int snapshotTick = in.getInt();
        int count = in.get();
        int first = in.getInt();
        if (snapshotTick < 0) {
            throw new ProtocolException("Ungültige Bestätigung: " + snapshotTick);
        }
        if (count < 1 || count > MAX_INPUTS) {
            throw new ProtocolException("Ungültige Zahl an Eingaben: " + count);
        }
        if (first <= 0 || first > Integer.MAX_VALUE - count) {
            throw new ProtocolException("Ungültige Eingabenummer: " + first);
        }
        List<Message.Input> inputs = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int buttons = in.get();
            if (!InputButtons.isValid(buttons)) {
                throw new ProtocolException("Ungültige Tasten: " + buttons);
            }
            inputs.add(new Message.Input(first + i, buttons));
        }
        return new Message.Inputs(snapshotTick, inputs);
    }

    private static Message.PlayerJoined readPlayerJoined(ByteBuffer in) throws ProtocolException {
        int playerId = in.getInt();
        int slot = in.get();
        if (slot < 0 || slot >= MAX_PLAYERS) {
            throw new ProtocolException("Ungültiger Platz: " + slot);
        }
        return new Message.PlayerJoined(playerId, slot, readName(in));
    }

    private static Message.Snapshot readSnapshot(ByteBuffer in) throws ProtocolException {
        int tick = in.getInt();
        int baseTick = in.getInt();
        int lastInputSequence = in.getInt();
        if (baseTick < 0 || baseTick >= tick) {
            throw new ProtocolException("Ungültiger Bezug: " + baseTick + " für Tick " + tick);
        }
        int changedCount = readPlayerCount(in);
        List<Message.PlayerEntry> changed = new ArrayList<>(changedCount);
        for (int i = 0; i < changedCount; i++) {
            changed.add(new Message.PlayerEntry(in.getInt(), readState(in)));
        }
        int removedCount = readPlayerCount(in);
        List<Integer> removed = new ArrayList<>(removedCount);
        for (int i = 0; i < removedCount; i++) {
            removed.add(in.getInt());
        }
        return new Message.Snapshot(tick, baseTick, lastInputSequence, changed, removed);
    }

    private static int readPlayerCount(ByteBuffer in) throws ProtocolException {
        int count = in.get();
        if (count < 0 || count > MAX_PLAYERS) {
            throw new ProtocolException("Ungültige Spielerzahl: " + count);
        }
        return count;
    }

    private static void writeName(ByteBuffer out, String name) {
        byte[] bytes = name.getBytes(StandardCharsets.UTF_8);
        out.put((byte) bytes.length).put(bytes);
    }

    private static String readName(ByteBuffer in) throws ProtocolException {
        int length = in.get();
        if (length < 1 || length > MAX_NAME_BYTES) {
            throw new ProtocolException("Ungültige Namenslänge: " + length);
        }
        byte[] bytes = new byte[length];
        in.get(bytes);
        // Ungültiges UTF-8 wird zu Ersatzzeichen, die im Namen nicht erlaubt sind.
        String name = new String(bytes, StandardCharsets.UTF_8);
        if (!PlayerNames.isValid(name)) {
            throw new ProtocolException("Ungültiger Name");
        }
        return name;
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
