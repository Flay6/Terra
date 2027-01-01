package terra.server.core;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import terra.server.entity.ServerPlayer;
import terra.shared.net.Message;

/** Laufende Bereit-Abfrage: Aufbruch in einen Dungeon oder gemeinsame Rückkehr. */
final class ReadyVote {
    private final int level;
    private final int starterId;
    private final int endTick;
    private final Set<Integer> ready = new HashSet<>();

    /** @param level Level des Dungeons oder 0 für die Rückkehr */
    ReadyVote(int level, int starterId, int endTick) {
        this.level = level;
        this.starterId = starterId;
        this.endTick = endTick;
        ready.add(starterId);
    }

    int level() {
        return level;
    }

    void accept(int playerId) {
        ready.add(playerId);
    }

    boolean isExpired(int tick) {
        return tick >= endTick;
    }

    /** Ausgeschiedene können beim Rückweg nicht mitentscheiden und halten niemanden auf. */
    boolean isUnanimous(List<ServerPlayer> voters) {
        return !voters.isEmpty() && voters.stream().allMatch(this::isReady);
    }

    Message.ReadyCheck message(List<ServerPlayer> voters) {
        int slots = 0;
        for (ServerPlayer voter : voters) {
            slots |= isReady(voter) ? 1 << voter.slot() : 0;
        }
        return new Message.ReadyCheck(level, starterId, endTick, slots);
    }

    private boolean isReady(ServerPlayer voter) {
        return ready.contains(voter.id()) || level == 0 && voter.state().isOut();
    }
}
