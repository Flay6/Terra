package terra.shared.dungeon;

public enum RoomType {
    START,
    COMBAT,
    TRAP,
    PUZZLE,
    TREASURE,
    /** Letzter Raum mit dem Ausgang. */
    GOAL,
    /** Zielraum auf jedem 10. Level. */
    BOSS;

    public boolean isGoal() {
        return this == GOAL || this == BOSS;
    }

    public boolean hasEnemies() {
        return this == COMBAT || isGoal();
    }

    /** Die Ausgänge bleiben zu, bis der Raum geschafft ist. */
    public boolean locksExits() {
        return this == COMBAT || this == PUZZLE;
    }
}
