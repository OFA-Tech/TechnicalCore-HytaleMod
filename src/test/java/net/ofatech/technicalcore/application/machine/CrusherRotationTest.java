package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.Recipe;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.StoreType;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.rotation.ConverterType;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/**
 * TC-069: gears and shafts drive a machine directly, the crusher first. Too little force stops it and says so, the
 * electric version stays, and one crusher never runs on both at once for double output.
 */
class CrusherRotationTest {

    private static final String CRUSHER = "test:crusher";
    private static final String ENGINE = "test:engine";
    private static final String WEAK_ENGINE = "test:weakEngine";
    private static final String CABLE = "test:cable";
    private static final String BATTERY = "test:battery";
    private static final String CONVERTER = "test:converter";
    private static final String SHAFT = "test:shaft";
    private static final PlayerId PLAYER = PlayerId.of(new UUID(1, 2));
    private static final Face WEST = Face.WEST;
    private static final Face EAST = Face.EAST;

    /** 2,000 J per crush at 500 W, so one crush takes 4 seconds of full power. */
    private static final Recipe<String> CRUSH = new Recipe<>(List.of("ore"), List.of("crushed", "crushed"), 2_000);

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final DomainEventBus bus = new DomainEventBus(log);
    private PlacedBlocks<String> blocks = fresh();

    CrusherRotationTest() {
        lists.sources()
                .add("test", ENGINE, 0, () -> SourceType.turning(1_000, 60).capacity(1_000));
        lists.sources()
                .add("test", WEAK_ENGINE, 0, () -> SourceType.turning(500, 60).capacity(1_000));
        lists.lines().add("test", CABLE, 0, () -> LineType.of(PowerKind.ELECTRICITY, 1_000, 10_000));
        lists.stores().add("test", BATTERY, 0, () -> StoreType.of(PowerKind.ELECTRICITY, 1_000_000, 2_000));
        MachineType crusherType = MachineType.of(
                        "TechnicalCore_Crusher", List.of(MachineType.Tier.of(1_000, 500, Map.of())), 1)
                .rotation(1_000);
        lists.machines().add("test", CRUSHER, 0, () -> crusherType);
        lists.recipes()
                .add(
                        "test",
                        "test:crush",
                        0,
                        () -> RecipeType.of(
                                "TechnicalCore_Crusher",
                                2_000,
                                List.of(new RecipeType.Ingredient("ore", 1)),
                                List.of(new RecipeType.Result("crushed", 2, 1_000))));
        lists.converters().add("test", CONVERTER, 0, () -> ConverterType.of(1_000, 1_000, 120));
    }

    @Test
    void electricCrusherStillWorks() {
        Host battery = load(0, BlockKind.STORE, BATTERY, chargedBattery(5_000));
        load(1, BlockKind.LINE, CABLE, null);
        Host crusher = load(2, BlockKind.MACHINE, CRUSHER, null);
        crusher.inputs.add("ore");

        run(5_000);

        assertThat(crusher.outputs).containsExactly("crushed", "crushed");
    }

    @Test
    void crusherRunsOnRotationFromAnEngine() {
        Host engine = load(0, BlockKind.SOURCE, ENGINE, null);
        engine.fuel = 1;
        load(1, BlockKind.SHAFT, SHAFT, null, EAST);
        Host crusher = load(2, BlockKind.MACHINE, CRUSHER, null, WEST);
        crusher.inputs.add("ore");

        run(12_000);

        assertThat(crusher.outputs).isNotEmpty();
        assertThat(readout(2).turning()).isNotNull();
        assertThat(readout(2).turning().force()).isPositive();
    }

    @Test
    void crusherStopsWithoutForce() {
        load(1, BlockKind.SHAFT, SHAFT, null, EAST);
        Host crusher = load(2, BlockKind.MACHINE, CRUSHER, null, WEST);
        crusher.inputs.add("ore");

        run(60_000);

        assertThat(crusher.outputs).isEmpty();
        assertThat(state(2)).isEqualTo(Readout.State.NO_POWER);
        assertThat(readout(2).turning().speed()).isZero();
    }

    @Test
    void crusherStopsWhenForceIsBelowTheLimit() {
        Host engine = load(0, BlockKind.SOURCE, WEAK_ENGINE, null);
        engine.fuel = 1;
        load(1, BlockKind.SHAFT, SHAFT, null, EAST);
        Host crusher = load(2, BlockKind.MACHINE, CRUSHER, null, WEST);
        crusher.inputs.add("ore");

        run(60_000);

        assertThat(crusher.outputs).isEmpty();
        assertThat(state(2)).isEqualTo(Readout.State.OVERLOADED);
    }

    @Test
    void anAddonMachineNeedsTheForceItAskedFor() {
        lists.machines()
                .add(
                        "test",
                        "test:heavy",
                        0,
                        () -> MachineType.of(
                                        "TechnicalCore_Crusher", List.of(MachineType.Tier.of(1_000, 500, Map.of())), 1)
                                .rotation(2_000));
        Host engine = load(0, BlockKind.SOURCE, ENGINE, null);
        engine.fuel = 1;
        load(1, BlockKind.SHAFT, SHAFT, null, EAST);
        load(2, BlockKind.MACHINE, "test:heavy", null, WEST).inputs.add("ore");

        run(12_000);

        assertThat(state(2)).isEqualTo(Readout.State.OVERLOADED);
    }

    @Test
    void onlyAnElectricMachineCanBeDrivenByAShaft() {
        MachineType plain = MachineType.of("Furnace", List.of(MachineType.Tier.of(1_000, 500, Map.of())), 1);

        assertThatThrownBy(() -> plain.power(PowerKind.HEAT).rotation(1_000)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> plain.rotation(1_000).power(PowerKind.HEAT)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> plain.rotation(0)).isInstanceOf(DomainException.class);
    }

    @Test
    void forceExactlyAtTheLimitTurns() {
        Host engine = load(0, BlockKind.SOURCE, ENGINE, null);
        engine.fuel = 1;
        load(1, BlockKind.SHAFT, SHAFT, null, EAST);
        Host crusher = load(2, BlockKind.MACHINE, CRUSHER, null, WEST);
        crusher.inputs.add("ore");

        run(12_000);

        // The line turns at the engine's 60 rpm with force exactly equal to the crusher's load.
        assertThat(readout(2).turning()).isNotNull();
        assertThat(readout(2).turning().speed()).isPositive();
        assertThat(readout(2).turning().force()).isEqualTo(1_000);
        assertThat(readout(2).turning().load()).isEqualTo(1_000);
        assertThat(crusher.outputs).isNotEmpty();
    }

    /** The line names no weakest part when overloaded: it shows the force it has and the load on it. */
    @Test
    void shaftOverloadShowsForceAndLoadAndNamesNoPart() {
        Host engine = load(0, BlockKind.SOURCE, ENGINE, null);
        engine.fuel = 1;
        load(1, BlockKind.SHAFT, SHAFT, null, EAST);
        Host first = load(2, BlockKind.MACHINE, CRUSHER, null, WEST);
        Host second = load(3, BlockKind.MACHINE, CRUSHER, null, WEST);
        first.inputs.add("ore");
        second.inputs.add("ore");

        run(60_000);

        assertThat(state(2)).isEqualTo(Readout.State.OVERLOADED);
        assertThat(readout(2).turning().speed()).isZero();
        assertThat(readout(2).turning().force()).isEqualTo(1_000);
        assertThat(readout(2).turning().load()).isEqualTo(2_000);
        assertThat(readout(2).turning().at()).isEmpty();
        assertThat(first.outputs).isEmpty();
        assertThat(second.outputs).isEmpty();
        // The ore is already in a job, nothing of it paid: breaking gives it back.
        assertThat(readout(2).paidJoules()).isZero();
        assertThat(blocks.remove(at(2)).orElseThrow().drops()).containsExactly("ore");
    }

    @Test
    void crusherStopsWhenOutputFull() {
        Host engine = load(0, BlockKind.SOURCE, ENGINE, null);
        engine.fuel = 100;
        load(1, BlockKind.SHAFT, SHAFT, null, EAST);
        Host crusher = load(2, BlockKind.MACHINE, CRUSHER, null, WEST);
        crusher.inputs.add("ore");
        // Room for one item only, and a crush gives two.
        crusher.outputs.addAll(java.util.Collections.nCopies(999, "other"));

        run(12_000);

        assertThat(state(2)).isEqualTo(Readout.State.OUTPUT_FULL);
        assertThat(crusher.inputs).containsExactly("ore");
        assertThat(crusher.outputs).hasSize(999);

        crusher.outputs.clear();
        run(12_000);

        assertThat(crusher.inputs).isEmpty();
        assertThat(crusher.outputs).containsExactly("crushed", "crushed");
    }

    @Test
    void removingTheShaftStopsTheCrusher() {
        Host engine = load(0, BlockKind.SOURCE, ENGINE, null);
        engine.fuel = 1;
        load(1, BlockKind.SHAFT, SHAFT, null, EAST);
        Host crusher = load(2, BlockKind.MACHINE, CRUSHER, null, WEST);
        crusher.inputs.add("ore");

        run(12_000);
        assertThat(crusher.outputs).containsExactly("crushed", "crushed");

        blocks.remove(at(1));
        run(12_000);

        // No shaft: no more crushing, and nothing already made is undone or doubled.
        assertThat(crusher.outputs).containsExactly("crushed", "crushed");
    }

    @Test
    void rotationAndElectricityNeverProduceDoubleOutput() {
        // Electric alone: one crush per 4 seconds at 500 W.
        PlacedBlocks<String> electricOnly = fresh();
        Host battery = loadInto(electricOnly, 0, BlockKind.STORE, BATTERY, chargedBattery(5_000));
        loadInto(electricOnly, 1, BlockKind.LINE, CABLE, null);
        Host crusherE = loadInto(electricOnly, 2, BlockKind.MACHINE, CRUSHER, null);
        crusherE.inputs.add("ore");
        runOn(electricOnly, 5_000);

        // Rotation and electricity together must not crush twice as fast.
        Host battery2 = load(0, BlockKind.STORE, BATTERY, chargedBattery(5_000));
        load(1, BlockKind.LINE, CABLE, null);
        Host engine = load(3, BlockKind.SOURCE, ENGINE, null);
        engine.fuel = 1;
        load(4, BlockKind.SHAFT, SHAFT, null, WEST);
        Host crusher = load(2, BlockKind.MACHINE, CRUSHER, null, WEST);
        crusher.inputs.add("ore");

        run(5_000);

        assertThat(crusher.outputs).hasSize(crusherE.outputs.size());
        assertThat(crusher.outputs).containsOnly("crushed");
    }

    private Host loadInto(PlacedBlocks<String> into, int x, BlockKind kind, String type, SavedData saved) {
        Host host = new Host();
        into.load(at(x), kind, type, saved, EAST, host);
        return host;
    }

    private void runOn(PlacedBlocks<String> into, int millis) {
        for (int i = 0; i < millis; i += 50) {
            into.step(50);
        }
    }

    @Test
    void closingTheShaftFaceCutsRotation() {
        Host engine = load(0, BlockKind.SOURCE, ENGINE, null);
        engine.fuel = 1;
        load(1, BlockKind.SHAFT, SHAFT, null, EAST);
        Host crusher = load(2, BlockKind.MACHINE, CRUSHER, null, WEST);
        crusher.inputs.add("ore");

        assertThat(blocks.setFace(at(2), WEST, false)).isTrue();
        run(60_000);

        assertThat(crusher.outputs).isEmpty();
        assertThat(readout(2).turning().speed()).isZero();
    }

    @Test
    void aRestartKeepsTheCrushProgress() {
        Host engine = load(0, BlockKind.SOURCE, ENGINE, null);
        engine.fuel = 1;
        load(1, BlockKind.SHAFT, SHAFT, null, EAST);
        Host crusher = load(2, BlockKind.MACHINE, CRUSHER, null, WEST);
        crusher.inputs.add("ore");

        // Half a crush: 1,000 J of the 2,000 J paid.
        run(2_000);
        assertThat(crusher.outputs).isEmpty();

        SavedData saved = blocks.unload(at(2));
        blocks = fresh();
        load(0, BlockKind.SOURCE, ENGINE, null).fuel = 1;
        load(1, BlockKind.SHAFT, SHAFT, null, EAST);
        Host reloaded = load(2, BlockKind.MACHINE, CRUSHER, saved, WEST);

        run(6_000);

        assertThat(reloaded.outputs).containsExactly("crushed", "crushed");
    }

    @Test
    void closedShaftFaceStaysClosedAfterRestart() {
        Host engine = load(0, BlockKind.SOURCE, ENGINE, null);
        engine.fuel = 1;
        load(1, BlockKind.SHAFT, SHAFT, null, EAST);
        Host crusher = load(2, BlockKind.MACHINE, CRUSHER, null, WEST);
        crusher.inputs.add("ore");

        assertThat(blocks.setFace(at(2), WEST, false)).isTrue();
        run(6_000);
        assertThat(crusher.outputs).isEmpty();

        // Closed face is saved with the block and reapplied to the shaft line on reload.
        SavedData saved = blocks.unload(at(2));
        blocks = fresh();
        load(0, BlockKind.SOURCE, ENGINE, null).fuel = 1;
        load(1, BlockKind.SHAFT, SHAFT, null, EAST);
        Host reloaded = load(2, BlockKind.MACHINE, CRUSHER, saved, WEST);
        reloaded.inputs.add("ore");

        run(6_000);
        assertThat(reloaded.outputs).isEmpty();
        assertThat(readout(2).turning().speed()).isZero();
    }

    @Test
    void gearDrivenMachineWithoutAddonStaysOffTheShaft() {
        load(0, BlockKind.SOURCE, ENGINE, null).fuel = 1;
        load(1, BlockKind.SHAFT, SHAFT, null, EAST);
        Host crusher = load(2, BlockKind.MACHINE, "gone:crusher", null, WEST);

        run(6_000);

        assertThat(crusher.outputs).isEmpty();
        assertThat(blocks.shafts().lines().lineAt(at(2))).isNull();
        assertThat(blocks.readout(at(2)).orElseThrow().turning()).isNull();
    }

    @Test
    void shaftFillsIdleBufferAndStopsDraining() {
        Host engine = load(0, BlockKind.SOURCE, ENGINE, null);
        engine.fuel = 100;
        load(1, BlockKind.SHAFT, SHAFT, null, EAST);
        Host crusher = load(2, BlockKind.MACHINE, CRUSHER, null, WEST);
        // No ore: the crusher is idle, but the shaft line still fills its buffer.
        run(6_000);
        long full = readout(2).energy();
        assertThat(full).isEqualTo(1_000); // tier-1 buffer

        // Buffer full: no more energy is taken from the shaft, so the engine stops draining.
        run(60_000);
        assertThat(readout(2).energy()).isEqualTo(full);
        assertThat(engine.fuel).isEqualTo(99); // only enough fuel to fill the buffer once
    }

    @Test
    void converterToShaftToCrusherLosesNeverGains() {
        Host battery = load(0, BlockKind.STORE, BATTERY, chargedBattery(5_000));
        load(1, BlockKind.LINE, CABLE, null);
        Host converter = load(2, BlockKind.CONVERTER, CONVERTER, null, Face.EAST);
        assertThat(blocks.setMode(at(2), Readout.Mode.TO_SHAFT)).isTrue();
        load(3, BlockKind.SHAFT, SHAFT, null, EAST);
        Host crusher = load(4, BlockKind.MACHINE, CRUSHER, null, WEST);
        crusher.inputs.add("ore");

        long batteryStart = readout(0).energy();
        run(6_000);

        assertThat(crusher.outputs).isNotEmpty();
        // The converter keeps 900 of 1,000 thousandths, so the battery loses more energy than
        // the crusher consumed: no energy is created on the shaft.
        long batteryLost = batteryStart - readout(0).energy();
        long crusherConsumed = readout(4).paidJoules();
        assertThat(batteryLost).isGreaterThanOrEqualTo(crusherConsumed);
    }

    @Test
    void stallHalfwayKeepsProgress() {
        Host engine = load(0, BlockKind.SOURCE, ENGINE, null);
        engine.fuel = 1;
        load(1, BlockKind.SHAFT, SHAFT, null, EAST);
        Host crusher = load(2, BlockKind.MACHINE, CRUSHER, null, WEST);
        crusher.inputs.add("ore");

        // Half a crush (1,000 J of the 2,000 J), then close the shaft face: the line stops at once.
        run(2_000);
        assertThat(crusher.outputs).isEmpty();
        long halfway = readout(2).paidJoules();
        assertThat(halfway).isPositive().isLessThan(2_000);

        assertThat(blocks.setFace(at(2), WEST, false)).isTrue();
        // Let the buffer drain so no shaft energy can still pay the job, then confirm progress is stable.
        run(6_000);
        long stalled = readout(2).paidJoules();
        run(6_000);
        assertThat(readout(2).paidJoules()).isEqualTo(stalled); // no more progress without the shaft
        assertThat(stalled).isGreaterThanOrEqualTo(halfway); // progress made is kept, not lost

        // Reopen the shaft and refuel: the half-finished crush completes, nothing lost or doubled.
        assertThat(blocks.setFace(at(2), WEST, true)).isTrue();
        engine.fuel = 2;
        run(8_000);
        assertThat(crusher.outputs).containsExactly("crushed", "crushed");
    }

    @Test
    void breakHalfwayReturnsOreNothingDoubled() {
        Host engine = load(0, BlockKind.SOURCE, ENGINE, null);
        engine.fuel = 1;
        load(1, BlockKind.SHAFT, SHAFT, null, EAST);
        Host crusher = load(2, BlockKind.MACHINE, CRUSHER, null, WEST);
        crusher.inputs.add("ore");

        run(2_000); // half a crush, ore is inside the job
        assertThat(crusher.outputs).isEmpty();

        var removed = blocks.remove(at(2)).orElseThrow();
        // The unpaid job's ingredients come back, nothing is crushed yet.
        assertThat(removed.drops()).containsExactly("ore");
        assertThat(crusher.outputs).isEmpty();
        assertThat(blocks.remove(at(2))).isEmpty();
    }

    /* ---------------------------------------------------------------- harness */

    private PlacedBlocks<String> fresh() {
        return new PlacedBlocks<>("world", "", lists, new TextItems(), bus, log);
    }

    private Host load(int x, BlockKind kind, String type, SavedData saved) {
        return load(x, kind, type, saved, EAST);
    }

    private Host load(int x, BlockKind kind, String type, SavedData saved, Face facing) {
        Host host = new Host();
        blocks.load(at(x), kind, type, saved, facing, host);
        return host;
    }

    private Host load(int x, BlockKind kind, String type) {
        return load(x, kind, type, null);
    }

    private static SavedData chargedBattery(long joules) {
        return new SavedData(3, Map.of("Type", BATTERY, "Private", false, "Energy", joules));
    }

    private Readout.State state(int x) {
        return blocks.readout(at(x)).orElseThrow().state();
    }

    private Readout readout(int x) {
        return blocks.readout(at(x)).orElseThrow();
    }

    private static BlockPos at(int x) {
        return new BlockPos(x, 0, 0);
    }

    private void run(int millis) {
        for (int i = 0; i < millis; i += 50) {
            blocks.step(50);
        }
    }

    private static final class TextItems implements net.ofatech.technicalcore.application.machine.ItemStacks<String> {
        @Override
        public String id(String stack) {
            return stack;
        }

        @Override
        public int count(String stack) {
            return 1;
        }

        @Override
        public String withCount(String stack, int count) {
            return stack;
        }

        @Override
        public int maxCount(String stack) {
            return 1;
        }

        @Override
        public boolean same(String one, String other) {
            return one.equals(other);
        }

        @Override
        public Object write(String stack) {
            return stack;
        }

        @Override
        public String read(Object saved) {
            return (String) saved;
        }
    }

    /** Mirrors PlacedBlocksTest.Host, but crushes one ore into two crushed ore. */
    private final class Host
            implements net.ofatech.technicalcore.application.machine.BlockHost<String>,
                    net.ofatech.technicalcore.domain.machine.Slots<String> {
        final List<String> inputs = new ArrayList<>();
        final List<String> outputs = new ArrayList<>();
        int fuel;
        int saves;
        SavedData saved;

        @Override
        public net.ofatech.technicalcore.application.machine.BlockHost.Neighbour beside(
                Face face,
                java.util.function.Function<BlockPos, net.ofatech.technicalcore.application.machine.BlockHost.Tanks>
                        asked) {
            return null;
        }

        @Override
        public net.ofatech.technicalcore.domain.machine.Surroundings around() {
            return null;
        }

        @Override
        public void save(net.ofatech.technicalcore.domain.save.SavedData data) {
            net.ofatech.technicalcore.infrastructure.platforms.hytale.block.HytaleSave.check(data);
            saves++;
            saved = data;
        }

        @Override
        public net.ofatech.technicalcore.domain.machine.Slots<String> slots() {
            return this;
        }

        @Override
        public Recipe<String> nextRecipe(MachineType type, Predicate<Recipe<String>> wanted) {
            if (inputs.contains("ore") && wanted.test(CRUSH)) {
                return CRUSH;
            }
            return null;
        }

        @Override
        public Optional<List<String>> pick(List<RecipeType.Ingredient> ingredients) {
            return Optional.empty();
        }

        @Override
        public Optional<String> preferred(String material, String form) {
            return Optional.empty();
        }

        @Override
        public String stack(String item, int count) {
            return item;
        }

        @Override
        public Object itemsNow() {
            return null;
        }

        @Override
        public Optional<net.ofatech.technicalcore.application.machine.BlockHost.Partial> partial(MachineType type) {
            return Optional.empty();
        }

        @Override
        public Set<String> items() {
            return Set.copyOf(inputs);
        }

        @Override
        public List<String> inputStacks() {
            return List.copyOf(inputs);
        }

        @Override
        public boolean returnItem(String item) {
            return inputs.add(item);
        }

        @Override
        public int freeOutputs() {
            return 1_000 - outputs.size();
        }

        @Override
        public boolean useItem(String item) {
            return inputs.remove(item);
        }

        @Override
        public long useFuel() {
            if (fuel == 0) {
                return 0;
            }
            fuel--;
            return 4_000;
        }

        @Override
        public boolean take(List<String> ingredients) {
            List<String> left = new ArrayList<>(inputs);
            return ingredients.stream().allMatch(left::remove)
                    && ingredients.stream().allMatch(inputs::remove);
        }

        @Override
        public long stored() {
            return outputs.size();
        }

        @Override
        public boolean fits(List<String> results) {
            return outputs.size() + results.size() <= 1_000;
        }

        @Override
        public boolean couldFit(List<String> results) {
            return results.size() <= 1_000;
        }

        @Override
        public boolean add(List<String> results) {
            outputs.addAll(results);
            return true;
        }
    }
}
