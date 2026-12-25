package net.ofatech.technicalcore.domain.rule;

/**
 * The own code of a machine. It runs on the thread of the block's world, and several worlds can call the same object at
 * once, so it keeps nothing outside {@link Memory}. If it throws, answers null or is slow five times in a row, its
 * block stops and keeps everything.
 *
 * <p>A call that throws or answers null stops the block at once. Only slowness is counted: more than 10 ms five
 * times in a row.
 */
@FunctionalInterface
public interface MachineRule {

    /**
     * Asked while the machine has room for another job, when its slots, tanks or upgrades changed, and otherwise once a
     * second.
     */
    Next next(MachineView view);

    /** Whether started jobs go on, and how fast. Asked at most once a second. */
    default Share share(MachineView view) {
        return Share.FULL;
    }

    /** The work of a job is done. Asked once for each job, and once a second while it waits. */
    default Finish finish(MachineView view, JobView job) {
        return Finish.giveResults();
    }
}
