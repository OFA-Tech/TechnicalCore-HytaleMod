package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.Host;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.TextItems;
import net.ofatech.technicalcore.domain.energy.CableData;
import net.ofatech.technicalcore.domain.energy.LineFlow;
import net.ofatech.technicalcore.domain.energy.LineRule;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.event.Subscription;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.ContentAmount;
import net.ofatech.technicalcore.domain.liquid.ContentEnergy;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.Job;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineData;
import net.ofatech.technicalcore.domain.machine.MachineFormats;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.StoreType;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.rotation.ConverterData;
import net.ofatech.technicalcore.domain.rotation.ConverterSave;
import net.ofatech.technicalcore.domain.rotation.ConverterType;
import net.ofatech.technicalcore.domain.rule.Finish;
import net.ofatech.technicalcore.domain.rule.JobView;
import net.ofatech.technicalcore.domain.rule.MachineRule;
import net.ofatech.technicalcore.domain.rule.MachineView;
import net.ofatech.technicalcore.domain.rule.Next;
import net.ofatech.technicalcore.domain.rule.Share;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** A source at 0, a cable at 1 and a store at 2 of a kind that an addon added. */
class PowerKindTest {

    private static final String MANA = "test:mana";
    private static final String AURA = "test:aura";
    private static final BlockPos PRESS = new BlockPos(1, 1, 0);

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private long nanos;
    private final PlacedBlocks<String> blocks =
            new PlacedBlocks<>("world", "", lists, new TextItems(), new DomainEventBus(log), log, () -> nanos);

    @Test
    void anAddonKindFlowsThroughItsOwnLines() {
        kind(LineRule.likeElectricity());
        build();

        run(1_000);

        assertThat(energy(2)).isPositive();
    }

    @Test
    void itsLinesDoNotCarryElectricity() {
        kind(LineRule.likeElectricity());
        build();
        lists.stores().add("test", "test:battery", 0, () -> StoreType.of(PowerKind.ELECTRICITY, 100_000, 10_000));
        blocks.load(new BlockPos(1, 1, 0), BlockKind.STORE, "test:battery", null, Face.UP, new Host());

        run(1_000);

        assertThat(blocks.readout(new BlockPos(1, 1, 0)).orElseThrow().energy()).isZero();
    }

    @Test
    void withoutItsKindNothingMovesAndNothingIsLost() {
        Subscription mana = kind(LineRule.likeElectricity());
        build();
        run(1_000);
        long stored = energy(2);
        long inCable = energy(1);

        mana.close();
        run(1_000);
        assertThat(blocks.readout(at(2)).orElseThrow().state()).isEqualTo(Readout.State.TYPE_MISSING);

        kind(LineRule.likeElectricity());
        blocks.step(1);
        assertThat(energy(2)).isBetween(stored, stored + 1);
        assertThat(energy(1)).isBetween(inCable - 1, inCable + 1);
    }

    @Test
    void aRuleThatMakesEnergyMovesNothingAndPausesTheLine() {
        kind((load, stored, capacity, limit) -> {
            LineFlow honest = LineRule.likeElectricity().share(load, stored, capacity, limit);
            return new LineFlow(
                    honest.stored() + 1,
                    honest.delivered(),
                    honest.taken(),
                    honest.batteryChanges(),
                    honest.lost(),
                    false);
        });
        build();

        run(1_000);

        assertThat(energy(2)).isZero();
        assertThat(blocks.readout(at(1)).orElseThrow().state()).isEqualTo(Readout.State.FAILED);
    }

    @Test
    void aRuleThatThrowsAnErrorPausesOnlyItsLine() {
        kind((load, stored, capacity, limit) -> {
            throw new AssertionError("addon");
        });
        build();

        run(1_000);

        assertThat(blocks.readout(at(1)).orElseThrow().state()).isEqualTo(Readout.State.FAILED);
    }

    @Test
    void aConverterTakesOneKindAndGivesAnotherWithTheLoss() {
        convert();
        run(10_000);

        long aura = energy(4) + energy(3) + energy(2);
        assertThat(energy(4)).isPositive();
        // At most 200 W for 10 s went in, of which 90% is left.
        assertThat(aura).isLessThanOrEqualTo(1_800);
    }

    @Test
    void aConverterTakesNoMoreThanItsPower() {
        convert(50);

        run(10_000);

        // At most 50 W for 10 s went in, of which 90% is left.
        assertThat(energy(4) + energy(3) + energy(2)).isPositive().isLessThanOrEqualTo(450);
    }

    @Test
    void aConverterWithoutOneOfItsKindsStaysOffAndKeepsItsBuffer() {
        Subscription aura = convert();
        run(1_000);
        var saved = blocks.unload(at(2));
        aura.close();
        Host host = new Host();
        blocks.load(at(2), BlockKind.CONVERTER, "test:prism", saved, Face.UP, host);

        run(1_000);

        assertThat(blocks.readout(at(2)).orElseThrow().state()).isEqualTo(Readout.State.TYPE_MISSING);
        assertThat(blocks.unload(at(2))).isEqualTo(saved);
    }

    @Test
    void aPlacedConverterFollowsAsSoonAsOneOfItsKindsGoes() {
        Subscription aura = convert();
        run(1_000);

        aura.close();
        run(50);

        assertThat(blocks.readout(at(2)).orElseThrow().state()).isEqualTo(Readout.State.TYPE_MISSING);
    }

    @Test
    void cutJoinedUnloadedAndRestartedItsLinesLoseNothing() {
        kind(LineRule.likeElectricity());
        lists.lines().add("test", "test:vein", 0, () -> LineType.of(MANA, 1_000, 10_000));
        blocks.load(
                at(0),
                BlockKind.LINE,
                "test:vein",
                CableData.FORMAT.write(new CableData(300, Set.of())).with("Power", MANA),
                Face.UP,
                new Host());
        blocks.load(
                at(1),
                BlockKind.LINE,
                "test:vein",
                CableData.FORMAT.write(new CableData(100, Set.of())).with("Power", MANA),
                Face.UP,
                new Host());
        run(50);

        blocks.setFace(at(0), Face.EAST, false);
        run(50);
        assertThat(energy(0) + energy(1)).isEqualTo(400);
        blocks.setFace(at(0), Face.EAST, true);
        run(50);
        // Joined, each of them shows the whole line.
        assertThat(energy(0)).isEqualTo(400);

        var first = blocks.unload(at(0));
        var second = blocks.unload(at(1));
        PlacedBlocks<String> restarted =
                new PlacedBlocks<>("world", "", lists, new TextItems(), new DomainEventBus(log), log);
        restarted.load(at(0), BlockKind.LINE, "test:vein", first, Face.UP, new Host());
        restarted.load(at(1), BlockKind.LINE, "test:vein", second, Face.UP, new Host());
        restarted.step(50);

        assertThat(restarted.readout(at(0)).orElseThrow().energy()).isEqualTo(400);
    }

    @Test
    void aHeaterCanRunOnAnAddonKind() {
        kind(LineRule.likeElectricity());
        build();
        lists.lines().add("test", "test:pipe", 0, () -> LineType.of(PowerKind.HEAT, 10_000, 10_000));
        lists.converters()
                .add(
                        "test",
                        "test:kiln",
                        0,
                        () -> ConverterType.heating(1_000, 100).kind(MANA));
        blocks.load(new BlockPos(1, 1, 0), BlockKind.CONVERTER, "test:kiln", null, Face.UP, new Host());
        blocks.load(new BlockPos(1, 2, 0), BlockKind.LINE, "test:pipe", null, Face.UP, new Host());

        run(2_000);

        assertThat(blocks.readout(new BlockPos(1, 2, 0)).orElseThrow().energy()).isPositive();
    }

    @Test
    void aShaftConverterCanUseAnAddonKind() {
        kind(LineRule.likeElectricity());
        build();
        lists.converters()
                .add(
                        "test",
                        "test:motor",
                        0,
                        () -> ConverterType.of(1_000, 10, 60).kind(MANA));
        blocks.load(
                new BlockPos(1, 1, 0),
                BlockKind.CONVERTER,
                "test:motor",
                ConverterSave.FORMAT.write(new MachineBlock<>(
                        "test:motor", Access.NOBODY, Set.of(), new ConverterSave(true, new ConverterData(0, 0)))),
                Face.UP,
                new Host());

        run(1_000);

        assertThat(blocks.readout(new BlockPos(1, 1, 0)).orElseThrow().energy()).isPositive();
    }

    @Test
    void onlyKindsThatStoresCanHoldAreConvertedOneIntoAnother() {
        assertThatThrownBy(() -> ConverterType.between(MANA, MANA, 100)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> ConverterType.between(MANA, PowerKind.HEAT, 100))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> ConverterType.between(PowerKind.ROTATION, MANA, 100))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> ConverterType.heating(100, 100).kind(PowerKind.HEAT))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(
                        () -> ConverterType.expanding("test:steam", 100, 10, 60).kind(MANA))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> ConverterType.between(MANA, AURA, 100).kind(MANA))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void aMachineRunsOnAnAddonKind() {
        kind(LineRule.likeElectricity());
        build();
        Host host = press(press().power(MANA), null);

        run(10_000);

        assertThat(host.outputs).contains("bar");
    }

    @Test
    void aMachineWithoutItsKindStaysOffAndKeepsWhatItHas() {
        Subscription mana = kind(LineRule.likeElectricity());
        build();
        Host host = press(press().power(MANA), null);
        run(1_000);

        mana.close();
        run(10_000);

        assertThat(blocks.readout(PRESS).orElseThrow().state()).isEqualTo(Readout.State.TYPE_MISSING);
        assertThat(host.outputs).isEmpty();
    }

    @Test
    void thePowerOfAnAddonKindPaysForNoContents() {
        kind(LineRule.likeElectricity());
        build();
        lists.contentEnergies().add("test", "test:mud", 0, () -> ContentEnergy.of(1));
        Host host = press(press().power(MANA), new ContentAmount(ContentKind.LIQUIDS, "test:mud", 1));

        run(10_000);

        assertThat(blocks.readout(PRESS).orElseThrow().reason()).isEqualTo("technicalcore.machine.tooMuchEnergy");
        assertThat(host.outputs).isEmpty();
    }

    @Test
    void norForContentsThatARuleAdds() {
        kind(LineRule.likeElectricity());
        build();
        lists.contentEnergies().add("test", "test:mud", 0, () -> ContentEnergy.of(1));
        Host host = press(
                press().power(MANA).rule(new MachineRule() {
                    @Override
                    public Next next(MachineView view) {
                        return Next.usual();
                    }

                    @Override
                    public Finish finish(MachineView view, JobView job) {
                        return Finish.add(List.of(), List.of(new ContentAmount(ContentKind.LIQUIDS, "test:mud", 1)));
                    }
                }),
                null);

        run(10_000);

        assertThat(blocks.readout(PRESS).orElseThrow().state()).isEqualTo(Readout.State.FAILED);
        assertThat(host.outputs).isEmpty();
    }

    @Test
    void noMachineRunsOnHeatOrRotation() {
        assertThatThrownBy(() -> press().power(PowerKind.HEAT)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> press().power(PowerKind.ROTATION)).isInstanceOf(DomainException.class);
    }

    @Test
    void storedPowerNeverTurnsIntoAnotherKind() {
        kind(LineRule.likeElectricity());
        List<Subscription> mana = blocksOf(MANA);
        run(1_000);
        List<Long> held = List.of(energy(1), energy(2));
        assertThat(held).allMatch(joules -> joules > 0);

        mana.forEach(Subscription::close);
        List<Subscription> electric = blocksOf(PowerKind.ELECTRICITY);
        run(1_000);

        for (int x = 1; x <= 2; x++) {
            assertThat(blocks.readout(at(x)).orElseThrow().state()).isEqualTo(Readout.State.OTHER_KIND);
        }
        var cable = blocks.unload(at(1));
        var store = blocks.unload(at(2));
        blocks.load(at(1), BlockKind.LINE, "test:vein", cable, Face.UP, new Host());
        blocks.load(at(2), BlockKind.STORE, "test:gem", store, Face.UP, new Host());
        run(1_000);
        assertThat(blocks.unload(at(1))).isEqualTo(cable);
        assertThat(blocks.unload(at(2))).isEqualTo(store);
        blocks.load(at(1), BlockKind.LINE, "test:vein", cable, Face.UP, new Host());
        blocks.load(at(2), BlockKind.STORE, "test:gem", store, Face.UP, new Host());

        electric.forEach(Subscription::close);
        blocksOf(MANA);
        blocks.step(1);
        assertThat(energy(1)).isBetween(held.get(0) - 1, held.get(0) + 1);
        assertThat(energy(2)).isBetween(held.get(1), held.get(1) + 1);
    }

    @Test
    void theItemOfABrokenStoreKeepsItsKind() {
        kind(LineRule.likeElectricity());
        List<Subscription> mana = blocksOf(MANA);
        run(1_000);
        var item = blocks.remove(at(2)).orElseThrow().item().orElseThrow();

        mana.forEach(Subscription::close);
        blocksOf(PowerKind.ELECTRICITY);
        // As the server places it: an empty block first, then the one of the item in its place.
        blocks.load(at(2), BlockKind.STORE, "test:gem", null, Face.UP, new Host());
        var placed = blocks.replace(at(2), BlockKind.STORE, "test:gem", item);
        blocks.load(at(2), BlockKind.STORE, "test:gem", placed, Face.UP, new Host());

        assertThat(blocks.readout(at(2)).orElseThrow().state()).isEqualTo(Readout.State.OTHER_KIND);
    }

    @Test
    void anEmptyBlockTakesTheNewKind() {
        kind(LineRule.likeElectricity());
        List<Subscription> mana = blocksOf(MANA);
        blocks.saveAll();
        var store = blocks.unload(at(2));

        mana.forEach(Subscription::close);
        blocksOf(PowerKind.ELECTRICITY);
        blocks.load(new BlockPos(9, 0, 0), BlockKind.STORE, "test:gem", store, Face.UP, new Host());

        assertThat(blocks.readout(new BlockPos(9, 0, 0)).orElseThrow().state()).isNotEqualTo(Readout.State.OTHER_KIND);
    }

    @Test
    void aJobPaidInOneKindDoesNotFinishOnAnother() {
        kind(LineRule.likeElectricity());
        Subscription mana = lists.machines().add("test", "test:kiln", 0, () -> press().power(MANA));
        lists.contentEnergies().add("test", "test:mud", 0, () -> ContentEnergy.of(1));
        lists.recipes()
                .add(
                        "test",
                        "test:baking",
                        0,
                        () -> new RecipeType(
                                "Press",
                                1_000,
                                List.of(new RecipeType.Ingredient("dirt", 1)),
                                List.of(new RecipeType.Result("bar", 1, 1_000)),
                                List.of(),
                                List.of(new ContentAmount(ContentKind.LIQUIDS, "test:mud", 50))));
        Host host = new Host();
        host.inputs.add("dirt");
        var electricityPaid = MachineFormats.machine(new TextItems()::write, new TextItems()::read)
                .write(new MachineBlock<>(
                        "test:kiln",
                        Access.NOBODY,
                        new MachineData<>(
                                1,
                                List.of(),
                                List.of(),
                                0,
                                List.of(new Job<>(
                                        List.of("dirt"),
                                        List.of("bar"),
                                        1_000,
                                        500,
                                        List.of(),
                                        List.of(),
                                        List.of())))));
        blocks.load(PRESS, BlockKind.MACHINE, "test:kiln", electricityPaid, Face.UP, host);

        run(10_000);

        assertThat(blocks.readout(PRESS).orElseThrow().state()).isEqualTo(Readout.State.OTHER_KIND);
        assertThat(host.outputs).isEmpty();
        assertThat(mana).isNotNull();
    }

    /** The well, cable and store of {@link #build}, on the given kind. */
    private List<Subscription> blocksOf(String kind) {
        List<Subscription> added = List.of(
                lists.sources()
                        .add(
                                "test",
                                "test:well",
                                0,
                                () -> SourceType.of(kind, 200).rule(view -> Share.FULL)),
                lists.lines().add("test", "test:vein", 0, () -> LineType.of(kind, 100, 10_000)),
                lists.stores().add("test", "test:gem", 0, () -> StoreType.of(kind, 100_000, 10_000)));
        if (blocks.readout(at(0)).isEmpty()) {
            blocks.load(at(0), BlockKind.SOURCE, "test:well", null, Face.UP, new Host());
            blocks.load(at(1), BlockKind.LINE, "test:vein", null, Face.UP, new Host());
            blocks.load(at(2), BlockKind.STORE, "test:gem", null, Face.UP, new Host());
        }
        return added;
    }

    private static MachineType press() {
        return MachineType.of("Press", List.of(MachineType.Tier.of(1_000, 100, Map.of())), 0)
                .tanks(List.of(new MachineType.TankSlot(false, ContentKind.LIQUIDS, 100)));
    }

    /** A press beside the cable, with dirt in it and one recipe. */
    private Host press(MachineType type, ContentAmount made) {
        lists.machines().add("test", "test:press", 0, () -> type);
        lists.recipes()
                .add(
                        "test",
                        "test:pressing",
                        0,
                        () -> new RecipeType(
                                "Press",
                                100,
                                List.of(new RecipeType.Ingredient("dirt", 1)),
                                List.of(new RecipeType.Result("bar", 1, 1_000)),
                                List.of(),
                                made == null ? List.of() : List.of(made)));
        Host host = new Host();
        host.inputs.add("dirt");
        blocks.load(PRESS, BlockKind.MACHINE, "test:press", null, Face.UP, host);
        return host;
    }
    /** A mana well and cable, a converter at 2, and an aura cable and store behind it. */
    private Subscription convert() {
        return convert(1_000);
    }

    private Subscription convert(long watts) {
        kind(LineRule.likeElectricity());
        Subscription aura = lists.powerKinds().add("test", AURA, 0, () -> PowerKind.of("Aura", "J"));
        lists.sources()
                .add("test", "test:well", 0, () -> SourceType.of(MANA, 200).rule(view -> Share.FULL));
        lists.lines().add("test", "test:vein", 0, () -> LineType.of(MANA, 100, 10_000));
        lists.lines().add("test", "test:ray", 0, () -> LineType.of(AURA, 100, 10_000));
        lists.stores().add("test", "test:orb", 0, () -> StoreType.of(AURA, 100_000, 10_000));
        lists.converters().add("test", "test:prism", 0, () -> ConverterType.between(MANA, AURA, watts));
        blocks.load(at(0), BlockKind.SOURCE, "test:well", null, Face.UP, new Host());
        blocks.load(at(1), BlockKind.LINE, "test:vein", null, Face.UP, new Host());
        blocks.load(at(2), BlockKind.CONVERTER, "test:prism", null, Face.UP, new Host());
        blocks.load(at(3), BlockKind.LINE, "test:ray", null, Face.UP, new Host());
        blocks.load(at(4), BlockKind.STORE, "test:orb", null, Face.UP, new Host());
        return aura;
    }

    @Test
    void anEntryUnderTheNameOfHeatDoesNotMakeHeatStorable() {
        lists.powerKinds().add("technicalcore", PowerKind.HEAT, 0, () -> PowerKind.of("Warm", "J"));
        lists.stores().add("test", "test:jar", 0, () -> StoreType.of(PowerKind.HEAT, 100_000, 10_000));

        blocks.load(at(0), BlockKind.STORE, "test:jar", null, Face.UP, new Host());

        assertThat(blocks.readout(at(0)).orElseThrow().state()).isEqualTo(Readout.State.TYPE_MISSING);
    }

    @Test
    void aSlowKindIsPausedAloneBesideAQuickOne() {
        kind((load, stored, capacity, limit) -> {
            nanos += 11_000_000;
            return LineRule.likeElectricity().share(load, stored, capacity, limit);
        });
        lists.powerKinds().add("test", AURA, 0, () -> PowerKind.of("Aura", "J").rule(LineRule.likeElectricity()));
        lists.lines().add("test", "test:ray", 0, () -> LineType.of(AURA, 100, 10_000));
        build();
        blocks.load(new BlockPos(9, 0, 0), BlockKind.LINE, "test:ray", null, Face.UP, new Host());

        run(1_000);

        assertThat(blocks.readout(at(1)).orElseThrow().state()).isEqualTo(Readout.State.FAILED);
        assertThat(blocks.readout(at(9)).orElseThrow().state()).isNotEqualTo(Readout.State.FAILED);
    }

    @Test
    void aLineThatKeepsFailingIsLoggedOnceUntilItHasWorkedAgain() {
        boolean[] broken = {true};
        kind((load, stored, capacity, limit) -> {
            if (broken[0]) {
                throw new IllegalStateException("broken after " + nanos++ + " tries");
            }
            return LineRule.likeElectricity().share(load, stored, capacity, limit);
        });
        build();
        run(100);

        for (int i = 0; i < 5; i++) {
            touch();
        }
        assertThat(log.lines)
                .filteredOn(line -> line.contains("Paused the line"))
                .hasSize(1);

        broken[0] = false;
        touch();
        broken[0] = true;
        touch();
        assertThat(log.lines)
                .filteredOn(line -> line.contains("Paused the line"))
                .hasSize(2);
    }

    /** A block placed and broken beside the line, which starts a paused one again. */
    private void touch() {
        blocks.load(PRESS, BlockKind.STORE, "test:gem", null, Face.UP, new Host());
        run(100);
        blocks.remove(PRESS);
        run(100);
    }

    private Subscription kind(LineRule rule) {
        return lists.powerKinds()
                .add("test", MANA, 0, () -> PowerKind.of("Mana", "J").rule(rule));
    }

    private void build() {
        lists.sources()
                .add("test", "test:well", 0, () -> SourceType.of(MANA, 200).rule(view -> Share.FULL));
        lists.lines().add("test", "test:vein", 0, () -> LineType.of(MANA, 100, 10_000));
        lists.stores().add("test", "test:gem", 0, () -> StoreType.of(MANA, 100_000, 10_000));
        blocks.load(at(0), BlockKind.SOURCE, "test:well", null, Face.UP, new Host());
        blocks.load(at(1), BlockKind.LINE, "test:vein", null, Face.UP, new Host());
        blocks.load(at(2), BlockKind.STORE, "test:gem", null, Face.UP, new Host());
    }

    private long energy(int x) {
        return blocks.readout(at(x)).orElseThrow().energy();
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
