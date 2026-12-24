package net.ofatech.technicalcore.domain.rotation;

/**
 * Decides when an engine with a buffer runs: it starts when the buffer is full and stops when it is empty. Without this
 * an engine with too little fuel would switch on and off on every tick.
 */
final class StoredForce {

    private final long force;
    private final long capacity;
    private boolean running;

    StoredForce(long force, long capacity) {
        this.force = force;
        this.capacity = capacity;
    }

    /** @return joules per turn with this much energy in the buffer */
    long at(long energy) {
        if (energy == 0) {
            running = false;
        } else if (energy >= capacity) {
            running = true;
        }
        return running ? force : 0;
    }
}
