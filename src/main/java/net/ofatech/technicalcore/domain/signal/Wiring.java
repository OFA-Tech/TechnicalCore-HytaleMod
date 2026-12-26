package net.ofatech.technicalcore.domain.signal;

import net.ofatech.technicalcore.domain.line.BlockPos;

/**
 * What a machine saves about signals.
 *
 * @param source where its switch stands less where the machine stands, so it holds when both move together; null for
 *     none. Not seen from the machine's front, so turning the machine keeps the switch.
 */
public record Wiring(Run run, BlockPos source) {

    /** How every machine was before there were signals. */
    public static final Wiring ALWAYS = new Wiring(Run.ALWAYS, null);

    public Wiring with(Run next) {
        return new Wiring(next, source);
    }

    public Wiring from(BlockPos next) {
        return new Wiring(run, next);
    }
}
