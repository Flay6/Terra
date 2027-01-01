package terra.server.save;

import java.util.UUID;

import terra.shared.base.Resources;
import terra.shared.net.PlayerNames;

/**
 * Gespeicherter Charakter eines Spielers in einer Welt.
 *
 * @param publicKey Schlüssel, mit dem sich nur sein Besitzer anmelden kann
 * @param weapon    Kennung der zuletzt getragenen Waffe
 */
public record CharacterSave(UUID id, String publicKey, String name, String weapon, long gold, int potions) {
    public CharacterSave {
        if (id == null || publicKey == null || weapon == null || name == null || !PlayerNames.isValid(name)
                || gold < 0 || gold > Resources.MAX || potions < 0) {
            throw new IllegalArgumentException("Ungültiger Charakter");
        }
    }
}
