package net.ofatech.technicalcore.application.machine;

import net.ofatech.technicalcore.domain.rule.Share;

/** Gives everything for a while after each press. A press before the end starts that time again and adds nothing. */
final class Crank implements GivenShare {

    private static final Share RESTING = Share.none("technicalcore.reason.not_turned");

    private final int pressMillis;
    private int left;

    Crank(int pressMillis) {
        this.pressMillis = pressMillis;
    }

    void press() {
        left = pressMillis;
    }

    @Override
    public Share last() {
        return left > 0 ? Share.FULL : RESTING;
    }

    @Override
    public void step(int millis) {
        left = Math.max(0, left - millis);
    }
}
