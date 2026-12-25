package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.TextItems;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.event.Subscription;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.ContentEnergy;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.liquid.TankType;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.GeneratorData;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineData;
import net.ofatech.technicalcore.domain.machine.MachineFormats;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.StoreType;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.PipeSave;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.domain.rotation.ConverterData;
import net.ofatech.technicalcore.domain.rotation.ConverterSave;
import net.ofatech.technicalcore.domain.rotation.ConverterType;
import net.ofatech.technicalcore.domain.save.SaveFormat;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(30)
class RenameAndShapeTest {

    private static final String STEAM = "technicalcore:steam";
    private static final Access OWNED = new Access(new PlayerId(UUID.randomUUID()), true);

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final PlacedBlocks<String> blocks =
            new PlacedBlocks<>("world", "", lists, new TextItems(), new DomainEventBus(log), log);
    private final BlockPos at = new BlockPos(0, 0, 0);

    /** A kind of block, how to add an entry of it under a name, and something to keep in it. */
    private record Kind<D>(
            BlockKind kind, Function<String, Subscription> add, SaveFormat<MachineBlock<D>> format, D holds) {}

    private List<Kind<?>> kinds() {
        return List.of(
                new Kind<>(
                        BlockKind.STORE,
                        name -> lists.stores()
                                .add("test", name, 0, () -> StoreType.of(PowerKind.ELECTRICITY, 1_000, 100)),
                        MachineFormats.BATTERY,
                        500L),
                new Kind<>(
                        BlockKind.SOURCE,
                        name -> lists.sources()
                                .add(
                                        "test",
                                        name,
                                        0,
                                        () -> SourceType.of(PowerKind.ELECTRICITY, 1_000)
                                                .capacity(1_000)),
                        MachineFormats.GENERATOR,
                        new GeneratorData(5_000, 7, 0)),
                new Kind<>(
                        BlockKind.MACHINE,
                        name -> lists.machines()
                                .add(
                                        "test",
                                        name,
                                        0,
                                        () -> MachineType.of(
                                                "Furnace", List.of(MachineType.Tier.of(1_000, 500, Map.of())), 1)),
                        MachineFormats.machine((String item) -> item, item -> (String) item),
                        new MachineData<String>(1, List.of(), List.of(), 40, List.of())),
                new Kind<>(
                        BlockKind.CONVERTER,
                        name -> lists.converters().add("test", name, 0, () -> ConverterType.of(1_000, 1_000, 120)),
                        ConverterSave.FORMAT,
                        new ConverterSave(true, new ConverterData(500, 0))),
                new Kind<>(
                        BlockKind.TANK,
                        name -> lists.tanks().add("test", name, 0, () -> TankType.of(ContentKind.LIQUIDS, 10_000)),
                        TankData.FORMAT,
                        new TankData("sciencecore:water", 5)),
                new Kind<>(
                        BlockKind.PIPE,
                        name -> lists.pipes().add("test", name, 0, () -> PipeType.carrying(ContentKind.LIQUIDS, 100)),
                        PipeSave.FORMAT,
                        PipeSave.NEW));
    }

    @Test
    void everyKindOfBlockFollowsItsRenamesAndKeepsOwnerAndData() {
        for (Kind<?> kind : kinds()) {
            followsRenames(kind);
        }
    }

    private <D> void followsRenames(Kind<D> kind) {
        String one = "test:one_" + kind.kind().ordinal();
        String two = "test:two_" + kind.kind().ordinal();
        String three = "test:three_" + kind.kind().ordinal();
        SavedData data = kind.format().write(new MachineBlock<>(one, OWNED, kind.holds()));
        for (String name : List.of(two, three, one)) {
            Subscription entry = kind.add().apply(name);
            load(kind.kind(), name, data);
            assertThat(state()).as("%s as %s", kind.kind(), name).isNotEqualTo(Readout.State.UNREADABLE);
            data = blocks.unload(at);
            assertThat(kind.format().read(data).value().value())
                    .isEqualTo(new MachineBlock<>(name, OWNED, kind.holds()));
            entry.close();
        }
    }

    @Test
    void anItemSavedUnderAnOldNameGoesIntoTheNewBlock() {
        for (Kind<?> kind : kinds()) {
            itemFollows(kind);
        }
    }

    private <D> void itemFollows(Kind<D> kind) {
        String old = "test:old_" + kind.kind().ordinal();
        String now = "test:now_" + kind.kind().ordinal();
        SavedData item = kind.format().write(new MachineBlock<>(old, OWNED, kind.holds()));
        kind.add().apply(now);
        load(kind.kind(), now, null);

        SavedData placed = blocks.replace(at, kind.kind(), now, item);
        load(kind.kind(), now, placed);

        assertThat(state()).as("%s", kind.kind()).isNotEqualTo(Readout.State.UNREADABLE);
        MachineBlock<D> saved = kind.format().read(blocks.unload(at)).value().value();
        assertThat(saved.type()).isEqualTo(now);
        assertThat(saved.data()).isEqualTo(kind.holds());
    }

    @Test
    void aBatterysDataInABlockOfAnotherKindStaysOffAndUntouched() {
        SavedData battery = MachineFormats.BATTERY.write(new MachineBlock<>("test:battery", OWNED, 500L));
        for (boolean installed : List.of(true, false)) {
            Subscription entry = lists.stores()
                    .add("test", "test:battery", 0, () -> StoreType.of(PowerKind.ELECTRICITY, 1_000, 100));
            if (!installed) {
                entry.close();
            }
            for (Kind<?> kind : kinds()) {
                if (kind.kind() == BlockKind.STORE) {
                    continue;
                }
                String name = "test:other_" + kind.kind().ordinal();
                Subscription other = kind.add().apply(name);
                load(kind.kind(), name, battery);

                assertThat(state()).as("%s %s", kind.kind(), installed).isEqualTo(Readout.State.UNREADABLE);
                assertThat(blocks.access(at)).isSameAs(Access.UNREADABLE);
                assertThat(blocks.unload(at)).isEqualTo(battery);
                other.close();
            }
            entry.close();
        }
    }

    private enum Shape {
        CONVERTER,
        HEATER,
        BOILER,
        ENGINE;

        ConverterType entry() {
            return switch (this) {
                case CONVERTER -> ConverterType.of(1_000, 6_000, 60);
                case HEATER -> ConverterType.heating(2_000, 600);
                case BOILER -> ConverterType.boiling("sciencecore:water", STEAM, 3_000, 120, 1_000_000, 2_000);
                case ENGINE -> ConverterType.expanding(STEAM, 1_000, 6_000, 10);
            };
        }

        ConverterSave filled() {
            ConverterData buffer = new ConverterData(500, 300);
            TankData water = new TankData("sciencecore:water", 900);
            TankData steam = new TankData(STEAM, 100, 2_257);
            return switch (this) {
                case CONVERTER, HEATER -> new ConverterSave(false, buffer);
                case BOILER -> new ConverterSave(false, new ConverterData(0, 0), water, steam, 7, 0);
                case ENGINE -> new ConverterSave(false, buffer, TankData.EMPTY, steam, 0, 7);
            };
        }

        /** Whether this shape has a place for everything the other one filled. */
        boolean holds(Shape other) {
            ConverterSave save = other.filled();
            boolean buffer = save.data().energy() > 0;
            return !(this == BOILER && buffer)
                    && !(this != BOILER && !save.liquid().equals(TankData.EMPTY))
                    && !(this != BOILER && this != ENGINE && !save.gas().equals(TankData.EMPTY))
                    && !(this != BOILER && save.heat() > 0)
                    && !(this != ENGINE && save.opened() > 0);
        }
    }

    @Test
    void aChangeOfShapeThatWouldLoseAnythingLeavesTheBlockOff() {
        lists.contentEnergies().add("test", STEAM, 0, () -> ContentEnergy.of(2_257));
        for (Shape from : Shape.values()) {
            for (Shape to : Shape.values()) {
                String type = "test:" + from + "_" + to;
                type = type.toLowerCase(java.util.Locale.ROOT);
                String name = type;
                lists.converters().add("test", name, 0, from::entry);
                SavedData full = ConverterSave.FORMAT.write(new MachineBlock<>(name, OWNED, from.filled()));
                load(BlockKind.CONVERTER, name, full);
                lists.converters().add("test", name, 1, to::entry);
                blocks.step(50);

                if (to.holds(from)) {
                    assertThat(state()).as(name).isNotEqualTo(Readout.State.UNREADABLE);
                    blocks.unload(at);
                } else {
                    assertThat(state()).as(name).isEqualTo(Readout.State.UNREADABLE);
                    assertThat(blocks.unload(at)).as(name).isEqualTo(full);
                }
            }
        }
    }

    @Test
    void joulesThatCannotBeToldToBeHeatOrSteamEnergyStayWhereTheyAre() {
        for (Shape shape : List.of(Shape.BOILER, Shape.ENGINE)) {
            String type = "test:unmarked_" + shape.ordinal();
            lists.converters().add("test", type, 0, shape::entry);
            SavedData data = withJoules(type, new ConverterData(0, 0), TankData.EMPTY);
            load(BlockKind.CONVERTER, type, data);

            assertThat(state()).as(type).isEqualTo(Readout.State.UNREADABLE);
            assertThat(blocks.unload(at)).isEqualTo(data);
        }
    }

    @Test
    void anOldSaveIsTakenByTheShapeItsOtherContentsName() {
        lists.converters().add("test", "test:old_boiler", 0, Shape.BOILER::entry);
        lists.converters().add("test", "test:old_engine", 0, Shape.ENGINE::entry);

        load(
                BlockKind.CONVERTER,
                "test:old_boiler",
                withJoules("test:old_boiler", new ConverterData(0, 0), new TankData("sciencecore:water", 5, 0)));
        assertThat(state()).isNotEqualTo(Readout.State.UNREADABLE);
        blocks.unload(at);

        load(
                BlockKind.CONVERTER,
                "test:old_engine",
                withJoules("test:old_engine", new ConverterData(3, 0), TankData.EMPTY));
        assertThat(state()).isNotEqualTo(Readout.State.UNREADABLE);
    }

    @Test
    void heatNeverBecomesAnEnginesEnergyAndTheOtherWayRound() {
        for (boolean heat : new boolean[] {true, false}) {
            Shape other = heat ? Shape.ENGINE : Shape.BOILER;
            String type = "test:swap_" + heat;
            lists.converters().add("test", type, 0, other::entry);
            SavedData data = ConverterSave.FORMAT.write(new MachineBlock<>(
                    type,
                    OWNED,
                    new ConverterSave(
                            false,
                            new ConverterData(0, 0),
                            TankData.EMPTY,
                            TankData.EMPTY,
                            heat ? 7 : 0,
                            heat ? 0 : 7)));

            load(BlockKind.CONVERTER, type, data);

            assertThat(state()).as(type).isEqualTo(Readout.State.UNREADABLE);
            assertThat(blocks.unload(at)).isEqualTo(data);
        }
    }

    @Test
    void aPlainConverterTakesNeitherHeatNorOpenedSteamEnergy() {
        lists.converters().add("test", "test:plain", 0, Shape.CONVERTER::entry);
        for (boolean heat : new boolean[] {true, false}) {
            SavedData data = ConverterSave.FORMAT.write(new MachineBlock<>(
                    "test:plain",
                    OWNED,
                    new ConverterSave(
                            false,
                            new ConverterData(0, 0),
                            TankData.EMPTY,
                            TankData.EMPTY,
                            heat ? 7 : 0,
                            heat ? 0 : 7)));

            load(BlockKind.CONVERTER, "test:plain", data);

            assertThat(state()).isEqualTo(Readout.State.UNREADABLE);
            assertThat(blocks.unload(at)).isEqualTo(data);
        }
    }

    private SavedData withJoules(String type, ConverterData buffer, TankData liquid) {
        SavedData data = ConverterSave.FORMAT.write(
                new MachineBlock<>(type, OWNED, new ConverterSave(false, buffer, liquid, TankData.EMPTY, 0, 0)));
        Map<String, Object> values = new HashMap<>(data.values());
        values.put("Joules", 7L);
        return new SavedData(data.version(), values);
    }

    @Test
    void lessThanOneJouleInABufferIsDroppedByAShapeChangeAndOneJouleIsNot() {
        for (int joules : List.of(0, 1)) {
            String type = "test:border" + joules;
            lists.converters().add("test", type, 0, Shape.CONVERTER::entry);
            ConverterSave left = new ConverterSave(false, new ConverterData(joules, 999));
            SavedData data = ConverterSave.FORMAT.write(new MachineBlock<>(type, OWNED, left));
            load(BlockKind.CONVERTER, type, data);
            lists.converters().add("test", type, 1, Shape.BOILER::entry);
            blocks.step(50);

            if (joules == 0) {
                assertThat(state()).isNotEqualTo(Readout.State.UNREADABLE);
                assertThat(ConverterSave.FORMAT
                                .read(blocks.unload(at))
                                .value()
                                .value()
                                .data())
                        .isEqualTo(ConverterSave.NEW);
            } else {
                assertThat(state()).isEqualTo(Readout.State.UNREADABLE);
                assertThat(blocks.unload(at)).isEqualTo(data);
            }
        }
    }

    @Test
    void aBoilerOrAnEngineLeavesAnotherGasExactlyAsItIs() {
        lists.contentEnergies().add("test", STEAM, 0, () -> ContentEnergy.of(2_257));
        lists.contentEnergies().add("test", "test:priced", 0, () -> ContentEnergy.of(3_000));
        lists.converters().add("test", "test:boiler", 0, Shape.BOILER::entry);
        lists.converters().add("test", "test:engine", 0, Shape.ENGINE::entry);
        for (TankData other : List.of(
                new TankData("test:smoke", 100, 1_000),
                new TankData("test:smoke", 100, 5_000),
                new TankData("test:priced", 100, 1_000))) {
            for (String type : List.of("test:boiler", "test:engine")) {
                ConverterSave save = new ConverterSave(false, new ConverterData(0, 0), TankData.EMPTY, other, 0, 0);
                load(BlockKind.CONVERTER, type, ConverterSave.FORMAT.write(new MachineBlock<>(type, OWNED, save)));
                blocks.step(50);

                assertThat(ConverterSave.FORMAT
                                .read(blocks.unload(at))
                                .value()
                                .value()
                                .data()
                                .gas())
                        .as("%s %s", type, other)
                        .isEqualTo(other);
            }
        }
    }

    @Test
    void anEngineSaysWhyItsSteamGivesNothing() {
        lists.converters().add("test", "test:engine", 0, Shape.ENGINE::entry);
        ConverterSave save =
                new ConverterSave(false, new ConverterData(0, 0), TankData.EMPTY, new TankData(STEAM, 100), 0, 0);
        SavedData data = ConverterSave.FORMAT.write(new MachineBlock<>("test:engine", OWNED, save));
        load(BlockKind.CONVERTER, "test:engine", data);
        assertThat(blocks.readout(at).orElseThrow().reason()).isEqualTo("technicalcore.engine.noEnergy");

        lists.contentEnergies().add("test", STEAM, 0, () -> ContentEnergy.of(2_257));

        assertThat(blocks.readout(at).orElseThrow().reason()).isEqualTo("technicalcore.engine.noValue");
    }

    @Test
    void gasTanksCablesAndBatteriesHaveFaceButtons() {
        lists.tanks().add("test", "test:gastank", 0, () -> TankType.of(ContentKind.GASES, 10_000));
        lists.lines()
                .add(
                        "test",
                        "test:cable",
                        0,
                        () -> net.ofatech.technicalcore.domain.machine.LineType.of(PowerKind.ELECTRICITY, 100, 10_000));
        lists.stores().add("test", "test:battery", 0, () -> StoreType.of(PowerKind.ELECTRICITY, 1_000, 100));
        for (var block : Map.of(
                        "test:gastank", BlockKind.TANK,
                        "test:cable", BlockKind.LINE,
                        "test:battery", BlockKind.STORE)
                .entrySet()) {
            load(block.getValue(), block.getKey(), null);

            assertThat(blocks.readout(at).orElseThrow().facesChange())
                    .as(block.getKey())
                    .isTrue();
            assertThat(blocks.setFace(at, Face.UP, false)).as(block.getKey()).isTrue();
            blocks.unload(at);
        }
    }

    @Test
    void anImpossibleAmountOrValueInASaveLeavesTheBlockOff() {
        lists.contentEnergies().add("test", STEAM, 0, () -> ContentEnergy.of(2_257));
        lists.tanks().add("test", "test:gastank", 0, () -> TankType.of(ContentKind.GASES, 10_000));
        for (var damaged : List.of(
                Map.of("Amount", 9_000_000_000_000_000L, "Worth", 1_000_000L),
                Map.of("Amount", 100L, "Worth", 9_000_000_000_000_000_000L))) {
            Map<String, Object> values = new java.util.HashMap<>(TankData.FORMAT
                    .write(new MachineBlock<>("test:gastank", OWNED, new TankData(STEAM, 1, 1)))
                    .values());
            values.putAll(damaged);
            SavedData data = new SavedData(1, values);

            load(BlockKind.TANK, "test:gastank", data);

            assertThat(state()).isEqualTo(Readout.State.UNREADABLE);
            assertThat(blocks.unload(at)).isEqualTo(data);
        }
    }

    private Readout.State state() {
        return blocks.readout(at).orElseThrow().state();
    }

    private void load(BlockKind kind, String type, SavedData saved) {
        blocks.load(at, kind, type, saved, Face.UP, new PlacedBlocksTest.Host());
    }
}
