package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.ofatech.controlcore.domain.model.frequency.Frequency;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineFormats;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.rule.Share;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.domain.signal.Run;
import net.ofatech.technicalcore.domain.signal.Signal;
import net.ofatech.technicalcore.domain.signal.SignalType;
import net.ofatech.technicalcore.domain.structure.Ground;
import net.ofatech.technicalcore.domain.structure.Site;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.FakeFrequencies;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** A machine that runs by a ControlCore frequency instead of a placed switch (TC-167). */
class WirelessSignalTest {

    private static final BlockPos MACHINE = new BlockPos(0, 0, 0);
    private static final BlockPos SENDER = new BlockPos(0, 0, -3);
    private static final BlockPos OTHER_SENDER = new BlockPos(0, 0, 2);
    private static final String FREQ = "furnace-line";
    private static final PlayerId OWNER = PlayerId.of(new UUID(1, 2));
    private static final PlayerId OTHER = PlayerId.of(new UUID(3, 4));
    private static final PlayerId ADMIN = PlayerId.of(new UUID(5, 6));

    private final RecordingLog log = new RecordingLog();
    private final FakeFrequencies frequencies =
            new FakeFrequencies(new Frequency(FREQ, cc(OWNER), "Furnace line", true, Instant.now()));
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final World world = new World();
    private final Host host = new Host();
    private PlacedBlocks<String> blocks = grid();

    WirelessSignalTest() {
        frequencies.admin(cc(ADMIN));
        lists.sources()
                .add(
                        "test",
                        "test:source",
                        0,
                        () -> SourceType.of(PowerKind.ELECTRICITY, 1_000).rule(view -> Share.FULL));
        lists.lines().add("test", "test:cable", 0, () -> LineType.of(PowerKind.ELECTRICITY, 1_000, 10_000));
        lists.machines()
                .add(
                        "test",
                        "test:press",
                        0,
                        () -> MachineType.of("Kiln", List.of(MachineType.Tier.of(10_000, 500, Map.of())), 0));
        lists.recipes()
                .add(
                        "test",
                        "test:bake",
                        0,
                        () -> RecipeType.of(
                                "Kiln",
                                1_000,
                                List.of(new RecipeType.Ingredient("dirt", 1)),
                                List.of(new RecipeType.Result("bar", 1, 1_000))));
        lists.signals().add("test", "test:switch", 0, SignalType::of);
        lists.signals().add("test", "test:sensor", 0, SignalType::stockSensor);
        power();
    }

    @Test
    void pageCanClearASwitchFrequencyWithNone() {
        sender("test:switch", OWNER);
        var actions = new MachineActions<>(blocks, SENDER);
        assertThat(actions.setFrequency(visitor(OWNER, false), FREQ).isSuccess())
                .isTrue();
        assertThat(actions.setFrequency(visitor(OWNER, false), null).isSuccess())
                .isTrue();
        assertThat(blocks.unload(SENDER).values()).doesNotContainKey("Frequency");
    }

    @Test
    void modCanClearAStockSensorFrequencyWithNull() {
        sender("test:sensor", OWNER);
        var actions = new MachineActions<>(blocks, SENDER);
        assertThat(actions.ownSetFrequency(FREQ).isSuccess()).isTrue();
        assertThat(actions.ownSetFrequency(null).isSuccess()).isTrue();
        assertThat(blocks.unload(SENDER).values()).doesNotContainKey("Frequency");
    }

    @Test
    void stockSensorUsesANewSaveVersionAndKeepsThresholdsAndTrust() {
        SavedData old = new SavedData(
                2,
                Map.of(
                        "Type",
                        "test:sensor",
                        "Low",
                        3L,
                        "High",
                        5L,
                        "On",
                        true,
                        "Owner",
                        OWNER.toString(),
                        "Private",
                        true,
                        "Trusted",
                        List.of(OTHER.toString())));
        blocks.load(SENDER, BlockKind.SIGNAL, "test:sensor", old, Face.NORTH, host);
        assertThat(new MachineActions<>(blocks, SENDER).ownSetFrequency(FREQ).isSuccess())
                .isTrue();
        SavedData saved = blocks.unload(SENDER);
        assertThat(saved.version()).isEqualTo(3);
        blocks.load(SENDER, BlockKind.SIGNAL, "test:sensor", saved, Face.NORTH, host);
        assertThat(blocks.unload(SENDER).values())
                .containsAllEntriesOf(old.values())
                .containsEntry("Frequency", FREQ);
    }

    @Test
    void senderRejectsUnknownAndOtherOwnersPrivateFrequencies() {
        sender("test:switch", OWNER);
        frequencies.add(new Frequency("other", cc(OTHER), "Other", false, Instant.EPOCH));
        var actions = new MachineActions<>(blocks, SENDER);
        assertThat(actions.setFrequency(visitor(OWNER, false), FREQ).isSuccess())
                .isTrue();
        assertThat(actions.setFrequency(visitor(OWNER, false), "missing")
                        .error()
                        .code())
                .isEqualTo("Machine.NoFrequency");
        assertThat(actions.ownSetFrequency("other").error().code()).isEqualTo("Machine.NoFrequency");
        assertThat(blocks.unload(SENDER).values()).containsEntry("Frequency", FREQ);
    }

    @Test
    void neitherAModNorAnAdminCanTuneAMachineToAFrequencyItsOwnerMayNotUse() {
        frequencies.add(new Frequency("admin-private", cc(ADMIN), "Admin private", false, Instant.EPOCH));
        press(OWNER);
        var receive = new MachineActions<>(blocks, MACHINE);
        assertThat(receive.ownLinkFrequency("admin-private").error().code()).isEqualTo("Machine.NoFrequency");
        assertThat(receive.linkFrequency(visitor(ADMIN, true), "admin-private")
                        .error()
                        .code())
                .isEqualTo("Machine.NoFrequency");
    }

    @Test
    void unownedSenderCanOnlyBindAPublicFrequency() {
        sender("test:switch", null);
        frequencies.add(new Frequency("private", cc(OWNER), "Private", false, Instant.EPOCH));
        var actions = new MachineActions<>(blocks, SENDER);
        assertThat(actions.ownSetFrequency("private").error().code()).isEqualTo("Machine.NoFrequency");
        assertThat(actions.ownSetFrequency(FREQ).isSuccess()).isTrue();
        assertThat(actions.frequencySwitches(visitor(ADMIN, true)).value())
                .extracting(choice -> choice.frequency())
                .containsExactly(FREQ);
    }

    @Test
    void adminChoicesAndPickRequireBothViewerAndBlockOwnerAccess() {
        frequencies.add(new Frequency("owner-private", cc(OWNER), "Owner private", false, Instant.EPOCH));
        frequencies.add(new Frequency("admin-private", cc(ADMIN), "Admin private", false, Instant.EPOCH));
        sender("test:switch", OWNER);
        press(OWNER);
        var admin = visitor(ADMIN, true);
        var send = new MachineActions<>(blocks, SENDER);
        var receive = new MachineActions<>(blocks, MACHINE);
        assertThat(send.frequencySwitches(admin).value())
                .extracting(choice -> choice.frequency())
                .containsExactly(FREQ);
        assertThat(receive.frequencySwitches(admin).value())
                .extracting(choice -> choice.frequency())
                .containsExactly(FREQ);
        assertThat(send.setFrequency(admin, "owner-private").error().code()).isEqualTo("Machine.NoFrequency");
        assertThat(receive.linkFrequency(admin, "owner-private").error().code()).isEqualTo("Machine.NoFrequency");
    }

    @Test
    void addonSignalReadsItsOwnMemoryAndKeepsItAcrossBindClearAndReload() {
        lists.signals()
                .add(
                        "test",
                        "test:addon",
                        0,
                        () -> SignalType.of().rule(view -> view.memory().read().isPresent() ? Signal.ON : Signal.OFF));
        Map<String, Object> memory = Map.of("Version", 1, "Values", Map.of("Marker", "kept"));
        SavedData saved = MachineFormats.SIGNAL
                .write(new MachineBlock<>("test:addon", new Access(OWNER, false), ""))
                .with("Memory", memory);
        blocks.load(SENDER, BlockKind.SIGNAL, "test:addon", saved, Face.NORTH, host);
        press(OWNER);
        var sender = new MachineActions<>(blocks, SENDER);
        assertThat(sender.ownSetFrequency(FREQ).isSuccess()).isTrue();
        assertThat(new MachineActions<>(blocks, MACHINE).ownLinkFrequency(FREQ).isSuccess())
                .isTrue();
        blocks.setRun(MACHINE, Run.WITH_SIGNAL);
        world.on.put(SENDER, Signal.OFF);
        run(5_000);
        assertThat(host.outputs).containsExactly("bar");
        assertThat(sender.ownSetFrequency(null).isSuccess()).isTrue();
        saved = blocks.unload(SENDER);
        blocks.load(SENDER, BlockKind.SIGNAL, "test:addon", saved, Face.NORTH, host);
        assertThat(blocks.unload(SENDER).values())
                .containsEntry("Memory", memory)
                .doesNotContainKey("Frequency");
    }

    private void sender(String type, PlayerId owner) {
        blocks.load(SENDER, BlockKind.SIGNAL, type, null, Face.NORTH, host);
        if (owner != null) {
            blocks.own(SENDER, owner);
        }
    }

    private static MachineActions.Visitor visitor(PlayerId player, boolean admin) {
        return new MachineActions.Visitor(player, admin, 0, 7);
    }

    /** Machine linked to FREQ, sender on FREQ, running with the signal. */
    private void setUp() {
        press(OWNER);
        blocks.load(SENDER, BlockKind.SIGNAL, "test:switch", null, Face.NORTH, host);
        blocks.own(SENDER, OWNER);
        assertThat(new MachineActions<>(blocks, SENDER).ownSetFrequency(FREQ).isSuccess())
                .isTrue();
        assertThat(blocks.linkFrequency(MACHINE, FREQ, OWNER)).isTrue();
        blocks.setRun(MACHINE, Run.WITH_SIGNAL);
        world.on.put(SENDER, Signal.ON);
    }

    @Test
    void aMachineLinkedToARunsOnlyWhileTheFrequencyIsOn() {
        setUp();
        world.on.put(SENDER, Signal.OFF);

        run(5_000);

        assertThat(readout().reason()).isEqualTo("technicalcore.signal.waits");
        assertThat(host.outputs).isEmpty();

        world.on.put(SENDER, Signal.ON);
        run(5_000);

        assertThat(host.outputs).containsExactly("bar");
    }

    @Test
    void aFrequencyWithNoSenderSaysUnknownAndStops() {
        press(OWNER);
        blocks.load(SENDER, BlockKind.SIGNAL, "test:switch", null, Face.NORTH, host);
        blocks.own(SENDER, OWNER);
        assertThat(new MachineActions<>(blocks, SENDER).ownSetFrequency(FREQ).isSuccess())
                .isTrue();
        assertThat(blocks.linkFrequency(MACHINE, FREQ, OWNER)).isTrue();
        blocks.setRun(MACHINE, Run.WITH_SIGNAL);
        blocks.unload(SENDER);

        run(5_000);

        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");
        assertThat(host.outputs).isEmpty();
    }

    @Test
    void anUnloadedSenderStopsTheMachineAndTheLinkIsKept() {
        setUp();
        run(5_000);
        assertThat(host.outputs).containsExactly("bar");

        blocks.unload(SENDER);
        run(5_000);

        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");

        blocks.load(SENDER, BlockKind.SIGNAL, "test:switch", null, Face.NORTH, host);
        blocks.own(SENDER, OWNER);
        assertThat(new MachineActions<>(blocks, SENDER).ownSetFrequency(FREQ).isSuccess())
                .isTrue();
        world.on.put(SENDER, Signal.ON);
        run(5_000);

        assertThat(readout().reason()).isEqualTo("");
    }

    @Test
    void twoSendersOnOneFrequencyAreHeardAsOr() {
        press(OWNER);
        blocks.load(SENDER, BlockKind.SIGNAL, "test:switch", null, Face.NORTH, host);
        blocks.own(SENDER, OWNER);
        assertThat(new MachineActions<>(blocks, SENDER).ownSetFrequency(FREQ).isSuccess())
                .isTrue();
        blocks.load(OTHER_SENDER, BlockKind.SIGNAL, "test:switch", null, Face.NORTH, host);
        blocks.own(OTHER_SENDER, OWNER);
        assertThat(new MachineActions<>(blocks, OTHER_SENDER)
                        .ownSetFrequency(FREQ)
                        .isSuccess())
                .isTrue();
        assertThat(blocks.linkFrequency(MACHINE, FREQ, OWNER)).isTrue();
        blocks.setRun(MACHINE, Run.WITH_SIGNAL);
        world.on.put(SENDER, Signal.OFF);
        world.on.put(OTHER_SENDER, Signal.ON);

        run(5_000);

        assertThat(host.outputs).containsExactly("bar");

        blocks.unload(OTHER_SENDER);
        run(5_000);
        assertThat(readout().reason()).isEqualTo("technicalcore.signal.waits");
    }

    @Test
    void aPrivateFrequencyIsOnlyHeardByItsOwnersMachines() {
        Frequency privateFreq = new Frequency("private", cc(OWNER), "Private", false, Instant.now());
        frequencies.add(privateFreq);
        press(OTHER);
        assertThat(blocks.linkFrequency(MACHINE, "private", OTHER)).isFalse();
        blocks.unload(MACHINE);
        press(OWNER);
        assertThat(blocks.linkFrequency(MACHINE, "private", OWNER)).isTrue();
    }

    @Test
    void theScreenListsTheFrequenciesThePlayerMayUse() {
        Frequency otherOwned = new Frequency("other-freq", cc(OTHER), "Other", true, Instant.now());
        Frequency mine = new Frequency("mine-freq", cc(OWNER), "Mine", false, Instant.now());
        frequencies.add(otherOwned);
        frequencies.add(mine);
        press(OWNER);

        assertThat(blocks.frequencyChoices(OWNER, OWNER))
                .extracting(f -> f.frequency())
                .containsExactlyInAnyOrder(FREQ, "mine-freq", "other-freq");
        assertThat(blocks.frequencyChoices(OTHER, OTHER))
                .extracting(f -> f.frequency())
                .containsExactlyInAnyOrder(FREQ, "other-freq");
    }

    @Test
    void anAdminStillDoesNotSeeAnotherPlayersPrivateFrequency() {
        Frequency mine = new Frequency("mine-freq", cc(OWNER), "Mine", false, Instant.now());
        frequencies.add(mine);
        // An admin sees every public frequency, but not another player's private one.
        assertThat(blocks.frequencyChoices(ADMIN, ADMIN))
                .extracting(f -> f.frequency())
                .containsExactlyInAnyOrder(FREQ);
    }

    @Test
    void theSettingAndTheFrequencyAreSaved() {
        setUp();
        run(1_000);

        SavedData saved = blocks.unload(MACHINE);
        SavedData senderSave = blocks.unload(SENDER);
        assertThat(saved).isNotNull();
        PlacedBlocks<String> again = grid();
        again.load(MACHINE, BlockKind.MACHINE, "test:press", saved, Face.EAST, host);
        again.own(MACHINE, OWNER);
        world.on.put(SENDER, Signal.ON);
        again.load(SENDER, BlockKind.SIGNAL, "test:switch", senderSave, Face.NORTH, host);

        again.step(50);
        assertThat(again.readout(MACHINE).orElseThrow().reason()).doesNotStartWith("technicalcore.signal");
        SavedData againSaved = again.unload(MACHINE);
        assertThat(againSaved).isNotNull();
        assertThat(againSaved.values().get("Frequency")).isEqualTo(FREQ);
    }

    @Test
    void aMachineInAnotherWorldDoesNotHearThisFrequency() {
        press(OWNER);
        assertThat(blocks.linkFrequency(MACHINE, FREQ, OWNER)).isTrue();
        blocks.setRun(MACHINE, Run.WITH_SIGNAL);
        PlacedBlocks<String> otherWorld = grid("another-world", "");
        otherWorld.load(SENDER, BlockKind.SIGNAL, "test:switch", null, Face.NORTH, host);
        otherWorld.own(SENDER, OWNER);
        assertThat(new MachineActions<>(otherWorld, SENDER)
                        .ownSetFrequency(FREQ)
                        .isSuccess())
                .isTrue();
        world.on.put(SENDER, Signal.ON);

        run(5_000);

        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");
        assertThat(host.outputs).isEmpty();
    }

    private void power() {
        BlockPos cable = new BlockPos(1, 0, 0);
        blocks.load(new BlockPos(2, 0, 0), BlockKind.SOURCE, "test:source", null, Face.EAST, host);
        blocks.load(cable, BlockKind.LINE, "test:cable", null, Face.EAST, host);
    }

    private void press(PlayerId owner) {
        host.inputs.add("dirt");
        blocks.load(MACHINE, BlockKind.MACHINE, "test:press", null, Face.EAST, host);
        if (owner != null) {
            blocks.own(MACHINE, owner);
        }
    }

    private void run(int millis) {
        for (int i = 0; i < millis / 50; i++) {
            blocks.step(50);
        }
    }

    private Readout readout() {
        return blocks.readout(MACHINE).orElseThrow();
    }

    private PlacedBlocks<String> grid() {
        return grid("world", "");
    }

    private PlacedBlocks<String> grid(String worldName, String gridId) {
        return new PlacedBlocks<>(
                worldName, gridId, lists, new PlacedBlocksTest.TextItems(), new DomainEventBus(log), log, frequencies);
    }

    private final class Host extends PlacedBlocksTest.Host {
        private final List<String> told = new ArrayList<>();
        private Long stock;

        @Override
        public void tell(PlayerId player, String key) {
            told.add(key);
        }

        @Override
        public Ground ground() {
            return world;
        }

        @Override
        public BlockHost.StockNeighbour stock(Face face) {
            return stock == null || face != Face.EAST
                    ? null
                    : new BlockHost.StockNeighbour(SENDER.next(face), false, () -> stock);
        }
    }

    private static final class World implements Ground {
        private final Map<BlockPos, Signal> on = new java.util.HashMap<>();
        private int reads;

        @Override
        public Site.Cell cell(BlockPos at) {
            return null;
        }

        @Override
        public long changes(BlockPos at) {
            return 0;
        }

        @Override
        public long claimChanges() {
            return 0;
        }

        @Override
        public Site.Land land(PlayerId owner, BlockPos at) {
            return Site.Land.ALLOWED;
        }

        @Override
        public Site.Land use(PlayerId player, BlockPos at) {
            return Site.Land.ALLOWED;
        }

        @Override
        public boolean claimsReadable() {
            return true;
        }

        @Override
        public Signal signal(BlockPos at) {
            reads++;
            return on.getOrDefault(at, Signal.UNKNOWN);
        }
    }

    private static net.ofatech.controlcore.domain.model.PlayerId cc(PlayerId id) {
        return net.ofatech.controlcore.domain.model.PlayerId.of(id.value());
    }

    @Test
    void aSenderWhoseOwnerMayNotUseAPrivateFrequencyDoesNotCount() {
        Frequency privateFreq = new Frequency("private", cc(OWNER), "Private", true, Instant.now());
        frequencies.add(privateFreq);
        press(OWNER);
        blocks.load(SENDER, BlockKind.SIGNAL, "test:switch", null, Face.NORTH, host);
        blocks.own(SENDER, OWNER);
        assertThat(new MachineActions<>(blocks, SENDER)
                        .ownSetFrequency("private")
                        .isSuccess())
                .isTrue();
        blocks.load(OTHER_SENDER, BlockKind.SIGNAL, "test:switch", null, Face.NORTH, host);
        blocks.own(OTHER_SENDER, OTHER);
        assertThat(new MachineActions<>(blocks, OTHER_SENDER)
                        .ownSetFrequency("private")
                        .isSuccess())
                .isTrue();
        assertThat(blocks.linkFrequency(MACHINE, "private", OWNER)).isTrue();
        frequencies.add(privateFreq.open(false));
        blocks.setRun(MACHINE, Run.WITH_SIGNAL);
        world.on.put(SENDER, Signal.ON);
        world.on.put(OTHER_SENDER, Signal.OFF);

        run(5_000);

        assertThat(host.outputs).containsExactly("bar");

        world.on.put(SENDER, Signal.OFF);
        world.on.put(OTHER_SENDER, Signal.ON);
        run(5_000);

        assertThat(host.outputs).hasSize(1);
    }

    @Test
    void aSenderWithNoOwnerDoesNotCountOnAPrivateFrequency() {
        Frequency privateFreq = new Frequency("private", cc(OWNER), "Private", true, Instant.now());
        frequencies.add(privateFreq);
        press(OWNER);
        blocks.load(SENDER, BlockKind.SIGNAL, "test:switch", null, Face.NORTH, host);
        assertThat(new MachineActions<>(blocks, SENDER)
                        .ownSetFrequency("private")
                        .isSuccess())
                .isTrue();
        assertThat(blocks.linkFrequency(MACHINE, "private", OWNER)).isTrue();
        frequencies.add(privateFreq.open(false));
        blocks.setRun(MACHINE, Run.WITH_SIGNAL);
        world.on.put(SENDER, Signal.ON);

        run(5_000);

        assertThat(host.outputs).isEmpty();
    }

    @Test
    void aReplacedSenderLeavesTheRegistry() {
        press(OWNER);
        blocks.load(SENDER, BlockKind.SIGNAL, "test:switch", null, Face.NORTH, host);
        blocks.own(SENDER, OWNER);
        assertThat(new MachineActions<>(blocks, SENDER).ownSetFrequency(FREQ).isSuccess())
                .isTrue();
        assertThat(blocks.linkFrequency(MACHINE, FREQ, OWNER)).isTrue();
        blocks.setRun(MACHINE, Run.WITH_SIGNAL);
        world.on.put(SENDER, Signal.ON);

        run(5_000);

        assertThat(host.outputs).containsExactly("bar");

        blocks.remove(SENDER);
        blocks.load(SENDER, BlockKind.LINE, "test:cable", null, Face.NORTH, host);

        run(5_000);

        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");
        assertThat(host.outputs).hasSize(1);
    }

    @Test
    void aMachineLoadsBeforeItsSenderStillHearsIt() {
        press(OWNER);
        assertThat(blocks.linkFrequency(MACHINE, FREQ, OWNER)).isTrue();
        blocks.setRun(MACHINE, Run.WITH_SIGNAL);

        run(5_000);

        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");
        assertThat(host.outputs).isEmpty();

        blocks.load(SENDER, BlockKind.SIGNAL, "test:switch", null, Face.NORTH, host);
        blocks.own(SENDER, OWNER);
        assertThat(new MachineActions<>(blocks, SENDER).ownSetFrequency(FREQ).isSuccess())
                .isTrue();
        world.on.put(SENDER, Signal.ON);

        run(5_000);

        assertThat(host.outputs).containsExactly("bar");
    }

    @Test
    void aSenderLoadsBeforeItsMachineStillHearsIt() {
        blocks.load(SENDER, BlockKind.SIGNAL, "test:switch", null, Face.NORTH, host);
        blocks.own(SENDER, OWNER);
        assertThat(new MachineActions<>(blocks, SENDER).ownSetFrequency(FREQ).isSuccess())
                .isTrue();
        world.on.put(SENDER, Signal.ON);

        press(OWNER);
        assertThat(blocks.linkFrequency(MACHINE, FREQ, OWNER)).isTrue();
        blocks.setRun(MACHINE, Run.WITH_SIGNAL);

        run(5_000);

        assertThat(host.outputs).containsExactly("bar");
    }

    @Test
    void aDeletedFrequencyStopsTheMachineAndRecoversWhenBack() {
        setUp();
        run(5_000);
        assertThat(host.outputs).containsExactly("bar");

        frequencies.remove(FREQ);

        run(5_000);

        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");
        assertThat(host.outputs).hasSize(1);

        frequencies.add(new Frequency(FREQ, cc(OWNER), "Furnace line", true, Instant.now()));
        host.inputs.add("dirt");

        run(15_000);

        assertThat(host.outputs).hasSize(2);
    }

    @Test
    void temporaryLookupFailurePausesWithoutErasingEitherSavedId() {
        setUp();
        var machine = new MachineActions<>(blocks, MACHINE);
        frequencies.readable(false);
        run(5_000);
        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");
        assertThat(machine.signalSetting().value().frequency()).isEqualTo(FREQ);
        SavedData sender = blocks.unload(SENDER);
        assertThat(sender.values()).containsEntry("Frequency", FREQ);
        blocks.load(SENDER, BlockKind.SIGNAL, "test:switch", sender, Face.NORTH, host);

        frequencies.readable(true);
        run(5_000);
        assertThat(host.outputs).containsExactly("bar");
    }

    @Test
    void anotherPlayersMachineStopsWhenTheFrequencyBecomesPrivate() {
        press(OTHER);
        sender("test:switch", OWNER);
        assertThat(new MachineActions<>(blocks, SENDER).ownSetFrequency(FREQ).isSuccess())
                .isTrue();
        assertThat(new MachineActions<>(blocks, MACHINE).ownLinkFrequency(FREQ).isSuccess())
                .isTrue();
        world.on.put(SENDER, Signal.ON);
        blocks.setRun(MACHINE, Run.WITH_SIGNAL);
        run(5_000);
        assertThat(host.outputs).containsExactly("bar");
        frequencies.add(new Frequency(FREQ, cc(OWNER), "Furnace line", false, Instant.EPOCH));
        run(5_000);
        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");
    }

    @Test
    void aPublicFrequencyWorksWithAnUnownedSenderButRequiresAnOwnedMachine() {
        press(null);
        sender("test:switch", null);
        assertThat(new MachineActions<>(blocks, SENDER).ownSetFrequency(FREQ).isSuccess())
                .isTrue();
        var actions = new MachineActions<>(blocks, MACHINE);
        assertThat(actions.ownLinkFrequency(FREQ).error().code()).isEqualTo("Machine.NoOwner");
        blocks.own(MACHINE, OWNER);
        assertThat(actions.ownLinkFrequency(FREQ).isSuccess()).isTrue();
        blocks.setRun(MACHINE, Run.WITH_SIGNAL);
        world.on.put(SENDER, Signal.ON);
        run(5_000);
        assertThat(host.outputs).containsExactly("bar");
    }

    @Test
    void aWirelessSwitchDoesNotCrossGridBoundaries() {
        press(OWNER);
        PlacedBlocks<String> movingGrid = grid("world", "ship");
        movingGrid.load(SENDER, BlockKind.SIGNAL, "test:switch", null, Face.NORTH, host);
        movingGrid.own(SENDER, OWNER);
        assertThat(new MachineActions<>(movingGrid, SENDER)
                        .ownSetFrequency(FREQ)
                        .isSuccess())
                .isTrue();
        assertThat(new MachineActions<>(blocks, MACHINE).ownLinkFrequency(FREQ).isSuccess())
                .isTrue();
        blocks.setRun(MACHINE, Run.WITH_SIGNAL);
        world.on.put(SENDER, Signal.ON);
        run(5_000);
        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");
    }

    @Test
    void rebindingReplacesTheOldRegistryEntryAndClearingRemovesTheNewOne() {
        setUp();
        frequencies.add(new Frequency("second", cc(OWNER), "Second", true, Instant.EPOCH));
        var send = new MachineActions<>(blocks, SENDER);
        var receive = new MachineActions<>(blocks, MACHINE);
        assertThat(send.ownSetFrequency("second").isSuccess()).isTrue();
        assertThat(send.ownSetFrequency("second").isSuccess()).isTrue();
        run(5_000);
        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");

        assertThat(receive.ownLinkFrequency("second").isSuccess()).isTrue();
        world.on.put(SENDER, Signal.OFF);
        world.reads = 0;
        blocks.step(50);
        assertThat(world.reads).isEqualTo(1);
        assertThat(readout().reason()).isEqualTo("technicalcore.signal.waits");

        assertThat(send.ownSetFrequency(null).isSuccess()).isTrue();
        run(5_000);
        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");
    }

    @Test
    void unloadingThenReplacingASenderWithAnUnboundSwitchDoesNotKeepSending() {
        setUp();
        blocks.unload(SENDER);
        sender("test:switch", OWNER);
        run(5_000);
        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");
        assertThat(host.outputs).isEmpty();
    }

    @Test
    void aStockSensorSendsItsStockSignalAfterItsThresholdsChange() {
        press(OWNER);
        sender("test:sensor", OWNER);
        host.stock = 0L;
        var send = new MachineActions<>(blocks, SENDER);
        assertThat(send.ownSetFrequency(FREQ).isSuccess()).isTrue();
        assertThat(send.setStockThresholds(visitor(OWNER, false), 3, 5).isSuccess())
                .isTrue();
        assertThat(new MachineActions<>(blocks, MACHINE).ownLinkFrequency(FREQ).isSuccess())
                .isTrue();
        blocks.setRun(MACHINE, Run.WITH_SIGNAL);
        world.on.put(SENDER, Signal.OFF);
        run(5_000);
        assertThat(host.outputs).containsExactly("bar");
        assertThat(blocks.unload(SENDER).values())
                .containsEntry("Frequency", FREQ)
                .containsEntry("On", true);
    }

    @Test
    void copyingAndPastingUsesTheReceivingFrequencyAndChecksAccessAgain() {
        setUp();
        var from = new MachineActions<>(blocks, MACHINE);
        var owner = visitor(OWNER, false);
        var copied = from.copy(owner).value();
        assertThat(copied.switchFrequency()).isEqualTo(FREQ);
        BlockPos target = new BlockPos(3, 0, 0);
        blocks.load(target, BlockKind.MACHINE, "test:press", null, Face.EAST, host);
        blocks.own(target, OWNER);
        var to = new MachineActions<>(blocks, target);
        assertThat(to.paste(owner, copied).value().switchLink()).isFalse();
        assertThat(to.signalSetting().value().frequency()).isEqualTo(FREQ);

        frequencies.add(new Frequency(FREQ, cc(OWNER), "Furnace line", false, Instant.EPOCH));
        blocks.own(target, OTHER);
        var other = visitor(OTHER, false);
        assertThat(to.paste(other, copied).value().switchLink()).isTrue();
        assertThat(to.signalSetting().value().run()).isEqualTo(Run.WITH_SIGNAL);
    }

    @Test
    void pickedUpMachineKeepsItsFrequencyAlongWithItsOtherSettings() {
        setUp();
        var before = new MachineActions<>(blocks, MACHINE);
        assertThat(before.setPrivate(visitor(OWNER, false), true).isSuccess()).isTrue();
        SavedData item = blocks.remove(MACHINE).orElseThrow().item().orElseThrow();
        SavedData placed = replaceMachineFromItem(item, OWNER);
        assertThat(placed.values()).containsEntry("Frequency", FREQ);
        blocks.load(MACHINE, BlockKind.MACHINE, "test:press", placed, Face.EAST, host);
        var setting = new MachineActions<>(blocks, MACHINE).signalSetting().value();
        assertThat(setting.run()).isEqualTo(Run.WITH_SIGNAL);
        assertThat(setting.frequency()).isEqualTo(FREQ);
    }

    @Test
    void pickedUpSwitchAndSensorKeepFrequencyAndTrustedWhenPlacedByOwner() {
        for (String type : List.of("test:switch", "test:sensor")) {
            SavedData old = type.equals("test:switch")
                    ? MachineFormats.SIGNAL.write(new MachineBlock<>(type, new Access(OWNER, true), FREQ))
                    : StockSensor.FORMAT.write(
                            new MachineBlock<>(type, new Access(OWNER, true), new StockSensor(3, 5, true, FREQ)));
            old = old.with("Trusted", List.of(OTHER.toString()));
            blocks.load(SENDER, BlockKind.SIGNAL, type, old, Face.NORTH, host);
            SavedData item = blocks.remove(SENDER).orElseThrow().item().orElseThrow();
            if (type.equals("test:sensor")) {
                // Only the frequency travels: the numbers and on/off state start afresh, as before.
                assertThat(item.values())
                        .containsEntry("Low", 0L)
                        .containsEntry("High", 0L)
                        .containsEntry("On", false);
            }
            // Placing the picked-up item again: same owner, so the frequency is kept.
            blocks.load(SENDER, BlockKind.SIGNAL, type, item, Face.NORTH, host);
            blocks.own(SENDER, OWNER);
            assertThat(blocks.access(SENDER).trusted()).containsExactly(OTHER);
            assertThat(blocks.unload(SENDER).values()).containsEntry("Frequency", FREQ);
        }
    }

    @Test
    void pickedUpSwitchAndSensorSendOnTheSameFrequencyAfterBeingPickedUpAndPlacedAgain() {
        for (String type : List.of("test:switch", "test:sensor")) {
            blocks.load(SENDER, BlockKind.SIGNAL, type, null, Face.NORTH, host);
            blocks.own(SENDER, OWNER);
            assertThat(new MachineActions<>(blocks, SENDER)
                            .ownSetFrequency(FREQ)
                            .isSuccess())
                    .isTrue();
            SavedData item = blocks.remove(SENDER).orElseThrow().item().orElseThrow();
            blocks.load(SENDER, BlockKind.SIGNAL, type, item, Face.NORTH, host);
            blocks.own(SENDER, OWNER);
            assertThat(blocks.unload(SENDER).values()).containsEntry("Frequency", FREQ);
        }
    }

    @Test
    void placedSwitchClearsAnotherPlayersPrivateFrequencyAndTellsThePlacer() {
        Frequency privateFreq = new Frequency("private", cc(OWNER), "Private", false, Instant.now());
        frequencies.add(privateFreq);
        blocks.load(
                SENDER,
                BlockKind.SIGNAL,
                "test:switch",
                MachineFormats.SIGNAL.write(new MachineBlock<>("test:switch", new Access(OWNER, true), "private")),
                Face.NORTH,
                host);
        SavedData item = blocks.remove(SENDER).orElseThrow().item().orElseThrow();
        // OTHER places it: cannot use OWNER's private frequency, so it is cleared and the placer is told.
        blocks.load(SENDER, BlockKind.SIGNAL, "test:switch", item, Face.NORTH, host);
        blocks.own(SENDER, OTHER);
        assertThat(host.told).containsExactly("technicalcore.place.frequency_refused");
        assertThat(blocks.unload(SENDER).values()).doesNotContainKey("Frequency");
    }

    @Test
    void placedSwitchKeepsADeletedFrequencyInsteadOfErasingIt() {
        frequencies.add(new Frequency("other", cc(OWNER), "Other", true, Instant.now()));
        blocks.load(
                SENDER,
                BlockKind.SIGNAL,
                "test:switch",
                MachineFormats.SIGNAL.write(new MachineBlock<>("test:switch", new Access(OWNER, true), FREQ)),
                Face.NORTH,
                host);
        SavedData item = blocks.remove(SENDER).orElseThrow().item().orElseThrow();
        frequencies.remove(FREQ); // deleted, while another frequency keeps the list readable
        blocks.load(SENDER, BlockKind.SIGNAL, "test:switch", item, Face.NORTH, host);
        blocks.own(SENDER, OWNER);
        assertThat(host.told).isEmpty();
        assertThat(blocks.unload(SENDER).values()).containsEntry("Frequency", FREQ);
    }

    @Test
    void aSwitchKeptItsPrivateFrequencyWhenTheListWasUnreadable() {
        Frequency privateFreq = new Frequency("private", cc(OWNER), "Private", false, Instant.now());
        frequencies.add(privateFreq);
        press(OWNER);
        // OWNER's own switch on "private": the machine hears it, so the machine is really connected.
        blocks.load(SENDER, BlockKind.SIGNAL, "test:switch", null, Face.NORTH, host);
        blocks.own(SENDER, OWNER);
        assertThat(new MachineActions<>(blocks, SENDER)
                        .ownSetFrequency("private")
                        .isSuccess())
                .isTrue();
        assertThat(new MachineActions<>(blocks, MACHINE)
                        .ownLinkFrequency("private")
                        .isSuccess())
                .isTrue();
        blocks.setRun(MACHINE, Run.WITH_SIGNAL);
        world.on.put(SENDER, Signal.ON);
        run(5_000);
        assertThat(readout().reason()).isEqualTo("");
        assertThat(host.outputs).containsExactly("bar");

        // OTHER picks up that switch and places it while the list is unreadable: the id is kept.
        SavedData item = blocks.remove(SENDER).orElseThrow().item().orElseThrow();
        frequencies.readable(false);
        blocks.load(SENDER, BlockKind.SIGNAL, "test:switch", item, Face.NORTH, host);
        blocks.own(SENDER, OTHER);
        assertThat(host.told).isEmpty();
        SavedData savedAgain = blocks.unload(SENDER);
        assertThat(savedAgain.values()).containsEntry("Frequency", "private");

        // Load it again from that data: it already has its owner, so no own() call. Readable again now.
        frequencies.readable(true);
        blocks.load(SENDER, BlockKind.SIGNAL, "test:switch", savedAgain, Face.NORTH, host);
        world.on.put(SENDER, Signal.ON);
        run(5_000);
        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");
        assertThat(host.outputs).hasSize(1); // still just the first bar: OTHER's switch is not heard
    }

    @Test
    void placedSwitchKeepsFrequencyWhenTheFrequencyListCannotBeRead() {
        frequencies.readable(false);
        blocks.load(
                SENDER,
                BlockKind.SIGNAL,
                "test:switch",
                MachineFormats.SIGNAL.write(new MachineBlock<>("test:switch", new Access(OWNER, true), FREQ)),
                Face.NORTH,
                host);
        SavedData item = blocks.remove(SENDER).orElseThrow().item().orElseThrow();
        blocks.load(SENDER, BlockKind.SIGNAL, "test:switch", item, Face.NORTH, host);
        blocks.own(SENDER, OWNER);
        assertThat(host.told).isEmpty();
        assertThat(blocks.unload(SENDER).values()).containsEntry("Frequency", FREQ);
    }

    @Test
    void anAdminPlacingAnotherPlayersPrivateFrequencyClearsItWithoutNamingIt() {
        Frequency privateFreq = new Frequency("private", cc(OWNER), "Private", false, Instant.now());
        frequencies.add(privateFreq);
        blocks.load(
                SENDER,
                BlockKind.SIGNAL,
                "test:switch",
                MachineFormats.SIGNAL.write(new MachineBlock<>("test:switch", new Access(OWNER, true), "private")),
                Face.NORTH,
                host);
        SavedData item = blocks.remove(SENDER).orElseThrow().item().orElseThrow();
        blocks.load(SENDER, BlockKind.SIGNAL, "test:switch", item, Face.NORTH, host);
        blocks.own(SENDER, ADMIN);
        assertThat(host.told).containsExactly("technicalcore.place.frequency_refused");
        assertThat(blocks.unload(SENDER).values()).doesNotContainKey("Frequency");
    }

    @Test
    void placedSwitchWithNoOwnerClearsAPrivateFrequencyWithoutTellingAnyone() {
        Frequency privateFreq = new Frequency("private", cc(OWNER), "Private", false, Instant.now());
        frequencies.add(privateFreq);
        blocks.load(
                SENDER,
                BlockKind.SIGNAL,
                "test:switch",
                MachineFormats.SIGNAL.write(new MachineBlock<>("test:switch", new Access(OWNER, true), "private")),
                Face.NORTH,
                host);
        SavedData item = blocks.remove(SENDER).orElseThrow().item().orElseThrow();
        blocks.load(SENDER, BlockKind.SIGNAL, "test:switch", item, Face.NORTH, host);
        blocks.own(SENDER, null);
        assertThat(host.told).isEmpty();
        assertThat(blocks.unload(SENDER).values()).doesNotContainKey("Frequency");
    }

    @Test
    void pickedUpItemsStackOnlyWhenTheFrequencyMatches() {
        frequencies.add(new Frequency("other-freq", cc(OWNER), "Other", true, Instant.now()));
        Optional<SavedData> sameA = pickedUpItem("test:switch", FREQ);
        Optional<SavedData> sameB = pickedUpItem("test:switch", FREQ);
        assertThat(sameA).isEqualTo(sameB); // same frequency → same item data → stack
        assertThat(pickedUpItem("test:switch", "other-freq")).isNotEqualTo(sameA); // different frequency → never merge
        Optional<SavedData> plain = pickedUpItem("test:switch", null);
        assertThat(plain).isEmpty(); // no frequency → plain item
        assertThat(pickedUpItem("test:switch", null)).isEqualTo(plain); // plain stacks with plain
    }

    @Test
    void nothingSentBeforePlacingAndTheOldPlaceStopsSendingOnPickup() {
        setUp();
        run(5_000);
        assertThat(host.outputs).containsExactly("bar");
        // Pick up the sender: the old place stops sending.
        blocks.remove(SENDER);
        run(5_000);
        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");
        assertThat(host.outputs).hasSize(1);
        // A fresh, unbound switch placed afterward sends nothing.
        blocks.load(SENDER, BlockKind.SIGNAL, "test:switch", null, Face.NORTH, host);
        blocks.own(SENDER, OWNER);
        run(5_000);
        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");
        assertThat(host.outputs).hasSize(1);
    }

    @Test
    void anExistingItemWithoutFrequencyPlacesNormallyAndKeepsItsTrustedList() {
        Map<String, Object> values = new HashMap<>();
        values.put("Type", "test:switch");
        values.put("Owner", OWNER.toString());
        values.put("Private", true);
        values.put("Trusted", List.of(OTHER.toString()));
        SavedData old = new SavedData(3, values); // picked up before this change: no Frequency field
        blocks.load(SENDER, BlockKind.SIGNAL, "test:switch", old, Face.NORTH, host);
        blocks.own(SENDER, OWNER);
        assertThat(blocks.access(SENDER).trusted()).containsExactly(OTHER);
        assertThat(blocks.unload(SENDER).values()).doesNotContainKey("Frequency");
    }

    @Test
    void anAddonSignalBlockFollowsTheSameFrequencyRule() {
        lists.signals().add("test", "test:addon", 0, () -> SignalType.of().rule(view -> Signal.ON));
        Frequency addonFreq = new Frequency("addon-freq", cc(OWNER), "Addon", true, Instant.now());
        frequencies.add(addonFreq);
        SavedData saved =
                MachineFormats.SIGNAL.write(new MachineBlock<>("test:addon", new Access(OWNER, true), "addon-freq"));
        blocks.load(SENDER, BlockKind.SIGNAL, "test:addon", saved, Face.NORTH, host);
        SavedData item = blocks.remove(SENDER).orElseThrow().item().orElseThrow();
        blocks.load(SENDER, BlockKind.SIGNAL, "test:addon", item, Face.NORTH, host);
        blocks.own(SENDER, OWNER);
        assertThat(blocks.unload(SENDER).values()).containsEntry("Frequency", "addon-freq");
    }

    @Test
    void anAddonSignalBlockClearsAFrequencyItsNewOwnerMayNotUse() {
        lists.signals().add("test", "test:addon", 0, () -> SignalType.of());
        Frequency privateFreq = new Frequency("private", cc(OTHER), "Private", false, Instant.now());
        frequencies.add(privateFreq);
        SavedData saved =
                MachineFormats.SIGNAL.write(new MachineBlock<>("test:addon", new Access(OWNER, true), "private"));
        blocks.load(SENDER, BlockKind.SIGNAL, "test:addon", saved, Face.NORTH, host);
        SavedData item = blocks.remove(SENDER).orElseThrow().item().orElseThrow();
        blocks.load(SENDER, BlockKind.SIGNAL, "test:addon", item, Face.NORTH, host);
        blocks.own(SENDER, OWNER);
        assertThat(host.told).containsExactly("technicalcore.place.frequency_refused");
        assertThat(blocks.unload(SENDER).values()).doesNotContainKey("Frequency");
    }

    /** Picks up a switch owned by OWNER, optionally bound to a frequency, and returns its item data. */
    private Optional<SavedData> pickedUpItem(String type, String frequency) {
        blocks.load(SENDER, BlockKind.SIGNAL, type, null, Face.NORTH, host);
        blocks.own(SENDER, OWNER);
        if (frequency != null) {
            assertThat(new MachineActions<>(blocks, SENDER)
                            .ownSetFrequency(frequency)
                            .isSuccess())
                    .isTrue();
        }
        return blocks.remove(SENDER).orElseThrow().item();
    }

    private SavedData replaceMachineFromItem(SavedData item, PlayerId placer) {
        blocks.load(MACHINE, BlockKind.MACHINE, "test:press", null, Face.EAST, host);
        blocks.own(MACHINE, placer);
        return blocks.replace(MACHINE, BlockKind.MACHINE, "test:press", item);
    }

    @Test
    void aSwitchSaveFromBeforeFrequenciesLoadsWithNoFrequency() {
        // A switch saved before frequencies existed: battery format, version 3, no Frequency field.
        Map<String, Object> values = new HashMap<>();
        values.put("Type", "test:switch");
        values.put("Owner", OWNER.toString());
        values.put("Private", true);
        values.put("Energy", 0);
        SavedData old = new SavedData(3, values);

        PlacedBlocks<String> again = grid();
        again.load(SENDER, BlockKind.SIGNAL, "test:switch", old, Face.NORTH, host);

        assertThat(again.readout(SENDER).orElseThrow().state())
                .isNotIn(Readout.State.TYPE_MISSING, Readout.State.UNREADABLE, Readout.State.OTHER_KIND);
        assertThat(again.access(SENDER)).isEqualTo(new Access(OWNER, true));
        // The frequency field is empty: the switch sends on nothing until a player binds one.
        SavedData againSaved = again.unload(SENDER);
        assertThat(MachineFormats.SIGNAL.read(againSaved).value().value().data())
                .isEqualTo("");
    }
}
