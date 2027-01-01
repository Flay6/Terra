package terra.server.save;

import java.util.Collection;
import java.util.UUID;

/** Welt ohne Dateien, für Tests, Messläufe und Starts ohne gewählte Welt. */
public final class UnsavedWorld implements WorldStorage {
    @Override
    public CharacterSave loadCharacter(UUID id) {
        return null;
    }

    @Override
    public void save(WorldSave world, Collection<CharacterSave> characters) {
        // Hier bleibt absichtlich nichts übrig.
    }

    @Override
    public Boolean pollResult() {
        return null;
    }

    @Override
    public void close() {
        // Nichts geöffnet.
    }
}
