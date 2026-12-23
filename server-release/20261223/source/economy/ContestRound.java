package ww.economy;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Main-thread-only, independent of Minecraft for deterministic tests. */
final class ContestRound {
    static final int MIN_ONLINE = 5;
    static final long ROUND_MS = 600_000L;
    static final long INTERVAL_MS = 7_200_000L;
    static final long FIRST_MS = 1_800_000L;
    record Score(UUID account, String name, int points, long reached) {}
    record Result(int competitors, List<Score> winners) {}

    private final Map<UUID, Score> scores = new HashMap<>();
    private long sequence;
    final UUID id = UUID.randomUUID();
    final long endsAt;
    final String objective;
    private boolean closed;

    ContestRound(String objective, long startedAt) {
        this.objective = objective;
        this.endsAt = startedAt + ROUND_MS;
    }

    static boolean canStart(int online, long now, long next) {
        return online >= MIN_ONLINE && now >= next;
    }

    boolean accepts(long now) { return !closed && now < endsAt; }

    void score(UUID account, String name, long now, int points) {
        if (!accepts(now) || points <= 0) return;
        var previous = scores.get(account);
        int score = points + (previous == null ? 0 : previous.points());
        scores.put(account, new Score(account, name, score, sequence++));
    }

    Result finish(long now) {
        if (closed || now < endsAt) return null;
        closed = true;
        var ranked = new ArrayList<>(scores.values());
        ranked.sort(Comparator.comparingInt(Score::points).reversed().thenComparingLong(Score::reached));
        return new Result(ranked.size(), List.copyOf(ranked.subList(0, Math.min(ranked.size(), places(ranked.size())))));
    }

    static int places(int competitors) {
        return competitors >= 12 ? 3 : competitors >= 8 ? 2 : 1;
    }
}
