package terra.client.net;

import java.security.KeyPair;
import java.util.UUID;

import terra.shared.net.LoginKey;
import terra.shared.net.Message;

/**
 * Woran Server einen Spieler wiedererkennen: eine zufällige Kennung und ein Schlüsselpaar. Der geheime
 * Schlüssel verlässt diesen Rechner nie.
 */
public record Identity(UUID id, KeyPair keys) {
    public static Identity create() {
        return new Identity(UUID.randomUUID(), LoginKey.generate());
    }

    public String publicKey() {
        return LoginKey.encode(keys.getPublic().getEncoded());
    }

    Message.Login answer(Message.Challenge challenge) {
        return new Message.Login(LoginKey.sign(keys.getPrivate(), id, challenge.nonce()));
    }

    /** Ohne Schlüssel, damit er nicht versehentlich in einer Ausgabe landet. */
    @Override
    public String toString() {
        return "Identity[" + id + "]";
    }
}
