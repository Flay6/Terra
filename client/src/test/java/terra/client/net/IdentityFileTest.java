package terra.client.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import terra.shared.net.LoginKey;
import terra.shared.net.Message;

class IdentityFileTest {
    @TempDir
    private Path home;

    @Test
    void identityStaysTheSame() throws IOException {
        Identity first;
        try (IdentityFile file = IdentityFile.open(home.resolve("neu"))) {
            first = file.identity();
        }
        try (IdentityFile file = IdentityFile.open(home.resolve("neu"))) {
            assertEquals(first.id(), file.identity().id());
            assertEquals(first.publicKey(), file.identity().publicKey());
            String nonce = LoginKey.encode(new byte[LoginKey.NONCE_BYTES]);
            Message.Login login = file.identity().answer(new Message.Challenge(nonce));
            assertTrue(LoginKey.verify(first.publicKey(), first.id(), nonce, login.signature()));
        }
    }

    @Test
    void secondWindowGetsItsOwnIdentity() throws IOException {
        try (IdentityFile first = IdentityFile.open(home); IdentityFile second = IdentityFile.open(home)) {
            assertNotEquals(first.identity().id(), second.identity().id());
        }
        try (IdentityFile again = IdentityFile.open(home)) {
            assertTrue(Files.readString(home.resolve("identity.json")).contains(again.identity().id().toString()));
        }
    }

    @Test
    void brokenFileIsReportedAndKept() throws IOException {
        IdentityFile.open(home).close();
        IdentityFile.open(home.resolve("other")).close();
        Path file = home.resolve("identity.json");
        String valid = Files.readString(file);
        String stranger = Files.readString(home.resolve("other/identity.json"));
        String mixed = valid.replaceAll("\"privateKey\": \"[^\"]*\"",
                stranger.replaceAll("(?s).*(\"privateKey\": \"[^\"]*\").*", "$1"));
        assertNotEquals(valid, mixed);
        for (String content : new String[] {"", "{", "{}", "[]", valid.replace("\"version\": 1", "\"version\": 2"),
            mixed}) {
            Files.writeString(file, content);
            assertThrows(IOException.class, () -> IdentityFile.open(home), content);
            assertEquals(content, Files.readString(file));
        }
        // Nach einem Fehler bleibt keine Sperre zurück.
        Files.writeString(file, valid);
        IdentityFile.open(home).close();
    }

    @Test
    void secretKeyNeverShowsUpInText() {
        Identity identity = Identity.create();
        assertFalse(identity.toString().contains(identity.publicKey()));
        assertEquals("Identity[" + identity.id() + "]", identity.toString());
    }
}
