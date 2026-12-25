package net.ofatech.technicalcore.application.machine;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.ofatech.technicalcore.application.addon.AddonLists;

/**
 * What pipes may bring into a machine, one rule for the game's bench recipes and the listed ones.
 *
 * <p>A pipe gives each item one input slot and never takes from the inputs, so a slot it starts for nothing stays
 * taken until a player empties it.
 */
public final class PipeRecipes {

    /**
     * One ingredient.
     *
     * @param kind equal for ingredients that name the same thing, so they can share a slot
     * @param sample an item that serves it, or null if none is known before it arrives
     */
    public record Need<S>(Object kind, Predicate<S> matches, S sample, int count) {}

    /** @param needs gives null if this machine can never run the recipe */
    public record Candidate<S>(String id, Supplier<List<Need<S>>> needs) {}

    private PipeRecipes() {}

    /** @return whether a recipe the machine can run takes this item at all */
    public static <S> boolean takes(AddonLists lists, List<Candidate<S>> recipes, S offered) {
        return recipes.stream()
                .anyMatch(recipe -> lists.attempt(recipe.id(), () -> {
                            List<Need<S>> needs = recipe.needs().get();
                            return needs != null
                                    && needs.stream()
                                            .anyMatch(need -> need.matches().test(offered));
                        })
                        .orElse(false));
    }

    /**
     * Asked before each input slot a pipe starts.
     *
     * @param present what lies in the input slots, one stack for each taken slot
     * @return whether some recipe would still fit with this item in one more slot
     */
    public static <S> boolean starts(
            AddonLists lists, List<Candidate<S>> recipes, S offered, List<S> present, int inputs, ItemStacks<S> items) {
        return recipes.stream()
                .anyMatch(
                        recipe -> lists.attempt(recipe.id(), () -> fits(lists, recipe, offered, present, inputs, items))
                                .orElse(false));
    }

    private static <S> boolean fits(
            AddonLists lists, Candidate<S> recipe, S offered, List<S> present, int inputs, ItemStacks<S> items) {
        List<Need<S>> needs = recipe.needs().get();
        if (needs == null) {
            return false;
        }
        List<Need<S>> open = needs.stream()
                .filter(need -> present.stream().noneMatch(need.matches()))
                .toList();
        if (open.stream().noneMatch(need -> need.matches().test(offered))) {
            return false;
        }
        if (!runsThroughPipes(needs, offered, inputs, items)) {
            lists.warnOnce(
                    recipe.id(),
                    "pipes",
                    "Recipe " + recipe.id() + " cannot run through pipes: it needs more input slots, or more of one "
                            + "item than a stack holds. Players can still fill the slots by hand");
            return false;
        }
        long missing = open.stream()
                .filter(need -> !need.matches().test(offered))
                .map(Need::kind)
                .distinct()
                .count();
        return missing <= inputs - present.size() - 1;
    }

    /** Every ingredient that one stack would serve is counted against that stack; in doubt it does not run. */
    private static <S> boolean runsThroughPipes(List<Need<S>> needs, S offered, int inputs, ItemStacks<S> items) {
        Set<Object> kinds = new HashSet<>();
        needs.forEach(need -> kinds.add(need.kind()));
        return kinds.size() <= inputs
                && Stream.concat(Stream.of(offered), needs.stream().map(Need::sample))
                        .filter(Objects::nonNull)
                        .allMatch(stack -> needs.stream()
                                        .filter(need -> need.matches().test(stack))
                                        .mapToInt(Need::count)
                                        .sum()
                                <= items.maxCount(stack));
    }
}
