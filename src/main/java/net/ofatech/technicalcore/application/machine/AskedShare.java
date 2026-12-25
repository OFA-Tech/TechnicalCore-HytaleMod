package net.ofatech.technicalcore.application.machine;

import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.ofatech.technicalcore.domain.rule.BlockView;
import net.ofatech.technicalcore.domain.rule.RuleCalls;
import net.ofatech.technicalcore.domain.rule.Share;

/** The last answer of addon code that says how much its block does. It is asked again after a fixed time. */
final class AskedShare implements GivenShare {

    private static final Share UNKNOWN = Share.of(0);

    private final Function<BlockView, Share> rule;
    private final Supplier<BlockView> view;
    private final int millisBetweenCalls;
    private final RuleCalls calls;
    private Share share = UNKNOWN;
    private int untilNext;

    AskedShare(Function<BlockView, Share> rule, Supplier<BlockView> view, int millisBetweenCalls, LongSupplier nanos) {
        this.rule = rule;
        this.view = view;
        this.millisBetweenCalls = millisBetweenCalls;
        calls = new RuleCalls(nanos);
    }

    /** @return the last answer, or nothing if there is none or the last call failed */
    @Override
    public Share last() {
        return share;
    }

    @Override
    public void step(int millis) {
        untilNext -= millis;
        if (untilNext <= 0) {
            // Forgotten first, so a rule that fails gives nothing and is asked at once after a resume.
            share = UNKNOWN;
            untilNext = 0;
            BlockView now = view.get();
            try {
                share = calls.ask(() -> rule.apply(now));
            } finally {
                CallSurroundings.end(now);
            }
            untilNext = millisBetweenCalls;
        }
    }
}
