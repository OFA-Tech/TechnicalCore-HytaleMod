package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.Generator;
import net.ofatech.technicalcore.domain.machine.MachineItems;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.ports.mods.MaterialValues;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.FakeSettings;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ClosedSidesKeptTest {

    private static final BlockPos AT = new BlockPos(0, 0, 0);
    private static final PlayerId OWNER = PlayerId.of(new UUID(0, 1));

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private PlacedBlocks<String> blocks;

    @BeforeEach
    void setUp() {
        new OwnBlocks(lists, new FakeSettings().api, MaterialValues.NONE).setup(null);
        blocks = new PlacedBlocks<>("world", "", lists, new PlacedBlocksTest.TextItems(), new DomainEventBus(log), log);
    }

    private void load(BlockKind kind, String type, SavedData saved) {
        blocks.load(AT, kind, "technicalcore:" + type, saved, Face.EAST, new PlacedBlocksTest.Host());
    }

    /** As the game does: an empty block that gets the placer, then the item's data in its place. */
    private void place(BlockKind kind, String type, SavedData item) {
        load(kind, type, null);
        blocks.own(AT, OWNER);
        if (item != null) {
            load(kind, type, blocks.replace(AT, kind, "technicalcore:" + type, item));
        }
    }

    private SavedData broken() {
        return blocks.remove(AT).orElseThrow().item().orElse(null);
    }

    @ParameterizedTest
    @CsvSource({"STORE, battery", "SOURCE, generator", "TANK, tank", "SOURCE, reinforced_generator"})
    void anEmptyOneKeepsItsClosedSides(BlockKind kind, String type) {
        place(kind, type, null);
        blocks.setFace(AT, Face.UP, false);

        place(kind, type, broken());

        assertThat(blocks.closed(AT)).containsExactly(Face.UP);
        assertThat(blocks.remove(AT).orElseThrow().drops()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"STORE, battery, 1234", "SOURCE, generator, 0"})
    void oneWithContentsKeepsItsClosedSidesAndItsContentsOnce(BlockKind kind, String type, long energy) {
        SavedData charged = kind == BlockKind.STORE
                ? MachineItems.battery("technicalcore:" + type, energy).orElseThrow()
                : MachineItems.generator(
                                "technicalcore:" + type,
                                new Generator.Broken(0, 0, new TankData("sciencecore:ethanol", 250)))
                        .orElseThrow();
        place(kind, type, charged);
        blocks.setFace(AT, Face.UP, false);
        blocks.setFace(AT, Face.DOWN, false);

        SavedData item = broken();
        place(kind, type, item);

        assertThat(blocks.closed(AT)).containsExactlyInAnyOrder(Face.UP, Face.DOWN);
        assertThat(blocks.readout(AT).orElseThrow().energy()).isEqualTo(energy);
        assertThat(broken()).isEqualTo(item);
        assertThat(blocks.remove(AT)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"STORE, battery", "SOURCE, generator", "TANK, tank"})
    void anItemFromBeforeStillPlacesWithEverySideOpen(BlockKind kind, String type) {
        place(kind, type, null);

        assertThat(broken()).isNull();

        SavedData old = MachineItems.battery("technicalcore:battery", 50).orElseThrow();
        place(BlockKind.STORE, "battery", old);

        assertThat(blocks.closed(AT)).isEmpty();
        assertThat(blocks.readout(AT).orElseThrow().energy()).isEqualTo(50);
    }

    @ParameterizedTest
    @CsvSource({"LINE, cable", "LINE, heat_pipe", "PIPE, pipe"})
    void cablesAndPipesComeOffAsNewOnes(BlockKind kind, String type) {
        place(kind, type, null);
        blocks.setFace(AT, Face.UP, false);

        assertThat(broken()).isNull();
    }
}
