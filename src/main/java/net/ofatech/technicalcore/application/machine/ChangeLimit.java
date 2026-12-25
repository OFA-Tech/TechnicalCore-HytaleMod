package net.ofatech.technicalcore.application.machine;

import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

/** Bounds the block changes of our machines: a few in one tick of a world, and so many a second on the server. */
public final class ChangeLimit {

    private final LongSupplier nanos;
    private long second;
    private int used;

    public ChangeLimit(LongSupplier nanos) {
        this.nanos = nanos;
    }

    /** @return the room of one tick of one world: true at most 8 times, and at most 100 times a second in all */
    public BooleanSupplier tick() {
        int[] left = {8};
        return () -> left[0] > 0 && take() && left[0]-- > 0;
    }

    private synchronized boolean take() {
        long now = nanos.getAsLong() / 1_000_000_000;
        if (now != second) {
            second = now;
            used = 0;
        }
        return used < 100 && ++used > 0;
    }
}
