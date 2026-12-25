package net.ofatech.technicalcore.domain.rule;

import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.machine.RecipeType;

/** What a machine does next: a job of its own, one of the usual recipes, or nothing for a reason. */
public final class Next {

    /** The most results of one job. */
    public static final int MOST_RESULTS = 16;

    private static final Next USUAL = new Next(null, "");

    private final RecipeType job;
    private final String reason;

    private Next(RecipeType job, String reason) {
        this.job = job;
        this.reason = reason;
    }

    /** The recipe the machine would take without a rule: from its bench and the list. */
    public static Next usual() {
        return USUAL;
    }

    /**
     * A job the rule makes up. Its bench is not looked at. It goes through the same checks as a listed recipe.
     */
    public static Next job(RecipeType job) {
        if (job == null || job.results().size() > MOST_RESULTS) {
            throw new DomainException("A job has at most " + MOST_RESULTS + " results");
        }
        return new Next(job, "");
    }

    /** @param reason key of the text a player reads on the machine's screen */
    public static Next none(String reason) {
        return new Next(null, Reasons.check(reason));
    }

    /** @return the job made up, or null */
    public RecipeType job() {
        return job;
    }

    /** @return why there is nothing to do, or empty */
    public String reason() {
        return reason;
    }
}
