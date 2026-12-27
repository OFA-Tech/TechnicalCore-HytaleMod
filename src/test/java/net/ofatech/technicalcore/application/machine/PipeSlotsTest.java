package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.machine.ItemSlotsTest.Items;
import net.ofatech.technicalcore.application.machine.ItemSlotsTest.Stack;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.FaceMode;
import net.ofatech.technicalcore.domain.pipe.Filter;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.pipe.PipeGrid;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class PipeSlotsTest {

    private final Items items = new Items();

    @Test
    void aSetThatFitsMovesTheWholeTypedSet() {
        Box box = new Box(null, null, null);
        PipeSlots<Stack> machine = machine(box, recipe("alloy", only("iron"), only("coal")));
        Box chest = new Box(stack("iron", 10), stack("coal", 10));

        assertThat(chest(chest).moveAll(Map.of(0, 2L, 1, 1L), machine)).isTrue();

        assertThat(box.slots).containsExactly(stack("iron", 2), stack("coal", 1), null);
        assertThat(chest.slots).containsExactly(stack("iron", 8), stack("coal", 9));
    }

    @Test
    void aSetWithOnePieceShortMovesNothingAtAll() {
        Box box = new Box(null, null, null);
        PipeSlots<Stack> machine = machine(box, recipe("alloy", only("iron"), only("coal")));
        Box chest = new Box(stack("iron", 2), stack("coal", 0));

        assertThat(chest(chest).moveAll(Map.of(0, 2L, 1, 1L), machine)).isFalse();

        assertThat(box.slots).containsExactly(null, null, null);
        assertThat(chest.slots).containsExactly(stack("iron", 2), stack("coal", 0));
    }

    @Test
    void twoItemsThatServeTheSameIngredientNeverFillBothSlots() {
        Box box = new Box(null, null, null);
        PipeSlots<Stack> machine = machine(box, recipe("alloy", bar(), only("coal")));
        Box chest = new Box(stack("iron_a", 5), stack("iron_b", 5), stack("coal", 5));

        for (int slot = 0; slot < 3; slot++) {
            chest(chest).move(slot, 5, machine);
        }

        assertThat(box.slots).containsExactly(stack("iron_a", 5), stack("coal", 5), null);
    }

    @Test
    void theFirstItemsOfTwoRecipesNeverFillBothSlots() {
        Box box = new Box(null, null, null);
        PipeSlots<Stack> machine =
                machine(box, recipe("glass", only("rock"), only("sand")), recipe("steel", only("iron"), only("coal")));
        Box chest = new Box(stack("rock", 5), stack("iron", 5), stack("sand", 5));

        for (int slot = 0; slot < 3; slot++) {
            chest(chest).move(slot, 5, machine);
        }

        assertThat(box.slots).containsExactly(stack("rock", 5), stack("sand", 5), null);
    }

    @Test
    void aSlotWithSomethingUselessLeavesRoomOnlyForARecipeThatStillFits() {
        Box box = new Box(stack("dirt", 1), null, null);
        PipeSlots<Stack> machine =
                machine(box, recipe("alloy", only("iron"), only("coal")), recipe("sand", only("rock")));
        Box chest = new Box(stack("iron", 5), stack("rock", 5));

        assertThat(chest(chest).move(0, 5, machine)).isZero();
        assertThat(chest(chest).move(1, 5, machine)).isEqualTo(5);
    }

    @Test
    void aStackThatAlreadyLiesThereIsFilledUpAlsoWhenNoNewSlotMayStart() {
        Box box = new Box(stack("iron", 1), stack("dirt", 1), null);
        PipeSlots<Stack> machine = machine(box, recipe("alloy", only("iron"), only("coal")));

        assertThat(chest(new Box(stack("iron", 4))).move(0, 4, machine)).isEqualTo(4);
    }

    @Test
    void anEarlierStackMovesToAnotherIngredientSoTheMissingOneStillGetsItsSlot() {
        Box box = new Box(stack("gold", 1), null, null);
        PipeSlots<Stack> machine = machine(box, recipe("plate", metal(), only("gold")));

        assertThat(chest(new Box(stack("iron", 5))).move(0, 5, machine)).isEqualTo(5);
    }

    @Test
    void anOverlapNeedsASecondKnownItemNotTheSumInOneStack() {
        Box box = new Box(null, null, null);
        PipeSlots<Stack> machine = machine(box, recipe("plate", only("gold", 8), metal(8)));

        assertThat(chest(new Box(stack("gold", 10))).move(0, 10, machine)).isZero();
        assertThat(chest(new Box(stack("iron", 10))).move(0, 10, machine)).isEqualTo(10);
        assertThat(chest(new Box(stack("gold", 10))).move(0, 10, machine)).isEqualTo(10);
    }

    @Test
    void twoIngredientsNoSampleIsKnownForCanStillStart() {
        Box box = new Box(null, null, null);
        PipeSlots<Stack> machine = machine(
                box,
                recipe(
                        "tags",
                        new PipeRecipes.Need<>("wood", stack -> stack.id().equals("oak"), null, 1),
                        new PipeRecipes.Need<>("stone", stack -> stack.id().equals("slate"), null, 1)));

        assertThat(chest(new Box(stack("oak", 1))).move(0, 1, machine)).isEqualTo(1);
        assertThat(chest(new Box(stack("slate", 1))).move(0, 1, machine)).isEqualTo(1);
    }

    /** One recipe of a random round, with what each ingredient takes. */
    private record Tried(List<PipeRecipes.Need<Stack>> needs, List<Set<String>> takes) {}

    @Test
    void whateverPipesStartSomeRecipeCanStillBeMade() {
        List<String> plain = List.of("a", "b", "c", "d", "e");
        // "a#x" is an "a" with other data: one item for a slot, another one for a recipe.
        List<String> ids = List.of("a", "b", "c", "d", "e", "a#x", "b#x");
        int started = 0;
        int run = 0;
        for (int round = 0; round < 20_000; round++) {
            Random random = new Random(round);
            Map<String, Integer> limits = new HashMap<>();
            plain.forEach(id -> limits.put(id, random.nextBoolean() ? 10 : 4));
            ItemStacks<Stack> limited = new Limited(limits);
            int inputs = 1 + random.nextInt(3);
            List<Tried> recipes = new ArrayList<>();
            Set<String> samples = new HashSet<>();
            for (int recipe = random.nextInt(3) == 0 ? 2 : 1; recipe > 0; recipe--) {
                Tried tried = new Tried(new ArrayList<>(), new ArrayList<>());
                for (int need = random.nextInt(3); need >= 0; need--) {
                    String sample = plain.get(random.nextInt(5));
                    boolean exact = random.nextInt(4) == 0;
                    Set<String> wanted = new HashSet<>(List.of(sample));
                    ids.stream().filter(id -> !exact && random.nextInt(3) == 0).forEach(wanted::add);
                    Object kind = exact ? sample : wanted;
                    int count = 1 + random.nextInt(9);
                    // An equal kind a second time, now and then.
                    for (int twice = random.nextInt(5) == 0 ? 2 : 1; twice > 0; twice--) {
                        tried.takes().add(wanted);
                        tried.needs()
                                .add(new PipeRecipes.Need<>(
                                        kind, stack -> wanted.contains(stack.id()), stack(sample, 1), count, exact));
                    }
                    samples.add(sample);
                }
                recipes.add(tried);
            }
            Box box = new Box(new Stack[inputs]);
            box.limits = limited;
            List<String> order = new ArrayList<>(ids);
            Collections.shuffle(order, random);
            // What a player put there before.
            boolean byHand = random.nextInt(4) == 0;
            if (byHand) {
                String there = order.get(random.nextInt(ids.size()));
                box.slots[random.nextInt(inputs)] = stack(there, 1 + random.nextInt(limited.maxCount(stack(there, 1))));
            }
            Stack[] before = box.slots.clone();
            AddonLists lists = new AddonLists(new FakeClashes(), new RecordingLog());
            List<PipeRecipes.Candidate<Stack>> candidates = new ArrayList<>();
            for (Tried tried : recipes) {
                candidates.add(new PipeRecipes.Candidate<>("recipes", "test:r" + candidates.size(), tried::needs));
            }
            PipeRecipes.Kept<Stack> kept = round % 2 == 0 ? new PipeRecipes.Kept<>() : null;
            PipeSlots<Stack> machine = PipeSlots.machine(
                    limited,
                    box,
                    inputs,
                    inputs,
                    stack -> true,
                    (stack, present) -> kept == null
                            ? PipeRecipes.starts(lists, "test:machine", candidates, stack, present, inputs, limited)
                            : kept.starts(lists, "test:machine", 100, candidates, stack, present, inputs, limited));
            // Everything the recipes name a sample of is there, and maybe more.
            boolean endless = random.nextBoolean();
            List<Stack> offered = order.stream()
                    .filter(id -> samples.contains(id) || random.nextBoolean())
                    .map(id -> stack(id, limited.maxCount(stack(id, 1))))
                    .map(full -> endless ? full : stack(full.id(), 1 + random.nextInt(full.count())))
                    .toList();
            Box chest = new Box(offered.toArray(Stack[]::new));
            int moves = 12 * offered.size();
            for (int move = 0; move < moves + 6 * offered.size(); move++) {
                // First one by one in any order, then pass after pass until nothing more moves.
                int slot = move < moves ? random.nextInt(offered.size()) : move % offered.size();
                PipeSlots.chest(limited, chest, offered.size())
                        .move(slot, move < moves ? 1 + random.nextInt(4) : 100, machine);
                if (endless) {
                    chest.slots[slot] = offered.get(slot);
                }
            }
            String what = "round %s: %s slots, %s from %s (endless %s), before %s, now %s"
                    .formatted(
                            round,
                            inputs,
                            recipes.stream().map(Tried::takes).toList(),
                            offered,
                            endless,
                            Arrays.toString(before),
                            Arrays.toString(box.slots));
            boolean startedOne = false;
            for (int slot = 0; slot < inputs; slot++) {
                startedOne |= before[slot] == null && box.slots[slot] != null;
            }
            if (startedOne) {
                started++;
                assertThat(possible(recipes, box.slots, samples, limits))
                        .as(what)
                        .isTrue();
                // With a chest that never runs out of anything that lies there, the machine really starts.
                if (endless
                        && Arrays.stream(box.slots)
                                .allMatch(there ->
                                        there == null || offered.stream().anyMatch(o -> o.id().equals(there.id())))) {
                    run++;
                    assertThat(recipes.stream()
                                    .anyMatch(tried ->
                                            canStart(tried.takes(), tried.needs(), box.slots, 0, new int[inputs])))
                            .as(what)
                            .isTrue();
                }
            } else if (!byHand) {
                // No recipe can be made from its own items and any one that the chest holds.
                for (Tried tried : recipes) {
                    for (Stack first : offered) {
                        Set<String> known = new HashSet<>(List.of(first.id()));
                        tried.needs().forEach(need -> known.add(need.sample().id()));
                        assertThat(possible(List.of(tried), box.slots, known, limits))
                                .as(what)
                                .isFalse();
                    }
                }
            }
        }
        assertThat(started).isGreaterThan(5_000);
        assertThat(run).isGreaterThan(2_000);
    }

    private static String plain(String id) {
        return id.split("#")[0];
    }

    /**
     * Fills every slot up, puts full stacks of samples into the free ones every way, and tries each recipe. It gives one
     * item only one slot on purpose, the same limit pipes have.
     */
    private static boolean possible(
            List<Tried> recipes, Stack[] slots, Set<String> samples, Map<String, Integer> limits) {
        Stack[] full = new Stack[slots.length];
        for (int i = 0; i < slots.length; i++) {
            full[i] = slots[i] == null ? null : stack(slots[i].id(), limits.get(plain(slots[i].id())));
        }
        return fill(recipes, full, 0, List.copyOf(samples), limits);
    }

    private static boolean fill(
            List<Tried> recipes, Stack[] slots, int slot, List<String> samples, Map<String, Integer> limits) {
        if (slot == slots.length) {
            return recipes.stream()
                    .anyMatch(tried -> canStart(tried.takes(), tried.needs(), slots, 0, new int[slots.length]));
        }
        if (slots[slot] != null) {
            return fill(recipes, slots, slot + 1, samples, limits);
        }
        boolean works = fill(recipes, slots, slot + 1, samples, limits);
        for (String id : samples) {
            // One item never takes two slots through pipes.
            if (!works
                    && Arrays.stream(slots)
                            .noneMatch(
                                    there -> there != null && plain(there.id()).equals(plain(id)))) {
                slots[slot] = stack(id, limits.get(plain(id)));
                works = fill(recipes, slots, slot + 1, samples, limits);
                slots[slot] = null;
            }
        }
        return works;
    }

    private static List<Integer> counts(List<PipeRecipes.Need<Stack>> needs) {
        return needs.stream().map(PipeRecipes.Need::count).toList();
    }

    /** Takes the ingredients item by item, trying every slot for each. */
    private static boolean canStart(
            List<Set<String>> takes, List<PipeRecipes.Need<Stack>> needs, Stack[] slots, int need, int[] used) {
        if (need == needs.size()) {
            return true;
        }
        return give(takes, needs, slots, need, used, needs.get(need).count(), 0);
    }

    private static boolean give(
            List<Set<String>> takes,
            List<PipeRecipes.Need<Stack>> needs,
            Stack[] slots,
            int need,
            int[] used,
            int missing,
            int slot) {
        if (missing == 0) {
            return canStart(takes, needs, slots, need + 1, used);
        }
        if (slot == slots.length) {
            return false;
        }
        boolean usable = slots[slot] != null && takes.get(need).contains(slots[slot].id());
        int most = usable ? Math.min(missing, slots[slot].count() - used[slot]) : 0;
        for (int taken = most; taken >= 0; taken--) {
            used[slot] += taken;
            boolean works = give(takes, needs, slots, need, used, missing - taken, slot + 1);
            used[slot] -= taken;
            if (works) {
                return true;
            }
        }
        return false;
    }

    @Test
    void manyRecipesAskTheMatcherOnlyAsOftenAsNeeded() {
        AtomicInteger calls = new AtomicInteger();
        List<PipeRecipes.Candidate<Stack>> recipes = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            List<PipeRecipes.Need<Stack>> needs = new ArrayList<>();
            for (String id : List.of("in" + i, "coal", "flux" + i)) {
                needs.add(new PipeRecipes.Need<>(
                        id,
                        stack -> {
                            calls.incrementAndGet();
                            return stack.id().equals(id);
                        },
                        stack(id, 1),
                        1));
            }
            recipes.add(new PipeRecipes.Candidate<>("recipes", "test:r" + i, () -> needs));
        }
        AddonLists lists = new AddonLists(new FakeClashes(), new RecordingLog());

        assertThat(PipeRecipes.starts(lists, "test:machine", recipes, stack("dirt", 1), List.of(), 9, items))
                .isFalse();
        assertThat(calls).hasValue(600);

        calls.set(0);
        assertThat(PipeRecipes.starts(
                        lists, "test:machine", recipes, stack("in199", 1), List.of(stack("coal", 1)), 9, items))
                .isTrue();
        // Three for each recipe that does not take it, and each ingredient of the one that does against three stacks.
        assertThat(calls.get()).isEqualTo(199 * 3 + 9);
    }

    /** Every ingredient takes every item, so no branch is cut before all the free slots are full. */
    @Test
    void aSearchThatRunsOutOfStepsAnswersNo() {
        List<PipeRecipes.Need<Stack>> needs = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            needs.add(new PipeRecipes.Need<>("any" + i, stack -> true, stack("m" + i, 1), 8));
        }
        List<Integer> steps = new ArrayList<>();
        RecordingLog log = new RecordingLog();
        AddonLists lists = new AddonLists(new FakeClashes(), log);
        var hard = new PipeRecipes.Candidate<Stack>("recipes", "test:hard", () -> needs);

        boolean starts = PipeRecipes.starts(
                lists, "test:machine", List.of(hard), stack("x", 1), List.of(), 9, items, steps::add);

        assertThat(starts).isFalse();
        assertThat(steps).containsExactly(2_000);
        assertThat(log.lines).singleElement().asString().contains("test:hard").doesNotContain("cannot run");
    }

    /** 200 recipes that share one tag ingredient, with many items known for it. */
    @Test
    void searchesOfOrdinaryRecipesStayFarBelowTheLimit() {
        Predicate<Stack> tag = stack -> stack.id().startsWith("log");
        List<PipeRecipes.Candidate<Stack>> recipes = new ArrayList<>();
        for (int r = 0; r < 200; r++) {
            List<PipeRecipes.Need<Stack>> needs = new ArrayList<>();
            needs.add(new PipeRecipes.Need<>("tag", tag, stack("log0", 1), 4));
            for (int i = 0; i < 7; i++) {
                String id = "part" + r + "_" + i;
                needs.add(new PipeRecipes.Need<>(id, stack -> stack.id().equals(id), stack(id, 1), 2, true));
            }
            // Two more of the tag's family, so there is something to choose between.
            needs.add(new PipeRecipes.Need<>("log1", stack -> stack.id().equals("log1"), stack("log1", 1), 10));
            needs.add(new PipeRecipes.Need<>("tag2", tag, stack("log2", 1), 8));
            recipes.add(new PipeRecipes.Candidate<>("recipes", "test:r" + r, () -> needs));
        }
        List<Integer> steps = new ArrayList<>();
        AddonLists lists = new AddonLists(new FakeClashes(), new RecordingLog());
        List<Stack> present = List.of(stack("log3", 1), stack("log4", 1));

        for (int inputs = 1; inputs <= 16; inputs++) {
            PipeRecipes.starts(lists, "test:machine", recipes, stack("log5", 1), present, inputs, items, steps::add);
        }

        assertThat(steps).allMatch(each -> each < 200);
    }

    @Test
    void anAnswerIsKeptUntilTheNextClearAndThenAskedAgain() {
        List<PipeRecipes.Need<Stack>> need = List.of(new PipeRecipes.Need<>("x", stack -> true, stack("x", 1), 1));
        var recipes = List.of(new PipeRecipes.Candidate<>("recipes", "test:one", () -> need));
        AddonLists lists = new AddonLists(new FakeClashes(), new RecordingLog());
        PipeRecipes.Kept<Stack> kept = new PipeRecipes.Kept<>();
        List<Integer> searches = new ArrayList<>();
        Runnable ask = () ->
                kept.starts(lists, "test:machine", 100, recipes, stack("x", 1), List.of(), 9, items, searches::add);

        ask.run();
        ask.run();
        assertThat(searches).hasSize(1);
        kept.clear();
        ask.run();

        assertThat(searches).hasSize(2);
    }

    @Test
    void oneQuestionHasABudgetAndEveryRecipeStillGetsItsTurn() {
        List<PipeRecipes.Need<Stack>> hard = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            hard.add(new PipeRecipes.Need<>("any" + i, stack -> true, stack("m" + i, 1), 8));
        }
        List<PipeRecipes.Candidate<Stack>> recipes = new ArrayList<>();
        // One cheap search first, so the budget does not divide evenly into whole ones.
        List<PipeRecipes.Need<Stack>> tooMuch =
                List.of(new PipeRecipes.Need<>("x", stack -> true, stack("x", 1), 10_000));
        recipes.add(new PipeRecipes.Candidate<>("recipes", "test:cheap", () -> tooMuch));
        for (int i = 0; i < 200; i++) {
            recipes.add(new PipeRecipes.Candidate<>("recipes", "test:hard" + i, () -> hard));
        }
        List<PipeRecipes.Need<Stack>> easy = List.of(new PipeRecipes.Need<>("x", stack -> true, stack("x", 1), 1));
        recipes.add(new PipeRecipes.Candidate<>("recipes", "test:good", () -> easy));
        RecordingLog log = new RecordingLog();
        AddonLists lists = new AddonLists(new FakeClashes(), log);
        PipeRecipes.Kept<Stack> kept = new PipeRecipes.Kept<>();
        List<Integer> steps = new ArrayList<>();
        // Two items asked about in turn, as two pipes at one machine would.
        Set<String> served = new HashSet<>();

        for (int tick = 0; tick < 100 && served.size() < 2; tick++) {
            // Another size of tank each tick, as upgrades or what lies in them make it.
            for (String id : List.of("x", "y")) {
                steps.clear();
                if (kept.starts(lists, "test:machine", tick, recipes, stack(id, 1), List.of(), 9, items, steps::add)) {
                    served.add(id);
                }
                assertThat(steps.stream().mapToInt(each -> each).sum()).isLessThanOrEqualTo(PipeRecipes.QUESTION_STEPS);
            }
            kept.clear();
        }

        assertThat(served).containsExactlyInAnyOrder("x", "y");
        assertThat(log.lines)
                .filteredOn(line -> line.contains("too many hard recipes"))
                .hasSize(1);
        assertThat(log.lines).noneMatch(line -> line.contains("cannot run"));
    }

    private static PipeRecipes.Need<Stack> only(String id, int count) {
        return new PipeRecipes.Need<>(id, stack -> stack.id().equals(id), stack(id, 1), count, true);
    }

    private static PipeRecipes.Need<Stack> metal(int count) {
        return new PipeRecipes.Need<>("metal", metal().matches(), null, count);
    }

    /** Stacks as high as each item says. */
    private class Limited implements ItemStacks<Stack> {
        private final Map<String, Integer> limits;

        private Limited(Map<String, Integer> limits) {
            this.limits = limits;
        }

        @Override
        public String id(Stack stack) {
            return plain(stack.id());
        }

        @Override
        public int count(Stack stack) {
            return stack.count();
        }

        @Override
        public Stack withCount(Stack stack, int count) {
            return new Stack(stack.id(), count);
        }

        @Override
        public int maxCount(Stack stack) {
            return limits.getOrDefault(plain(stack.id()), 10);
        }

        @Override
        public boolean same(Stack one, Stack other) {
            return one.id().equals(other.id());
        }

        @Override
        public Object write(Stack stack) {
            return items.write(stack);
        }

        @Override
        public Stack read(Object saved) {
            return items.read(saved);
        }
    }

    @Test
    void nothingStartsThatIsNotNeededOrHasNoRoomLeftForTheRest() {
        var alloy = recipe("alloy", bar(), only("coal"));
        assertThat(starts(alloy, stack("iron_b", 1), 3, stack("iron_a", 1))).isFalse();

        // One gold stack serves both.
        var plate = recipe("plate", only("gold", 1), metal(1));
        assertThat(starts(plate, stack("gold", 1), 1)).isTrue();
        // Three that overlap, in two slots: gold serves two of them, iron two.
        var three = recipe("three", only("gold", 1), metal(1), only("iron", 1));
        assertThat(starts(three, stack("gold", 1), 2)).isTrue();
        assertThat(starts(three, stack("gold", 1), 1)).isFalse();

        // The ingredient nothing is known for keeps a slot free.
        var tags = recipe(
                "tags",
                new PipeRecipes.Need<>("wood", stack -> stack.id().equals("oak"), null, 1),
                new PipeRecipes.Need<>("stone", stack -> stack.id().equals("slate"), null, 1));
        assertThat(starts(tags, stack("oak", 1), 2, stack("dirt", 1))).isFalse();
    }

    @Test
    void onlyAListedRecipeThatCanNeverRunThroughPipesIsWarnedAbout() {
        RecordingLog log = new RecordingLog();
        AddonLists lists = new AddonLists(new FakeClashes(), log);
        List<PipeRecipes.Need<Stack>> needs = List.of(only("iron", 20));
        for (String list : List.of(AddonLists.BENCH, AddonLists.RECIPES)) {
            var recipe = new PipeRecipes.Candidate<Stack>(list, "test:" + list, () -> needs);
            PipeRecipes.starts(lists, "test:machine", List.of(recipe), stack("iron", 1), List.of(), 2, items);
        }

        assertThat(log.lines).singleElement().asString().contains("test:recipes");
    }

    @Test
    void theWarningIsGivenOnlyForWhatHoldsForGoodAndOncePerMachine() {
        RecordingLog log = new RecordingLog();
        AddonLists lists = new AddonLists(new FakeClashes(), log);
        var tooMany = recipe("kinds", only("gold"), only("coal"));
        var tooHigh = recipe("high", only("gold", 11));
        // The first item known for it stacks to 10, but another one may stack higher.
        var any =
                recipe("any", new PipeRecipes.Need<>("wood", stack -> stack.id().equals("oak"), stack("oak", 1), 80));
        // What only one item serves is already too much, whatever the unknown one turns out to be.
        var unknown = recipe(
                "unknown",
                only("gold", 11),
                new PipeRecipes.Need<>("stone", stack -> stack.id().equals("slate"), null, 1));
        for (var recipe : List.of(tooMany, tooHigh, any, unknown)) {
            for (String machine : List.of("test:press", "test:mill", "test:press")) {
                String offered = recipe.id().equals("any") ? "oak" : "gold";
                assertThat(PipeRecipes.starts(lists, machine, List.of(recipe), stack(offered, 1), List.of(), 1, items))
                        .isFalse();
            }
        }

        assertThat(log.lines).hasSize(6);
        assertThat(log.lines).filteredOn(line -> line.contains("unknown")).hasSize(2);
        assertThat(log.lines).filteredOn(line -> line.contains("kinds")).hasSize(2);
        assertThat(log.lines).filteredOn(line -> line.contains("high")).hasSize(2);
        assertThat(log.lines).filteredOn(line -> line.contains("test:mill")).hasSize(3);
    }

    @Test
    void oneIngredientIsMadeUpFromSeveralItems() {
        // A stack holds 10, so gold and iron together make up the twelve.
        var plate = recipe("plate", metal(12), only("gold", 1));
        assertThat(starts(plate, stack("gold", 1), 3, stack("iron", 1))).isTrue();

        Box box = new Box(null, null, null);
        var twelve = recipe("twelve", new PipeRecipes.Need<>("metal", metal().matches(), stack("iron", 1), 12));
        Box chest = new Box(stack("gold", 10), stack("iron", 10));
        for (int slot = 0; slot < 2; slot++) {
            chest(chest).move(slot, 10, machine(box, twelve));
        }
        assertThat(box.slots).containsExactly(stack("gold", 10), stack("iron", 10), null);
    }

    @Test
    void aKeptAnswerTellsStacksWithOtherDataApart() {
        var kept = new PipeRecipes.Kept<Stack>();
        var recipes = List.of(recipe("cell", only("cell"), only("coal")));
        var stacks = new Limited(new HashMap<>());
        AddonLists lists = new AddonLists(new FakeClashes(), new RecordingLog());

        assertThat(kept.starts(lists, "test:machine", 100, recipes, stack("cell#full", 1), List.of(), 2, stacks))
                .isFalse();
        assertThat(kept.starts(lists, "test:machine", 100, recipes, stack("cell", 1), List.of(), 2, stacks))
                .isTrue();
        assertThat(kept.starts(
                        lists,
                        "test:machine",
                        100,
                        recipes,
                        stack("coal", 1),
                        List.of(stack("cell#full", 1)),
                        2,
                        stacks))
                .isFalse();
        assertThat(kept.starts(
                        lists, "test:machine", 100, recipes, stack("coal", 1), List.of(stack("cell", 1)), 2, stacks))
                .isTrue();
    }

    @Test
    void ingredientsThatNeedMoreSlotsThanAreFreeAreGivenUpAtOnce() {
        AtomicInteger counted = new AtomicInteger();
        ItemStacks<Stack> counting = new Limited(new HashMap<>()) {
            @Override
            public int maxCount(Stack stack) {
                return 10;
            }

            @Override
            public int count(Stack stack) {
                counted.incrementAndGet();
                return stack.count();
            }
        };
        List<PipeRecipes.Need<Stack>> needs = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            needs.add(only("in" + i, 1));
        }
        var recipe = new PipeRecipes.Candidate<Stack>("recipes", "test:wide", () -> needs);
        // Every need is exact, so only the dirt in one slot keeps 16 kinds from fitting 16 slots.
        assertThat(PipeRecipes.starts(
                        new AddonLists(new FakeClashes(), new RecordingLog()),
                        "test:machine",
                        List.of(recipe),
                        stack("in0", 1),
                        List.of(stack("dirt", 1)),
                        16,
                        counting))
                .isFalse();
        assertThat(counted.get()).isLessThan(200);
    }

    private boolean starts(PipeRecipes.Candidate<Stack> recipe, Stack offered, int inputs, Stack... present) {
        return PipeRecipes.starts(
                new AddonLists(new FakeClashes(), new RecordingLog()),
                "test:machine",
                List.of(recipe),
                offered,
                List.of(present),
                inputs,
                items);
    }

    private static PipeRecipes.Need<Stack> metal() {
        return new PipeRecipes.Need<>(
                "metal", stack -> stack.id().equals("gold") || stack.id().equals("iron"), null, 1);
    }

    @SafeVarargs
    @SuppressWarnings("varargs")
    private PipeSlots<Stack> machine(Box box, PipeRecipes.Candidate<Stack>... recipes) {
        AddonLists lists = new AddonLists(new FakeClashes(), new RecordingLog());
        return PipeSlots.machine(
                items,
                box,
                2,
                3,
                stack -> true,
                (stack, present) ->
                        PipeRecipes.starts(lists, "test:machine", List.of(recipes), stack, present, 2, items));
    }

    @SafeVarargs
    @SuppressWarnings("varargs")
    private static PipeRecipes.Candidate<Stack> recipe(String id, PipeRecipes.Need<Stack>... needs) {
        return new PipeRecipes.Candidate<>("recipes", id, () -> List.of(needs));
    }

    private static PipeRecipes.Need<Stack> only(String id) {
        return new PipeRecipes.Need<>(id, stack -> stack.id().equals(id), stack(id, 1), 1, true);
    }

    private static PipeRecipes.Need<Stack> bar() {
        return new PipeRecipes.Need<>("bar", stack -> stack.id().startsWith("iron"), null, 1);
    }

    @Test
    void fillsMatchingStacksBeforeEmptySlots() {
        Box from = new Box(stack("ore", 5));
        Box to = new Box(null, stack("coal", 1), stack("ore", 8));

        assertThat(chest(from).move(0, 5, chest(to))).isEqualTo(5);

        assertThat(from.slots).containsExactly((Stack) null);
        assertThat(to.slots).containsExactly(stack("ore", 3), stack("coal", 1), stack("ore", 10));
    }

    @Test
    void movesNoMoreThanAskedAndKeepsWhatDoesNotFit() {
        Box from = new Box(stack("ore", 5));
        Box to = new Box(stack("ore", 9), stack("coal", 1));

        assertThat(chest(from).move(0, 3, chest(to))).isEqualTo(1);
        assertThat(from.slots).containsExactly(stack("ore", 4));

        assertThat(chest(from).move(0, 3, chest(to))).isZero();
        assertThat(from.slots).containsExactly(stack("ore", 4));
        assertThat(to.slots).containsExactly(stack("ore", 10), stack("coal", 1));

        Box empty = new Box((Stack) null);
        assertThat(chest(from).move(0, 3, chest(empty))).isEqualTo(3);
        assertThat(empty.slots).containsExactly(stack("ore", 3));
    }

    @Test
    void aMachineGivesOnlyItsResultsAndTakesOnlyIntoItsInputs() {
        Box box = new Box(stack("ore", 1), null, null, stack("bar", 2));
        PipeSlots<Stack> machine =
                PipeSlots.machine(items, box, 2, 4, stack -> items.id(stack).equals("ore"));

        assertThat(machine.slots()).isEqualTo(2);
        assertThat(machine.offered(0)).isNull();
        assertThat(machine.offered(1)).isEqualTo("bar");

        Box chest = new Box(stack("coal", 4), stack("ore", 4), null);
        assertThat(chest(chest).move(0, 4, machine)).isZero();
        assertThat(chest(chest).move(1, 4, machine)).isEqualTo(4);
        assertThat(machine.move(1, 8, chest(chest))).isEqualTo(2);

        assertThat(box.slots).containsExactly(stack("ore", 5), null, null, null);
        assertThat(chest.slots).containsExactly(stack("coal", 4), stack("bar", 2), null);
    }

    @Test
    void oneIngredientNeverTakesTheRoomOfTheOther() {
        Box box = new Box(null, null, null);
        PipeSlots<Stack> machine = PipeSlots.machine(items, box, 2, 3, stack -> true);
        Box chest = new Box(stack("ore", 10), stack("ore", 10), stack("coal", 10));

        assertThat(chest(chest).move(0, 10, machine)).isEqualTo(10);
        assertThat(chest(chest).move(1, 10, machine)).isZero();
        assertThat(chest(chest).move(2, 10, machine)).isEqualTo(10);

        assertThat(box.slots).containsExactly(stack("ore", 10), stack("coal", 10), null);
        assertThat(chest.slots).containsExactly(null, stack("ore", 10), null);
    }

    @Test
    void whatDoesNotFitTheFirstInputSlotStaysInTheChest() {
        Box box = new Box(stack("ore", 8), null, null);
        Box chest = new Box(stack("ore", 5));

        assertThat(chest(chest).move(0, 5, PipeSlots.machine(items, box, 2, 3, stack -> true)))
                .isEqualTo(2);

        assertThat(box.slots).containsExactly(stack("ore", 10), null, null);
        assertThat(chest.slots).containsExactly(stack("ore", 3));
    }

    @Test
    void aFurnaceIsFilledInItsFuelAndInputSlotsAndGivesOnlyItsResults() {
        // One fuel slot, two input slots, one result slot.
        Box box = new Box(null, null, null, stack("bar", 2));
        PipeSlots<Stack> furnace = PipeSlots.furnace(items, box, 1, 2, 4);
        assertThat(furnace.slots()).isEqualTo(1);
        assertThat(furnace.offered(0)).isEqualTo("bar");

        Box chest = new Box(stack("ore", 4), null);
        box.locked.add(0); // the fuel slot takes no ore
        assertThat(chest(chest).move(0, 4, furnace)).isEqualTo(4);
        assertThat(furnace.move(0, 8, chest(chest))).isEqualTo(2);

        assertThat(box.slots).containsExactly(null, stack("ore", 4), null, null);
        assertThat(chest.slots).containsExactly(stack("bar", 2), null);
    }

    @Test
    void whatBurnsAndIsAnIngredientGetsAFuelSlotAndOneInputSlot() {
        Box box = new Box(null, null, null, null);
        Box chest = new Box(stack("wood", 10), stack("wood", 10), stack("wood", 10));
        PipeSlots<Stack> furnace = PipeSlots.furnace(items, box, 1, 2, 4);

        assertThat(chest(chest).move(0, 10, furnace)).isEqualTo(10);
        assertThat(chest(chest).move(1, 10, furnace)).isEqualTo(10);
        assertThat(chest(chest).move(2, 10, furnace)).isZero();

        assertThat(box.slots).containsExactly(stack("wood", 10), stack("wood", 10), null, null);
    }

    @Test
    void aBenchWithoutFuelIsFilledFromItsFirstSlot() {
        // A tannery: two input slots, one result slot.
        Box box = new Box(null, null, stack("leather", 1));
        PipeSlots<Stack> tannery = PipeSlots.furnace(items, box, 0, 2, 3);
        Box chest = new Box(stack("hide", 4), null);

        assertThat(chest(chest).move(0, 4, tannery)).isEqualTo(4);
        assertThat(tannery.move(0, 8, chest(chest))).isEqualTo(1);

        assertThat(box.slots).containsExactly(stack("hide", 4), null, null);
        assertThat(chest.slots).containsExactly(stack("leather", 1), null);
    }

    @Test
    void aSlotThatRefusesIsSkipped() {
        Box from = new Box(stack("ore", 5));
        Box to = new Box(null, null);
        to.locked.add(0);

        assertThat(chest(from).move(0, 5, chest(to))).isEqualTo(5);
        assertThat(to.slots).containsExactly(null, stack("ore", 5));

        to.locked.add(1);
        assertThat(chest(to).move(1, 5, chest(from))).isZero();
        assertThat(to.slots).containsExactly(null, stack("ore", 5));
    }

    @Test
    void aFilterThatNamesALiquidAlsoMeansItsFullBucket() {
        Filter water = Filter.of(List.of("sciencecore:water"), false);
        assertThat(piped(water)).containsExactly(stack("bucket_water", 1), null, null);

        Filter allButWater = Filter.of(List.of("sciencecore:water"), true);
        assertThat(piped(allButWater)).containsExactly(stack("bucket", 1), stack("ore", 1), null);
    }

    /** What a chest with a full bucket, an empty one and ore sends through a pipe with this filter. */
    private Stack[] piped(Filter filter) {
        Box from = new Box(stack("bucket_water", 1), stack("bucket", 1), stack("ore", 1));
        Box to = new Box(null, null, null);
        PipeGrid grid = new PipeGrid();
        grid.add(
                new BlockPos(0, 0, 0),
                PipeType.carrying(ContentKind.ITEMS, 8).and(ContentKind.LIQUIDS, 1_000),
                Access.NOBODY,
                Map.of(
                        Face.WEST,
                        PipeFace.of(FaceMode.PULL, filter),
                        Face.EAST,
                        PipeFace.of(FaceMode.PUSH, Filter.NONE)));
        for (int i = 0; i < 200; i++) {
            grid.step(50, (pipe, face) -> chest(face == Face.WEST ? from : to));
        }
        return to.slots;
    }

    @Test
    void anEmptySlotGivesNothing() {
        assertThat(chest(new Box((Stack) null)).move(0, 5, chest(new Box((Stack) null))))
                .isZero();
    }

    @Test
    void twoViewsOfTheSameBoxAreTheSameContainer() {
        Box box = new Box(stack("ore", 5));

        assertThat(chest(box).identity()).isEqualTo(chest(box).identity());
        assertThat(chest(box).identity())
                .isNotEqualTo(chest(new Box(stack("ore", 5))).identity());
    }

    private PipeSlots<Stack> chest(Box box) {
        return PipeSlots.chest(items, box, box.slots.length);
    }

    private static Stack stack(String id, int count) {
        return new Stack(id, count);
    }

    /** Behaves like Hytale's slot to slot move: it swaps when the target holds something else. */
    private final class Box implements PipeSlots.Box<Stack> {
        private final Stack[] slots;
        private ItemStacks<Stack> limits = items;
        private final Set<Integer> locked = new HashSet<>();

        private Box(Stack... slots) {
            this.slots = slots;
        }

        @Override
        public Object identity() {
            return this;
        }

        @Override
        public Stack get(int slot) {
            return slots[slot];
        }

        @Override
        public void move(int slot, int count, PipeSlots.Box<Stack> into, int target) {
            Box to = (Box) into;
            if (locked.contains(slot) || to.locked.contains(target)) {
                return;
            }
            Stack stack = slots[slot];
            Stack there = to.slots[target];
            if (there != null && !items.same(stack, there)) {
                slots[slot] = there;
                to.slots[target] = stack;
                return;
            }
            int before = there == null ? 0 : items.count(there);
            int moved = Math.min(count, limits.maxCount(stack) - before);
            int rest = items.count(stack) - moved;
            to.slots[target] = items.withCount(stack, before + moved);
            slots[slot] = rest == 0 ? null : items.withCount(stack, rest);
        }

        @Override
        public String toString() {
            return Arrays.toString(slots);
        }
    }

    @Test
    void aMovedItemKeepsItsData() {
        Box from = new Box(stack("cell#full", 1));
        Box to = new Box((Stack) null);

        assertThat(chest(from).move(0, 1, chest(to))).isEqualTo(1);
        assertThat(to.slots).containsExactly(stack("cell#full", 1));
    }

    @Test
    void anAmountCountsTheSlotsOfTheSideAPipeUses() {
        PipeSlots<Stack> machine = PipeSlots.machine(
                items, new Box(stack("iron", 5), stack("coal", 2), stack("iron", 30)), 2, 3, any -> true);
        PipeSlots<Stack> chest = chest(new Box(stack("iron", 5), stack("coal", 2), stack("iron", 30)));

        assertThat(machine.count("iron", true, 100)).isEqualTo(5);
        assertThat(machine.count("iron", false, 100)).isEqualTo(30);
        assertThat(chest.count("iron", true, 100)).isEqualTo(35);
        assertThat(chest.count("iron", false, 100)).isEqualTo(35);
        assertThat(chest.count("iron", false, 7)).isEqualTo(7);
        assertThat(chest.offeredMatches(1, "coal")).isTrue();
        assertThat(chest.offeredMatches(1, "iron")).isFalse();
    }

    @Test
    void theSecondItemIsRefusedByEveryTargetSlotMoveAllIsFalseAndNothingChanges() {
        Box chest = new Box(stack("iron", 2), stack("coal", 1));
        Box target = new Box(null, null);
        target.locked.add(1); // the second target slot refuses coal

        assertThat(chest(chest).moveAll(Map.of(0, 2L, 1, 1L), chest(target))).isFalse();

        assertThat(chest.slots).containsExactly(stack("iron", 2), stack("coal", 1));
        assertThat(target.slots).containsExactly(null, null);
    }

    @Test
    void aTargetSlotThatTakesOnlyPartOfAStepPutsEverythingBack() {
        Box chest = new Box(stack("iron", 5));
        Box target = new Box(stack("iron", 8)); // room for only 2

        assertThat(chest(chest).moveAll(Map.of(0, 5L), chest(target))).isFalse();

        assertThat(chest.slots).containsExactly(stack("iron", 5));
        assertThat(target.slots).containsExactly(stack("iron", 8));
    }

    @Test
    void aFurnaceWhoseFuelSlotRefusesOreTakesTheSetThroughTheInputs() {
        Box furnaceBox = new Box(null, null, null, null);
        furnaceBox.locked.add(0); // the fuel slot takes no ore
        PipeSlots<Stack> furnace = PipeSlots.furnace(items, furnaceBox, 1, 2, 4);
        Box chest = new Box(stack("ore", 3), stack("coal", 2));

        assertThat(chest(chest).moveAll(Map.of(0, 3L, 1, 2L), furnace)).isTrue();

        assertThat(chest.slots).containsExactly(null, null);
        assertThat(furnaceBox.slots).containsExactly(null, stack("ore", 3), stack("coal", 2), null);
    }

    @Test
    void aMachineAsSourceCountsSlotNumbersFromItsFirstOutput() {
        Box machineBox = new Box(null, null, stack("iron", 5));
        PipeSlots<Stack> machine = machine(machineBox, recipe("plate", only("iron", 1)));
        Box chest = new Box((Stack) null);

        assertThat(machine.moveAll(Map.of(0, 5L), chest(chest))).isTrue();

        assertThat(machineBox.slots).containsExactly(null, null, null);
        assertThat(chest.slots).containsExactly(stack("iron", 5));
    }

    @Test
    void twentyOreIntoAnEmptyChestWithStacksOfTenFillsTwoSlots() {
        Box chest = new Box(stack("ore", 20));
        Box target = new Box((Stack) null, (Stack) null);

        assertThat(chest(chest).moveAll(Map.of(0, 20L), chest(target))).isTrue();

        assertThat(chest.slots).containsExactly((Stack) null);
        assertThat(target.slots).containsExactly(stack("ore", 10), stack("ore", 10));
    }

    @Test
    void theSameIdWithDifferentDataMovesIntoAChestButNotIntoAMachine() {
        Box chest = new Box(stack("cell#full", 1), stack("cell", 1));
        Box machineBox = new Box(null, null);
        PipeSlots<Stack> machine = machine(machineBox, recipe("cell", only("cell")));
        Box targetChest = new Box((Stack) null, (Stack) null);

        assertThat(chest(chest).moveAll(Map.of(0, 1L, 1, 1L), machine)).isFalse();
        assertThat(chest.slots).containsExactly(stack("cell#full", 1), stack("cell", 1));
        assertThat(machineBox.slots).containsExactly(null, null);

        assertThat(chest(chest).moveAll(Map.of(0, 1L, 1, 1L), chest(targetChest)))
                .isTrue();
        assertThat(chest.slots).containsExactly(null, null);
        assertThat(targetChest.slots).containsExactly(stack("cell#full", 1), stack("cell", 1));
    }

    @Test
    void aStepTheGameDoesOnlyPartOfIsPutBackToo() {
        Box chest = new Box(stack("iron", 5));
        chest.limits = new Limited(Map.of("iron", 3)); // the game moves only 3 of the planned 5
        Box target = new Box((Stack) null);

        assertThat(chest(chest).moveAll(Map.of(0, 5L), chest(target))).isFalse();

        assertThat(chest.slots).containsExactly(stack("iron", 5));
        assertThat(target.slots).containsExactly((Stack) null);
    }

    @Test
    void aSetNeverOpensASecondInputSlotForAnItem() {
        Box chest = new Box(stack("iron", 2));
        Box machineBox = new Box(stack("iron", 10), null, null);
        PipeSlots<Stack> machine = PipeSlots.machine(items, machineBox, 2, 3, stack -> true);

        assertThat(chest(chest).moveAll(Map.of(0, 2L), machine)).isFalse();

        assertThat(chest.slots).containsExactly(stack("iron", 2));
        assertThat(machineBox.slots).containsExactly(stack("iron", 10), null, null);
    }

    @Test
    void anItemTheMachineDoesNotAcceptMovesNothing() {
        Box chest = new Box(stack("dirt", 1));
        Box machineBox = new Box(null, null, null);
        PipeSlots<Stack> machine =
                PipeSlots.machine(items, machineBox, 2, 3, stack -> !stack.id().equals("dirt"));

        assertThat(chest(chest).moveAll(Map.of(0, 1L), machine)).isFalse();

        assertThat(chest.slots).containsExactly(stack("dirt", 1));
        assertThat(machineBox.slots).containsExactly(null, null, null);
    }

    @Test
    void anItemTheMachinesStartsRuleRefusesMovesNothing() {
        Box chest = new Box(stack("iron", 1));
        Box machineBox = new Box(null, null, null);
        PipeSlots<Stack> machine = machine(machineBox, recipe("plate", only("coal", 1)));

        assertThat(chest(chest).moveAll(Map.of(0, 1L), machine)).isFalse();

        assertThat(chest.slots).containsExactly(stack("iron", 1));
        assertThat(machineBox.slots).containsExactly(null, null, null);
    }
}
