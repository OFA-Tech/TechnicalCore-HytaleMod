package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.Host;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.TextItems;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.Problem;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.StoreType;
import net.ofatech.technicalcore.domain.machine.Turning;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.rotation.ConverterType;
import net.ofatech.technicalcore.domain.rotation.Engine;
import net.ofatech.technicalcore.domain.rotation.LineSpeed;
import net.ofatech.technicalcore.domain.rotation.Motor;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TurningBlocksTest {

    private static final String ENGINE = "test:engine";
    private static final String CONVERTER = "test:converter";
    private static final PlayerId PLAYER = PlayerId.of(new UUID(1, 2));

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private PlacedBlocks<String> blocks = fresh();

    TurningBlocksTest() {
        lists.sources()
                .add("test", ENGINE, 0, () -> SourceType.turning(1_000, 60).capacity(1_000));
        lists.converters().add("test", CONVERTER, 0, () -> ConverterType.of(1_000, 1_000, 120));
        lists.lines().add("test", "test:cable", 0, () -> LineType.of(PowerKind.ELECTRICITY, 1_000, 10_000));
        lists.stores().add("test", "test:battery", 0, () -> StoreType.of(PowerKind.ELECTRICITY, 1_000_000, 2_000));
        lists.machines()
                .add(
                        "test",
                        "test:furnace",
                        0,
                        () -> MachineType.of("Furnace", List.of(MachineType.Tier.of(1_000, 500, Map.of())), 1));
    }

    @Test
    void anEngineDrivesAFurnaceThroughAConverter() {
        load(0, BlockKind.SOURCE, ENGINE, null, Face.EAST).fuel = 1;
        load(1, BlockKind.SHAFT, "test:shaft", null, Face.EAST);
        load(2, BlockKind.CONVERTER, CONVERTER, null, Face.WEST);
        load(3, BlockKind.LINE, "test:cable", null, Face.UP);
        Host furnace = load(4, BlockKind.MACHINE, "test:furnace", null, Face.UP);
        furnace.inputs.add("ore");

        run(8_000);

        assertThat(furnace.outputs).containsExactly("bar");
    }

    /** A pipe fills the slot without telling the engine. */
    @Test
    void anEngineThatStoodStillStartsWhenFuelAppearsInItsSlot() {
        Host engine = load(0, BlockKind.SOURCE, ENGINE, null, Face.EAST);
        load(1, BlockKind.SHAFT, "test:shaft", null, Face.EAST);
        run(60_000);
        assertThat(speed(1)).isZero();

        engine.fuel = 5;
        run(10_000);

        assertThat(speed(1)).isPositive();
    }

    @Test
    void aSwitchedConverterTurnsAShaftWithElectricity() {
        batteryAndConverter();
        run(3_000);
        assertThat(speed(3)).isZero();

        assertThat(blocks.setMode(at(2), Readout.Mode.TO_SHAFT)).isTrue();
        run(3_000);

        assertThat(speed(3)).isEqualTo(120 * LineSpeed.ONE_RPM);
    }

    @Test
    void onlyAConverterHasAMode() {
        load(0, BlockKind.SHAFT, "test:shaft", null, Face.EAST);

        assertThat(blocks.setMode(at(0), Readout.Mode.TO_SHAFT)).isFalse();
        assertThat(blocks.setMode(at(9), Readout.Mode.TO_SHAFT)).isFalse();
    }

    @Test
    void settingTheSameModeTwiceChangesNothing() {
        batteryAndConverter();
        assertThat(blocks.readout(at(2)).orElseThrow().mode()).isEqualTo(Readout.Mode.TO_CABLE);
        assertThat(blocks.readout(at(3)).orElseThrow().mode()).isNull();

        blocks.setMode(at(2), Readout.Mode.TO_SHAFT);
        run(3_000);
        long turning = speed(3);
        assertThat(blocks.setMode(at(2), Readout.Mode.TO_SHAFT)).isTrue();

        assertThat(turning).isPositive();
        assertThat(speed(3)).isEqualTo(turning);
        assertThat(blocks.readout(at(2)).orElseThrow().mode()).isEqualTo(Readout.Mode.TO_SHAFT);
    }

    @Test
    void aConverterRemembersItsModeAndOwner() {
        load(2, BlockKind.CONVERTER, CONVERTER, null, Face.EAST);
        blocks.own(at(2), PLAYER);
        blocks.setMode(at(2), Readout.Mode.TO_SHAFT);
        SavedData saved = blocks.unload(at(2));

        blocks = fresh();
        load(0, BlockKind.STORE, "test:battery", chargedBattery(), Face.UP);
        load(1, BlockKind.LINE, "test:cable", null, Face.UP);
        load(2, BlockKind.CONVERTER, CONVERTER, saved, Face.EAST);
        load(3, BlockKind.SHAFT, "test:shaft", null, Face.EAST);
        run(3_000);

        assertThat(speed(3)).isPositive();
        assertThat(blocks.access(at(2)).owner()).isEqualTo(PLAYER);
    }

    @Test
    void enginesInARowThatFaceTheSameWayAddUp() {
        load(0, BlockKind.SOURCE, ENGINE, null, Face.EAST).fuel = 1;
        load(1, BlockKind.SOURCE, ENGINE, null, Face.EAST).fuel = 1;
        run(1_100);

        assertThat(blocks.readout(at(0)).orElseThrow().turning().force()).isEqualTo(2_000);
    }

    @Test
    void theFacingOfAnEngineDecidesTheDirection() {
        load(0, BlockKind.SOURCE, ENGINE, null, Face.WEST).fuel = 1;
        load(1, BlockKind.SHAFT, "test:shaft", null, Face.EAST);
        run(1_100);

        assertThat(speed(1)).isEqualTo(-60 * LineSpeed.ONE_RPM);
    }

    @Test
    void aBrokenEngineKeepsItsBurnTimeAndLosesItsEnergyOnce() {
        load(0, BlockKind.SOURCE, ENGINE, null, Face.EAST).fuel = 1;
        run(500);

        var removed = blocks.remove(at(0)).orElseThrow();

        assertThat(removed.item().orElseThrow().values()).containsEntry("BurnMillis", 3_500L);
        assertThat(removed.energyLost()).isEqualTo(500);
        assertThat(blocks.remove(at(0))).isEmpty();
    }

    @Test
    void anEngineItemKeepsItsBurnTimeAndGetsAnOwner() {
        load(0, BlockKind.SOURCE, ENGINE, null, Face.EAST).fuel = 1;
        run(500);
        SavedData item = blocks.remove(at(0)).orElseThrow().item().orElseThrow();

        load(0, BlockKind.SOURCE, ENGINE, null, Face.EAST);
        blocks.own(at(0), PLAYER);
        SavedData next = blocks.replace(at(0), BlockKind.SOURCE, ENGINE, item);

        assertThat(next.values()).containsEntry("BurnMillis", 3_500L).containsEntry("Owner", PLAYER.toString());
    }

    @Test
    void removingAShaftStopsWhatWasBehindIt() {
        load(0, BlockKind.SOURCE, ENGINE, null, Face.EAST).fuel = 1;
        load(1, BlockKind.SHAFT, "test:shaft", null, Face.EAST);
        load(2, BlockKind.SHAFT, "test:shaft", null, Face.EAST);
        run(1_100);
        assertThat(speed(2)).isPositive();

        blocks.remove(at(1));
        run(50);

        assertThat(speed(2)).isZero();
        assertThat(speed(0)).isPositive();
    }

    @Test
    void aTurningBlockWithoutItsAddonStaysOffAndKeepsItsData() {
        SavedData saved = new SavedData(1, Map.of("Anything", 1));

        load(0, BlockKind.SOURCE, "gone:engine", saved, Face.EAST);
        load(1, BlockKind.CONVERTER, "gone:converter", saved, Face.EAST);
        run(100);

        assertThat(blocks.unload(at(0))).isEqualTo(saved);
        assertThat(blocks.unload(at(1))).isEqualTo(saved);
    }

    @Test
    void aCableOnTheShaftSideOfAConverterGivesItNothing() {
        load(0, BlockKind.STORE, "test:battery", chargedBattery(), Face.UP);
        load(1, BlockKind.LINE, "test:cable", null, Face.UP);
        load(2, BlockKind.CONVERTER, CONVERTER, null, Face.WEST);
        blocks.setMode(at(2), Readout.Mode.TO_SHAFT);

        run(3_000);
        assertThat(blocks.readout(at(2)).orElseThrow().energy()).isZero();

        blocks.setFace(at(2), Face.UP, false);
        run(3_000);
        assertThat(blocks.readout(at(2)).orElseThrow().energy()).isZero();
    }

    @Test
    void onlyBlocksThatConnectToCablesHaveFacesToClose() {
        load(0, BlockKind.SHAFT, "test:shaft", null, Face.EAST);
        load(1, BlockKind.SOURCE, ENGINE, null, Face.EAST);
        load(2, BlockKind.CONVERTER, CONVERTER, null, Face.WEST);

        assertThat(blocks.setFace(at(0), Face.EAST, false)).isFalse();
        assertThat(blocks.setFace(at(1), Face.EAST, false)).isFalse();
        assertThat(blocks.setFace(at(2), Face.EAST, false)).isTrue();
    }

    @Test
    void aTurningPartShowsItsSpeedAndTheForceOfItsLine() {
        load(0, BlockKind.SOURCE, ENGINE, null, Face.EAST).fuel = 1;
        load(1, BlockKind.SHAFT, "test:shaft", null, Face.EAST);
        load(2, BlockKind.CONVERTER, CONVERTER, null, Face.WEST);
        run(1_100);

        Readout shaft = blocks.readout(at(1)).orElseThrow();

        assertThat(shaft.state()).isEqualTo(Readout.State.TURNING);
        assertThat(shaft.turning()).isEqualTo(new Turning(60 * LineSpeed.ONE_RPM, 1_000, 1_000, List.of()));
        assertThat(blocks.problems()).isEmpty();
    }

    @Test
    void aLineWithoutARunningEngineIsNoProblem() {
        load(0, BlockKind.SHAFT, "test:shaft", null, Face.EAST);
        run(50);

        assertThat(state(0)).isEqualTo(Readout.State.NO_FORCE);
        assertThat(blocks.problems()).isEmpty();
    }

    @Test
    void aBlockThatDoesNotTurnHasNoTurning() {
        load(0, BlockKind.LINE, "test:cable", null, Face.UP);
        run(50);

        assertThat(blocks.readout(at(0)).orElseThrow().turning()).isNull();
    }

    @Test
    void anOverloadedLineIsListedOnceAndSaysWhatItNeeds() {
        load(0, BlockKind.CONVERTER, CONVERTER, null, Face.EAST);
        load(1, BlockKind.SOURCE, ENGINE, null, Face.EAST).fuel = 1;
        load(2, BlockKind.CONVERTER, CONVERTER, null, Face.WEST);
        run(1_100);

        assertThat(state(0)).isEqualTo(Readout.State.OVERLOADED);
        assertThat(blocks.readout(at(0)).orElseThrow().turning()).isEqualTo(new Turning(0, 1_000, 2_000, List.of()));
        assertThat(blocks.problems()).containsExactly(new Problem(at(0), CONVERTER, Readout.State.OVERLOADED, ""));
    }

    @Test
    void enginesOfTheSameForceAgainstEachOtherAreNamed() {
        load(0, BlockKind.SHAFT, "test:shaft", null, Face.EAST);
        load(1, BlockKind.SOURCE, ENGINE, null, Face.EAST).fuel = 1;
        load(2, BlockKind.SOURCE, ENGINE, null, Face.WEST).fuel = 1;
        run(1_100);

        assertThat(state(0)).isEqualTo(Readout.State.TIED);
        assertThat(blocks.readout(at(0)).orElseThrow().turning().at()).containsExactlyInAnyOrder(at(1), at(2));
        assertThat(blocks.problems()).singleElement().satisfies(problem -> {
            assertThat(problem.state()).isEqualTo(Readout.State.TIED);
            assertThat(problem.pos()).isIn(at(1), at(2));
            assertThat(problem.detail()).isEqualTo("1,0,0 / 2,0,0");
        });
    }

    @Test
    void anEngineOnTheWeakerSideSaysSo() {
        load(0, BlockKind.SOURCE, ENGINE, null, Face.EAST).fuel = 1;
        load(1, BlockKind.SOURCE, ENGINE, null, Face.EAST).fuel = 1;
        load(2, BlockKind.SOURCE, ENGINE, null, Face.WEST).fuel = 1;
        run(1_100);

        assertThat(state(2)).isEqualTo(Readout.State.TURNS_AGAINST);
        assertThat(state(0)).isNotEqualTo(Readout.State.TURNS_AGAINST);
    }

    @Test
    void anEngineOnTheWeakerSideSaysSoAlsoWhenTheStrongSideHasNoFuel() {
        load(0, BlockKind.SOURCE, ENGINE, null, Face.EAST);
        load(1, BlockKind.SOURCE, ENGINE, null, Face.EAST);
        load(2, BlockKind.SOURCE, ENGINE, null, Face.WEST).fuel = 1;
        run(1_100);

        assertThat(state(0)).isEqualTo(Readout.State.NO_FUEL);
        assertThat(state(2)).isEqualTo(Readout.State.TURNS_AGAINST);
    }

    @Test
    void anEngineTooSlowForItsLineSaysSo() {
        lists.sources()
                .add(
                        "test",
                        "test:fast",
                        0,
                        () -> SourceType.turning(1_000, 120).capacity(4_000));
        load(0, BlockKind.SOURCE, "test:fast", null, Face.EAST).fuel = 1;
        load(1, BlockKind.SOURCE, ENGINE, null, Face.EAST).fuel = 1;
        run(8_000);

        assertThat(state(1)).isEqualTo(Readout.State.TOO_SLOW);
    }

    @Test
    void aConverterWithoutElectricitySaysSo() {
        load(0, BlockKind.CONVERTER, CONVERTER, null, Face.EAST);
        blocks.setMode(at(0), Readout.Mode.TO_SHAFT);
        run(50);

        assertThat(state(0)).isEqualTo(Readout.State.NO_POWER);
    }

    @Test
    void aPausedShaftLineIsListedAndCanBeResumed() {
        batteryAndConverter();
        blocks.setMode(at(2), Readout.Mode.TO_SHAFT);
        run(3_000);
        blocks.shafts().addMotor(at(3), new Engine(1, 1, 1), new Motor() {
            @Override
            public long force() {
                throw new IllegalStateException("bad motor");
            }
        });
        run(50);

        assertThat(state(3)).isEqualTo(Readout.State.FAILED);
        assertThat(blocks.problems()).containsExactly(new Problem(at(2), CONVERTER, Readout.State.FAILED, "bad motor"));

        assertThat(blocks.resume(at(3))).isTrue();
        assertThat(blocks.problems()).isEmpty();
        assertThat(blocks.resume(at(3))).isFalse();
    }

    /** The cable gives a little on every tick, before the shaft takes. That must not keep the converter running. */
    @Test
    void aConverterWithTooLittleElectricityRunsInBurstsFromFullToEmpty() {
        List<Long> energy = energies(weakBatteryAndLoad(500), 60_000, false);

        int bursts = 0;
        long peak = 0;
        boolean draining = false;
        for (int i = 1; i < energy.size(); i++) {
            long before = energy.get(i - 1);
            long now = energy.get(i);
            if (now < before && !draining) {
                // It fills up and gives its first joules in the same tick, so the peak seen here is a tick short.
                assertThat(peak).as("starts at tick %s", i).isGreaterThanOrEqualTo(900);
                draining = true;
            } else if (now > before && draining) {
                assertThat(before).as("stops at tick %s", i).isZero();
                draining = false;
                bursts++;
                peak = 0;
            }
            peak = Math.max(peak, now);
        }
        assertThat(bursts).isGreaterThanOrEqualTo(5);
    }

    @Test
    void lookingAtAConverterChangesNothing() {
        List<Long> alone = energies(weakBatteryAndLoad(500), 60_000, false);

        blocks = fresh();

        assertThat(energies(weakBatteryAndLoad(500), 60_000, true)).isEqualTo(alone);
    }

    /** The line reads forces at most every 5 seconds, so a shorter burst can end without the line knowing yet. */
    @ParameterizedTest
    @ValueSource(ints = {50, 100, 500, 1_000, 1_900})
    void aLineShowsAsTurningForAtMostFiveSecondsAfterItsConverterRanEmpty(int watts) {
        Host converter = weakBatteryAndLoad(watts);
        long before = 0;
        int idle = 0;
        int longest = 0;
        for (int i = 0; i < 300_000; i += 50) {
            blocks.step(50);
            blocks.save(at(2));
            long now = energyOf(converter);
            boolean turning = speed(3) != 0;
            boolean gives = now < before || now == 0 && before > 0;
            idle = turning && !gives ? idle + 50 : 0;
            longest = Math.max(longest, idle);
            before = now;
        }
        assertThat(longest).isLessThanOrEqualTo(5_000);
    }

    /** @param watts the electricity there is for a load of 2,000 W */
    private Host weakBatteryAndLoad(int watts) {
        lists.stores().add("test", "test:weak", 0, () -> StoreType.of(PowerKind.ELECTRICITY, 1_000_000, watts));
        SavedData charged = new SavedData(1, Map.of("Type", "test:weak", "Private", false, "Energy", 1_000_000L));
        load(0, BlockKind.STORE, "test:weak", charged, Face.UP);
        load(1, BlockKind.LINE, "test:cable", null, Face.UP);
        Host converter = load(2, BlockKind.CONVERTER, CONVERTER, null, Face.EAST);
        blocks.setMode(at(2), Readout.Mode.TO_SHAFT);
        load(3, BlockKind.SHAFT, "test:shaft", null, Face.EAST);
        load(4, BlockKind.CONVERTER, CONVERTER, null, Face.WEST);
        load(5, BlockKind.LINE, "test:cable", null, Face.UP);
        load(6, BlockKind.STORE, "test:battery", null, Face.UP);
        return converter;
    }

    private static long energyOf(Host host) {
        return ((Number) host.saved.values().get("Energy")).longValue();
    }

    /** @return what the converter at 2 holds after each tick */
    private List<Long> energies(Host converter, int millis, boolean looking) {
        List<Long> energies = new ArrayList<>();
        for (int i = 0; i < millis; i += 50) {
            blocks.step(50);
            blocks.save(at(2));
            energies.add(energyOf(converter));
            if (looking) {
                blocks.readout(at(2));
            }
        }
        return energies;
    }

    private Readout.State state(int x) {
        return blocks.readout(at(x)).orElseThrow().state();
    }

    private void batteryAndConverter() {
        load(0, BlockKind.STORE, "test:battery", chargedBattery(), Face.UP);
        load(1, BlockKind.LINE, "test:cable", null, Face.UP);
        load(2, BlockKind.CONVERTER, CONVERTER, null, Face.EAST);
        load(3, BlockKind.SHAFT, "test:shaft", null, Face.EAST);
    }

    private static SavedData chargedBattery() {
        return new SavedData(1, Map.of("Type", "test:battery", "Private", false, "Energy", 100_000L));
    }

    private PlacedBlocks<String> fresh() {
        return new PlacedBlocks<>("world", "", lists, new TextItems(), new DomainEventBus(log), log);
    }

    private Host load(int x, BlockKind kind, String type, SavedData saved, Face facing) {
        Host host = new Host();
        blocks.load(at(x), kind, type, saved, facing, host);
        return host;
    }

    private long speed(int x) {
        return blocks.shafts().lines().speedOf(at(x));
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
