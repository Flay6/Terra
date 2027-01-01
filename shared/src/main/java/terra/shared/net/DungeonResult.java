package terra.shared.net;

/** Ausgang eines Dungeons. Die Reihenfolge ist Teil des Netzwerkformats. */
public enum DungeonResult {
    COMPLETED,
    /** Die ganze Gruppe wurde besiegt. */
    DEFEATED,
    /** Gemeinsam vorzeitig umgekehrt. */
    ABANDONED
}
