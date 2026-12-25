package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.Host;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.TextItems;
import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.event.Subscription;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.FuelType;
import net.ofatech.technicalcore.domain.machine.ItemFacts;
import net.ofatech.technicalcore.domain.machine.ItemMatch;
import net.ofatech.technicalcore.domain.machine.Job;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineData;
import net.ofatech.technicalcore.domain.machine.MachineFormats;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.Recipe;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import net.ofatech.technicalcore.domain.machine.RecipeType.Ingredient;
import net.ofatech.technicalcore.domain.machine.RecipeType.Result;
import net.ofatech.technicalcore.domain.machine.UpgradeType;
import net.ofatech.technicalcore.domain.save.SaveFormat;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(30)
class RecipeListTest {

    private static final String PRESS = "test:press";

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final SaveFormat<MachineBlock<MachineData<String>>> format =
            MachineFormats.machine((String item) -> item, item -> (String) item);
    private final BlockPos at = new BlockPos(0, 0, 0);
    private final AtomicInteger rolls = new AtomicInteger();
    private PlacedBlocks<String> blocks;
    private Host host;
    private int rolled;

    @BeforeEach
    void machine() {
        lists.machines()
                .add(
                        "test",
                        PRESS,
                        0,
                        () -> MachineType.of("Press", List.of(MachineType.Tier.of(100_000, 500, Map.of())), 1));
        restart();
        host = load(null);
    }

    private void restart() {
        blocks = new PlacedBlocks<>("world", "", lists, new TextItems(), new DomainEventBus(log), log);
        blocks.dice = () -> {
            rolls.incrementAndGet();
            return rolled;
        };
    }

    private Host load(SavedData saved) {
        Host loaded = new Host();
        loaded.room = 3;
        SavedData data = saved == null ? powered(List.of()) : saved;
        blocks.load(at, BlockKind.MACHINE, PRESS, data, Face.UP, loaded);
        return loaded;
    }

    private SavedData powered(List<String> upgrades) {
        return format.write(new MachineBlock<>(
                PRESS, Access.NOBODY, new MachineData<>(1, upgrades, List.of(), 100_000, List.of())));
    }

    private Subscription recipe(String id, RecipeType recipe) {
        return lists.recipes().add("test", id, 0, () -> recipe);
    }

    private static RecipeType gems() {
        return RecipeType.of(
                "Press",
                500,
                List.of(new Ingredient("rock", 1)),
                List.of(new Result("sand", 1, 1_000), new Result("gem", 1, 250)));
    }

    private void run(int millis) {
        for (int i = 0; i < millis; i += 50) {
            blocks.step(50);
        }
    }

    private MachineData<String> saved() {
        return format.read(host.saved).value().value().data();
    }

    @Test
    void aRecipeOfOursIsMadeAndItsChanceDecides() {
        recipe("test:gems", gems());
        for (int roll : new int[] {249, 250}) {
            rolled = roll;
            host.outputs.clear();
            host.inputs.add("rock");

            run(2_000);

            assertThat(host.inputs).isEmpty();
            assertThat(host.outputs).isEqualTo(roll < 250 ? List.of("sand", "gem") : List.of("sand"));
        }
        assertThat(rolls).hasValue(2);
    }

    @Test
    void aRecipeOfAnotherBenchIsNotMade() {
        recipe(
                "test:other",
                RecipeType.of("Anvil", 500, List.of(new Ingredient("rock", 1)), List.of(new Result("sand", 1, 1_000))));
        host.inputs.add("rock");

        run(2_000);

        assertThat(host.inputs).containsExactly("rock");
    }

    @Test
    void theRecipeWithMoreIngredientsWinsThenTheOneWithMoreExactOnesThenTheId() {
        recipe(
                "test:two",
                RecipeType.of(
                        "Press",
                        500,
                        List.of(new Ingredient("ore", 1), new Ingredient("coal", 1)),
                        List.of(new Result("steel", 1, 1_000))));
        host.inputs.addAll(List.of("ore", "coal"));

        run(2_000);

        assertThat(host.outputs).containsExactly("steel");

        // The bench's own recipe of one ore makes a bar. Ours of one ore comes first only if its id does.
        host.outputs.clear();
        host.benchRank = new Recipe.Rank(1, 1, "test:m");
        recipe(
                "test:z",
                RecipeType.of("Press", 500, List.of(new Ingredient("ore", 1)), List.of(new Result("late", 1, 1_000))));
        host.inputs.add("ore");
        run(2_000);
        assertThat(host.outputs).containsExactly("bar");

        host.outputs.clear();
        recipe(
                "test:a",
                RecipeType.of("Press", 500, List.of(new Ingredient("ore", 1)), List.of(new Result("early", 1, 1_000))));
        host.inputs.add("ore");
        run(2_000);
        assertThat(host.outputs).containsExactly("early");

        host.outputs.clear();
        host.benchRank = new Recipe.Rank(1, 0, "a:a");
        host.inputs.add("ore");
        run(2_000);
        assertThat(host.outputs).containsExactly("early");
    }

    @Test
    void theRollIsSavedSoBreakingOrRestartingCannotRollAgain() {
        recipe("test:gems", gems());
        rolled = 999;
        host.full = false;
        host.inputs.add("rock");
        run(100);
        host.full = true;
        run(2_000);
        assertThat(saved().jobs()).singleElement().extracting(Job::results).isEqualTo(List.of("sand"));

        rolled = 0;
        SavedData data = blocks.unload(at);
        restart();
        host = load(data);
        run(1_000);

        assertThat(host.outputs).containsExactly("sand");
        assertThat(rolls).hasValue(1);
    }

    @Test
    void aMachineBrokenBeforeTheRollGivesTheIngredientsAndOneBrokenAfterItTheResults() {
        recipe("test:gems", gems());
        host.inputs.add("rock");
        run(500);
        assertThat(blocks.remove(at).orElseThrow().drops()).containsExactly("rock");
        assertThat(rolls).hasValue(0);

        host = load(null);
        rolled = 999;
        host.inputs.add("rock");
        run(100);
        host.full = true;
        run(2_000);

        assertThat(blocks.remove(at).orElseThrow().drops()).containsExactly("sand");
    }

    @Test
    void aSaveInTheMiddleOfAJobKeepsTheChanceForLater() {
        Subscription gems = recipe("test:gems", gems());
        host.inputs.add("rock");
        run(500);
        SavedData data = blocks.unload(at);
        gems.close();
        restart();
        rolled = 999;
        host = load(data);

        run(2_000);

        assertThat(host.outputs).containsExactly("sand");
    }

    @Test
    void aRecipeThatIsChangedOrGoneNeitherLosesTheIngredientsNorGivesTwice() {
        Subscription gems = recipe("test:gems", gems());
        rolled = 0;
        host.inputs.addAll(List.of("rock"));
        run(500);

        gems.close();
        recipe(
                "test:gems",
                RecipeType.of("Press", 500, List.of(new Ingredient("rock", 1)), List.of(new Result("mud", 1, 1_000))));
        run(3_000);

        assertThat(host.inputs).isEmpty();
        assertThat(host.outputs).containsExactly("sand", "gem");
    }

    @Test
    void aJobOnlyStartsWithRoomForEverythingAllRunningJobsCouldMake() {
        lists.upgrades()
                .add("test", "test:jobs", 0, () -> UpgradeType.of("jobs").change(UpgradeType.JOBS, 1));
        blocks.remove(at);
        host = load(powered(List.of("jobs")));
        recipe("test:gems", gems());
        rolled = 999;
        host.inputs.addAll(List.of("rock", "rock"));

        run(100);

        // There is room for three, and two jobs could make four.
        assertThat(host.inputs).containsExactly("rock");
        assertThat(saved().jobs()).hasSize(1);
    }

    @Test
    void theScreenShowsTheChanceAndAnUpgradeRaisesIt() {
        lists.upgrades()
                .add("test", "test:luck", 0, () -> UpgradeType.of("luck").change(UpgradeType.CHANCE, 100));
        blocks.remove(at);
        host = load(powered(List.of("luck")));
        recipe("test:gems", gems());
        rolled = 499;
        host.inputs.add("rock");
        run(100);

        assertThat(blocks.readout(at).orElseThrow().chances()).isEqualTo(Map.of("gem", 500));

        run(2_000);

        assertThat(host.outputs).containsExactly("sand", "gem");
        assertThat(blocks.readout(at).orElseThrow().chances()).isEmpty();
    }

    @Test
    void pipesAreToldWhatTheListedRecipesOfABenchTake() {
        recipe("test:gems", gems());
        recipe(
                "test:other",
                RecipeType.of("Anvil", 500, List.of(new Ingredient("iron", 1)), List.of(new Result("nail", 1, 1_000))));

        assertThat(pipeBrings("rock", 1)).isTrue();
        assertThat(pipeBrings("iron", 1)).isFalse();
    }

    @Test
    void pipesBringNothingForARecipeWithAResultTheMachineCannotMake() {
        recipe(
                "test:plate",
                RecipeType.of(
                        "Press",
                        500,
                        List.of(new Ingredient("rock", 1)),
                        List.of(new Result(ItemMatch.material("sciencecore:iron", "plate"), 1, 1_000))));

        assertThat(pipeBrings("rock", 1)).isFalse();
        host.preferred.put("sciencecore:iron plate", "plate_a");
        assertThat(pipeBrings("rock", 1)).isTrue();
    }

    @Test
    void pipesBringNothingForARecipeThatNeedsMoreOfAnItemThanOneStack() {
        recipe("test:big", takes(new Ingredient("rock", 40), new Ingredient("rock", 25)));
        recipe("test:broad", takes(new Ingredient(ItemMatch.resourceType("Rocks"), 65)));

        assertThat(pipeBrings("rock", 2)).isFalse();
        assertThat(pipeBrings("rock", 2)).isFalse();
        assertThat(log.lines.stream().filter(line -> line.contains("test:big"))).hasSize(1);
        // Some other rock may stack higher, so nobody is told that it never runs.
        assertThat(log.lines).noneMatch(line -> line.contains("test:broad"));
    }

    @Test
    void pipesBringNothingForARecipeWithMoreIngredientsThanInputSlots() {
        recipe("test:two", takes(new Ingredient("rock", 1), new Ingredient("coal", 1)));

        assertThat(pipeBrings("rock", 1)).isFalse();
        assertThat(pipeBrings("rock", 2)).isTrue();
    }

    @Test
    void aRecipeThatThrowsIsSkippedAloneAndLoggedOnce() {
        recipe(
                "test:bad",
                RecipeType.of(
                        "Press",
                        500,
                        List.of(new Ingredient("rock", 1), new Ingredient("coal", 1)),
                        List.of(new Result("Empty", 1, 1_000))));
        recipe("test:gems", gems());
        host.inputs.add("rock");
        host.inputs.add("coal");

        run(2_000);

        assertThat(host.outputs).contains("sand");
        assertThat(log.lines.stream().filter(line -> line.contains("test:bad"))).hasSize(1);
        assertThat(pipeBrings("rock", 2)).isTrue();
    }

    @Test
    void aJobWhoseEveryRollFailsGivesNothingAndTheNextOneStarts() {
        recipe(
                "test:dice",
                RecipeType.of("Press", 500, List.of(new Ingredient("rock", 1)), List.of(new Result("gem", 1, 1))));
        rolled = 999;
        host.inputs.addAll(List.of("rock", "rock"));

        run(4_000);

        assertThat(host.inputs).isEmpty();
        assertThat(host.outputs).isEmpty();
        assertThat(saved().jobs()).isEmpty();
        assertThat(rolls).hasValue(2);
    }

    @Test
    void aChanceUpgradePutInOrTakenOutDuringAJobChangesNothingForIt() {
        lists.upgrades()
                .add("test", "test:luck", 0, () -> UpgradeType.of("luck").change(UpgradeType.CHANCE, 100));
        recipe("test:gems", gems());
        rolled = 300;

        host.inputs.add("rock");
        run(500);
        reloadWith(List.of("luck"));
        run(2_000);
        assertThat(host.outputs).containsExactly("sand");

        blocks.remove(at);
        host = load(powered(List.of("luck")));
        host.inputs.add("rock");
        run(500);
        reloadWith(List.of());
        run(2_000);
        assertThat(host.outputs).containsExactly("sand", "gem");
    }

    @Test
    void severalFinishedJobsWaitForRoomAcrossARestartAndAreGivenOnce() {
        lists.upgrades()
                .add("test", "test:jobs", 0, () -> UpgradeType.of("jobs").change(UpgradeType.JOBS, 1));
        blocks.remove(at);
        host = load(powered(List.of("jobs")));
        recipe("test:sand", takes(new Ingredient("rock", 1)));
        host.inputs.addAll(List.of("rock", "rock"));
        run(100);
        assertThat(saved().jobs()).hasSize(2);
        host.full = true;
        run(3_000);

        SavedData data = blocks.unload(at);
        restart();
        host = load(data);
        host.full = true;
        run(1_000);
        assertThat(host.outputs).isEmpty();
        host.full = false;
        run(1_000);

        assertThat(host.outputs).containsExactly("sand", "sand");
        assertThat(saved().jobs()).isEmpty();
    }

    @Test
    void replacingTheMachinesEntryDuringJobsKeepsThemAndTheirPrice() {
        recipe("test:sand", takes(new Ingredient("rock", 1)));
        host.inputs.add("rock");
        run(500);
        var job = saved().jobs().getFirst();

        lists.machines()
                .add(
                        "other",
                        PRESS,
                        1,
                        () -> MachineType.of("Anvil", List.of(MachineType.Tier.of(100_000, 100, Map.of())), 1));
        run(100);

        assertThat(saved().jobs().getFirst().joules()).isEqualTo(job.joules());
        run(10_000);
        assertThat(host.outputs).containsExactly("sand");
    }

    /** Loads the machine again with other upgrades and the same jobs. */
    private void reloadWith(List<String> upgrades) {
        MachineBlock<MachineData<String>> block =
                format.read(blocks.unload(at)).value().value();
        MachineData<String> data = block.data();
        List<String> outputs = host.outputs;
        host = load(format.write(new MachineBlock<>(
                PRESS,
                block.access(),
                new MachineData<>(data.tier(), upgrades, data.paidForTier(), data.energy(), data.jobs()))));
        host.outputs.addAll(outputs);
    }

    @Test
    void aRecipeHasAsManyChancesAsResultsOrNone() {
        assertThatThrownBy(() ->
                        new Recipe<>(List.of("a"), List.of("b", "c"), 100, List.of(500), new Recipe.Rank(1, 1, "x")))
                .isInstanceOf(DomainException.class);
    }

    private static RecipeType takes(Ingredient... ingredients) {
        return RecipeType.of("Press", 500, List.of(ingredients), List.of(new Result("sand", 1, 1_000)));
    }

    @Test
    void aMachineWhoseRecipesCannotBeListedIsBuiltOnceUntilCleared() {
        var kept = new PipeRecipes.Kept<String>();
        AtomicInteger built = new AtomicInteger();
        Supplier<List<PipeRecipes.Candidate<String>>> make = () -> {
            built.incrementAndGet();
            throw new IllegalStateException("broken bench");
        };

        for (int pass = 1; pass <= 2; pass++) {
            assertThat(kept.get(lists, "press", 100, make)).isEmpty();
            assertThat(kept.get(lists, "press", 100, make)).isEmpty();
            assertThat(built).hasValue(pass);
            kept.clear();
        }
        assertThat(log.lines.stream().filter(line -> line.contains("broken bench")))
                .hasSize(1);
    }

    @Test
    void aReplacedMachineWhoseRecipesStillCannotBeListedIsLoggedAgain() {
        var kept = new PipeRecipes.Kept<String>();
        Supplier<List<PipeRecipes.Candidate<String>>> make = () -> {
            throw new IllegalStateException("broken bench");
        };
        Supplier<MachineType> mill =
                () -> MachineType.of("Mill", List.of(MachineType.Tier.of(100_000, 500, Map.of())), 1);
        Subscription first = lists.machines().add("test", "test:mill", 0, mill::get);
        kept.get(lists, "test:mill", 100, make);

        first.close();
        lists.machines().add("test", "test:mill", 0, mill::get);
        kept.clear();
        kept.get(lists, "test:mill", 100, make);

        assertThat(log.lines.stream().filter(line -> line.contains("broken bench")))
                .hasSize(2);
    }

    @Test
    void theSameQuestionIsAnsweredOnceUntilCleared() {
        var kept = new PipeRecipes.Kept<String>();
        AtomicInteger asked = new AtomicInteger();
        List<PipeRecipes.Candidate<String>> recipes = List.of(new PipeRecipes.Candidate<>("recipes", "test:x", () -> {
            asked.incrementAndGet();
            return List.of(new PipeRecipes.Need<>("rock", "rock"::equals, "rock", 1));
        }));
        ItemStacks<String> stacks = new TextItems() {};

        for (int pass = 1; pass <= 2; pass++) {
            for (int again = 0; again < 2; again++) {
                assertThat(kept.starts(lists, "press", 100, recipes, "rock", List.of(), 2, stacks))
                        .isTrue();
                // Other tanks are another question.
                assertThat(kept.starts(lists, "press", 200, List.of(), "rock", List.of(), 2, stacks))
                        .isFalse();
                assertThat(kept.starts(lists, "press", 100, recipes, "coal", List.of(), 2, stacks))
                        .isFalse();
                assertThat(kept.starts(lists, "press", 100, recipes, "rock", List.of("coal"), 2, stacks))
                        .isTrue();
                assertThat(kept.starts(lists, "press", 100, recipes, "rock", List.of("coal"), 1, stacks))
                        .isFalse();
                assertThat(kept.starts(lists, "mill", 100, recipes, "rock", List.of(), 2, stacks))
                        .isTrue();
            }
            assertThat(asked).hasValue(5 * pass);
            kept.clear();
        }
    }

    private boolean pipeBrings(String offered, int inputs, String... present) {
        // A stack of more than one is written "id*n".
        ItemStacks<String> stacks = new TextItems() {
            @Override
            public String id(String stack) {
                return stack.split("\\*")[0];
            }

            @Override
            public int count(String stack) {
                return stack.contains("*") ? Integer.parseInt(stack.split("\\*")[1]) : 1;
            }

            @Override
            public String withCount(String stack, int count) {
                return id(stack) + "*" + count;
            }

            @Override
            public int maxCount(String stack) {
                return 64;
            }
        };
        return PipeRecipes.starts(
                lists,
                "test:machine",
                ListedRecipes.candidates(
                        lists,
                        lists.machines().find(PRESS).orElseThrow(),
                        (what, stack) -> what.matches(facts(stacks.id(stack))),
                        host,
                        new BlockHost.Tanks(100, Set.of()),
                        results -> true),
                offered,
                List.of(present),
                inputs,
                stacks);
    }

    /** "bar" is an iron plate, and everything is a rock of some type. */
    private static ItemFacts facts(String stack) {
        return new ItemFacts(
                stack,
                () -> stack.startsWith("plate")
                        ? Optional.of(new ItemFacts.Material("sciencecore:iron", "plate"))
                        : Optional.empty(),
                Map.of("Kind", new String[] {"stone"}),
                List.of("Rocks"));
    }

    @Test
    void pipesBringNothingThatOneStackOfTheOnlyKnownItemCannotCover() {
        host.preferred.put("sciencecore:iron plate", "plate_a");
        recipe(
                "test:exact",
                takes(
                        new Ingredient("plate_a", 40),
                        new Ingredient(ItemMatch.material("sciencecore:iron", "plate"), 40),
                        new Ingredient("coal", 1)));

        assertThat(pipeBrings("coal", 3)).isFalse();
        assertThat(pipeBrings("plate_a", 3)).isFalse();
    }

    @Test
    void pipesCountNamesOfAMaterialInAnyCase() {
        host.preferred.put("sciencecore:iron plate", "plate_a");
        host.preferred.put("ScienceCore:Iron Plate", "plate_a");
        recipe(
                "test:case",
                takes(
                        new Ingredient(ItemMatch.material("ScienceCore:Iron", "Plate"), 40),
                        new Ingredient(ItemMatch.material("sciencecore:iron", "plate"), 40),
                        new Ingredient("coal", 1)));
        recipe(
                "test:small",
                takes(
                        new Ingredient(ItemMatch.material("ScienceCore:Iron", "Plate"), 1),
                        new Ingredient(ItemMatch.material("sciencecore:iron", "plate"), 1)));

        assertThat(pipeBrings("coal", 3)).isFalse();
        // One kind of thing, so one slot is enough for the small one.
        assertThat(pipeBrings("plate_a", 1)).isTrue();
    }

    @Test
    void aFuelCanBeNamedByTagOrMaterialAndAThrowingOneIsSkippedAlone() {
        fuel("test", "test:material", 1, ItemMatch.material("ScienceCore:Iron", "Plate"), 3);
        assertThat(lists.burnMillis(facts("plate_a"), 0)).isEqualTo(3);
        fuel("test", "test:tag", 1, ItemMatch.tag("Kind=stone"), 4);
        assertThat(lists.burnMillis(facts("rock"), 0)).isEqualTo(4);

        ItemFacts broken = new ItemFacts(
                "plate_a",
                () -> {
                    throw new IllegalStateException("no material list");
                },
                Map.of("Kind", new String[] {"stone"}),
                List.of("Fuel"));
        assertThat(lists.burnMillis(broken, 2)).isEqualTo(4);
        assertThat(lists.burnMillis(broken, 2)).isEqualTo(4);
        assertThat(log.lines.stream().filter(line -> line.contains("test:material")))
                .hasSize(1);
    }

    @Test
    void stationFuelBurnsByItsQualityWhereNoListedFuelSaysOtherwise() {
        ItemFacts coal = new ItemFacts("coal", Optional::empty, Map.of(), List.of("Fuel"));

        assertThat(lists.burnMillis(coal, 2.5)).isEqualTo(2_500);
        assertThat(lists.burnMillis(facts("rock"), 2.5)).isZero();
        fuel("test", "test:coal", 1, ItemMatch.item("coal"), 9);
        assertThat(lists.burnMillis(coal, 2.5)).isEqualTo(9);
    }

    @Test
    void anEntryIsWarnedAboutOncePerKindAndAgainAfterItIsReplaced() {
        lists.warnOnce("recipes", "test:x", "one", "first");
        lists.warnOnce("recipes", "test:x", "two", "second");
        lists.warnOnce("recipes", "test:x", "two", "second");
        assertThat(log.lines).containsSubsequence("WARN first", "WARN second").containsOnlyOnce("WARN second");

        Subscription entry = lists.recipes().add("test", "test:x", 1, () -> gems());
        lists.warnOnce("recipes", "test:x", "one", "first");
        entry.close();
        lists.warnOnce("recipes", "test:x", "one", "first");

        assertThat(log.lines.stream().filter("WARN first"::equals)).hasSize(3);
    }

    @Test
    void anotherKindOfErrorOfTheSameEntryIsLoggedToo() {
        lists.skip("recipes", "test:x", new IllegalStateException("first"));
        lists.skip("recipes", "test:x", new IllegalStateException("first"));
        lists.skip("recipes", "test:x", new IllegalArgumentException("second"));

        assertThat(log.lines).hasSize(2).allMatch(line -> line.contains("recipes test:x"));
    }

    @Test
    void aChangedFuelIsWarnedAboutAgain() {
        Subscription coal = fuel("test", "test:coal", 1, ItemMatch.item("coal"), 9);
        lists.skip("fuels", "test:coal", new IllegalStateException("broken"));
        coal.close();
        fuel("test", "test:coal", 1, ItemMatch.item("coal"), 9);
        lists.skip("fuels", "test:coal", new IllegalStateException("broken"));

        assertThat(log.lines).hasSize(2);
    }

    @Test
    void aRecipeThatThrowsIsNotBuiltAgainUntilCleared() {
        PipeRecipes.Kept<String> kept = new PipeRecipes.Kept<>();
        AtomicInteger asked = new AtomicInteger();
        Supplier<List<PipeRecipes.Candidate<String>>> make =
                () -> List.of(new PipeRecipes.Candidate<>("recipes", "test:x", () -> {
                    asked.incrementAndGet();
                    throw new IllegalStateException("broken");
                }));

        var needs = kept.get(lists, "press", 100, make).getFirst().needs();
        assertThatThrownBy(needs::get).isInstanceOf(IllegalStateException.class);
        assertThat(needs.get()).isNull();
        assertThat(asked).hasValue(1);
    }

    @Test
    void realIngredientsCountStacksThatLieThereAndOverlaps() {
        host.preferred.put("sciencecore:iron plate", "plate_a");
        recipe(
                "test:mix",
                takes(
                        new Ingredient("plate_a", 40),
                        new Ingredient(ItemMatch.material("sciencecore:iron", "plate"), 40)));

        assertThat(pipeBrings("plate_a", 2)).isFalse();
        assertThat(pipeBrings("plate_b", 2)).isTrue();
        assertThat(pipeBrings("plate_a", 2, "plate_b")).isTrue();
        assertThat(pipeBrings("plate_a", 2, "rock")).isFalse();
    }

    @Test
    void workThatGivesNothingIsEmptyAndNotAFailure() {
        assertThat(lists.attempt("recipes", "test:none", () -> null)).isEmpty();
        assertThat(log.lines).isEmpty();
    }

    @Test
    void aFuelAndARecipeOfTheSameIdAreWarnedAboutApart() {
        fuel("test", "test:same", 1, ItemMatch.material("sciencecore:iron", "plate"), 3);
        recipe(
                "test:same",
                RecipeType.of(
                        "Press", 500, List.of(new Ingredient("rock", 1)), List.of(new Result("Empty", 1, 1_000))));
        ItemFacts broken = new ItemFacts(
                "rock",
                () -> {
                    throw new IllegalStateException("no material list");
                },
                Map.of(),
                List.of());
        host.inputs.add("rock");

        run(100);
        lists.burnMillis(broken, 0);

        assertThat(log.lines.stream().filter(line -> line.contains("test:same")))
                .hasSize(2);
    }

    @Test
    void anOutOfMemoryIsNeverSkipped() {
        OutOfMemoryError full = new OutOfMemoryError("test");

        assertThatThrownBy(() -> lists.attempt("recipes", "test:x", () -> {
                    throw full;
                }))
                .isSameAs(full);
        assertThatThrownBy(() -> lists.skip("recipes", "test:x", full)).isSameAs(full);
    }

    @Test
    void aFuelTakenOutAfterALookupIsNoLongerFound() {
        Subscription coal = fuel("test", "test:coal", 1, ItemMatch.item("coal"), 9);
        assertThat(burns(subject("coal", "Fuel"))).isEqualTo(9);

        coal.close();

        assertThat(lists.fuel(subject("coal", "Fuel"))).isEmpty();
    }

    @Test
    void whatPipesKeepIsBuiltOnceUntilItIsCleared() {
        PipeRecipes.Kept<String> kept = new PipeRecipes.Kept<>();
        AtomicInteger built = new AtomicInteger();
        AtomicInteger asked = new AtomicInteger();
        Supplier<List<PipeRecipes.Candidate<String>>> make = () -> {
            built.incrementAndGet();
            return List.of(new PipeRecipes.Candidate<>("recipes", "test:x", () -> {
                asked.incrementAndGet();
                return List.of();
            }));
        };

        for (int pass = 1; pass <= 2; pass++) {
            kept.get(lists, "press", 100, make).getFirst().needs().get();
            kept.get(lists, "press", 100, make).getFirst().needs().get();

            assertThat(built).hasValue(pass);
            assertThat(asked).hasValue(pass);
            kept.clear();
        }
    }

    @Test
    void anEnergyUpgradeOnTheDearestRecipeStaysAtTheLimit() {
        lists.upgrades()
                .add("test", "test:dear", 0, () -> UpgradeType.of("dear").change(UpgradeType.ENERGY, 900));
        blocks.remove(at);
        host = load(powered(List.of("dear")));
        recipe(
                "test:dear",
                RecipeType.of(
                        "Press", Cable.MAX, List.of(new Ingredient("rock", 1)), List.of(new Result("sand", 1, 1_000))));
        host.inputs.add("rock");

        run(100);

        assertThat(blocks.readout(at).orElseThrow().jobJoules()).isEqualTo(Cable.MAX);
    }

    @Test
    void theMostExactIngredientsAreServedFirst() {
        Ingredient resource = new Ingredient(ItemMatch.resourceType("Rocks"), 1);
        Ingredient tag = new Ingredient(ItemMatch.tag("Family=Seeds"), 1);
        Ingredient material = new Ingredient(ItemMatch.material("sciencecore:iron", "bar"), 1);
        Ingredient item = new Ingredient("rock", 1);
        recipe(
                "test:four",
                RecipeType.of(
                        "Press", 500, List.of(resource, tag, material, item), List.of(new Result("sand", 1, 1_000))));

        run(100);

        assertThat(host.asked).containsExactly(item, material, tag, resource);
    }

    @Test
    void aResultNamingAMaterialIsChosenWhenTheJobStartsAndKeptWithIt() {
        recipe(
                "test:plate",
                RecipeType.of(
                        "Press",
                        500,
                        List.of(new Ingredient("rock", 1)),
                        List.of(new Result(ItemMatch.material("sciencecore:iron", "plate"), 1, 1_000))));
        host.inputs.add("rock");

        run(1_000);

        assertThat(host.inputs).containsExactly("rock");
        assertThat(blocks.readout(at).orElseThrow().reason()).isEqualTo("technicalcore.machine.noResult");

        host.preferred.put("sciencecore:iron plate", "plate_a");
        run(100);
        assertThat(blocks.readout(at).orElseThrow().reason()).isEmpty();
        host.preferred.put("sciencecore:iron plate", "plate_b");
        run(2_000);

        assertThat(host.outputs).containsExactly("plate_a");
    }

    @Test
    void theMoreExactFuelWinsThenThePriorityThenTheModId() {
        ItemMatch.Subject log = subject("wood_log", "Fuel_Wood");
        fuel("zzz", "zzz:resource", 5, ItemMatch.resourceType("Fuel_Wood"), 1);
        assertThat(burns(log)).isEqualTo(1);

        fuel("bbb", "bbb:high", 9, ItemMatch.resourceType("Fuel_Wood"), 2);
        assertThat(burns(log)).isEqualTo(2);

        fuel("aaa", "aaa:high", 9, ItemMatch.resourceType("Fuel_Wood"), 3);
        assertThat(burns(log)).isEqualTo(3);

        Subscription exact = fuel("zzz", "zzz:item", 0, ItemMatch.item("wood_log"), 4);
        assertThat(burns(log)).isEqualTo(4);

        exact.close();
        assertThat(burns(log)).isEqualTo(3);
        assertThat(lists.fuel(subject("stone", "Rocks"))).isEmpty();
    }

    @Test
    void theClashWinnerOfOneFuelIdCountsWithItsOwnPriority() {
        ItemMatch wood = ItemMatch.item("wood_log");
        fuel("aaa", "test:same", 1, wood, 1);
        fuel("bbb", "test:same", 7, wood, 2);
        fuel("ccc", "test:other", 5, wood, 3);

        assertThat(burns(subject("wood_log", "Fuel_Wood"))).isEqualTo(2);
    }

    @Test
    void theHigherPriorityWinsAlsoWhenItsModComesLater() {
        ItemMatch wood = ItemMatch.item("wood_log");
        fuel("aaa", "aaa:low", 1, wood, 1);
        fuel("zzz", "zzz:high", 20, wood, 2);

        assertThat(burns(subject("wood_log", "Fuel_Wood"))).isEqualTo(2);
    }

    @Test
    void aClosedEntryTakesItsPriorityWithIt() {
        ItemMatch wood = ItemMatch.item("wood_log");
        fuel("aaa", "test:same", 1, wood, 1);
        fuel("zzz", "test:same", 9, wood, 2).close();
        fuel("ccc", "test:other", 5, wood, 3);

        assertThat(burns(subject("wood_log", "Fuel_Wood"))).isEqualTo(3);
    }

    private Subscription fuel(String mod, String id, int priority, ItemMatch match, long millis) {
        return lists.fuels().add(mod, id, priority, () -> FuelType.of(match, millis));
    }

    private long burns(ItemMatch.Subject item) {
        return lists.fuel(item).orElseThrow().burnMillis();
    }

    private static ItemMatch.Subject subject(String item, String resourceType) {
        return new ItemMatch.Subject() {
            @Override
            public String item() {
                return item;
            }

            @Override
            public boolean isMaterial(String materialId, String form) {
                return false;
            }

            @Override
            public boolean hasTag(String key, String value) {
                return false;
            }

            @Override
            public boolean hasResourceType(String id) {
                return id.equals(resourceType);
            }
        };
    }

    @Test
    void anImpossibleRecipeIsRefused() {
        List<Ingredient> in = List.of(new Ingredient("rock", 1));
        List<Result> out = List.of(new Result("sand", 1, 1_000));
        List<Runnable> wrong = new ArrayList<>();
        wrong.add(() -> RecipeType.of(" ", 500, in, out));
        wrong.add(() -> RecipeType.of("Press", 0, in, out));
        wrong.add(() -> RecipeType.of("Press", 500, List.of(), out));
        wrong.add(() -> RecipeType.of("Press", 500, in, List.of()));
        wrong.add(() -> new Ingredient(" ", 1));
        wrong.add(() -> new Ingredient("rock", 0));
        wrong.add(() -> new Ingredient("rock", 101));
        wrong.add(() -> new Result(" ", 1, 1));
        wrong.add(() -> new Result("sand", 0, 1));
        wrong.add(() -> new Result("sand", 101, 1));
        wrong.add(() -> new Result("sand", 1, 0));
        wrong.add(() -> new Result("sand", 1, 1_001));
        wrong.add(() -> RecipeType.of("Press", 500, java.util.Collections.nCopies(17, in.getFirst()), out));
        wrong.add(() -> ItemMatch.tag("Family"));
        wrong.add(() -> ItemMatch.tag("=Seeds"));
        wrong.add(() -> ItemMatch.material("sciencecore:iron", " "));
        wrong.add(() -> ItemMatch.resourceType(" "));
        wrong.add(() -> new Result(ItemMatch.tag("Family=Seeds"), 1, 1_000));
        for (Runnable each : wrong) {
            assertThatThrownBy(each::run).isInstanceOf(DomainException.class);
        }
    }
}
