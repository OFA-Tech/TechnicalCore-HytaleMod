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
import java.util.function.IntConsumer;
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
     * @param exact whether only the sample serves it
     */
    public record Need<S>(Object kind, Predicate<S> matches, S sample, int count, boolean exact) {
        public Need(Object kind, Predicate<S> matches, S sample, int count) {
            this(kind, matches, sample, count, false);
        }
    }

    /**
     * @param list the list the recipe is from, so two of one id are warned about apart
     * @param needs gives null if this machine can never run the recipe
     */
    public record Candidate<S>(String list, String id, Supplier<List<Need<S>>> needs) {}

    /**
     * The candidates of each machine type, built once until cleared. The game does not say when its own recipes
     * change, so they are cleared once per world tick, and at once when an addon list changes.
     */
    public static final class Kept<S> {
        private final Map<List<Object>, List<Candidate<S>>> kept = new HashMap<>();
        private final Map<List<Object>, Boolean> answers = new HashMap<>();
        /** Where the next question starts. It outlives a clear, or the last recipes would never get their turn. */
        private final Map<List<Object>, Integer> turns = new HashMap<>();

        private long changes;

        /** A machine type whose recipes cannot be listed gets none until cleared, and costs no other pipe. */
        public List<Candidate<S>> get(AddonLists lists, String type, Object tanks, Supplier<List<Candidate<S>>> make) {
            if (changes != lists.changes()) {
                changes = lists.changes();
                clear();
            }
            return kept.computeIfAbsent(
                    List.of(type, tanks),
                    key -> lists.attempt(
                                    AddonLists.MACHINES,
                                    type,
                                    () -> make.get().stream().map(Kept::once).toList())
                            .orElse(List.of()));
        }

        /**
         * {@link PipeRecipes#starts}, asked once for each offered item and what lies there until cleared, because a
         * pipe asks again for every slot and every tick.
         */
        public boolean starts(
                AddonLists lists,
                String type,
                Object tanks,
                List<Candidate<S>> recipes,
                S offered,
                List<S> present,
                int inputs,
                ItemStacks<S> items) {
            return starts(lists, type, tanks, recipes, offered, present, inputs, items, steps -> {});
        }

        boolean starts(
                AddonLists lists,
                String type,
                Object tanks,
                List<Candidate<S>> recipes,
                S offered,
                List<S> present,
                int inputs,
                ItemStacks<S> items,
                IntConsumer searched) {
            // Whole stacks of one, because a recipe may tell apart two stacks of one item by their data.
            List<Object> question = List.of(
                    type,
                    tanks,
                    inputs,
                    items.withCount(offered, 1),
                    present.stream().map(stack -> items.withCount(stack, 1)).toList());
            // By the offered item, so two items asked about in turn do not move each other past a recipe.
            List<Object> turn = List.of(type, items.id(offered));
            // Kept for the tick even when the search was cut off, because searching is what costs.
            return answers.computeIfAbsent(question, key -> {
                Answer answer = PipeRecipes.ask(
                        lists, type, recipes, turns.getOrDefault(turn, 0), offered, present, inputs, items, searched);
                turns.put(turn, answer.next());
                return answer.starts();
            });
        }

        public void clear() {
            answers.clear();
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

    /** The most steps of one search for a choice of items. Past them the answer is no. */
    static final int MOST_STEPS = 2_000;

    /** The most steps of all the searches of one question together. The recipes left out are first next time. */
    static final int QUESTION_STEPS = 10_000;

    private record Answer(boolean starts, int next) {}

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
            AddonLists lists,
            String machine,
            List<Candidate<S>> recipes,
            S offered,
            List<S> present,
            int inputs,
            ItemStacks<S> items) {
        return starts(lists, machine, recipes, offered, present, inputs, items, steps -> {});
    }

    /** @param searched told the steps of each search for a choice of items */
    static <S> boolean starts(
            AddonLists lists,
            String machine,
            List<Candidate<S>> recipes,
            S offered,
            List<S> present,
            int inputs,
            ItemStacks<S> items,
            IntConsumer searched) {
        return ask(lists, machine, recipes, 0, offered, present, inputs, items, searched)
                .starts();
    }

    /** Asks the recipes in order from {@code from}, round to the one before it. */
    private static <S> Answer ask(
            AddonLists lists,
            String machine,
            List<Candidate<S>> recipes,
            int from,
            S offered,
            List<S> present,
            int inputs,
            ItemStacks<S> items,
            IntConsumer searched) {
        int[] left = {QUESTION_STEPS};
        for (int n = 0; n < recipes.size(); n++) {
            int at = Math.floorMod(from + n, recipes.size());
            Candidate<S> recipe = recipes.get(at);
            int limit = Math.min(MOST_STEPS, left[0]);
            boolean[] cut = {false};
            IntConsumer count = steps -> {
                left[0] -= steps;
                cut[0] = steps >= limit && limit < MOST_STEPS;
                searched.accept(steps);
            };
            if (lists.attempt(
                            recipe.list(),
                            recipe.id(),
                            () -> fits(lists, machine, recipe, offered, present, inputs, items, limit, count))
                    .orElse(false)) {
                return new Answer(true, at);
            }
            // A search cut short by the question's budget gets a whole one next time.
            if (cut[0] || left[0] <= 0 && n + 1 < recipes.size()) {
                lists.warnOnce(
                        AddonLists.MACHINES,
                        machine,
                        "pipes question",
                        "Pipes of " + machine + " have too many hard recipes to ask them all at once");
                return new Answer(false, cut[0] ? at : at + 1);
            }
        }
        return new Answer(false, from);
    }

    /**
     * Whether the recipe could be made from one full stack of each item known here: the offered one, those that lie
     * there and the samples. An ingredient that none of them serves gets a slot of its own.
     */
    private static <S> boolean fits(
            AddonLists lists,
            String machine,
            Candidate<S> recipe,
            S offered,
            List<S> present,
            int inputs,
            ItemStacks<S> items,
            int limit,
            IntConsumer searched) {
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
        if (neverFits(needs, inputs, items)) {
            // The game's own recipes are nobody's to change.
            if (recipe.list().equals(AddonLists.RECIPES)) {
                lists.warnOnce(
                        recipe.list(),
                        recipe.id(),
                        "pipes " + machine,
                        "Recipe " + recipe.id() + " cannot run through pipes in " + machine + ": it needs more "
                                + "different items than there are input slots, or more of one item than a stack holds");
            }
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
        int unknown = 0;
        List<Object> kinds = List.copyOf(counts.keySet());
        for (int k = 0; k < total.length; k++) {
            Need<S> wanted = needs.get(first.get(kinds.get(k)));
            boolean[] row = takes[k];
            if (full.stream().anyMatch(stack -> row[column.get(stack)])) {
                covered.add(new ItemSlots.Need<>(stack -> row[column.get(stack)], total[k]));
            } else if (wanted.sample() != null) {
                // The one slot its item gets holds that id with other data, which does not serve it.
                return false;
            } else {
                unknown++;
            }
        }

        // Also useful: an ingredient more gets a stack of its own, for a player's stack that is not full.
        boolean another = served(takes, own + 1) > served(takes, own);
        List<S> samples = new ArrayList<>();
        for (int i = own + 1; i < full.size(); i++) {
            int at = i;
            if (covered.stream().anyMatch(need -> need.matches().test(full.get(at)))) {
                samples.add(full.get(i));
            }
        }
        List<S> with = new ArrayList<>(full.subList(0, own));
        with.add(full.get(own));
        int[] steps = new int[1];
        boolean found = new Choice<>(
                        items, covered, samples, full.get(own), another, inputs - own - 1 - unknown, steps, limit)
                .from(with, 0);
        searched.accept(steps[0]);
        if (!found && steps[0] >= MOST_STEPS) {
            lists.warnOnce(
                    recipe.list(),
                    recipe.id(),
                    "pipes gave up " + machine,
                    "Pipes brought nothing for recipe " + recipe.id() + " in " + machine
                            + ": the search for what to bring was cut off");
        }
        return found;
    }

    /**
     * Whether what only one item serves already rules the recipe out, whatever lies there or is offered.
     */
    private static <S> boolean neverFits(List<Need<S>> needs, int inputs, ItemStacks<S> items) {
        Map<String, Integer> totals = new HashMap<>();
        Map<String, Integer> limits = new HashMap<>();
        for (Need<S> need : needs) {
            if (need.exact() && need.sample() != null) {
                totals.merge(items.id(need.sample()), need.count(), Integer::sum);
                limits.put(items.id(need.sample()), items.maxCount(need.sample()));
            }
        }
        return totals.size() > inputs
                || totals.entrySet().stream().anyMatch(total -> total.getValue() > limits.get(total.getKey()));
    }

    /**
     * Searches which samples to add in the free slots. More stacks never cover less, so a branch ends as soon as even
     * all the samples left would not do, or the ingredients still open need more slots than are free.
     */
    private record Choice<S>(
            ItemStacks<S> items,
            List<ItemSlots.Need<S>> needs,
            List<S> samples,
            S offered,
            boolean another,
            int spare,
            int[] steps,
            int limit) {

        /** @param with what lies there, the offered item and the samples chosen so far */
        boolean from(List<S> with, int next) {
            if (spare < 0 || steps[0] >= limit) {
                return false;
            }
            steps[0]++;
            if (ItemSlots.covers(items, needs, with)) {
                // Where it does without the offered item, it does so with any more samples too.
                if (another) {
                    return true;
                }
                List<S> without = new ArrayList<>(with);
                without.removeIf(stack -> stack == offered);
                return !ItemSlots.covers(items, needs, without);
            }
            List<S> all = new ArrayList<>(with);
            all.addAll(samples.subList(next, samples.size()));
            int free = spare - (int) with.stream().filter(samples::contains).count();
            if (free <= 0 || !ItemSlots.covers(items, needs, all) || apart(with) > free) {
                return false;
            }
            for (int i = next; i < samples.size(); i++) {
                List<S> more = new ArrayList<>(with);
                more.add(samples.get(i));
                if (from(more, i + 1)) {
                    return true;
                }
            }
            return false;
        }

        /** @return at least this many more stacks are needed: open ingredients that no one sample serves together */
        private int apart(List<S> with) {
            List<S> used = new ArrayList<>();
            int count = 0;
            for (ItemSlots.Need<S> need : needs) {
                if (with.stream().anyMatch(need.matches())) {
                    continue;
                }
                List<S> serving = samples.stream().filter(need.matches()).toList();
                if (serving.stream().noneMatch(used::contains)) {
                    used.addAll(serving);
                    count++;
                }
            }
            return count;
        }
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
