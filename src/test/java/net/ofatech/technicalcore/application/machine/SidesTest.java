package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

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
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import net.ofatech.technicalcore.domain.machine.SideMode;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.FaceMode;
import net.ofatech.technicalcore.domain.pipe.Filter;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.pipe.PipeSave;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** What each face of a machine lets through, channel by channel. The machine is at 0, its neighbour at 1 is east. */
class SidesTest {

    private static final int PER_DEGREE = 200;

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final PlacedBlocks<String> blocks =
            new PlacedBlocks<>("world", "", lists, new PlacedBlocksTest.TextItems(), new DomainEventBus(log), log);

    SidesTest() {
        lists.lines().add("test", "test:heatpipe", 0, () -> LineType.of(PowerKind.HEAT, PER_DEGREE, 10_000));
        lists.lines().add("test", "test:cable", 0, () -> LineType.of(PowerKind.ELECTRICITY, 1_000, 10_000));
        lists.machines().add("test", "test:kiln", 0, () -> machine().power(PowerKind.HEAT));
        lists.machines().add("test", "test:press", 0, SidesTest::machine);
        lists.pipes().add("test", "test:pipe", 0, () -> PipeType.carrying(ContentKind.LIQUIDS, 1_000));
    }

    private static MachineType machine() {
        return MachineType.of("Kiln", List.of(MachineType.Tier.of(10_000, 500, Map.of())), 2);
    }

    private void recipe(RecipeType recipe) {
        lists.recipes().add("test", "test:bake", 0, () -> recipe);
    }

    private static RecipeType bake() {
        return RecipeType.of(
                "Kiln",
                1_000,
                List.of(new RecipeType.Ingredient("dirt", 1)),
                List.of(new RecipeType.Result("bar", 1, 1_000)));
    }

    @Test
    void aSideButtonStepsThroughWhatTheChannelCanDo() {
        assertThat(SideMode.BOTH.next(false)).isEqualTo(SideMode.IN);
        assertThat(SideMode.IN.next(false)).isEqualTo(SideMode.OUT);
        assertThat(SideMode.OUT.next(false)).isEqualTo(SideMode.OFF);
        assertThat(SideMode.OFF.next(false)).isEqualTo(SideMode.BOTH);
        assertThat(SideMode.BOTH.next(true)).isEqualTo(SideMode.OFF);
        assertThat(SideMode.OFF.next(true)).isEqualTo(SideMode.BOTH);
    }

    @Test
    void aMachineListsTheChannelsThatCanCrossItsSides() {
        machine("test:press", 6, Map.of());

        assertThat(readout().sides())
                .extracting(Readout.Channel::id, Readout.Channel::oneWay)
                .containsExactly(
                        org.assertj.core.api.Assertions.tuple(ContentKind.ITEMS, false),
                        org.assertj.core.api.Assertions.tuple(PowerKind.ELECTRICITY, true),
                        org.assertj.core.api.Assertions.tuple(PowerKind.HEAT, true));
        assertThat(readout().sides().getFirst().faces()).containsEntry(Face.EAST, SideMode.BOTH);
    }

    @Test
    void itemsGoOnlyTheWayTheSideAllows() {
        machine("test:press", 6, Map.of());
        pipeBeside();

        assertThat(blocks.setSide(at(0), Face.EAST, ContentKind.ITEMS, SideMode.IN))
                .isTrue();
        assertThat(blocks.beside(at(1), Face.WEST, ContentKind.ITEMS))
                .as("push into it")
                .isNotNull();
        blocks.setSide(at(0), Face.EAST, ContentKind.ITEMS, SideMode.OUT);
        assertThat(blocks.beside(at(1), Face.WEST, ContentKind.ITEMS))
                .as("push into it")
                .isNull();
        pipeBeside(FaceMode.PULL);
        assertThat(blocks.beside(at(1), Face.WEST, ContentKind.ITEMS))
                .as("pull out of it")
                .isNotNull();
        blocks.setSide(at(0), Face.EAST, ContentKind.ITEMS, SideMode.IN);
        assertThat(blocks.beside(at(1), Face.WEST, ContentKind.ITEMS))
                .as("pull out of it")
                .isNull();
    }

    @Test
    void powerComesInOnlyThroughASideThatIsOn() {
        machine("test:press", 6, Map.of());
        line("test:cable", 300);

        blocks.setSide(at(0), Face.EAST, PowerKind.ELECTRICITY, SideMode.OFF);
        run(500);
        assertThat(line()).isEqualTo(300);

        blocks.setSide(at(0), Face.EAST, PowerKind.ELECTRICITY, SideMode.BOTH);
        run(500);
        assertThat(line()).isZero();
    }

    @Test
    void aHeatSideThatOnlyGivesTakesNoHeat() {
        recipe(bake().needsHeat(200));
        PlacedBlocksTest.Host kiln = machine("test:kiln", 6, Map.of());
        line("test:heatpipe", celsius(400));

        blocks.setSide(at(0), Face.EAST, PowerKind.HEAT, SideMode.OUT);
        run(2_500);
        assertThat(kiln.outputs).isEmpty();
        assertThat(line()).isEqualTo(celsius(400));

        blocks.setSide(at(0), Face.EAST, PowerKind.HEAT, SideMode.IN);
        run(2_500);
        assertThat(kiln.outputs).containsExactly("bar");
    }

    @Test
    void givenOffHeatLeavesOnlyThroughASideThatLetsItOut() {
        recipe(bake().givesHeat(500, 300));
        PlacedBlocksTest.Host press = machine("test:press", 6, Map.of("Energy", 10_000L));
        line("test:heatpipe", 0);

        blocks.setSide(at(0), Face.EAST, PowerKind.HEAT, SideMode.IN);
        run(3_000);
        assertThat(line()).isZero();

        blocks.setSide(at(0), Face.EAST, PowerKind.HEAT, SideMode.OUT);
        press.inputs.add("dirt");
        run(3_000);
        assertThat(press.outputs).containsExactly("bar", "bar");
        assertThat(line()).isEqualTo(500);
    }

    @Test
    void aClosedFaceStaysOffForEveryChannelUntilOneIsOpenedByName() {
        machine("test:press", 6, Map.of("Closed", List.of("EAST")));
        pipeBeside();

        assertThat(readout().sides())
                .allSatisfy(channel -> assertThat(channel.faces())
                        .containsEntry(Face.EAST, SideMode.OFF)
                        .containsEntry(Face.WEST, SideMode.BOTH));
        assertThat(blocks.beside(at(1), Face.WEST, ContentKind.ITEMS)).isNull();

        blocks.setSide(at(0), Face.EAST, ContentKind.ITEMS, SideMode.BOTH);

        assertThat(blocks.beside(at(1), Face.WEST, ContentKind.ITEMS)).isNotNull();
        assertThat(readout().sides().get(1).faces()).containsEntry(Face.EAST, SideMode.OFF);
    }

    @Test
    void openingOrClosingAWholeFaceForgetsItsChannelSettings() {
        machine("test:press", 6, Map.of());
        blocks.setSide(at(0), Face.EAST, ContentKind.ITEMS, SideMode.IN);

        blocks.setFace(at(0), Face.EAST, false);
        blocks.setFace(at(0), Face.EAST, true);

        assertThat(readout().sides().getFirst().faces()).containsEntry(Face.EAST, SideMode.BOTH);
    }

    @Test
    void sidesAreSavedAtOnceAndLoadedAgain() {
        PlacedBlocksTest.Host press = machine("test:press", 6, Map.of());
        blocks.setSide(at(0), Face.EAST, ContentKind.ITEMS, SideMode.OUT);
        assertThat(press.saves).isEqualTo(1);

        SavedData saved = blocks.unload(at(0));
        blocks.load(at(0), BlockKind.MACHINE, "test:press", saved, Face.UP, new PlacedBlocksTest.Host());

        assertThat(saved.version()).isEqualTo(11);
        assertThat(readout().sides().getFirst().faces()).containsEntry(Face.EAST, SideMode.OUT);
    }

    @Test
    void aChannelTheBlockDoesNotHaveIsRefused() {
        machine("test:press", 6, Map.of());
        line("test:cable", 0);

        assertThat(blocks.setSide(at(0), Face.EAST, ContentKind.GASES, SideMode.OFF))
                .isFalse();
        assertThat(blocks.setSide(at(1), Face.EAST, ContentKind.ITEMS, SideMode.OFF))
                .isFalse();
    }

    private PlacedBlocksTest.Host machine(String type, int version, Map<String, Object> more) {
        PlacedBlocksTest.Host host = new PlacedBlocksTest.Host();
        host.inputs.add("dirt");
        Map<String, Object> values = new HashMap<>(Map.of("Type", type, "Private", false));
        values.putAll(Map.of("Tier", 1, "Upgrades", List.of(), "PaidForTier", List.of(), "Energy", 0L));
        values.putAll(more);
        blocks.load(at(0), BlockKind.MACHINE, type, new SavedData(version, values), Face.UP, host);
        return host;
    }

    private void line(String type, long joules) {
        SavedData cable =
                CableData.FORMAT.write(new CableData(joules, Set.of(), type.equals("test:heatpipe") ? PER_DEGREE : 0));
        blocks.load(at(1), BlockKind.LINE, type, cable, Face.UP, new PlacedBlocksTest.Host());
    }

    private void pipeBeside() {
        pipeBeside(FaceMode.PUSH);
    }

    /** A pipe at 1 whose west face is on the machine. */
    private void pipeBeside(FaceMode mode) {
        blocks.remove(at(1));
        PlacedBlocksTest.Host pipe = new PlacedBlocksTest.Host();
        pipe.own.put(Face.WEST, at(0));
        pipe.beside.put(Face.WEST, new othermod.Foreign(0));
        blocks.load(
                at(1),
                BlockKind.PIPE,
                "test:pipe",
                PipeSave.FORMAT.write(new MachineBlock<>(
                        "test:pipe", Access.NOBODY, PipeSave.NEW.with(Face.WEST, PipeFace.of(mode, Filter.NONE)))),
                Face.UP,
                pipe);
    }

    private long line() {
        return blocks.readout(at(1)).orElseThrow().energy();
    }

    private Readout readout() {
        return blocks.readout(at(0)).orElseThrow();
    }

    private static long celsius(int degrees) {
        return (degrees - 20L) * PER_DEGREE;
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
