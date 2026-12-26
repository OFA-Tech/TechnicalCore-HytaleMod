package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.GeneratorData;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineFormats;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Engines, generators and fireboxes burning liquids. A heating value is in MJ per litre, as ScienceCore has it. */
class LiquidFuelTest {

    private static final String GENERATOR = "test:generator";
    private static final String ENGINE = "test:engine";
    private static final String FIREBOX = "test:firebox";
    private static final String FAST = "test:fast";
    private static final String OIL = "test:oil";
    private static final BlockPos AT = new BlockPos(0, 0, 0);

    private final RecordingLog log = new RecordingLog();
    private final Map<String, Double> heating = new HashMap<>(Map.of(OIL, 2.0));
    private final AddonLists lists = new AddonLists(new FakeClashes(), log, id -> Optional.ofNullable(heating.get(id)));
    private PlacedBlocks<String> blocks = fresh();
    private final PlacedBlocksTest.Host host = new PlacedBlocksTest.Host();

    LiquidFuelTest() {
        add(GENERATOR, SourceType.of(PowerKind.ELECTRICITY, 1_000).capacity(1_000_000));
        add(ENGINE, SourceType.turning(100, 60).capacity(1_000_000));
        add(FIREBOX, SourceType.heating(1_000, 500).capacity(1_000_000));
        add(FAST, SourceType.of(PowerKind.ELECTRICITY, 1_000_000_000));
    }

    @ParameterizedTest
    @ValueSource(strings = {GENERATOR, ENGINE, FIREBOX})
    void allOfTheHeatingValueComesOutAndNoMore(String type) {
        load(type, fuelled(type, OIL, 5));

        run(200_000);

        assertThat(readout().energy())
                .describedAs(readout().toString() + log.lines)
                .isEqualTo(5 * 2_000);
        assertThat(fuel()).isNull();
    }

    @Test
    void theValueIsRoundedDown() {
        heating.put(OIL, 0.0019999);
        load(GENERATOR, fuelled(GENERATOR, OIL, 1_000));

        run(5_000);

        assertThat(readout().energy()).isEqualTo(1_000);
    }

    @Test
    void aPortionBurnsAtLeastASecondAtTheHighestPower() {
        load(FAST, fuelled(FAST, OIL, 600_000));

        run(50);

        // A second at a gigawatt is 500 of the 600 litres.
        assertThat(fuel()).isEqualTo(100_000);
    }

    @Test
    void lessThanAPortionStillBurns() {
        load(FAST, fuelled(FAST, OIL, 3_000));

        run(50);

        assertThat(readout().energy()).isEqualTo(6_000_000);
        assertThat(fuel()).isNull();
    }

    @Test
    void aPortionIsTheFewestMillilitresThatBurnASecond() {
        heating.put(OIL, 0.3);
        load(GENERATOR, fuelled(GENERATOR, OIL, 5));

        run(50);

        assertThat(fuel()).isEqualTo(1);
    }

    @Test
    void aTankAloneIsPowerSoAnotherKindKeepsTheBlockOff() {
        blocks.load(
                AT,
                BlockKind.SOURCE,
                GENERATOR,
                fuelled(GENERATOR, OIL, 10).with("Power", PowerKind.ROTATION),
                Face.EAST,
                host);

        assertThat(readout().state()).isEqualTo(Readout.State.OTHER_KIND);
    }

    @Test
    void anEngineNowTurnedByHandKeepsItsFuelOnTheItem() {
        lists.sources().add("test", "test:crank", 0, () -> SourceType.turnedByHand(100, 60, 1_000));
        load("test:crank", fuelled("test:crank", OIL, 10));

        SavedData item = blocks.remove(AT).orElseThrow().item().orElseThrow();
        load(ENGINE, item.with("Type", ENGINE));

        assertThat(fuel()).isEqualTo(10);
    }

    @Test
    void theTankBurnsBeforeTheSlot() {
        host.fuel = 1;
        load(GENERATOR, fuelled(GENERATOR, OIL, 1));

        run(2_000);
        assertThat(host.fuel).isEqualTo(1);

        run(50);
        assertThat(host.fuel).isZero();
    }

    @Test
    void breakingAndPlacingAgainKeepsTheFuelAndTheBurnTimeOnce() {
        load(GENERATOR, fuelled(GENERATOR, OIL, 10));
        run(500);

        SavedData item = blocks.remove(AT).orElseThrow().item().orElseThrow();
        assertThat(blocks.remove(AT)).isEmpty();
        load(GENERATOR, item);
        run(60_000);

        // The joules of the first half second were in the buffer, which breaking loses.
        assertThat(readout().energy()).isEqualTo(10 * 2_000 - 500);
    }

    @Test
    void aTankWithNoBurnTimeIsKeptOnTheItemToo() {
        load(GENERATOR, fuelled(GENERATOR, "test:gone", 10));

        SavedData item = blocks.remove(AT).orElseThrow().item().orElseThrow();
        load(GENERATOR, item);

        assertThat(fuel()).isEqualTo(10);
    }

    @Test
    void unloadingAndRestartingKeepsFuelBurnTimeAndEnergy() {
        load(GENERATOR, fuelled(GENERATOR, OIL, 10));
        run(500);
        SavedData saved = blocks.unload(AT);

        blocks = fresh();
        load(GENERATOR, saved);
        run(60_000);

        assertThat(readout().energy()).isEqualTo(10 * 2_000);
    }

    @Test
    void aFuelWithoutAValueIsKeptAndBurnsOnceTheValueIsBack() {
        heating.clear();
        host.fuel = 1;
        load(GENERATOR, fuelled(GENERATOR, OIL, 5));

        run(10_000);
        assertThat(fuel()).isEqualTo(5);
        assertThat(readout().energy()).isEqualTo(4_000);

        heating.put(OIL, 2.0);
        run(10_000);
        assertThat(fuel()).isNull();
        assertThat(readout().energy()).isEqualTo(14_000);
    }

    @Test
    void aChangedValueCountsFromTheNextPortion() {
        load(GENERATOR, fuelled(GENERATOR, OIL, 2));
        run(50);

        heating.put(OIL, 3.0);
        run(60_000);

        assertThat(readout().energy()).isEqualTo(2_000 + 3_000);
    }

    @Test
    void theScreenShowsTheTank() {
        load(GENERATOR, fuelled(GENERATOR, "test:gone", 10));

        assertThat(readout().tanks()).singleElement().satisfies(line -> {
            assertThat(line.input()).isTrue();
            assertThat(line.contents().content()).isEqualTo("test:gone");
            assertThat(line.contents().amount()).isEqualTo(10);
            assertThat(line.contents().capacity()).isEqualTo(10_000);
        });
    }

    @Test
    void aBlockSavedBeforeItHadATankLoadsWithAnEmptyOne() {
        load(
                GENERATOR,
                MachineFormats.GENERATOR.write(
                        new MachineBlock<>(GENERATOR, Access.NOBODY, new GeneratorData(1_000, 7, 0))));

        assertThat(readout().tanks())
                .singleElement()
                .satisfies(line -> assertThat(line.contents().content()).isNull());
        assertThat(readout().energy()).isEqualTo(7);
    }

    private void add(String type, SourceType entry) {
        lists.sources().add("test", type, 0, () -> entry.fuelTank(10_000));
    }

    private PlacedBlocks<String> fresh() {
        return new PlacedBlocks<>("world", "", lists, new PlacedBlocksTest.TextItems(), new DomainEventBus(log), log);
    }

    private static SavedData fuelled(String type, String liquid, long millilitres) {
        return MachineFormats.GENERATOR.write(
                new MachineBlock<>(type, Access.NOBODY, new GeneratorData(0, 0, 0, new TankData(liquid, millilitres))));
    }

    private void load(String type, SavedData saved) {
        // A save that holds power names its kind, as the block writes it.
        if (saved != null) {
            saved = saved.with("Power", lists.sources().find(type).orElseThrow().kind());
        }
        blocks.load(AT, BlockKind.SOURCE, type, saved, Face.EAST, host);
    }

    private void run(int millis) {
        for (int i = 0; i < millis; i += 50) {
            blocks.step(50);
        }
    }

    private Readout readout() {
        return blocks.readout(AT).orElseThrow();
    }

    /** @return the millilitres in the tank, or null if it is empty */
    private Long fuel() {
        var contents = readout().tanks().getFirst().contents();
        return contents.content() == null ? null : contents.amount();
    }
}
