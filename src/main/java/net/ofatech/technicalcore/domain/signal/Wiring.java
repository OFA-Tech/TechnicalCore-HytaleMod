package net.ofatech.technicalcore.domain.signal;

import net.ofatech.technicalcore.domain.line.BlockPos;

/**
 * What a machine saves about signals.
 *
 * @param run when it runs
 * @param source where its switch stands less where the machine stands, so it holds when both move together; null for
 *     none. Mutually exclusive with {@link #frequency}.
 * @param frequency the ControlCore frequency its switch listens to, or null for none. Mutually exclusive with
 *     {@link #source}.
 */
public record Wiring(Run run, BlockPos source, String frequency) {

    public Wiring(Run run, BlockPos source) {
        this(run, source, null);
    }

    /** How every machine was before there were signals. */
    public static final Wiring ALWAYS = new Wiring(Run.ALWAYS, null);

    public Wiring with(Run next) {
        return new Wiring(next, source, frequency);
    }

    public Wiring from(BlockPos next) {
        return new Wiring(run, next, null);
    }

    /** Sets the switch to a ControlCore frequency, clearing any block source. */
    public Wiring fromFrequency(String next) {
        return new Wiring(run, null, next);
    }

    /** @return whether the switch is a ControlCore frequency rather than a placed block */
    public boolean isFrequency() {
        return frequency != null;
    }
}
