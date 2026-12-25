package net.ofatech.technicalcore.domain.machine;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.guard.Guard;
import net.ofatech.technicalcore.domain.liquid.ContentAmount;

/**
 * A recipe Hytale's benches cannot hold, for the machines of one bench.
 *
 * @param bench the {@link MachineType#bench()} of the machines that make it
 * @param joules energy one job costs
 * @param used what one job takes from the input tanks
 * @param made what one job always pours into the output tanks
 * @param heat the temperature it needs and the heat it gives off
 */
public record RecipeType(
        String bench,
        long joules,
        List<Ingredient> ingredients,
        List<Result> results,
        List<ContentAmount> used,
        List<ContentAmount> made,
        RecipeHeat heat) {

    /** The most ingredients of one recipe, so that finding who gets which item stays quick. */
    public static final int MAX_INGREDIENTS = 16;

    public record Ingredient(ItemMatch what, int count) {

        public Ingredient {
            Guard.notNull(what, "what");
            Guard.inRange(count, 1, 100, "count");
        }

        public Ingredient(String item, int count) {
            this(ItemMatch.item(item), count);
        }
    }

    /**
     * @param what an item, or a material whose preferred item is asked when a job starts
     * @param chance in thousandths, 1,000 for a result that always comes
     */
    public record Result(ItemMatch what, int count, int chance) {

        public Result {
            Guard.notNull(what, "what");
            if (what.by() != ItemMatch.By.ITEM && what.by() != ItemMatch.By.MATERIAL) {
                throw new DomainException("A result names an item or a material, not " + what.by());
            }
            Guard.inRange(count, 1, 100, "count");
            Guard.inRange(chance, 1, 1_000, "chance");
        }

        public Result(String item, int count, int chance) {
            this(ItemMatch.item(item), count, chance);
        }
    }

    public RecipeType {
        Guard.notBlank(bench, "bench");
        Guard.inRange(joules, 1, Cable.MAX, "joules");
        Guard.notNull(heat, "heat");
        ingredients = List.copyOf(ingredients);
        results = List.copyOf(results);
        used = List.copyOf(used);
        made = List.copyOf(made);
        Guard.inRange(ingredients.size(), 0, MAX_INGREDIENTS, "ingredients");
        Guard.inRange(used.size(), 0, MAX_INGREDIENTS, "used");
        Guard.inRange(made.size(), 0, MAX_INGREDIENTS, "made");
        // Once each, so that no reader has to add up.
        used = merged(used);
        made = merged(made);
        if (ingredients.isEmpty() && used.isEmpty() || results.isEmpty() && made.isEmpty()) {
            throw new DomainException("A recipe needs ingredients and results");
        }
    }

    private static List<ContentAmount> merged(List<ContentAmount> amounts) {
        Map<List<String>, ContentAmount> once = new LinkedHashMap<>();
        for (ContentAmount amount : amounts) {
            once.merge(
                    List.of(amount.kind(), amount.content()),
                    amount,
                    (one, more) -> new ContentAmount(one.kind(), one.content(), one.amount() + more.amount()));
        }
        return List.copyOf(once.values());
    }

    public RecipeType(
            String bench,
            long joules,
            List<Ingredient> ingredients,
            List<Result> results,
            List<ContentAmount> used,
            List<ContentAmount> made) {
        this(bench, joules, ingredients, results, used, made, RecipeHeat.NONE);
    }

    /** @return the same recipe, run only with heat hotter than this */
    public RecipeType needsHeat(int celsius) {
        return with(new RecipeHeat(celsius, heat.gives(), heat.givenCelsius()));
    }

    /** @return the same recipe, giving off heat when its results are delivered */
    public RecipeType givesHeat(long joules, int celsius) {
        return with(new RecipeHeat(heat.needs(), joules, celsius));
    }

    private RecipeType with(RecipeHeat other) {
        return new RecipeType(bench, joules, ingredients, results, used, made, other);
    }

    public RecipeType(String bench, long joules, List<Ingredient> ingredients, List<Result> results) {
        this(bench, joules, ingredients, results, List.of(), List.of());
    }

    public static RecipeType of(String bench, long joules, List<Ingredient> ingredients, List<Result> results) {
        return new RecipeType(bench, joules, ingredients, results);
    }
}
