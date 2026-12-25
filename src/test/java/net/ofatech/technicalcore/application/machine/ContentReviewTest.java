package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.TextItems;
import net.ofatech.technicalcore.domain.energy.CableData;
import net.ofatech.technicalcore.domain.energy.HeatLoad;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.liquid.TankType;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineFormats;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(30)
class ContentReviewTest {

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final PlacedBlocks<String> blocks =
            new PlacedBlocks<>("world", "", lists, new TextItems(), new DomainEventBus(log), log);

    @Test
    void aTankCannotHoldItemsAndOnlyThatEntryIsLost() {
        assertThatThrownBy(() -> TankType.of(ContentKind.ITEMS, 10))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("items");

        lists.tanks().add("test", "test:itemtank", 0, () -> TankType.of(ContentKind.ITEMS, 10));
        lists.tanks().add("test", "test:tank", 0, () -> TankType.of(ContentKind.LIQUIDS, 10));

        assertThat(lists.tanks().all()).containsOnlyKeys("test:tank");
    }

    @Test
    void onlyWeAddContentKindsUnderOurName() {
        lists.contentKinds().add("test", ContentKind.GASES, 9, () -> ContentKind.of("test.gases", "t", 5));
        lists.contentKinds().add("test", "test:dust", 0, () -> ContentKind.of("test.dust", "g", 1));
        lists.contentKinds()
                .add("technicalcore", ContentKind.LIQUIDS, 0, () -> ContentKind.of("a.liquids", "L", 1_000));

        assertThat(lists.contentKinds().all()).containsOnlyKeys("test:dust", ContentKind.LIQUIDS);
    }

    @Test
    void aContentKindNeedsANameAndAUnitSize() {
        assertThatThrownBy(() -> ContentKind.of(" ", "L", 1)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> ContentKind.of("a.name", "L", 0)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> ContentKind.of("a.name", "L", 2_000_000_000L)).isInstanceOf(DomainException.class);
    }

    @Test
    void aTankKeepsItsContentWhenItsKindIsTakenOut() {
        var kind = lists.contentKinds().add("test", "test:dust", 0, () -> ContentKind.of("test.dust", "g", 1_000));
        lists.tanks().add("test", "test:silo", 0, () -> TankType.of("test:dust", 10_000));
        load(BlockKind.TANK, "test:silo", tank("test:silo", new TankData("test:flour", 5_000)));
        assertThat(readout().contents().perUnit()).isEqualTo(1_000);

        kind.close();
        blocks.step(50);

        assertThat(readout().contents().amount()).isEqualTo(5_000);
        assertThat(readout().contents().perUnit()).isEqualTo(1);
    }

    @Test
    void aNewOwnerGetsNoneOfTheOldTrustedPlayers() {
        SavedData old = new SavedData(1, Map.of("Type", "a", "Private", true, "Trusted", "someone", "Energy", 5L));

        SavedData now = MachineFormats.withAccess(old, new Access(PlayerId.of(UUID.randomUUID()), false));

        assertThat(now.values()).containsKey("Energy").doesNotContainKey("Trusted");
    }

    @Test
    void savedDataOfAnotherTypeIsUnreadable() {
        lists.tanks().add("test", "test:tank", 0, () -> TankType.of(ContentKind.LIQUIDS, 10_000));
        lists.tanks().add("test", "test:silo", 0, () -> TankType.of(ContentKind.LIQUIDS, 10_000));

        load(BlockKind.TANK, "test:tank", tank("test:silo", new TankData("test:flour", 5_000)));

        assertThat(readout().state()).isEqualTo(Readout.State.UNREADABLE);
    }

    @Test
    void theHeatBarRunsFromTheAirToTheTop() {
        assertThat(HeatLoad.share(20, 100)).isEqualTo(0);
        assertThat(HeatLoad.share(60, 100)).isEqualTo(0.5f);
        assertThat(HeatLoad.share(10, 100)).isEqualTo(0);
        assertThat(HeatLoad.share(180, 100)).isEqualTo(1);
    }

    @Test
    void aHeatPipeShowsTheTemperatureItsStoredHeatMakes() {
        lists.lines().add("test", "test:heatpipe", 0, () -> LineType.of(PowerKind.HEAT, 1_000, 10_000));
        load(BlockKind.LINE, "test:heatpipe", CableData.FORMAT.write(new CableData(70_000, Set.of(), 1_000)));

        assertThat(readout().celsius()).isEqualTo(90);
    }

    @Test
    void anEnergyBarIsShownOnlyForABlockWithoutContentsThatIsNotAPipe() {
        lists.lines().add("test", "test:heatpipe", 0, () -> LineType.of(PowerKind.HEAT, 1_000, 10_000));
        load(BlockKind.LINE, "test:heatpipe", CableData.FORMAT.write(new CableData(0, Set.of(), 1_000)));
        assertThat(readout().showsEnergyBar()).isFalse();
        assertThat(readout().showsBuckets()).isFalse();
    }

    @Test
    void onlyALiquidTankTakesBuckets() {
        lists.tanks().add("test", "test:tank", 0, () -> TankType.of(ContentKind.LIQUIDS, 10_000));
        lists.tanks().add("test", "test:gastank", 0, () -> TankType.of(ContentKind.GASES, 10_000));

        load(BlockKind.TANK, "test:tank", tank("test:tank", TankData.EMPTY));
        assertThat(readout().showsBuckets()).isTrue();
        assertThat(readout().showsEnergyBar()).isFalse();

        blocks.unload(new BlockPos(0, 0, 0));
        load(BlockKind.TANK, "test:gastank", tank("test:gastank", TankData.EMPTY));
        assertThat(readout().showsBuckets()).isFalse();
    }

    @Test
    void aPipeBringsASourceOnlyWhatItBurns() {
        lists.sources()
                .add(
                        "test",
                        "test:burner",
                        0,
                        () -> SourceType.of(PowerKind.ELECTRICITY, 100)
                                .burner(source -> null)
                                .fuelItems("mymod_rod"));
        lists.sources().add("test", "test:plain", 0, () -> SourceType.of(PowerKind.ELECTRICITY, 100));

        assertThat(lists.sourceTakes("test:burner", "mymod_rod", () -> false)).isTrue();
        assertThat(lists.sourceTakes("test:burner", "Wood", () -> true)).isFalse();
        assertThat(lists.sourceTakes("test:plain", "Wood", () -> true)).isTrue();
        assertThat(lists.sourceTakes("test:plain", "Stone", () -> false)).isFalse();
        assertThat(lists.sourceTakes("test:gone", "Wood", () -> true)).isFalse();
    }

    private void load(BlockKind kind, String type, SavedData saved) {
        blocks.load(new BlockPos(0, 0, 0), kind, type, saved, Face.UP, new PlacedBlocksTest.Host());
    }

    private Readout readout() {
        return blocks.readout(new BlockPos(0, 0, 0)).orElseThrow();
    }

    private static SavedData tank(String type, TankData data) {
        return TankData.FORMAT.write(new MachineBlock<>(type, Access.NOBODY, data));
    }
}
