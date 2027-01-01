package terra.client.net;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.UUID;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import terra.shared.net.LoginKey;

/**
 * Kennung dieses Spielers im Spielordner. Sie entsteht beim ersten Start. Ein zweites Fenster auf demselben
 * Rechner bekommt eine eigene, sonst könnten beide nicht in derselben Welt spielen.
 */
public final class IdentityFile implements AutoCloseable {
    private static final int VERSION = 1;
    private static final int MAX_WINDOWS = 8;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private record Content(int version, UUID id, String publicKey, String privateKey) {
    }

    private final FileChannel lock;
    private final Identity identity;

    private IdentityFile(FileChannel lock, Identity identity) {
        this.lock = lock;
        this.identity = identity;
    }

    /**
     * Nimmt die erste Kennung, die kein anderes Fenster benutzt, und hält sie bis {@link #close} fest.
     *
     * @throws IOException wenn der Ordner nicht beschreibbar oder die Datei beschädigt ist. Eine beschädigte
     *                     Datei bleibt liegen, mit ihr hängen alle Charaktere des Spielers zusammen.
     */
    public static IdentityFile open(Path home) throws IOException {
        Files.createDirectories(home);
        for (int number = 1; number <= MAX_WINDOWS; number++) {
            String name = number == 1 ? "identity" : "identity-" + number;
            FileChannel lock = lock(home.resolve(name + ".lock"));
            if (lock == null) {
                continue;
            }
            try {
                return new IdentityFile(lock, readOrCreate(home.resolve(name + ".json")));
            } catch (IOException | RuntimeException e) {
                lock.close();
                throw e;
            }
        }
        throw new IOException("Zu viele Fenster benutzen " + home);
    }

    public Identity identity() {
        return identity;
    }

    @Override
    public void close() {
        try {
            lock.close();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** {@code null}, wenn ein anderes Fenster die Sperre hat. */
    private static FileChannel lock(Path file) throws IOException {
        FileChannel channel = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        FileLock lock = null;
        try {
            lock = channel.tryLock();
        } catch (OverlappingFileLockException e) {
            // Im selben Prozess schon vergeben, zählt wie ein anderes Fenster.
        } finally {
            if (lock == null) {
                channel.close();
            }
        }
        return lock == null ? null : channel;
    }

    private static Identity readOrCreate(Path file) throws IOException {
        if (Files.exists(file)) {
            return read(file);
        }
        Identity identity = Identity.create();
        Content content = new Content(VERSION, identity.id(), identity.publicKey(),
                LoginKey.encode(identity.keys().getPrivate().getEncoded()));
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temporary, GSON.toJson(content));
        try {
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temporary, file);
        }
        return identity;
    }

    private static Identity read(Path file) throws IOException {
        String text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        try {
            Content content = GSON.fromJson(text, Content.class);
            if (content.version() != VERSION) {
                throw new IOException(file + " hat die unbekannte Version " + content.version());
            }
            KeyFactory factory = KeyFactory.getInstance(LoginKey.ALGORITHM);
            KeyPair keys = new KeyPair(
                    factory.generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(content.publicKey()))),
                    factory.generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(content.privateKey()))));
            Identity identity = new Identity(content.id(), keys);
            String nonce = LoginKey.encode(new byte[LoginKey.NONCE_BYTES]);
            if (!LoginKey.verify(content.publicKey(), content.id(), nonce,
                    LoginKey.sign(keys.getPrivate(), content.id(), nonce))) {
                throw new IOException(file + ": Die Schlüssel passen nicht zusammen");
            }
            return identity;
        } catch (GeneralSecurityException | RuntimeException e) {
            throw new IOException(file + " ist beschädigt", e);
        }
    }
}
