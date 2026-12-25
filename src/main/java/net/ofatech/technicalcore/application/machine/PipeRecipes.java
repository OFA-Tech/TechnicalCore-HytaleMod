package net.ofatech.technicalcore.application.machine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

    /**
     * @param list the list the recipe is from, so two of one id are warned about apart
     * @param needs gives null if this machine can never run the recipe
     */
    public record Candidate<S>(String list, String id, Supplier<List<Need<S>>> needs) {}

    /**
     * The candidates of each machine type, built once until cleared. The game does not say when its own recipes
     * change, so they are kept for one pipe pass only.
     */
    public static final class Kept<S> {
        private final Map<String, List<Candidate<S>>> kept = new HashMap<>();

        public List<Candidate<S>> get(String type, Supplier<List<Candidate<S>>> make) {
            return kept.computeIfAbsent(
                    type, key -> make.get().stream().map(Kept::once).toList());
        }

        public void clear() {
            kept.clear();
        }

        private static <S> Candidate<S> once(Candidate<S> candidate) {
            List<List<Need<S>>> needs = new ArrayList<>(1);
            return new Candidate<>(candidate.list(), candidate.id(), () -> {
                if (needs.isEmpty()) {
                    needs.add(candidate.needs().get());
                }
                return needs.getFirst();
            });
        }
    }

    private PipeRecipes() {}

    /** @return whether a recipe the machine can run takes this item at all */
    public static <S> boolean takes(AddonLists lists, List<Candidate<S>> recipes, S offered) {
        return recipes.stream()
                .anyMatch(recipe -> lists.attempt(recipe.list(), recipe.id(), () -> {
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
                .anyMatch(recipe -> lists.attempt(
                                recipe.list(), recipe.id(), () -> fits(lists, recipe, offered, present, inputs, items))
                        .orElse(false));
    }

    private static <S> boolean fits(
            AddonLists lists, Candidate<S> recipe, S offered, List<S> present, int inputs, ItemStacks<S> items) {
        List<Need<S>> needs = recipe.needs().get();
        if (needs == null) {
            return false;
        }
        Map<Object, Predicate<S>> kinds = new LinkedHashMap<>();
        needs.forEach(need -> kinds.putIfAbsent(need.kind(), need.matches()));
        List<Predicate<S>> wanted = List.copyOf(kinds.values());
        List<S> with = Stream.concat(present.stream(), Stream.of(offered)).toList();
        int served = served(wanted, with);
        if (served == served(wanted, present)) {
            return false;
        }
        if (!runsThroughPipes(needs, offered, inputs, items)) {
            lists.warnOnce(
                    recipe.list(),
                    recipe.id(),
                    "pipes",
                    "Recipe " + recipe.id() + " cannot run through pipes: it needs more input slots, or more of one "
                            + "item than a stack holds. Players can still fill the slots by hand");
            return false;
        }
        return wanted.size() - served <= inputs - present.size() - 1;
    }

    /** @return how many of the ingredients can each have a stack of their own */
    private static <S> int served(List<Predicate<S>> wanted, List<S> stacks) {
        boolean[][] fits = new boolean[wanted.size()][stacks.size()];
        for (int need = 0; need < wanted.size(); need++) {
            for (int i = 0; i < stacks.size(); i++) {
                fits[need][i] = wanted.get(need).test(stacks.get(i));
            }
        }
        int[] holder = new int[stacks.size()];
        Arrays.fill(holder, -1);
        int served = 0;
        for (int need = 0; need < wanted.size(); need++) {
            if (give(need, fits, holder, new boolean[stacks.size()])) {
                served++;
            }
        }
        return served;
    }

    /** Gives the ingredient a stack, moving earlier ones to other stacks where that helps. */
    private static boolean give(int need, boolean[][] fits, int[] holder, boolean[] seen) {
        for (int i = 0; i < holder.length; i++) {
            if (fits[need][i] && !seen[i]) {
                seen[i] = true;
                if (holder[i] < 0 || give(holder[i], fits, holder, seen)) {
                    holder[i] = need;
                    return true;
                }
            }
        }
        return false;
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
