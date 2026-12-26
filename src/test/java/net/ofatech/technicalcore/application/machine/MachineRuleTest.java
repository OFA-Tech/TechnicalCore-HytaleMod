package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.ContentAmount;
import net.ofatech.technicalcore.domain.liquid.ContentEnergy;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.Surroundings;
import net.ofatech.technicalcore.domain.machine.UpgradeType;
import net.ofatech.technicalcore.domain.rotation.ConverterType;
import net.ofatech.technicalcore.domain.rule.BlockView;
import net.ofatech.technicalcore.domain.rule.Finish;
import net.ofatech.technicalcore.domain.rule.Fuel;
import net.ofatech.technicalcore.domain.rule.JobView;
import net.ofatech.technicalcore.domain.rule.MachineRule;
import net.ofatech.technicalcore.domain.rule.MachineView;
import net.ofatech.technicalcore.domain.rule.Next;
import net.ofatech.technicalcore.domain.rule.Share;
import net.ofatech.technicalcore.domain.rule.SourceRule;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class MachineRuleTest {

    private static final String PRESS = "test:press";
    private static final String LIQUIDS = "technicalcore:liquids";
    private static final String WATER = "test:water";

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private long nanos;
    private final PlacedBlocks<String> blocks = new PlacedBlocks<>(
            "world", "", lists, new PlacedBlocksTest.TextItems(), new DomainEventBus(log), log, () -> nanos);

    /** What the rule does, changed by each test. */
    private Function<MachineView, Next> next = view -> Next.job(press(500));

    private Function<MachineView, Share> share = view -> Share.FULL;
    private BiFunction<MachineView, JobView, Finish> finish = (view, job) -> Finish.giveResults();
    private int asked;
    private int finishes;

    MachineRuleTest() {
        lists.contentEnergies().add("test", WATER, 0, () -> ContentEnergy.of(10));
        lists.machines()
                .add(
                        "test",
                        PRESS,
                        0,
                        () -> machine().rule(new MachineRule() {
                            @Override
                            public Next next(MachineView view) {
                                asked++;
                                return next.apply(view);
                            }

                            @Override
                            public Share share(MachineView view) {
                                return share.apply(view);
                            }

                            @Override
                            public Finish finish(MachineView view, JobView job) {
                                finishes++;
                                return finish.apply(view, job);
                            }
                        }));
        lists.machines().add("test", "test:plain", 0, MachineRuleTest::machine);
        lists.upgrades().add("test", "test:own", 0, () -> UpgradeType.of("own").change("test:power", 3));
    }

    private static MachineType machine() {
        return MachineType.of("Press", List.of(MachineType.Tier.of(10_000, 500, Map.of())), 2)
                .tanks(List.of(new MachineType.TankSlot(false, LIQUIDS, 1_000)));
    }

    private static RecipeType press(long joules) {
        return RecipeType.of(
                "Press",
                joules,
                List.of(new RecipeType.Ingredient("dirt", 1)),
                List.of(new RecipeType.Result("bar", 1, 1_000)));
    }

    private static Finish water(long amount) {
        return Finish.add(List.of(), List.of(new ContentAmount(LIQUIDS, WATER, amount)));
    }

    @Test
    void aRuleMakesUpAJobAndTheMachineRunsIt() {
        PlacedBlocksTest.Host host = press(PRESS, "dirt");

        run(2_000);

        assertThat(host.outputs).containsExactly("bar");
        assertThat(host.inputs).isEmpty();
        assertThat(finishes).isEqualTo(1);
    }

    @Test
    void aRuleWithNothingToDoSaysWhyAndIsAskedOnceASecond() {
        next = view -> Next.none("test.night");
        PlacedBlocksTest.Host host = press(PRESS, "dirt");

        run(3_000);

        assertThat(host.inputs).containsExactly("dirt");
        assertThat(readout().reason()).isEqualTo("test.night");
        assertThat(asked).isBetween(3, 4);
    }

    @Test
    void aRuleCanLeaveTheChoiceToTheUsualRecipes() {
        next = view -> Next.usual();
        lists.recipes().add("test", "test:pressing", 0, () -> press(500));
        PlacedBlocksTest.Host host = press(PRESS, "dirt");

        run(2_000);

        assertThat(host.outputs).containsExactly("bar");
    }

    @Test
    void aJobThatGivesMoreEnergyThanItTakesDoesNotStart() {
        next = view -> Next.job(new RecipeType(
                "Press",
                500,
                List.of(new RecipeType.Ingredient("dirt", 1)),
                List.of(),
                List.of(),
                List.of(new ContentAmount(LIQUIDS, WATER, 51))));
        PlacedBlocksTest.Host host = press(PRESS, "dirt");

        run(2_000);

        assertThat(host.inputs).containsExactly("dirt");
        assertThat(readout().reason()).isEqualTo("technicalcore.machine.tooMuchEnergy");
    }

    @Test
    void aShareOfNothingHoldsTheJobAndSaysWhy() {
        PlacedBlocksTest.Host host = press(PRESS, "dirt");
        run(500);
        share = view -> Share.none("test.noon");
        run(1_100);
        long paid = readout().paidJoules();

        run(3_000);

        assertThat(readout().paidJoules()).isEqualTo(paid);
        assertThat(readout().reason()).isEqualTo("test.noon");
        share = view -> Share.FULL;
        run(3_000);
        assertThat(host.outputs).containsExactly("bar");
    }

    @Test
    void finishAddsContentsThatTheJobPaidFor() {
        finish = (view, job) -> water(50);
        PlacedBlocksTest.Host host = press(PRESS, "dirt");

        run(2_000);

        assertThat(host.outputs).containsExactly("bar");
        assertThat(tankAmount()).isEqualTo(50);
    }

    @Test
    void finishThatGivesMoreThanWentInGivesNothingKeepsTheJobAndStopsTheBlock() {
        finish = (view, job) -> {
            count(view);
            return water(51);
        };
        PlacedBlocksTest.Host host = press(PRESS, "dirt");
        PlacedBlocksTest.Host other = place(1, "test:plain");
        other.inputs.add("ore");

        run(5_000);

        assertThat(host.outputs).isEmpty();
        assertThat(tankAmount()).isZero();
        assertThat(readout().state()).isEqualTo(Readout.State.FAILED);
        assertThat(readout().jobJoules()).isEqualTo(500);
        assertThat(host.saved.values()).doesNotContainKey("Memory");
        assertThat(finishes).isEqualTo(1);
        assertThat(log.lines.stream().filter(line -> line.contains("Stopped"))).hasSize(1);
        assertThat(other.outputs).containsExactly("bar");
    }

    @Test
    void aWaitingJobIsAskedAgainAfterASecondAndGivenOnce() {
        finish = (view, job) -> Finish.waiting("test.cooling");
        PlacedBlocksTest.Host host = press(PRESS, "dirt");

        run(3_900);

        assertThat(host.outputs).isEmpty();
        assertThat(readout().reason()).isEqualTo("test.cooling");
        assertThat(finishes).isBetween(3, 4);
        finish = (view, job) -> Finish.giveResults();
        run(3_000);
        assertThat(host.outputs).containsExactly("bar");
    }

    @Test
    void aJobWaitingForRoomWasFinishedOnceAlsoAfterAReload() {
        finish = (view, job) -> {
            count(view);
            return water(10);
        };
        PlacedBlocksTest.Host host = press(PRESS, "dirt");
        run(100);
        host.full = true;
        run(2_000);
        reload(host, PRESS);
        run(2_000);
        host.full = false;
        run(1_000);

        assertThat(finishes).isEqualTo(1);
        assertThat(host.outputs).containsExactly("bar");
        assertThat(tankAmount()).isEqualTo(10);
        assertThat(counted(host)).isEqualTo(1);
    }

    @Test
    void aReloadBetweenStartAndFinishFinishesOnce() {
        PlacedBlocksTest.Host host = press(PRESS, "dirt");
        run(500);

        reload(host, PRESS);
        finish = (view, job) -> water(50);
        run(3_000);

        assertThat(host.outputs).containsExactly("bar");
        // What the job had left over is saved with it.
        assertThat(tankAmount()).isEqualTo(50);
        assertThat(finishes).isEqualTo(1);
    }

    @Test
    void whatIsRememberedIsSavedAndUntouchedWhileTheAddonIsMissing() {
        finish = (view, job) -> {
            count(view);
            return Finish.giveResults();
        };
        PlacedBlocksTest.Host host = press(PRESS, "dirt");
        run(2_000);
        Object memory = host.saved.values().get("Memory");
        assertThat(counted(host)).isEqualTo(1);

        blocks.unload(at(0));
        blocks.load(at(0), BlockKind.MACHINE, "test:gone", host.saved, Face.UP, host);
        run(1_000);
        blocks.saveAll();
        assertThat(host.saved.values().get("Memory")).isEqualTo(memory);

        reload(host, PRESS);
        host.inputs.add("dirt");
        run(2_000);
        assertThat(counted(host)).isEqualTo(2);
    }

    @Test
    void rememberingTooMuchStopsTheBlockAndKeepsWhatItHad() {
        finish = (view, job) -> {
            count(view);
            return Finish.giveResults();
        };
        PlacedBlocksTest.Host host = press(PRESS, "dirt");
        run(2_000);
        finish = (view, job) -> {
            view.block().memory().write(new SavedData(1, Map.of("Text", "x".repeat(5_000))));
            return Finish.giveResults();
        };
        host.inputs.add("dirt");

        run(2_000);

        assertThat(readout().state()).isEqualTo(Readout.State.FAILED);
        assertThat(counted(host)).isEqualTo(1);
        assertThat(host.outputs).containsExactly("bar");
    }

    @Test
    void aSourceRemembersToo() {
        lists.sources()
                .add(
                        "test",
                        "test:wheel",
                        0,
                        () -> SourceType.of(PowerKind.ELECTRICITY, 100).rule(view -> {
                            count(view);
                            return Share.FULL;
                        }));
        PlacedBlocksTest.Host host = place(0, BlockKind.SOURCE, "test:wheel");
        run(1_000);
        assertThat(counted(host)).isEqualTo(1);

        SavedData data = blocks.unload(at(0));
        blocks.load(at(0), BlockKind.SOURCE, "test:wheel", data, Face.UP, host);
        run(1_000);

        assertThat(counted(host)).isEqualTo(2);
    }

    @Test
    void aConverterRemembersToo() {
        lists.converters()
                .add(
                        "test",
                        "test:dynamo",
                        0,
                        () -> ConverterType.of(1_000, 1_000, 120).rule(view -> {
                            count(view);
                            return Share.FULL;
                        }));
        PlacedBlocksTest.Host host = place(0, BlockKind.CONVERTER, "test:dynamo");
        run(1_000);
        long before = counted(host);
        assertThat(before).isPositive();

        SavedData data = blocks.unload(at(0));
        blocks.load(at(0), BlockKind.CONVERTER, "test:dynamo", data, Face.UP, host);
        run(1_000);

        assertThat(counted(host)).isGreaterThan(before);
    }

    @Test
    void theChoiceOfFuelRemembersToo() {
        lists.sources()
                .add(
                        "test",
                        "test:burner",
                        0,
                        () -> SourceType.of(PowerKind.ELECTRICITY, 1_000)
                                .capacity(100_000)
                                .burner(new SourceRule() {
                                    @Override
                                    public Share share(BlockView view) {
                                        return Share.FULL;
                                    }

                                    @Override
                                    public Optional<Fuel> nextFuel(BlockView view) {
                                        count(view);
                                        return Optional.of(Fuel.item("rod", 1_000));
                                    }
                                }));
        PlacedBlocksTest.Host host = place(0, BlockKind.SOURCE, "test:burner");
        host.inputs.addAll(List.of("rod", "rod", "rod", "rod"));
        run(500);
        long before = counted(host);
        assertThat(before).isPositive();

        SavedData data = blocks.unload(at(0));
        blocks.load(at(0), BlockKind.SOURCE, "test:burner", data, Face.UP, host);
        run(3_000);

        assertThat(counted(host)).isGreaterThan(before);
    }

    @Test
    void anUpgradeOfTheAddonsOwnValueGoesIntoAMachineWithARuleWhichReadsIt() {
        List<Map<String, Integer>> seen = new ArrayList<>();
        next = view -> {
            seen.add(view.block().upgrades());
            return Next.none("test.night");
        };
        press(PRESS, "dirt");
        place(1, "test:plain");

        assertThat(blocks.addUpgrade(at(1), "own", pocket()).isFailure()).isTrue();
        assertThat(blocks.addUpgrade(at(0), "own", pocket()).isSuccess()).isTrue();
        run(100);

        assertThat(seen).last().isEqualTo(Map.of("test:power", 3));
    }

    @Test
    void codeThatThrowsStopsOnlyItsBlock() {
        next = view -> {
            throw new AssertionError("broken");
        };
        press(PRESS, "dirt");
        PlacedBlocksTest.Host other = place(1, "test:plain");
        other.inputs.add("ore");

        run(3_000);

        assertThat(readout().state()).isEqualTo(Readout.State.FAILED);
        assertThat(other.outputs).containsExactly("bar");
    }

    @Test
    void finishThatAddsWhatCanNeverFitStopsTheBlock() {
        finish = (view, job) -> Finish.add(
                List.of(new RecipeType.Result("bar", 1, 1_000), new RecipeType.Result("bar", 1, 1_000)), List.of());
        PlacedBlocksTest.Host host = press(PRESS, "dirt");
        host.room = 2;

        run(2_000);

        assertThat(readout().state()).isEqualTo(Readout.State.FAILED);
        assertThat(host.outputs).isEmpty();
    }

    @Test
    void finishThatAddsMoreThanTheTanksCanEverHoldStopsTheBlock() {
        // Nothing prices it, so only the room speaks against it.
        finish = (view, job) -> Finish.add(List.of(), List.of(new ContentAmount(LIQUIDS, "test:slag", 1_001)));
        PlacedBlocksTest.Host host = press(PRESS, "dirt");

        run(2_000);

        assertThat(readout().state()).isEqualTo(Readout.State.FAILED);
        assertThat(host.outputs).isEmpty();
    }

    @Test
    void codeThatIsSlowOrAnswersNothingStopsOnlyItsBlockWithOneLine() {
        for (Function<MachineView, Next> broken : List.<Function<MachineView, Next>>of(view -> null, view -> {
            nanos += 20_000_000;
            return Next.none("test.night");
        })) {
            next = broken;
            press(PRESS, "dirt");
            PlacedBlocksTest.Host other = place(1, "test:plain");
            other.inputs.add("ore");

            run(8_000);

            assertThat(readout().state()).isEqualTo(Readout.State.FAILED);
            assertThat(other.outputs).containsExactly("bar");
            blocks.remove(at(0));
            blocks.remove(at(1));
        }
        assertThat(log.lines).filteredOn(line -> line.contains("Stopped")).hasSize(2);
    }

    @Test
    void breakingBetweenStartAndFinishGivesTheItemsBackOnce() {
        press(PRESS, "dirt");
        run(500);

        assertThat(blocks.remove(at(0)).orElseThrow().drops()).containsExactly("dirt");
        assertThat(finishes).isZero();
    }

    @Test
    void aMadeUpJobWhoseResultsCanNeverFitIsNotStarted() {
        next = view -> Next.job(RecipeType.of(
                "Press",
                500,
                List.of(new RecipeType.Ingredient("dirt", 1)),
                List.of(new RecipeType.Result("bar", 1, 1_000), new RecipeType.Result("slag", 1, 1_000))));
        PlacedBlocksTest.Host host = press(PRESS, "dirt");
        host.room = 1;

        run(2_000);

        assertThat(host.inputs).containsExactly("dirt");
        assertThat(readout().reason()).isEqualTo("technicalcore.machine.tooBig");
    }

    @Test
    void whatIsAroundCannotBeAskedAfterTheCall() {
        AtomicReference<Surroundings> kept = new AtomicReference<>();
        next = view -> {
            kept.set(view.block().around());
            kept.get().height();
            return Next.none("test.night");
        };
        press(PRESS, "dirt").around = still();

        run(500);

        assertThatThrownBy(() -> kept.get().height()).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void twoBlocksWithTheSameRuleDoNotShareAMemory() {
        finish = (view, job) -> {
            count(view);
            return Finish.giveResults();
        };
        PlacedBlocksTest.Host first = press(PRESS, "dirt");
        run(2_000);
        PlacedBlocksTest.Host second = place(1, PRESS);
        second.inputs.add("dirt");
        run(2_000);

        assertThat(counted(first)).isEqualTo(1);
        assertThat(counted(second)).isEqualTo(1);
    }

    @Test
    void aFinishThatThrewIsAskedAgainAfterARestart() {
        finish = (view, job) -> {
            throw new IllegalStateException("broken");
        };
        PlacedBlocksTest.Host host = press(PRESS, "dirt");
        run(2_000);
        assertThat(readout().state()).isEqualTo(Readout.State.FAILED);

        finish = (view, job) -> Finish.giveResults();
        reload(host, PRESS);
        run(2_000);

        assertThat(host.outputs).containsExactly("bar");
    }

    @Test
    void anOldSaveWithARunningJobStillFinishes() {
        PlacedBlocksTest.Host host = new PlacedBlocksTest.Host();
        Map<String, Object> job =
                Map.of("Ingredients", List.of("dirt"), "Results", List.of("bar"), "Joules", 500L, "Paid", 100L);
        SavedData old = new SavedData(
                1,
                Map.of(
                        "Type",
                        "test:plain",
                        "Private",
                        false,
                        "Tier",
                        1,
                        "Upgrades",
                        List.of(),
                        "PaidForTier",
                        List.of(),
                        "Energy",
                        10_000L,
                        "Job",
                        job));
        blocks.load(at(0), BlockKind.MACHINE, "test:plain", old, Face.UP, host);

        run(2_000);

        assertThat(host.outputs).containsExactly("bar");
    }

    @Test
    void whateverMayCarryAMemoryIsSavedInAFormatOlderVersionsRefuse() {
        lists.sources()
                .add(
                        "test",
                        "test:wheel",
                        0,
                        () -> SourceType.of(PowerKind.ELECTRICITY, 100).rule(view -> {
                            count(view);
                            return Share.FULL;
                        }));
        lists.converters()
                .add(
                        "test",
                        "test:dynamo",
                        0,
                        () -> ConverterType.of(1_000, 1_000, 120).rule(view -> {
                            count(view);
                            return Share.FULL;
                        }));
        for (Map.Entry<String, BlockKind> block : Map.of(
                        "test:wheel", BlockKind.SOURCE, "test:dynamo", BlockKind.CONVERTER)
                .entrySet()) {
            PlacedBlocksTest.Host host = place(0, block.getValue(), block.getKey());
            run(1_000);
            SavedData saved = blocks.unload(at(0));
            assertThat(saved.version()).as(block.getKey()).isEqualTo(block.getValue() == BlockKind.SOURCE ? 5 : 4);

            // What an older version wrote still loads.
            blocks.load(at(0), block.getValue(), block.getKey(), new SavedData(1, saved.values()), Face.UP, host);
            run(1_000);
            assertThat(readout().state()).as(block.getKey()).isNotEqualTo(Readout.State.UNREADABLE);
            assertThat(counted(host)).as(block.getKey()).isEqualTo(2);
            blocks.remove(at(0));
        }
    }

    private static Surroundings still() {
        return new Surroundings() {
            @Override
            public int daylight() {
                return 0;
            }

            @Override
            public boolean openSky() {
                return false;
            }

            @Override
            public int height() {
                return 7;
            }

            @Override
            public Optional<Liquid> liquid(Face face) {
                return Optional.empty();
            }
        };
    }

    private static void count(MachineView view) {
        count(view.block());
    }

    private static void count(BlockView view) {
        long before = view.memory()
                .read()
                .map(data -> ((Number) data.values().get("Count")).longValue())
                .orElse(0L);
        view.memory().write(new SavedData(1, Map.of("Count", before + 1)));
    }

    private static long counted(PlacedBlocksTest.Host host) {
        Map<?, ?> memory = (Map<?, ?>) host.saved.values().get("Memory");
        return ((Number) ((Map<?, ?>) memory.get("Values")).get("Count")).longValue();
    }

    private PlacedBlocksTest.Host press(String type, String item) {
        PlacedBlocksTest.Host host = place(0, type);
        host.inputs.add(item);
        return host;
    }

    private PlacedBlocksTest.Host place(int x, String type) {
        return place(x, BlockKind.MACHINE, type);
    }

    private PlacedBlocksTest.Host place(int x, BlockKind kind, String type) {
        PlacedBlocksTest.Host host = new PlacedBlocksTest.Host();
        Map<String, Object> values = new HashMap<>(Map.of("Type", type, "Private", false));
        if (kind == BlockKind.MACHINE) {
            values.putAll(Map.of("Tier", 1, "Upgrades", List.of(), "PaidForTier", List.of(), "Energy", 10_000L));
        }
        blocks.load(at(x), kind, type, kind == BlockKind.MACHINE ? new SavedData(3, values) : null, Face.UP, host);
        return host;
    }

    private void reload(PlacedBlocksTest.Host host, String type) {
        SavedData data = blocks.unload(at(0));
        blocks.load(at(0), BlockKind.MACHINE, type, data, Face.UP, host);
        host.saved = data;
    }

    private Readout readout() {
        return blocks.readout(at(0)).orElseThrow();
    }

    private long tankAmount() {
        return readout().tanks().stream()
                .mapToLong(tank -> tank.contents().amount())
                .sum();
    }

    private void run(int millis) {
        for (int i = 0; i < millis; i += 50) {
            blocks.step(50);
        }
    }

    private static BlockPos at(int x) {
        return new BlockPos(x, 0, 0);
    }

    private static MachineActions.Purse<String> pocket() {
        return new MachineActions.Purse<>() {
            @Override
            public void give(String stack) {}

            @Override
            public void giveNew(String item) {}

            @Override
            public Optional<List<String>> take(Map<String, Integer> items) {
                return Optional.of(List.copyOf(items.keySet()));
            }
        };
    }
}
