package net.ofatech.technicalcore.application.machine;

import java.util.function.LongSupplier;

/** Bounds the block changes of our machines: a few in one tick of a world, and so many a second on the server. */
public final class ChangeLimit {

    private final LongSupplier nanos;
    private long second;
    private int used;

    public ChangeLimit(LongSupplier nanos) {
        this.nanos = nanos;
    }

    /** The changes one tick of one world may still make. */
    public interface Room {

        /** @return whether a change could be made now; uses nothing up */
        boolean left();

        /** Uses up one change. @return false if there was none */
        boolean take();
    }

    /** @return the room of one tick of one world: at most 8 changes, and at most 100 a second in all */
    public Room tick() {
        return new Room() {
            private int left = 8;

            @Override
            public boolean left() {
                return left > 0 && free();
            }

            @Override
            public boolean take() {
                if (left == 0 || !ChangeLimit.this.use()) {
                    return false;
                }
                left--;
                return true;
            }
        };
    }

    private synchronized boolean use() {
        if (!free()) {
            return false;
        }
        used++;
        return true;
    }

    private synchronized boolean free() {
        long now = nanos.getAsLong() / 1_000_000_000;
        if (now != second) {
            second = now;
            used = 0;
        }
        return used < 100;
    }
}
