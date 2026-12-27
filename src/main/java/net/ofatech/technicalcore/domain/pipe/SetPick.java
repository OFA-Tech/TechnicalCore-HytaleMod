package net.ofatech.technicalcore.domain.pipe;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Which pieces of a source make a set, each piece counted once. */
final class SetPick {

    /** At most {@code left} pieces may come out of the slots it covers: a leave or fill-up-to amount. */
    static final class Limit {
        private final boolean[] slots;
        private long left;

        Limit(boolean[] slots, long left) {
            this.slots = slots;
            this.left = left;
        }
    }

    private final boolean[][] fits;
    private final long[] held;
    private final long[] used;
    private final long[][] given;
    private final List<Limit> limits;

    private SetPick(long[] held, boolean[][] fits, List<Limit> limits) {
        this.fits = fits;
        this.held = held;
        this.used = new long[held.length];
        this.given = new long[fits.length][held.length];
        this.limits = limits;
    }

    /**
     * @param wanted how many each entry of the set asks for
     * @param held how many may be taken from each slot
     * @param fits by entry, then slot
     * @param limits used up by this call
     * @return how many to take from each slot, or null if the set cannot be made
     */
    // shortcut: a limit shared by different items goes to the first that asks, so a tag limit over two items can
    // refuse a set that another choice would make; search over the choices if players hit it.
    static Map<Integer, Long> pick(long[] wanted, long[] held, boolean[][] fits, List<Limit> limits) {
        SetPick pick = new SetPick(held, fits, limits);
        for (int entry = 0; entry < wanted.length; entry++) {
            for (long one = 0; one < wanted[entry]; one++) {
                if (!pick.add(entry, new boolean[held.length])) {
                    return null;
                }
            }
        }
        Map<Integer, Long> take = new LinkedHashMap<>();
        for (int slot = 0; slot < held.length; slot++) {
            if (pick.used[slot] > 0) {
                take.put(slot, pick.used[slot]);
            }
        }
        return take;
    }

    /** One more piece for the entry, moving another entry to a different piece where needed. */
    private boolean add(int entry, boolean[] seen) {
        for (int slot = 0; slot < held.length; slot++) {
            if (!fits[entry][slot] || seen[slot]) {
                continue;
            }
            seen[slot] = true;
            if (used[slot] < held[slot] && spend(slot)) {
                used[slot]++;
                given[entry][slot]++;
                return true;
            }
            for (int other = 0; other < fits.length; other++) {
                if (given[other][slot] > 0 && add(other, seen)) {
                    given[other][slot]--;
                    given[entry][slot]++;
                    return true;
                }
            }
        }
        return false;
    }

    private boolean spend(int slot) {
        if (limits.stream().anyMatch(limit -> limit.slots[slot] && limit.left <= 0)) {
            return false;
        }
        limits.forEach(limit -> limit.left -= limit.slots[slot] ? 1 : 0);
        return true;
    }
}
