package terra.server.save;

import java.util.Collection;
import java.util.UUID;

/** Ablage einer geöffneten Welt. Nur der Server-Thread ruft die Methoden auf. */
public interface WorldStorage extends AutoCloseable {
    /** Gespeicherter Charakter oder {@code null}, wenn der Spieler neu ist. */
    CharacterSave loadCharacter(UUID id) throws SaveException;

    /** Speichert im Hintergrund, der Server läuft dabei weiter. */
    void save(WorldSave world, Collection<CharacterSave> characters);

    /** Ergebnis eines inzwischen beendeten Speicherns oder {@code null}. */
    Boolean pollResult();

    /** Wartet, bis alles geschrieben ist, und gibt die Welt frei. */
    @Override
    void close();
}
