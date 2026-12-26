package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.domain.energy.CableData;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class HeatRecipeTest {

    private static final int PER_DEGREE = 200;

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final PlacedBlocks<String> blocks =
            new PlacedBlocks<>("world", "", lists, new PlacedBlocksTest.TextItems(), new DomainEventBus(log), log);

    HeatRecipeTest() {
        lists.lines().add("test", "test:heatpipe", 0, () -> LineType.of(PowerKind.HEAT, PER_DEGREE, 10_000));
        lists.machines().add("test", "test:kiln", 0, () -> machine().power(PowerKind.HEAT));
        lists.machines().add("test", "test:press", 0, HeatRecipeTest::machine);
    }

    private static MachineType machine() {
        return MachineType.of("Kiln", List.of(MachineType.Tier.of(10_000, 500, Map.of())), 2);
    }

    private static RecipeType bake(long joules) {
        return RecipeType.of(
                "Kiln",
                joules,
                List.of(new RecipeType.Ingredient("dirt", 1)),
                List.of(new RecipeType.Result("bar", 1, 1_000)));
    }

    private void recipe(RecipeType recipe) {
        lists.recipes().add("test", "test:bake", 0, () -> recipe);
    }

    @Test
    void heatGivenOffIsNeverHotterThanTheHeatTheRecipeNeeds() {
        assertThatThrownBy(() -> bake(1_000).needsHeat(200).givesHeat(100, 201)).hasMessageContaining("hotter");
        assertThatThrownBy(() -> bake(1_000).givesHeat(100, 601)).hasMessageContaining("600");
        assertThatThrownBy(() -> bake(1_000).givesHeat(100, 300).needsHeat(200)).hasMessageContaining("hotter");
        assertThat(bake(1_000).givesHeat(100, 600).heat().givenCelsius()).isEqualTo(600);
    }

    @Test
    void aHeatMachineBakesWithTheHeatBesideIt() {
        recipe(bake(1_000).needsHeat(200));
        PlacedBlocksTest.Host kiln = kiln("test:kiln");
        pipe(celsius(400));

        run(2_500);

        assertThat(kiln.outputs).containsExactly("bar");
        assertThat(stored()).isEqualTo(celsius(400) - 1_000);
    }

    @Test
    void tooColdKeepsTheProgressAndSaysTheTemperatureNeeded() {
        recipe(bake(1_000).needsHeat(200));
        PlacedBlocksTest.Host kiln = kiln("test:kiln");
        // 400 joules above what it needs.
        pipe(celsius(200) + 400);

        run(3_000);

        assertThat(kiln.outputs).isEmpty();
        assertThat(stored()).isEqualTo(celsius(200));
        Readout readout = readout();
        assertThat(readout.paidJoules()).isEqualTo(400);
        assertThat(readout.reason()).isEqualTo("technicalcore.machine.tooCold");
        assertThat(readout.topCelsius()).isEqualTo(200);
    }

    @Test
    void aMachineWithoutHeatDoesNotTakeARecipeThatNeedsIt() {
        recipe(bake(1_000).needsHeat(200));
        PlacedBlocksTest.Host press = kiln("test:press");

        run(1_000);

        assertThat(press.inputs).containsExactly("dirt");
        assertThat(readout().reason()).isEqualTo("technicalcore.machine.needsHeat");
    }

    @Test
    void twoHeatLinesDoNotMakeItFaster() {
        recipe(bake(1_000).needsHeat(200));
        kiln("test:kiln");
        pipe(celsius(400));
        blocks.load(at(-1), BlockKind.LINE, "test:heatpipe", cable(celsius(400)), Face.UP, new PlacedBlocksTest.Host());

        run(1_000);

        assertThat(readout().paidJoules()).isBetween(400L, 500L);
    }

    @Test
    void theScreenShowsTheHeatAJobGivesAndWhyAHeatMachineStands() {
        recipe(bake(1_000).needsHeat(200).givesHeat(300, 100));
        kiln("test:kiln");

        run(1_000);

        assertThat(readout().heatGiven()).isEqualTo(300);
        assertThat(readout().reason()).isEqualTo("technicalcore.boiler.noHeat");
    }

    @Test
    void theHeatGivenOffGoesIntoThePipeWhenTheJobIsDelivered() {
        recipe(bake(1_000).givesHeat(600, 300));
        PlacedBlocksTest.Host press = kiln("test:press");
        pipe(0);

        run(4_000);

        assertThat(press.outputs).containsExactly("bar");
        assertThat(stored()).isEqualTo(600);
        assertThat(readout().reason()).isEmpty();
    }

    @Test
    void heatWithNowhereToGoIsLostAndTheScreenSaysSo() {
        recipe(bake(1_000).givesHeat(600, 300));
        PlacedBlocksTest.Host press = kiln("test:press");

        run(4_000);

        assertThat(press.outputs).containsExactly("bar");
        assertThat(readout().reason()).isEqualTo("technicalcore.machine.heatLost");
        // It is not kept to be given later.
        pipe(0);
        run(1_000);
        assertThat(stored()).isZero();
    }

    @Test
    void aRecipeThatGivesMoreHeatThanItCostsDoesNotRun() {
        recipe(bake(1_000).givesHeat(1_001, 300));
        PlacedBlocksTest.Host press = kiln("test:press");

        run(1_000);

        assertThat(press.inputs).containsExactly("dirt");
        assertThat(readout().reason()).isEqualTo("technicalcore.machine.tooMuchEnergy");
    }

    @Test
    void aHeatMachineNeverGivesHeatHotterThanWhatItTakes() {
        recipe(bake(1_000).givesHeat(100, 300));
        PlacedBlocksTest.Host kiln = kiln("test:kiln");
        pipe(celsius(400));

        run(1_000);

        assertThat(kiln.inputs).containsExactly("dirt");
        assertThat(readout().reason()).isEqualTo("technicalcore.machine.heatTooHot");
    }

    @Test
    void aJobRemembersItsHeatOverAReload() {
        recipe(bake(1_000).needsHeat(200).givesHeat(500, 100));
        PlacedBlocksTest.Host kiln = kiln("test:kiln");
        pipe(celsius(200) + 400);
        run(1_000);

        SavedData saved = blocks.unload(at(0));
        assertThat(saved.version()).isEqualTo(10);
        blocks.load(at(0), BlockKind.MACHINE, "test:kiln", saved, Face.UP, kiln);
        blocks.unload(at(1));
        pipe(celsius(400));
        // A second, cold line: heat never goes back into a hotter one.
        blocks.load(at(-1), BlockKind.LINE, "test:heatpipe", cable(0), Face.UP, new PlacedBlocksTest.Host());
        run(2_000);

        assertThat(kiln.outputs).containsExactly("bar");
        assertThat(stored()).isEqualTo(celsius(400) - 600);
        assertThat(blocks.readout(at(-1)).orElseThrow().energy()).isEqualTo(500);
    }

    @Test
    void heatTheLineCanOnlyTakeSlowlyWaitsAndIsSavedWithTheMachine() {
        recipe(bake(3_000).givesHeat(2_000, 300));
        PlacedBlocksTest.Host press = kiln("test:press");
        pipe(0);
        for (int i = 0; i < 200 && press.outputs.isEmpty(); i++) {
            run(50);
        }

        blocks.saveAll();
        long given = stored();
        assertThat(given).isPositive().isLessThan(2_000);
        assertThat(((Number) press.saved.values().get("Heat")).longValue()).isEqualTo(2_000 - given);
        SavedData saved = blocks.unload(at(0));
        blocks.load(at(0), BlockKind.MACHINE, "test:press", saved, Face.UP, press);
        run(1_000);

        assertThat(stored()).isEqualTo(2_000);
        assertThat(readout().reason()).isEmpty();
    }

    private static long celsius(int degrees) {
        return (degrees - 20L) * PER_DEGREE;
    }

    private PlacedBlocksTest.Host kiln(String type) {
        PlacedBlocksTest.Host host = new PlacedBlocksTest.Host();
        host.inputs.add("dirt");
        Map<String, Object> values = new HashMap<>(Map.of("Type", type, "Private", false));
        values.putAll(Map.of("Tier", 1, "Upgrades", List.of(), "PaidForTier", List.of()));
        // A heat machine has no buffer of its own to fill.
        values.put("Energy", type.equals("test:kiln") ? 0L : 10_000L);
        blocks.load(at(0), BlockKind.MACHINE, type, new SavedData(6, values), Face.UP, host);
        return host;
    }

    private PlacedBlocksTest.Host pipe;

    private void pipe(long joules) {
        pipe = new PlacedBlocksTest.Host();
        blocks.load(at(1), BlockKind.LINE, "test:heatpipe", cable(joules), Face.UP, pipe);
    }

    private static SavedData cable(long joules) {
        return CableData.FORMAT.write(new CableData(joules, Set.of(), PER_DEGREE));
    }

    private long stored() {
        return blocks.readout(at(1)).orElseThrow().energy();
    }

    private Readout readout() {
        return blocks.readout(at(0)).orElseThrow();
    }

    private void run(int millis) {
        for (int i = 0; i < millis; i += 50) {
            blocks.step(50);
        }
    }

    private static BlockPos at(int x) {
        return new BlockPos(x, 0, 0);
    }
}
