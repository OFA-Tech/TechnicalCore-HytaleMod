package net.ofatech.technicalcore.domain.rule;

import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;

/**
 * How much of its full power a source gives now.
 *
 * @param thousandths 0 to 1,000
 * @param reason key of the text that says why it gives nothing, or empty
 */
public record Share(int thousandths, String reason) {

    public static final Share FULL = new Share(1_000, "");

    public Share {
        Guard.inRange(thousandths, 0, 1_000, "thousandths");
        Guard.notNull(reason, "reason");
    }

    public static Share of(int thousandths) {
        return new Share(thousandths, "");
    }

    /** @param reason key of the text a player reads on the block's screen */
    public static Share none(String reason) {
        if (reason == null || reason.isBlank()) {
            throw new DomainException("A source that gives nothing must say why");
        }
        return new Share(0, reason);
    }

    /** @return this share of the amount, rounded down */
    public long part(long amount) {
        return amount * thousandths / 1_000;
    }
}
