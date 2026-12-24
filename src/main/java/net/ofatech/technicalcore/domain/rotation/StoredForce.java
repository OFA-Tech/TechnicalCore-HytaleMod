package net.ofatech.technicalcore.domain.rotation;

/**
 * Decides when an engine with a buffer runs: it starts when the buffer is full and stops when it is empty. Without this
 * an engine with too little fuel would switch on and off on every tick.
 */
final class StoredForce {

    private final long force;
    private final long capacity;
    private boolean running;

    StoredForce(long force, long capacity, long energy) {
        this.force = force;
        this.capacity = capacity;
        changed(energy);
    }

    /**
     * Call it after every change of the buffer. A tick can empty it and fill it a little again, so looking only once per
     * tick would miss that it was empty.
     */
    void changed(long energy) {
        if (energy == 0) {
            running = false;
        } else if (energy >= capacity) {
            running = true;
        }
    }

    /** @return joules per turn */
    long now() {
        return running ? force : 0;
    }
}
