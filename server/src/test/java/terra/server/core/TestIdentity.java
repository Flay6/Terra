package terra.server.core;

import java.security.KeyPair;
import java.util.UUID;

import terra.shared.data.GameData;
import terra.shared.net.LoginKey;
import terra.shared.net.Message;
import terra.shared.net.MessageCodec;

/** Kennung und Schlüssel eines Spielers, so wie sie sonst der Client verwaltet. */
record TestIdentity(UUID id, KeyPair keys) {
    static TestIdentity create() {
        return new TestIdentity(UUID.randomUUID(), LoginKey.generate());
    }

    Message.Hello hello(GameData data, String name) {
        return new Message.Hello(MessageCodec.PROTOCOL_VERSION, data.checksum(), name, id,
                LoginKey.encode(keys.getPublic().getEncoded()));
    }

    Message.Login answer(Message.Challenge challenge) {
        return new Message.Login(LoginKey.sign(keys.getPrivate(), id, challenge.nonce()));
    }
}
