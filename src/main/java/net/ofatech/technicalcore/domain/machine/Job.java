package net.ofatech.technicalcore.domain.machine;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.liquid.ContentAmount;
import net.ofatech.technicalcore.domain.liquid.MachineTanks;

/**
 * A started job. It holds the ingredients it took and everything needed to finish, so it survives a restart and a
 * recipe that was changed or removed.
 *
 * @param paid joules already worked off
 * @param chances of each result in thousandths until the work is done, then empty: the results are what was rolled
 * @param spare joules that went in beyond the worth of what it pours, so a rule can add no more than that
 * @param finished whether the rule of its machine has had its say
 * @param heat the temperature it needs and the heat it gives off
 */
public record Job<S>(
        List<S> ingredients,
        List<S> results,
        long joules,
        long paid,
        List<Integer> chances,
        List<ContentAmount> used,
        List<MachineTanks.Output> made,
        long spare,
        boolean finished,
        RecipeHeat heat) {

    public Job(
            List<S> ingredients,
            List<S> results,
            long joules,
            long paid,
            List<Integer> chances,
            List<ContentAmount> used,
            List<MachineTanks.Output> made,
            long spare,
            boolean finished) {
        this(ingredients, results, joules, paid, chances, used, made, spare, finished, RecipeHeat.NONE);
    }

    public Job(
            List<S> ingredients,
            List<S> results,
            long joules,
            long paid,
            List<Integer> chances,
            List<ContentAmount> used,
            List<MachineTanks.Output> made) {
        this(ingredients, results, joules, paid, chances, used, made, 0, false);
    }

    public Job(List<S> ingredients, List<S> results, long joules, long paid, List<Integer> chances) {
        this(ingredients, results, joules, paid, chances, List.of(), List.of());
    }

    public Job(List<S> ingredients, List<S> results, long joules, long paid) {
        this(ingredients, results, joules, paid, List.of());
    }

    public Job {
        ingredients = List.copyOf(ingredients);
        results = List.copyOf(results);
        chances = List.copyOf(chances);
        used = List.copyOf(used);
        made = List.copyOf(made);
        if (joules < 1
                || paid < 0
                || paid > joules
                || !chances.isEmpty() && (paid == joules || chances.size() != results.size())) {
            throw new DomainException("Impossible job: " + paid + " of " + joules + " joules");
        }
    }

    public boolean done() {
        return paid == joules;
    }

    /**
     * Rolls the chances with the payment that finishes the work, so what is saved never leaves room for a second try.
     *
     * @param roll gives 0 to 999
     */
    Job<S> pay(long more, IntSupplier roll) {
        if (paid + more < joules || chances.isEmpty()) {
            return new Job<>(ingredients, results, joules, paid + more, chances, used, made, spare, finished, heat);
        }
        List<S> won = new ArrayList<>();
        for (int i = 0; i < results.size(); i++) {
            if (chances.get(i) >= 1_000 || roll.getAsInt() < chances.get(i)) {
                won.add(results.get(i));
            }
        }
        return new Job<>(ingredients, won, joules, joules, List.of(), used, made, spare, finished, heat);
    }

    /** @return this job with what its rule made of it, after which it is not asked again */
    public Job<S> finish(List<S> nowResults, List<MachineTanks.Output> nowMade) {
        return new Job<>(ingredients, nowResults, joules, paid, chances, used, nowMade, spare, true, heat);
    }

    /** Never both: the ingredients became the results when the work was done. */
    List<S> contents() {
        return done() ? results : ingredients;
    }
}
