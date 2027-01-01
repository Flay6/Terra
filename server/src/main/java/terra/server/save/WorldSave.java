package terra.server.save;

import java.util.List;

import terra.shared.base.BaseState;

/**
 * Gespeicherter Stand einer Welt. Karten und Dungeons entstehen aus dem Seed neu.
 *
 * @param freeLevel bis zu diesem Level sind alle Knoten der Weltkarte von Anfang an offen
 * @param completed Nummern der geschafften Knoten
 * @param clock     Ticks seit Tagesbeginn, damit die Uhrzeit nach dem Laden weiterläuft
 */
public record WorldSave(long seed, int freeLevel, List<Integer> completed, BaseState base, int clock) {
    public WorldSave {
        completed = List.copyOf(completed);
        if (clock < 0) {
            throw new IllegalArgumentException("Ungültige Uhrzeit: " + clock);
        }
    }
}
