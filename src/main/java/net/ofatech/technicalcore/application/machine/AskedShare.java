package net.ofatech.technicalcore.application.machine;

import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.ofatech.technicalcore.domain.rule.BlockView;
import net.ofatech.technicalcore.domain.rule.RuleCalls;
import net.ofatech.technicalcore.domain.rule.Share;
import net.ofatech.technicalcore.domain.rule.SourceRule;

/** The last answer of a source's rule, which is asked again every 5 seconds. */
final class AskedShare {

    private static final int MILLIS_BETWEEN_CALLS = 5_000;
    private static final Share UNKNOWN = Share.of(0);

    private final SourceRule rule;
    private final Supplier<BlockView> view;
    private final RuleCalls calls;
    private Share share = UNKNOWN;
    private int untilNext;

    AskedShare(SourceRule rule, Supplier<BlockView> view, LongSupplier nanos) {
        this.rule = rule;
        this.view = view;
        calls = new RuleCalls(nanos);
    }

    /** @return the last answer, or nothing if there is none or the last call failed */
    Share last() {
        return share;
    }

    void step(int millis) {
        untilNext -= millis;
        if (untilNext <= 0) {
            // Forgotten first, so a rule that fails gives nothing and is asked at once after a resume.
            share = UNKNOWN;
            untilNext = 0;
            share = calls.ask(() -> rule.share(view.get()));
            untilNext = MILLIS_BETWEEN_CALLS;
        }
    }
}
