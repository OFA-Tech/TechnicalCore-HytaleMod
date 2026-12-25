package net.ofatech.technicalcore.domain.rule;

import net.ofatech.technicalcore.domain.guard.DomainException;

final class Reasons {

    private static final int MOST = 200;

    private Reasons() {}

    static String check(String reason) {
        if (reason == null || reason.isBlank() || reason.length() > MOST) {
            throw new DomainException("A reason is a text key of 1 to " + MOST + " characters");
        }
        return reason;
    }
}
