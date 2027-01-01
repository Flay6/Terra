package terra.server.core;

import java.util.ArrayList;
import java.util.List;

import terra.shared.entity.PlayerState;
import terra.shared.net.Connection;
import terra.shared.net.Connection.Delivery;
import terra.shared.net.MemoryConnection;
import terra.shared.net.Message;
import terra.shared.net.MessageCodec;
import terra.shared.net.ProtocolException;

/** Ein Client, der nur das Nötigste versteht. */
final class TestPlayer {
    final Connection connection;
    final TestIdentity identity;
    final List<Message.FromServer> received = new ArrayList<>();
    int visit;
    /** Knoten der Weltkarte oder 0 in der Basis. */
    int node;
    int sequence;
    int buttons;
    int weapon;
    PlayerState state;

    TestPlayer(GameServer server) {
        this(server, TestIdentity.create());
    }

    TestPlayer(GameServer server, TestIdentity identity) {
        this.identity = identity;
        MemoryConnection.Pair pair = MemoryConnection.createPair();
        server.accept(pair.server());
        connection = pair.client();
        send(identity.hello(GameServerTest.DATA, "Anna"));
    }

    void send(Message.FromClient message) {
        connection.send(MessageCodec.encode(message), Delivery.RELIABLE);
    }

    void read() {
        try {
            byte[] bytes;
            while ((bytes = connection.poll()) != null) {
                Message.FromServer message = MessageCodec.decodeFromServer(bytes);
                if (message instanceof Message.Challenge challenge) {
                    send(identity.answer(challenge));
                    continue;
                }
                received.add(message);
                if (message instanceof Message.EnterArea area) {
                    visit = area.visit();
                    node = area.node();
                    state = area.state();
                    sequence = 0;
                }
            }
        } catch (ProtocolException e) {
            throw new AssertionError(e);
        }
    }

    <T> T last(Class<T> type) {
        List<T> all = all(type);
        return all.isEmpty() ? null : all.getLast();
    }

    <T> List<T> all(Class<T> type) {
        return received.stream().filter(type::isInstance).map(type::cast).toList();
    }
}
