package net.ofatech.technicalcore.domain.machine;

import java.util.List;
import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;

/**
 * A recipe Hytale's benches cannot hold, for the machines of one bench.
 *
 * @param bench the {@link MachineType#bench()} of the machines that make it
 * @param joules energy one job costs
 */
public record RecipeType(String bench, long joules, List<Ingredient> ingredients, List<Result> results) {

    /** @param item id of the Hytale item */
    public record Ingredient(String item, int count) {

        public Ingredient {
            Guard.notBlank(item, "item");
            Guard.inRange(count, 1, 100, "count");
        }
    }

    /** @param chance in thousandths, 1,000 for a result that always comes */
    public record Result(String item, int count, int chance) {

        public Result {
            Guard.notBlank(item, "item");
            Guard.inRange(count, 1, 100, "count");
            Guard.inRange(chance, 1, 1_000, "chance");
        }
    }

    public RecipeType {
        Guard.notBlank(bench, "bench");
        Guard.inRange(joules, 1, Cable.MAX, "joules");
        ingredients = List.copyOf(ingredients);
        results = List.copyOf(results);
        if (ingredients.isEmpty() || results.isEmpty()) {
            throw new DomainException("A recipe needs ingredients and results");
        }
    }

    public static RecipeType of(String bench, long joules, List<Ingredient> ingredients, List<Result> results) {
        return new RecipeType(bench, joules, ingredients, results);
    }
}
