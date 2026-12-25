package net.ofatech.technicalcore.domain.rule;

import java.util.List;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.liquid.ContentAmount;
import net.ofatech.technicalcore.domain.machine.RecipeType;

/** What happens to a job whose work is done. */
public final class Finish {

    private static final Finish GIVE = new Finish(List.of(), List.of(), "");

    private final List<RecipeType.Result> items;
    private final List<ContentAmount> contents;
    private final String reason;

    private Finish(List<RecipeType.Result> items, List<ContentAmount> contents, String reason) {
        this.items = items;
        this.contents = contents;
        this.reason = reason;
    }

    public static Finish giveResults() {
        return GIVE;
    }

    /**
     * Gives the results and more. The contents go through the energy check of a recipe: if they are worth more than
     * the job had left over, or if they could never fit, nothing is given and the block stops.
     *
     * @param items each with a chance of 1,000
     */
    public static Finish add(List<RecipeType.Result> items, List<ContentAmount> contents) {
        items = List.copyOf(items);
        contents = List.copyOf(contents);
        if (items.size() > Next.MOST_RESULTS
                || contents.size() > Next.MOST_RESULTS
                || items.stream().anyMatch(item -> item.chance() != 1_000)) {
            throw new DomainException("A job adds at most " + Next.MOST_RESULTS + " items and contents, all certain");
        }
        return new Finish(items, contents, "");
    }

    /** Keeps the job. It is asked again after a second. */
    public static Finish waiting(String reason) {
        return new Finish(List.of(), List.of(), Reasons.check(reason));
    }

    public List<RecipeType.Result> items() {
        return items;
    }

    public List<ContentAmount> contents() {
        return contents;
    }

    /** @return why the job waits, or empty if it does not */
    public String reason() {
        return reason;
    }
}
