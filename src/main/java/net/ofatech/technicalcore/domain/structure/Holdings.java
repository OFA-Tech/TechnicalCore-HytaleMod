package net.ofatech.technicalcore.domain.structure;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.ofatech.technicalcore.domain.line.BlockPos;

/**
 * Which main block holds each place of one grid. Kept in memory only; what survives a restart is the time each main
 * block completed, which it saves itself.
 */
public final class Holdings {

    private static final Comparator<BlockPos> LOWER =
            Comparator.comparingInt(BlockPos::y).thenComparingInt(BlockPos::x).thenComparingInt(BlockPos::z);

    private record Holder(BlockPos main, long since) {}

    private final Map<BlockPos, Holder> holders = new HashMap<>();
    /** The places each main block took, also those an older one has since taken from it. */
    private final Map<BlockPos, Set<BlockPos>> held = new HashMap<>();

    private long highest;
    private long changes;

    /** @param highest the highest time ever given out, so that a clock that moved back gives no earlier one */
    public Holdings(long highest) {
        this.highest = highest;
    }

    public long highest() {
        return highest;
    }

    /** @return a number that rises when a place gets another holder or loses its one */
    public long changes() {
        return changes;
    }

    /** A time that a main block had saved. */
    public void seen(long time) {
        highest = Math.max(highest, time);
    }

    /** @param since when the asker completed, 0 if it is not complete now */
    public boolean taken(BlockPos at, BlockPos asker, long since) {
        Holder holder = holders.get(at);
        if (holder == null || holder.main().equals(asker)) {
            return false;
        }
        return since == 0
                || holder.since() < since
                || (holder.since() == since && LOWER.compare(holder.main(), asker) < 0);
    }

    /**
     * Takes or gives up places after a check that used {@link #taken}.
     *
     * @return the time the main block has to save, 0 for none
     */
    public long settle(BlockPos main, long since, Check check, long now) {
        if (check.state() == Check.State.CANNOT_TELL) {
            return since;
        }
        if (check.state() == Check.State.NOT_COMPLETE) {
            release(main);
            return 0;
        }
        long time = since != 0 ? since : Math.max(now, highest + 1);
        highest = Math.max(highest, time);
        Holder holder = new Holder(main, time);
        Set<BlockPos> before = held.get(main);
        if (before != null && !before.equals(check.positions())) {
            release(main);
        }
        held.put(main, check.positions());
        for (BlockPos at : check.positions()) {
            if (!holder.equals(holders.put(at, holder))) {
                changes++;
            }
        }
        return time;
    }

    /** For a main block that was broken or unloaded. */
    public void release(BlockPos main) {
        for (BlockPos at : held.getOrDefault(main, Set.of())) {
            Holder holder = holders.get(at);
            if (holder != null && holder.main().equals(main)) {
                holders.remove(at);
                changes++;
            }
        }
        held.remove(main);
    }
}
