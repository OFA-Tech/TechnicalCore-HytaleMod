package net.ofatech.technicalcore.application.machine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;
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
     * change, so they are cleared once per world tick.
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
                    // Stays if building throws, so a broken recipe is not built again until the next clear.
                    needs.add(null);
                    needs.set(0, candidate.needs().get());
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

    /**
     * Whether the recipe could be made from one full stack of each item known here: the offered one, those that lie
     * there and the samples. An ingredient that none of them serves gets a slot of its own.
     */
    private static <S> boolean fits(
            AddonLists lists, Candidate<S> recipe, S offered, List<S> present, int inputs, ItemStacks<S> items) {
        List<Need<S>> needs = recipe.needs().get();
        if (needs == null) {
            return false;
        }
        boolean[] takesOffered = new boolean[needs.size()];
        boolean useful = false;
        for (int i = 0; i < takesOffered.length; i++) {
            takesOffered[i] = needs.get(i).matches().test(offered);
            useful |= takesOffered[i];
        }
        if (!useful) {
            return false;
        }

        // Equal kinds are one ingredient with their counts added up.
        Map<Object, Integer> counts = new LinkedHashMap<>();
        Map<Object, Integer> first = new HashMap<>();
        for (int i = 0; i < needs.size(); i++) {
            counts.merge(needs.get(i).kind(), needs.get(i).count(), Integer::sum);
            first.putIfAbsent(needs.get(i).kind(), i);
        }
        List<S> known = new ArrayList<>(present);
        known.add(offered);
        Set<String> ids = new HashSet<>();
        known.forEach(stack -> ids.add(items.id(stack)));
        for (Need<S> need : needs) {
            if (need.sample() != null && ids.add(items.id(need.sample()))) {
                known.add(need.sample());
            }
        }
        int own = present.size();
        boolean[][] takes = new boolean[counts.size()][known.size()];
        int[] total = new int[counts.size()];
        int kind = 0;
        for (var wanted : counts.entrySet()) {
            int need = first.get(wanted.getKey());
            total[kind] = wanted.getValue();
            for (int i = 0; i < known.size(); i++) {
                takes[kind][i] = i == own
                        ? takesOffered[need]
                        : needs.get(need).matches().test(known.get(i));
            }
            kind++;
        }

        // One full stack of each, and the ingredients they have to cover.
        Map<S, Integer> column = new IdentityHashMap<>();
        List<S> full = new ArrayList<>();
        for (S stack : known) {
            S filled = items.withCount(stack, items.maxCount(stack));
            column.put(filled, full.size());
            full.add(filled);
        }
        List<ItemSlots.Need<S>> covered = new ArrayList<>();
        boolean aboveAStack = false;
        int unknown = 0;
        for (int k = 0; k < total.length; k++) {
            int largest = 0;
            for (int i = 0; i < known.size(); i++) {
                if (takes[k][i]) {
                    largest = Math.max(largest, items.maxCount(known.get(i)));
                }
            }
            if (largest == 0) {
                unknown++;
            } else {
                boolean[] row = takes[k];
                covered.add(new ItemSlots.Need<>(stack -> row[column.get(stack)], total[k]));
                aboveAStack |= total[k] > largest;
            }
        }
        if (counts.size() > inputs || aboveAStack) {
            // The game's own recipes are nobody's to change.
            if (recipe.list().equals(AddonLists.RECIPES)) {
                lists.warnOnce(
                        recipe.list(),
                        recipe.id(),
                        "pipes",
                        "Recipe " + recipe.id() + " cannot run through pipes: it needs more input slots, or more of "
                                + "one item than a stack holds. Players can still fill the slots by hand");
            }
            return false;
        }

        // Also useful: an ingredient more gets a stack of its own, for a player's stack that is not full.
        boolean another = served(takes, own + 1) > served(takes, own);
        int spare = inputs - own - 1 - unknown;
        List<S> samples = full.subList(own + 1, full.size());
        for (int chosen = 0; spare >= 0 && chosen < 1 << samples.size(); chosen++) {
            if (Integer.bitCount(chosen) > spare) {
                continue;
            }
            List<S> with = new ArrayList<>(full.subList(0, own));
            for (int i = 0; i < samples.size(); i++) {
                if ((chosen & 1 << i) != 0) {
                    with.add(samples.get(i));
                }
            }
            List<S> without = List.copyOf(with);
            with.add(full.get(own));
            if (ItemSlots.covers(items, covered, with) && (another || !ItemSlots.covers(items, covered, without))) {
                return true;
            }
        }
        return false;
    }

    /** @return how many of the ingredients can each have one of the first {@code stacks} stacks of their own */
    private static int served(boolean[][] takes, int stacks) {
        int[] holder = new int[stacks];
        Arrays.fill(holder, -1);
        int served = 0;
        for (int need = 0; need < takes.length; need++) {
            if (give(need, takes, holder, new boolean[stacks])) {
                served++;
            }
        }
        return served;
    }

    /** Gives the ingredient a stack, moving earlier ones to other stacks where that helps. */
    private static boolean give(int need, boolean[][] takes, int[] holder, boolean[] seen) {
        for (int i = 0; i < holder.length; i++) {
            if (takes[need][i] && !seen[i]) {
                seen[i] = true;
                if (holder[i] < 0 || give(holder[i], takes, holder, seen)) {
                    holder[i] = need;
                    return true;
                }
            }
        }
        return false;
    }
}
