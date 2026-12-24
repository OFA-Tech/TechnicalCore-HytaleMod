package net.ofatech.technicalcore.domain.machine;

import java.util.List;
import net.ofatech.technicalcore.domain.guard.DomainException;

/**
 * A started job. It holds the ingredients it took and everything needed to finish, so it survives a restart and a
 * recipe that was changed or removed.
 *
 * @param paid joules already worked off
 */
public record Job<S>(List<S> ingredients, List<S> results, long joules, long paid) {

    public Job {
        ingredients = List.copyOf(ingredients);
        results = List.copyOf(results);
        if (joules < 1 || paid < 0 || paid > joules) {
            throw new DomainException("Impossible job: " + paid + " of " + joules + " joules");
        }
    }

    public boolean done() {
        return paid == joules;
    }

    Job<S> pay(long more) {
        return new Job<>(ingredients, results, joules, paid + more);
    }

    /** Never both: the ingredients became the results when the work was done. */
    List<S> contents() {
        return done() ? results : ingredients;
    }
}
