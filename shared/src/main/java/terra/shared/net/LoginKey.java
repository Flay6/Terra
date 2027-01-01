package terra.shared.net;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.UUID;

/**
 * Nachweis, dass ein Client zu einer gespeicherten Figur gehört. Der geheime Schlüssel bleibt auf dem Rechner
 * des Spielers, auch ein fremder Server erfährt ihn nie. Schlüssel, Zufallswert und Unterschrift stehen in
 * Base64, übertragen werden die rohen Bytes.
 */
public final class LoginKey {
    public static final String ALGORITHM = "Ed25519";
    public static final int PUBLIC_KEY_BYTES = 44;
    public static final int NONCE_BYTES = 32;
    public static final int SIGNATURE_BYTES = 64;
    /** Trennt diese Unterschrift von jedem anderen denkbaren Zweck des Schlüssels. */
    private static final byte[] PURPOSE = "terra-login".getBytes(StandardCharsets.US_ASCII);

    private LoginKey() {
    }

    public static KeyPair generate() {
        try {
            return KeyPairGenerator.getInstance(ALGORITHM).generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public static String encode(byte[] bytes) {
        return Base64.getEncoder().encodeToString(bytes);
    }

    /** Unterschreibt den Zufallswert des Servers zusammen mit der eigenen Kennung. */
    public static String sign(PrivateKey key, UUID player, String nonce) {
        try {
            Signature signature = Signature.getInstance(ALGORITHM);
            signature.initSign(key);
            signature.update(content(player, nonce));
            return encode(signature.sign());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Falsche Unterschriften und unbrauchbare Schlüssel ergeben beide {@code false}. */
    public static boolean verify(String publicKey, UUID player, String nonce, String signed) {
        try {
            Signature signature = Signature.getInstance(ALGORITHM);
            signature.initVerify(KeyFactory.getInstance(ALGORITHM)
                    .generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(publicKey))));
            signature.update(content(player, nonce));
            return signature.verify(Base64.getDecoder().decode(signed));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return false;
        }
    }

    private static byte[] content(UUID player, String nonce) {
        byte[] random = Base64.getDecoder().decode(nonce);
        return ByteBuffer.allocate(PURPOSE.length + 2 * Long.BYTES + random.length).put(PURPOSE)
                .putLong(player.getMostSignificantBits()).putLong(player.getLeastSignificantBits()).put(random)
                .array();
    }
}
