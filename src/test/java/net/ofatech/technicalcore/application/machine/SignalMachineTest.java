package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import com.google.gson.ToNumberPolicy;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.liquid.TankType;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineFormats;
import net.ofatech.technicalcore.domain.machine.MachineSettings;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import net.ofatech.technicalcore.domain.machine.Setup;
import net.ofatech.technicalcore.domain.machine.SideMode;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.ports.mods.MaterialValues;
import net.ofatech.technicalcore.domain.rule.Share;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.domain.signal.Run;
import net.ofatech.technicalcore.domain.signal.Signal;
import net.ofatech.technicalcore.domain.signal.SignalSetting;
import net.ofatech.technicalcore.domain.signal.SignalType;
import net.ofatech.technicalcore.domain.signal.SwitchChoice;
import net.ofatech.technicalcore.domain.signal.Wiring;
import net.ofatech.technicalcore.domain.structure.Ground;
import net.ofatech.technicalcore.domain.structure.Site;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.FakeSettings;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

/** A machine that runs by the signal of a switch three blocks north of it. It faces east. */
class SignalMachineTest {

    private static final BlockPos MACHINE = new BlockPos(0, 0, 0);
    private static final BlockPos SWITCH = new BlockPos(0, 0, -3);
    private static final BlockPos SENSOR = new BlockPos(0, 0, -2);
    private static final String STOCK = "test:stock_sensor";
    private static final PlayerId OWNER = PlayerId.of(new UUID(1, 2));
    private static final PlayerId OTHER = PlayerId.of(new UUID(3, 4));
    private static final PlayerId FRIEND = PlayerId.of(new UUID(5, 6));

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final World world = new World();
    private final Host host = new Host();
    private final Map<Face, BlockHost.StockNeighbour> stock = new java.util.EnumMap<>(Face.class);
    private long count;
    private PlacedBlocks<String> blocks = grid();

    SignalMachineTest() {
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
        power();
        blocks.load(SWITCH, BlockKind.SIGNAL, "test:switch", null, Face.NORTH, host);
        world.on.put(SWITCH, Signal.OFF);
    }

    @Test
    void aMachineRunsAlwaysUnlessAPlayerSaysOtherwiseAndAsksNothing() {
        press(OWNER);

        run(5_000);

        assertThat(host.outputs).containsExactly("bar");
        assertThat(world.reads).isZero();
        assertThat(world.asks).isZero();
    }

    @Test
    void aMachineSetToNeverKeepsItsJobAndEnergy() {
        press(OWNER);
        run(1_000);
        long paid = readout().paidJoules();
        assertThat(paid).isPositive();

        assertThat(blocks.setRun(MACHINE, Run.NEVER)).isTrue();
        run(50);
        long energy = readout().energy();
        run(20_000);

        assertThat(readout().reason()).isEqualTo("technicalcore.signal.never");
        assertThat(readout().paidJoules()).isEqualTo(paid);
        assertThat(readout().energy()).isEqualTo(energy);
        assertThat(host.outputs).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(
            value = Run.class,
            names = {"WITH_SIGNAL", "WITHOUT_SIGNAL"})
    void itRunsOnlyWhileTheSwitchSaysWhatItsSettingWants(Run setting) {
        Signal wanted = setting == Run.WITH_SIGNAL ? Signal.ON : Signal.OFF;
        world.on.put(SWITCH, wanted == Signal.ON ? Signal.OFF : Signal.ON);
        press(OWNER);
        assertThat(link(SWITCH)).isTrue();
        blocks.setRun(MACHINE, setting);

        run(5_000);

        assertThat(readout().reason()).isEqualTo("technicalcore.signal.waits");
        assertThat(readout().energy()).isZero();
        assertThat(host.inputs).containsExactly("dirt");

        flip(wanted);
        run(5_000);

        assertThat(host.outputs).containsExactly("bar");
    }

    @ParameterizedTest
    @EnumSource(
            value = Run.class,
            names = {"WITH_SIGNAL", "WITHOUT_SIGNAL"})
    void withNoSwitchChosenNothingStartsAndThePageSaysSo(Run setting) {
        press(OWNER);
        blocks.setRun(MACHINE, setting);

        run(5_000);

        assertThat(readout().reason()).isEqualTo("technicalcore.signal.none");
        assertThat(readout().energy()).isZero();
    }

    @ParameterizedTest
    @EnumSource(
            value = Run.class,
            names = {"WITH_SIGNAL", "WITHOUT_SIGNAL"})
    void aSwitchThatIsGoneOrNotLoadedStopsItAndTheLinkIsKept(Run setting) {
        linked(setting);
        run(1_000);

        world.on.remove(SWITCH);
        world.changes++;
        run(20_000);

        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");
        assertThat(host.outputs).isEmpty();

        flip(setting == Run.WITH_SIGNAL ? Signal.ON : Signal.OFF);
        run(5_000);

        assertThat(host.outputs).containsExactly("bar");
    }

    @Test
    void aSwitchFurtherThanTheReachStopsItUntilTheReachIsBack() {
        linked(Run.WITH_SIGNAL);
        blocks.signalReach = () -> 2;

        run(5_000);

        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");
        assertThat(host.outputs).isEmpty();

        blocks.signalReach = () -> 3;
        run(5_000);

        assertThat(host.outputs).containsExactly("bar");
    }

    @Test
    void aRightThatIsTakenAwayStopsItAtOnceWhenClaimsSaySo() {
        linked(Run.WITH_SIGNAL);
        run(1_000);

        world.forbidden.add(OWNER);
        world.claimChanges++;
        run(100);

        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");
    }

    @Test
    void aRightTakenAwayWithoutNoticeIsUsedForTenSecondsAtMost() {
        linked(Run.WITH_SIGNAL);
        run(1_000);

        world.forbidden.add(OWNER);
        run(10_050);

        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");
    }

    @Test
    void claimsThatCannotBeReadStopItInTheSameStep() {
        linked(Run.WITH_SIGNAL);
        run(1_000);

        world.unreadable = true;
        run(50);

        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");
    }

    @Test
    void aFlipNoCountShowsIsSeenWithinTenSeconds() {
        linked(Run.WITH_SIGNAL);
        flip(Signal.OFF);
        run(1_000);

        world.on.put(SWITCH, Signal.ON);
        run(15_000);

        assertThat(host.outputs).containsExactly("bar");
    }

    @Test
    void theClaimAndTheSwitchAreNotAskedAtEveryStep() {
        linked(Run.WITH_SIGNAL);
        flip(Signal.OFF);
        run(50);
        int reads = world.reads;
        int asks = world.asks;

        run(60_000);

        assertThat(world.asks - asks).isBetween(5, 7);
        assertThat(world.reads - reads).isBetween(5, 7);
    }

    @Test
    void aMachineWithoutAnOwnerCannotBeGivenASwitch() {
        press(null);

        assertThat(link(SWITCH)).isFalse();
    }

    @Test
    void aLinkOfAMachineThatLostItsOwnerAnswersNothing() {
        linked(Run.WITH_SIGNAL);
        SavedData saved = blocks.unload(MACHINE);
        Map<String, Object> values = new java.util.HashMap<>(saved.values());
        values.remove("Owner");

        load(new SavedData(saved.version(), values));
        run(5_000);

        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");
    }

    @Test
    void onlyASwitchInReachThatTheOwnerAndThePlayerMayUseCanBeChosen() {
        press(OWNER);

        assertThat(blocks.link(MACHINE, new BlockPos(0, 0, -4), OWNER))
                .as("no switch there")
                .isFalse();
        assertThat(blocks.link(MACHINE, MACHINE, OWNER)).as("itself").isFalse();
        blocks.signalReach = () -> 2;
        assertThat(blocks.link(MACHINE, SWITCH, OWNER)).as("too far").isFalse();
        blocks.signalReach = () -> 16;
        world.forbidden.add(OTHER);
        assertThat(blocks.link(MACHINE, SWITCH, OTHER)).as("the player may not").isFalse();
        world.forbidden.add(OWNER);
        world.forbidden.remove(OTHER);
        assertThat(blocks.link(MACHINE, SWITCH, OTHER)).as("the owner may not").isFalse();
        world.forbidden.clear();
        world.unreadable = true;
        assertThat(blocks.link(MACHINE, SWITCH, OWNER)).as("claims unreadable").isFalse();
    }

    @Test
    void aChosenSwitchCanBeForgotten() {
        linked(Run.WITH_SIGNAL);

        assertThat(blocks.unlink(MACHINE)).isTrue();
        run(5_000);

        assertThat(readout().reason()).isEqualTo("technicalcore.signal.none");
    }

    @Test
    void theSettingAndTheSwitchAreSaved() {
        linked(Run.WITHOUT_SIGNAL);
        SavedData saved = blocks.unload(MACHINE);

        load(saved);
        flip(Signal.ON);
        run(5_000);

        assertThat(readout().reason()).isEqualTo("technicalcore.signal.waits");
        flip(Signal.OFF);
        run(5_000);
        assertThat(host.outputs).containsExactly("bar");
    }

    @Test
    void aMachineSavedBeforeThereWereSignalsRunsAlways() throws IOException {
        var example = JsonParser.parseString(
                        Files.readString(Path.of("src/test/resources/saves/machine-before-signals.json")))
                .getAsJsonObject();
        Gson gson = new GsonBuilder()
                .setObjectToNumberStrategy(ToNumberPolicy.LONG_OR_DOUBLE)
                .create();
        Map<String, Object> values =
                gson.fromJson(example.get("values"), new TypeToken<Map<String, Object>>() {}.getType());
        AddonLists ours = new AddonLists(new FakeClashes(), log);
        new OwnBlocks(ours, new FakeSettings().api, MaterialValues.NONE).setup(null);
        PlacedBlocks<String> old =
                new PlacedBlocks<>("world", "", ours, new PlacedBlocksTest.TextItems(), new DomainEventBus(log), log);

        old.load(
                MACHINE,
                BlockKind.MACHINE,
                (String) values.get("Type"),
                new SavedData(example.get("version").getAsInt(), values),
                Face.EAST,
                host);
        old.step(50);

        assertThat(old.readout(MACHINE).orElseThrow().reason()).doesNotStartWith("technicalcore.signal");
        SavedData again = old.unload(MACHINE);
        assertThat(again.values()).doesNotContainKeys("Run", "Signal");
    }

    @Test
    void theRightToUseTheSwitchIsEnoughWithoutTheRightToBuildThere() {
        world.buildForbidden.add(OWNER);
        world.buildForbidden.add(OTHER);
        press(OWNER);

        assertThat(blocks.link(MACHINE, SWITCH, OTHER)).isTrue();
        blocks.setRun(MACHINE, Run.WITHOUT_SIGNAL);
        run(5_000);

        assertThat(host.outputs).containsExactly("bar");
    }

    @Test
    void aPrivateSwitchIsLinkedOnlyByItsOwnerForHisOwnMachine() {
        press(OWNER);
        closedBlockAtTheSwitch(OTHER);
        assertThat(link(SWITCH)).isFalse();
        assertThat(blocks.link(MACHINE, SWITCH, OTHER)).isFalse();

        blocks.own(SWITCH, OWNER);
        blocks.setPrivate(SWITCH, true);

        assertThat(blocks.link(MACHINE, SWITCH, OTHER)).isFalse();
        assertThat(link(SWITCH)).isTrue();
    }

    @Test
    void aSwitchSomebodyElseMadePrivateLaterStopsCounting() {
        closedBlockAtTheSwitch(OTHER);
        blocks.setPrivate(SWITCH, false);
        linked(Run.WITH_SIGNAL);
        run(1_000);

        blocks.setPrivate(SWITCH, true);
        run(5_000);

        assertThat(host.outputs).isEmpty();
        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");
    }

    @Test
    void aTrustedPlayerMayFlipAndLinkAPrivateSwitch() {
        press(OWNER);
        closedBlockAtTheSwitch(OTHER);
        assertThat(link(SWITCH)).isFalse();

        blocks.trust(SWITCH, OWNER, true);

        assertThat(blocks.mayUse(SWITCH, OWNER)).isTrue();
        assertThat(link(SWITCH)).isTrue();
    }

    @Test
    void aSwitchStopsCountingOnceItsOwnerStopsTrusting() {
        closedBlockAtTheSwitch(OTHER);
        blocks.trust(SWITCH, OWNER, true);
        flip(Signal.ON);
        press(OWNER);
        assertThat(link(SWITCH)).isTrue();
        blocks.setRun(MACHINE, Run.WITH_SIGNAL);
        run(500);

        blocks.trust(SWITCH, OWNER, false);
        run(5_000);

        assertThat(host.outputs).isEmpty();
        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");
    }

    @Test
    void onlyWhoMayChangeTheMachineSetsItsSignals() {
        press(OWNER);
        var actions = new MachineActions<>(blocks, MACHINE);
        var stranger = new MachineActions.Visitor(OTHER, false, 1, 5);
        var owner = new MachineActions.Visitor(OWNER, false, 1, 5);

        assertThat(actions.setRun(stranger, Run.NEVER).error().code()).isEqualTo("Machine.NotOwner");
        assertThat(actions.link(stranger, SWITCH).error().code()).isEqualTo("Machine.NotOwner");
        assertThat(actions.link(owner, SWITCH).isSuccess()).isTrue();
        assertThat(actions.unlink(stranger).error().code()).isEqualTo("Machine.NotOwner");
        assertThat(actions.setRun(owner, Run.WITH_SIGNAL).isSuccess()).isTrue();
        run(5_000);
        assertThat(readout().reason()).isEqualTo("technicalcore.signal.waits");

        assertThat(actions.unlink(owner).isSuccess()).isTrue();
        run(100);
        assertThat(readout().reason()).isEqualTo("technicalcore.signal.none");
        assertThat(actions.link(owner, new BlockPos(0, 0, -30)).error().code()).isEqualTo("Machine.NotASwitch");
    }

    @Test
    void aModActingForItselfSetsReadsAndListsWithoutAPlayer() {
        press(OWNER);
        var actions = new MachineActions<>(blocks, MACHINE);
        assertThat(actions.signalSetting().value()).isEqualTo(new SignalSetting(Run.ALWAYS, null));
        assertThat(actions.ownSwitches().value()).extracting(SwitchChoice::at).containsExactly(SWITCH);

        assertThat(actions.ownSetRun(Run.WITH_SIGNAL).isSuccess()).isTrue();
        assertThat(actions.ownLink(SWITCH).isSuccess()).isTrue();
        assertThat(actions.signalSetting().value()).isEqualTo(new SignalSetting(Run.WITH_SIGNAL, SWITCH));

        // Away from the middle of the world, where a place and its distance from the machine differ.
        BlockPos other = new BlockPos(0, 0, 2);
        blocks.load(other, BlockKind.MACHINE, "test:press", null, Face.EAST, host);
        blocks.own(other, OWNER);
        var second = new MachineActions<>(blocks, other);
        assertThat(second.ownLink(SWITCH).isSuccess()).isTrue();
        assertThat(second.signalSetting().value().switchAt()).isEqualTo(SWITCH);

        assertThat(actions.ownUnlink().isSuccess()).isTrue();
        assertThat(actions.signalSetting().value()).isEqualTo(new SignalSetting(Run.WITH_SIGNAL, null));
    }

    @Test
    void aModIsStillHeldToReachASignalBlockAndTheOwnersRight() {
        press(OWNER);
        var actions = new MachineActions<>(blocks, MACHINE);
        BlockPos far = new BlockPos(0, 0, -30);
        blocks.load(far, BlockKind.SIGNAL, "test:switch", null, Face.NORTH, host);
        world.on.put(far, Signal.ON);

        assertThat(actions.ownLink(far).error().code()).as("reach").isEqualTo("Machine.NotASwitch");
        assertThat(actions.ownLink(new BlockPos(1, 0, 0)).error().code())
                .as("not a signal block")
                .isEqualTo("Machine.NotASwitch");

        closedBlockAtTheSwitch(OTHER);
        assertThat(actions.ownLink(SWITCH).error().code()).as("private").isEqualTo("Machine.NotASwitch");
        assertThat(actions.ownSwitches().value()).isEmpty();

        blocks.setPrivate(SWITCH, false);
        world.forbidden.add(OWNER);
        assertThat(actions.ownLink(SWITCH).error().code()).as("claim").isEqualTo("Machine.NotASwitch");
    }

    @Test
    void aModGetsAClearAnswerWithoutAMachineOrAnOwner() {
        var actions = new MachineActions<>(blocks, MACHINE);
        assertThat(actions.signalSetting().error().code()).isEqualTo("Machine.Gone");
        assertThat(actions.ownLink(SWITCH).error().code()).isEqualTo("Machine.Gone");

        press(null);
        assertThat(actions.ownLink(SWITCH).error().code()).isEqualTo("Machine.NoOwner");
        assertThat(actions.ownSwitches().error().code()).isEqualTo("Machine.NoOwner");
    }

    @Test
    void noRunIsRefusedWithAndWithoutAPlayerAndNeverSaved() {
        press(OWNER);
        var actions = new MachineActions<>(blocks, MACHINE);
        assertThat(actions.ownSetRun(Run.NEVER).isSuccess()).isTrue();

        assertThat(actions.ownSetRun(null).error().code()).isEqualTo("Machine.NoRun");
        assertThat(actions.setRun(visitor(OWNER), null).error().code()).isEqualTo("Machine.NoRun");
        assertThat(actions.signalSetting().value().run()).isEqualTo(Run.NEVER);
    }

    private void closedBlockAtTheSwitch(PlayerId owner) {
        blocks.own(SWITCH, owner);
        blocks.setPrivate(SWITCH, true);
    }

    @Test
    void aPickedUpMachineKeepsItsSidesRunAndSwitch() {
        setUp(Run.WITHOUT_SIGNAL);
        String channel = readout().sides().get(0).id();
        blocks.setFace(MACHINE, Face.UP, false);
        blocks.setSide(MACHINE, Face.DOWN, channel, SideMode.OFF);

        place(pickUp(), OWNER);

        assertThat(blocks.closed(MACHINE)).containsExactly(Face.UP);
        assertThat(readout().sides().get(0).faces().get(Face.DOWN)).isEqualTo(SideMode.OFF);
        assertThat(blocks.wiring(MACHINE).orElseThrow())
                .isEqualTo(new Wiring(Run.WITHOUT_SIGNAL, new BlockPos(0, 0, -3)));
        assertThat(host.told).isEmpty();
    }

    @Test
    void twoMachinesBrokenInTurnGiveTheirContentsOnceAndTheItemsHoldNone() {
        setUp(Run.ALWAYS);
        blocks.setRun(MACHINE, Run.NEVER);
        blocks.setRun(MACHINE, Run.ALWAYS);
        run(1_000);
        BlockPos second = new BlockPos(0, 0, 3);
        Host other = new Host();
        other.inputs.add("dirt");
        blocks.load(second, BlockKind.MACHINE, "test:press", null, Face.EAST, other);
        blocks.own(second, OWNER);
        blocks.setRun(second, Run.NEVER);

        var first = blocks.remove(MACHINE).orElseThrow();
        var next = blocks.remove(second).orElseThrow();

        assertThat(first.drops()).containsExactly("dirt");
        assertThat(blocks.remove(MACHINE)).isEmpty();
        assertThat(blocks.remove(second)).isEmpty();
        assertThat(first.item().orElseThrow().values()).containsOnlyKeys("Setup");
        assertThat(next.item().orElseThrow().values()).containsOnlyKeys("Setup");

        place(next.item().orElseThrow(), OWNER);

        assertThat(readout().energy()).isZero();
        assertThat(readout().paidJoules()).isZero();
        assertThat(blocks.remove(MACHINE).orElseThrow().drops()).isEmpty();
    }

    @Test
    void onlyDifferentSetupsMakeDifferentItems() {
        press(OWNER);
        assertThat(blocks.remove(MACHINE).orElseThrow().item()).isEmpty();

        assertThat(itemSetTo(Run.NEVER, Face.UP, Face.DOWN)).isEqualTo(itemSetTo(Run.NEVER, Face.DOWN, Face.UP));
        assertThat(itemSetTo(Run.NEVER, Face.UP, Face.DOWN))
                .isNotEqualTo(itemSetTo(Run.WITH_SIGNAL, Face.UP, Face.DOWN))
                .isNotEqualTo(itemSetTo(Run.NEVER, Face.UP, Face.WEST));
    }

    /** A set's order changes from one server start to the next, and items stack only when their data is equal. */
    @Test
    void theClosedFacesAreSavedInOneOrder() {
        assertThat(savedFaces(Face.UP, Face.DOWN, Face.WEST)).isEqualTo(savedFaces(Face.WEST, Face.DOWN, Face.UP));
    }

    private static SavedData savedFaces(Face... faces) {
        Set<Face> ordered = new java.util.LinkedHashSet<>(List.of(faces));
        return MachineFormats.itemWithSetup(null, new Setup(ordered, Map.of(), Run.ALWAYS, null));
    }

    @Test
    void aSwitchThePlacerMayNotUseIsDroppedTheRestKeptAndThePlayerTold() {
        setUp(Run.WITH_SIGNAL);
        blocks.setFace(MACHINE, Face.UP, false);
        SavedData item = pickUp();
        world.forbidden.add(OTHER);

        place(item, OTHER);

        assertDropped();
        assertThat(blocks.closed(MACHINE)).containsExactly(Face.UP);
    }

    @Test
    void aSwitchThatIsGoneIsDroppedAndThePlayerTold() {
        setUp(Run.WITH_SIGNAL);
        SavedData item = pickUp();
        blocks.remove(SWITCH);

        place(item, OWNER);

        assertDropped();
    }

    @Test
    void aSwitchOfAnotherWorldIsDroppedThoughOneStandsAtTheSamePlace() {
        setUp(Run.WITH_SIGNAL);
        SavedData item = pickUp();
        blocks = new PlacedBlocks<>("other", "", lists, new PlacedBlocksTest.TextItems(), new DomainEventBus(log), log);
        blocks.load(SWITCH, BlockKind.SIGNAL, "test:switch", null, Face.NORTH, host);

        place(item, OWNER);

        assertDropped();
    }

    @Test
    void aMachineWhoseAddonWasGoneDoesNotCarryItsSwitchToAnotherPlace() {
        setUp(Run.WITH_SIGNAL);
        SavedData whole = blocks.unload(MACHINE);
        load(null);
        blocks.own(MACHINE, OWNER);

        load(blocks.replace(MACHINE, BlockKind.MACHINE, "test:press", whole));

        assertDropped();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aMachinePickedUpWithItsAddonGoneBelongsToWhoPlacesItAndKeepsTheListOnlyForItsOwner(boolean addonBack) {
        press(OWNER);
        SavedData whole =
                MachineFormats.withAccess(blocks.unload(MACHINE), new Access(OWNER, true).withTrusted(Set.of(FRIEND)));
        if (!addonBack) {
            blocks = new PlacedBlocks<>(
                    "world",
                    "",
                    new AddonLists(new FakeClashes(), log),
                    new PlacedBlocksTest.TextItems(),
                    new DomainEventBus(log),
                    log);
        }

        place(whole, OTHER);
        assertThat(blocks.access(MACHINE)).isEqualTo(new Access(OTHER, false));
        SavedData theirs = blocks.unload(MACHINE);
        assertThat(MachineFormats.access(theirs.values(), false).owner()).isEqualTo(OTHER);

        place(whole, OWNER);
        assertThat(blocks.access(MACHINE)).isEqualTo(new Access(OWNER, false).withTrusted(Set.of(FRIEND)));
    }

    private void assertDropped() {
        assertThat(blocks.wiring(MACHINE).orElseThrow()).isEqualTo(new Wiring(Run.WITH_SIGNAL, null));
        assertThat(host.told).containsExactly("technicalcore.place.switch_dropped");
    }

    private void setUp(Run run) {
        press(OWNER);
        blocks.setRun(MACHINE, run);
        assertThat(blocks.link(MACHINE, SWITCH, OWNER)).isTrue();
    }

    private SavedData pickUp() {
        return blocks.remove(MACHINE).orElseThrow().item().orElseThrow();
    }

    private SavedData itemSetTo(Run run, Face first, Face second) {
        load(null);
        blocks.own(MACHINE, OWNER);
        blocks.setRun(MACHINE, run);
        blocks.setFace(MACHINE, first, false);
        blocks.setFace(MACHINE, second, false);
        return pickUp();
    }

    /** As the game does: an empty block that gets the placer, then the item's data in its place. */
    private void place(SavedData item, PlayerId placer) {
        load(null);
        blocks.own(MACHINE, placer);
        load(blocks.replace(MACHINE, BlockKind.MACHINE, "test:press", item));
    }

    private PlacedBlocks<String> grid() {
        return new PlacedBlocks<>("world", "", lists, new PlacedBlocksTest.TextItems(), new DomainEventBus(log), log);
    }

    private void power() {
        BlockPos cable = new BlockPos(1, 0, 0);
        blocks.load(
                new BlockPos(2, 0, 0), BlockKind.SOURCE, "test:source", null, Face.EAST, new PlacedBlocksTest.Host());
        blocks.load(cable, BlockKind.LINE, "test:cable", null, Face.EAST, new PlacedBlocksTest.Host());
    }

    private void press(PlayerId owner) {
        host.inputs.add("dirt");
        blocks.load(MACHINE, BlockKind.MACHINE, "test:press", null, Face.EAST, host);
        if (owner != null) {
            blocks.own(MACHINE, owner);
        }
    }

    private void load(SavedData saved) {
        blocks.load(MACHINE, BlockKind.MACHINE, "test:press", saved, Face.EAST, host);
    }

    private void linked(Run setting) {
        flip(setting == Run.WITHOUT_SIGNAL ? Signal.OFF : Signal.ON);
        press(OWNER);
        assertThat(link(SWITCH)).isTrue();
        blocks.setRun(MACHINE, setting);
    }

    private boolean link(BlockPos source) {
        return blocks.link(MACHINE, source, OWNER);
    }

    @Test
    void theListHoldsTheSwitchesThePlayerMayUseInReachNearestFirst() {
        BlockPos near = new BlockPos(0, 2, 0);
        BlockPos closedOne = new BlockPos(0, 0, 1);
        for (BlockPos at : List.of(near, closedOne, new BlockPos(0, 0, -20))) {
            blocks.load(at, BlockKind.SIGNAL, "test:switch", null, Face.NORTH, host);
        }
        world.on.put(near, Signal.OFF);
        world.on.put(closedOne, Signal.OFF);
        world.on.put(new BlockPos(0, 0, -20), Signal.OFF);
        blocks.own(closedOne, OTHER);
        blocks.setPrivate(closedOne, true);
        press(OWNER);

        assertThat(actions().switches(visitor(OWNER)).value())
                .containsExactly(new SwitchChoice(near, "test:switch"), new SwitchChoice(SWITCH, "test:switch"));
    }

    @Test
    void aSwitchInLandThePlayerMayNotUseIsNotListed() {
        press(OWNER);
        world.forbidden.add(OWNER);

        assertThat(actions().switches(visitor(OWNER)).value()).isEmpty();
    }

    @Test
    void onlyWhoMayChangeTheMachineGetsTheList() {
        press(OWNER);

        assertThat(actions().switches(visitor(OTHER)).error().code()).isEqualTo("Machine.NotOwner");
    }

    @Test
    void aMachineWithoutAnOwnerSaysSoInsteadOfListing() {
        press(null);

        var admin = new MachineActions.Visitor(OWNER, true, 1, 7);

        assertThat(actions().switches(admin).error().code()).isEqualTo("Machine.NoOwner");
    }

    @Test
    void theScreenReadsWhatTheMachineIsSetTo() {
        linked(Run.WITH_SIGNAL);

        assertThat(actions().wiring(visitor(OWNER)).value())
                .contains(new Wiring(Run.WITH_SIGNAL, new BlockPos(0, 0, -3)));
    }

    private static final BlockPos SECOND = new BlockPos(0, 0, 5);

    private final Wrench wrench = new Wrench();

    @Test
    void pastingGivesAnotherMachineTheSameSidesRunSettingAndSwitch() {
        linked(Run.WITH_SIGNAL);
        blocks.setFace(MACHINE, Face.UP, false);
        blocks.setSide(MACHINE, Face.EAST, "items", SideMode.IN);
        second("test:press", BlockKind.MACHINE, SECOND);

        assertThat(use(Wrench.Action.COPY, OWNER, MACHINE)).containsExactly("technicalcore.wrench.copied");
        assertThat(use(Wrench.Action.PASTE, OWNER, SECOND)).containsExactly("technicalcore.wrench.pasted");

        var copy = blocks.readout(SECOND).orElseThrow();
        assertThat(copy.closed()).containsExactly(Face.UP);
        assertThat(copy.sides()).isEqualTo(readout().sides());
        assertThat(at(SECOND).signalSetting().value()).isEqualTo(new SignalSetting(Run.WITH_SIGNAL, SWITCH));
    }

    @Test
    void anotherKindOfBlockTakesWhatFitsAndSaysWhatWasLeft() {
        linked(Run.WITH_SIGNAL);
        blocks.setFace(MACHINE, Face.UP, false);
        second("test:source", BlockKind.SOURCE, SECOND);

        use(Wrench.Action.COPY, OWNER, MACHINE);

        assertThat(use(Wrench.Action.PASTE, OWNER, SECOND))
                .containsExactly(
                        "technicalcore.wrench.pasted",
                        "technicalcore.wrench.left_sides",
                        "technicalcore.wrench.left_run",
                        "technicalcore.wrench.left_switch");
        assertThat(blocks.readout(SECOND).orElseThrow().closed()).containsExactly(Face.UP);
    }

    @Test
    void aSwitchTheOtherMachineCannotUseIsLeftAndItsOwnIsKept() {
        linked(Run.ALWAYS);
        BlockPos far = new BlockPos(0, 0, 14);
        BlockPos its = new BlockPos(0, 0, 13);
        second("test:press", BlockKind.MACHINE, far);
        blocks.load(its, BlockKind.SIGNAL, "test:switch", null, Face.NORTH, host);
        world.on.put(its, Signal.OFF);
        assertThat(blocks.link(far, its, OWNER)).isTrue();

        use(Wrench.Action.COPY, OWNER, MACHINE);

        assertThat(use(Wrench.Action.PASTE, OWNER, far))
                .containsExactly("technicalcore.wrench.pasted", "technicalcore.wrench.left_switch");
        assertThat(at(far).signalSetting().value().switchAt()).isEqualTo(its);
    }

    @Test
    void aMachineWithoutASwitchTakesTheOtherMachinesSwitchAway() {
        press(OWNER);
        second("test:press", BlockKind.MACHINE, SECOND);
        assertThat(blocks.link(SECOND, SWITCH, OWNER)).isTrue();

        use(Wrench.Action.COPY, OWNER, MACHINE);
        use(Wrench.Action.PASTE, OWNER, SECOND);

        assertThat(at(SECOND).signalSetting().value().switchAt()).isNull();
    }

    @Test
    void aSwitchCopiedInAnotherWorldIsNeverUsed() {
        linked(Run.ALWAYS);
        second("test:press", BlockKind.MACHINE, SECOND);
        var copied = actions().copy(visitor(OWNER)).value();
        var elsewhere = new MachineSettings(
                new BlockAddress("other", copied.from().grid(), MACHINE),
                copied.closed(),
                copied.sides(),
                copied.run(),
                copied.switchAt());

        assertThat(at(SECOND).paste(visitor(OWNER), elsewhere).value().switchLink())
                .isTrue();
        assertThat(at(SECOND).signalSetting().value().switchAt()).isNull();
    }

    @Test
    void theWrenchWorksOnlyForWhoMayChangeTheMachineCheckedOnEachUse() {
        linked(Run.NEVER);
        second("test:press", BlockKind.MACHINE, SECOND);
        use(Wrench.Action.COPY, OWNER, MACHINE);
        blocks.own(SECOND, OTHER);
        blocks.setPrivate(SECOND, true);
        blocks.trust(SECOND, OWNER, true);

        for (var action : Wrench.Action.values()) {
            assertThat(wrench.use(action, visitor(OWNER), at(SECOND), Face.UP)
                            .error()
                            .code())
                    .isEqualTo("Machine.NotOwner");
        }
        assertThat(at(SECOND).signalSetting().value()).isEqualTo(new SignalSetting(Run.ALWAYS, null));
        assertThat(blocks.readout(SECOND).orElseThrow().closed()).isEmpty();
    }

    @Test
    void theOwnerAndTheTrustedListAreNeverCopied() {
        press(OWNER);
        blocks.setPrivate(MACHINE, true);
        blocks.trust(MACHINE, OTHER, true);
        second("test:press", BlockKind.MACHINE, SECOND);

        use(Wrench.Action.COPY, OWNER, MACHINE);
        use(Wrench.Action.PASTE, OWNER, SECOND);

        assertThat(blocks.access(SECOND)).isEqualTo(new Access(OWNER, false));
    }

    @Test
    void eachPlayerHasTheirOwnCopy() {
        linked(Run.NEVER);
        use(Wrench.Action.COPY, OWNER, MACHINE);

        var admin = new MachineActions.Visitor(OTHER, true, 1, 7);

        assertThat(wrench.use(Wrench.Action.PASTE, admin, actions(), Face.UP)
                        .error()
                        .code())
                .isEqualTo("Machine.NothingCopied");
    }

    @Test
    void crouchingOpensAndClosesTheSideThatWasClicked() {
        press(OWNER);

        assertThat(wrench.use(Wrench.Action.FACE, visitor(OWNER), actions(), Face.UP)
                        .value())
                .containsExactly("technicalcore.wrench.face_closed");
        assertThat(readout().closed()).containsExactly(Face.UP);
        assertThat(wrench.use(Wrench.Action.FACE, visitor(OWNER), actions(), Face.UP)
                        .value())
                .containsExactly("technicalcore.wrench.face_open");
        assertThat(readout().closed()).isEmpty();
    }

    @Test
    void anInOrOutSettingIsLeftOnAChannelThatOnlyTurnsOnAndOff() {
        press(OWNER);
        var before = readout().sides();
        var power = before.stream().filter(Readout.Channel::oneWay).findFirst().orElseThrow();
        var wanted = new Readout.Channel(power.id(), false, Map.of(Face.UP, SideMode.OUT));

        var left = actions().paste(visitor(OWNER), settings(Set.of(), List.of(wanted)));

        assertThat(left.value().sides()).isTrue();
        assertThat(readout().sides()).isEqualTo(before);
    }

    @Test
    void settingsAModLeftEmptyChangeNothing() {
        linked(Run.ALWAYS);
        blocks.setFace(MACHINE, Face.UP, false);
        var channel = new Readout.Channel("items", false, null);

        assertThat(actions().paste(visitor(OWNER), settings(null, null)).isSuccess())
                .isTrue();
        assertThat(actions()
                        .paste(visitor(OWNER), settings(null, List.of(channel)))
                        .isSuccess())
                .isTrue();

        assertThat(readout().closed()).containsExactly(Face.UP);
    }

    @Test
    void settingsKeepTheirOwnCopyAndSayWhereTheyAreFrom() {
        Set<Face> closed = new java.util.HashSet<>(Set.of(Face.UP));
        Map<Face, SideMode> faces = new java.util.HashMap<>(Map.of(Face.UP, SideMode.OFF));
        List<Readout.Channel> sides = new java.util.ArrayList<>(List.of(new Readout.Channel("items", false, faces)));
        var settings = settings(closed, sides);

        closed.clear();
        faces.clear();
        sides.clear();

        assertThat(settings.closed()).containsExactly(Face.UP);
        assertThat(settings.sides()).hasSize(1);
        assertThat(settings.sides().get(0).faces()).containsKey(Face.UP);
        assertThatThrownBy(() -> new MachineSettings(null, Set.of(), List.of(), null, null))
                .hasMessageContaining("from");
    }

    private static MachineSettings settings(Set<Face> closed, List<Readout.Channel> sides) {
        return new MachineSettings(new BlockAddress("world", "main", MACHINE), closed, sides, null, null);
    }

    private void second(String type, BlockKind kind, BlockPos at) {
        blocks.load(at, kind, type, null, Face.NORTH, host);
        blocks.own(at, OWNER);
    }

    private List<String> use(Wrench.Action action, PlayerId by, BlockPos at) {
        return wrench.use(action, visitor(by), at(at), Face.UP).value();
    }

    private MachineActions<String> at(BlockPos pos) {
        return new MachineActions<>(blocks, pos);
    }

    private MachineActions<String> actions() {
        return new MachineActions<>(blocks, MACHINE);
    }

    private static MachineActions.Visitor visitor(PlayerId player) {
        return new MachineActions.Visitor(player, false, 1, 7);
    }

    @Test
    void aPrivateSwitchIsUsedByItsOwnerAloneAndAnythingElseByAnyone() {
        blocks.own(SWITCH, OWNER);
        assertThat(blocks.mayUse(SWITCH, OTHER)).isTrue();

        assertThat(blocks.setPrivate(SWITCH, true)).isTrue();

        assertThat(blocks.mayUse(SWITCH, OWNER)).isTrue();
        assertThat(blocks.mayUse(SWITCH, OTHER)).isFalse();
        assertThat(blocks.mayUse(SWITCH, null)).isFalse();
        blocks.setPrivate(MACHINE, true);
        assertThat(blocks.mayUse(MACHINE, OTHER)).isTrue();
    }

    @Test
    void aSwitchStaysPrivateAfterARestart() {
        blocks.own(SWITCH, OWNER);
        blocks.setPrivate(SWITCH, true);
        SavedData saved = blocks.unload(SWITCH);

        blocks.load(SWITCH, BlockKind.SIGNAL, "test:switch", saved, Face.NORTH, host);

        assertThat(blocks.mayUse(SWITCH, OTHER)).isFalse();
        assertThat(blocks.mayUse(SWITCH, OWNER)).isTrue();
    }

    @Test
    void aSignalBlockAnswersWhatItsStateOrItsRuleSays() {
        assertThat(blocks.signal(SWITCH)).isEqualTo(Signal.OFF);
        world.on.put(SWITCH, Signal.ON);
        assertThat(blocks.signal(SWITCH)).isEqualTo(Signal.ON);
        assertThat(blocks.signal(MACHINE)).isEqualTo(Signal.UNKNOWN);

        lists.signals().add("test", "test:sensor", 0, () -> SignalType.of().rule(view -> Signal.OFF));
        BlockPos sensor = new BlockPos(0, 0, -2);
        blocks.load(sensor, BlockKind.SIGNAL, "test:sensor", null, Face.NORTH, host);

        assertThat(blocks.signal(sensor)).isEqualTo(Signal.OFF);
    }

    @Test
    void stockUsesStrictThresholdsAndOnlyStepsChangeTheLatch() {
        stockSensor();
        chest(Face.EAST);
        count = 2;
        var sensor = at(SENSOR);
        assertThat(sensor.setStockThresholds(visitor(OWNER), 3, 5).isSuccess()).isTrue();
        int saves = host.saves;
        assertThat(sensor.stockSensor(visitor(OWNER)).value().amount()).isEqualTo(2);
        assertThat(blocks.signal(SENSOR)).isEqualTo(Signal.OFF);
        blocks.readout(SENSOR);
        assertThat(host.saves).isEqualTo(saves);
        assertThat(host.stockLooks).isEmpty();
        stepStock(2, Signal.ON);
        stepStock(5, Signal.ON);
        stepStock(6, Signal.OFF);
        assertThat(host.stockLooks).containsExactly(true, true, false);
        stepStock(3, Signal.OFF);
        stepStock(4, Signal.OFF);
        stepStock(2, Signal.ON);
        stock.clear();
        stepStock(0, Signal.UNKNOWN);
        chest(Face.EAST);
        stepStock(4, Signal.ON);
    }

    @Test
    void stockNumbersAndLatchAreSavedButAreNotOnTheDroppedItem() {
        stockSensor();
        chest(Face.EAST);
        at(SENSOR).setStockThresholds(visitor(OWNER), 3, 5);
        stepStock(2, Signal.ON);
        SavedData saved = blocks.unload(SENSOR);
        blocks.load(SENSOR, BlockKind.SIGNAL, STOCK, saved, Face.WEST, host);
        stepStock(4, Signal.ON);
        var restored = at(SENSOR).stockSensor(visitor(OWNER)).value();
        assertThat(restored.low()).isEqualTo(3);
        assertThat(restored.high()).isEqualTo(5);
        assertThat(blocks.remove(SENSOR).orElseThrow().item()).isEmpty();
        blocks.load(SENSOR, BlockKind.SIGNAL, STOCK, null, Face.NORTH, host);
        blocks.own(SENSOR, OWNER);
        var fresh = at(SENSOR).stockSensor(visitor(OWNER)).value();
        assertThat(fresh.low()).isZero();
        assertThat(fresh.high()).isZero();
        assertThat(fresh.signal()).isEqualTo(Signal.OFF);
    }

    @Test
    void stockFindsTheFirstFaceAndDoesNotReadThroughDeniedOrUnreadableStock() {
        stockSensor();
        chest(Face.WEST);
        chest(Face.EAST);
        var sensor = at(SENSOR);
        sensor.setStockThresholds(visitor(OWNER), 3, 5);
        blocks.own(SENSOR, null);
        stepStock(1, Signal.UNKNOWN);
        blocks.own(SENSOR, OWNER);
        stepStock(1, Signal.ON);
        assertThat(sensor.stockSensor(visitor(OWNER)).value().face()).isEqualTo(Face.EAST);
        int[] reads = {0};
        stock.put(Face.EAST, new BlockHost.StockNeighbour(SENSOR.next(Face.EAST), false, () -> ++reads[0]));
        try (var guard =
                lists.pipeRules().guard("test", use -> !use.block().pos().equals(SENSOR.next(Face.EAST)))) {
            assertThat(guard).isNotNull();
            stepStock(1, Signal.UNKNOWN);
        }
        world.forbidden.add(OWNER);
        stepStock(1, Signal.UNKNOWN);
        world.forbidden.clear();
        world.unreadable = true;
        stepStock(1, Signal.UNKNOWN);
        world.unreadable = false;
        assertThat(reads[0]).isZero();
        stock.put(Face.EAST, new BlockHost.StockNeighbour(SENSOR.next(Face.EAST), false, () -> {
            throw new IllegalStateException("broken chest");
        }));
        stepStock(1, Signal.UNKNOWN);
        stock.put(Face.EAST, new BlockHost.StockNeighbour(null, false, null));
        stepStock(1, Signal.UNKNOWN);
        stock.remove(Face.EAST);
        stepStock(1, Signal.ON);
        assertThat(sensor.stockSensor(visitor(OWNER)).value().face()).isEqualTo(Face.WEST);
    }

    @Test
    void stockCountsTankUnitsAndRespectsPrivateAndTrustedAccess() {
        stockSensor();
        var tank = SENSOR.next(Face.EAST);
        lists.contentKinds().add("test", "test:fluid", 0, () -> ContentKind.of("fluid", "L", 1_000));
        lists.tanks().add("test", "test:tank", 0, () -> TankType.of("test:fluid", 10_000));
        SavedData saved = TankData.FORMAT.write(new MachineBlock<>(
                "test:tank", new Access(OTHER, true, Set.of(OWNER)), Set.of(), new TankData("test:water", 5_001)));
        blocks.load(tank, BlockKind.TANK, "test:tank", saved, Face.NORTH, host);
        stock.put(Face.EAST, new BlockHost.StockNeighbour(tank, true, null));
        var sensor = at(SENSOR);
        sensor.setStockThresholds(visitor(OWNER), 6, 7);
        stepStock(0, Signal.ON);
        var reading = sensor.stockSensor(visitor(OWNER)).value();
        assertThat(reading.amount()).isEqualTo(5_001);
        assertThat(reading.perUnit()).isEqualTo(1_000);
        assertThat(reading.unit()).isEqualTo("L");
        sensor.setStockThresholds(visitor(OWNER), 3, 5);
        stepStock(0, Signal.OFF);
        blocks.trust(tank, OWNER, false);
        stepStock(0, Signal.UNKNOWN);
        blocks.unload(tank);
        stepStock(0, Signal.UNKNOWN);
    }

    @Test
    void onlySomeoneWhoMayChangeTheSensorCanSaveValidThresholds() {
        stockSensor();
        var sensor = at(SENSOR);
        blocks.setPrivate(SENSOR, true);
        blocks.trust(SENSOR, FRIEND, true);
        assertThat(sensor.stockSensor(visitor(FRIEND)).isSuccess()).isTrue();
        assertThat(sensor.setStockThresholds(visitor(FRIEND), 1, 2).isFailure()).isTrue();
        world.forbidden.add(OWNER);
        assertThat(sensor.stockSensor(visitor(OWNER)).isFailure()).isTrue();
        assertThat(sensor.setStockThresholds(visitor(OWNER), 1, 2).isFailure()).isTrue();
        world.forbidden.clear();
        assertThat(sensor.setStockThresholds(new MachineActions.Visitor(OWNER, false, 8, 7), 1, 2)
                        .isFailure())
                .isTrue();
        assertThat(sensor.setStockThresholds(visitor(OWNER), -1, 0).isFailure()).isTrue();
        assertThat(sensor.setStockThresholds(visitor(OWNER), 5, 4).isFailure()).isTrue();
        assertThat(sensor.setStockThresholds(visitor(OWNER), 0, 1_000_000_001).isFailure())
                .isTrue();
        assertThat(sensor.stockSensor(visitor(OWNER)).value().high()).isZero();
        assertThat(sensor.setStockThresholds(visitor(OWNER), 1_000_000_000, 1_000_000_000)
                        .isSuccess())
                .isTrue();
        blocks.remove(SENSOR);
        stockSensor();
        assertThat(sensor.setStockThresholds(visitor(OWNER), 1, 2).isFailure()).isTrue();
    }

    @Test
    void aStockSensorReadsTwiceASecondAndAtOnceAfterNewNumbers() {
        stockSensor();
        chest(Face.EAST);
        count = 4;
        var sensor = at(SENSOR);
        blocks.step(50);
        sensor.setStockThresholds(visitor(OWNER), 5, 6);
        blocks.step(50);
        assertThat(blocks.signal(SENSOR)).isEqualTo(Signal.ON);
        count = 7;
        int looks = host.stockLooks.size();
        blocks.step(450);
        assertThat(host.stockLooks).hasSize(looks);
        blocks.step(50);
        assertThat(host.stockLooks).hasSize(looks + 1);
        assertThat(blocks.signal(SENSOR)).isEqualTo(Signal.OFF);
    }

    @Test
    void aStockSensorSavesOnlyWhenItTurns() {
        stockSensor();
        chest(Face.EAST);
        at(SENSOR).setStockThresholds(visitor(OWNER), 3, 5);
        int saves = host.saves;
        stepStock(2, Signal.ON);
        assertThat(host.saves).isEqualTo(saves + 1);
        stepStock(4, Signal.ON);
        assertThat(host.saves).isEqualTo(saves + 1);
    }

    @Test
    void aStrangerDoesNotReadAPrivateStockSensor() {
        stockSensor();
        assertThat(at(SENSOR).stockSensor(visitor(OTHER)).isSuccess()).isTrue();
        blocks.setPrivate(SENSOR, true);
        assertThat(at(SENSOR).stockSensor(visitor(OTHER)).isFailure()).isTrue();
    }

    @Test
    void anAdminMaySetAPrivateStockSensor() {
        stockSensor();
        blocks.setPrivate(SENSOR, true);
        var admin = new MachineActions.Visitor(OTHER, true, 1, 7);
        assertThat(at(SENSOR).setStockThresholds(admin, 1, 2).isSuccess()).isTrue();
    }

    @Test
    void machinesListLinkAndPauseByTheStockSensorLikeASwitch() {
        stockSensor();
        chest(Face.EAST);
        press(OWNER);
        lists.signalReach(1);
        assertThat(link(SENSOR)).isFalse();
        lists.signalReach(2);
        blocks.own(SENSOR, OTHER);
        blocks.setPrivate(SENSOR, true);
        assertThat(link(SENSOR)).isFalse();
        blocks.trust(SENSOR, OWNER, true);
        assertThat(actions().switches(visitor(OWNER)).value()).containsExactly(new SwitchChoice(SENSOR, STOCK));
        assertThat(link(SENSOR)).isTrue();
        at(SENSOR).setStockThresholds(visitor(OTHER), 3, 5);
        blocks.setRun(MACHINE, Run.WITH_SIGNAL);
        stepStock(1, Signal.ON);
        assertThat(readout().reason()).isEmpty();
        stock.clear();
        blocks.step(500);
        assertThat(readout().reason()).isEqualTo("technicalcore.signal.unknown");
        assertThat(blocks.wiring(MACHINE).orElseThrow().source()).isEqualTo(SENSOR);
    }

    private void stockSensor() {
        if (lists.signals().find(STOCK).isEmpty()) {
            lists.signals().add("test", STOCK, 0, SignalType::stockSensor);
        }
        blocks.load(SENSOR, BlockKind.SIGNAL, STOCK, null, Face.NORTH, host);
        blocks.own(SENSOR, OWNER);
    }

    private void chest(Face face) {
        stock.put(face, new BlockHost.StockNeighbour(SENSOR.next(face), false, () -> count));
    }

    private void stepStock(long amount, Signal expected) {
        count = amount;
        blocks.step(500);
        assertThat(blocks.signal(SENSOR)).isEqualTo(expected);
    }

    @Test
    void aRuleThatFailsSaysNothingAndIsLoggedOnce() {
        lists.signals()
                .add(
                        "test",
                        "test:broken",
                        0,
                        () -> SignalType.of().rule(view -> {
                            throw new IllegalStateException("no");
                        }));
        BlockPos broken = new BlockPos(0, 0, -2);
        blocks.load(broken, BlockKind.SIGNAL, "test:broken", null, Face.NORTH, host);

        assertThat(blocks.signal(broken)).isEqualTo(Signal.UNKNOWN);
        assertThat(blocks.signal(broken)).isEqualTo(Signal.UNKNOWN);

        assertThat(log.lines).filteredOn(line -> line.contains("test:broken")).hasSize(1);
    }

    @Test
    void aSwitchWhoseTypeIsGoneSaysNothing() {
        BlockPos gone = new BlockPos(0, 0, -2);
        blocks.load(gone, BlockKind.SIGNAL, "test:gone", null, Face.NORTH, host);

        assertThat(blocks.signal(gone)).isEqualTo(Signal.UNKNOWN);
        assertThat(link(gone)).isFalse();
    }

    @Test
    void aSwitchFartherThanTheSettingCannotBeChosen() {
        press(OWNER);
        lists.signalReach(2);
        assertThat(link(SWITCH)).isFalse();

        lists.signalReach(3);
        assertThat(link(SWITCH)).isTrue();
    }

    @Test
    void anotherBlockInTheSwitchsPlaceSaysNothing() {
        blocks.remove(SWITCH);
        blocks.load(SWITCH, BlockKind.LINE, "test:cable", null, Face.NORTH, host);
        world.on.put(SWITCH, Signal.ON);
        press(OWNER);

        assertThat(blocks.signal(SWITCH)).isEqualTo(Signal.UNKNOWN);
        assertThat(link(SWITCH)).isFalse();
    }

    @Test
    void aPlaceWithoutASignalBlockCannotBeChosen() {
        BlockPos bare = new BlockPos(0, 0, -2);
        world.on.put(bare, Signal.ON);

        assertThat(link(bare)).isFalse();
    }

    private void flip(Signal signal) {
        world.on.put(SWITCH, signal);
        world.changes++;
    }

    private Readout readout() {
        return blocks.readout(MACHINE).orElseThrow();
    }

    private void run(int millis) {
        for (int i = 0; i < millis / 50; i++) {
            blocks.step(50);
        }
    }

    private final class Host extends PlacedBlocksTest.Host {
        private final List<String> told = new java.util.ArrayList<>();
        private final List<Boolean> stockLooks = new java.util.ArrayList<>();

        @Override
        public void tell(PlayerId player, String key) {
            told.add(key);
        }

        @Override
        public Ground ground() {
            return world;
        }

        @Override
        public StockNeighbour stock(Face face) {
            return stock.get(face);
        }

        @Override
        public void stockLook(boolean on) {
            stockLooks.add(on);
        }
    }

    private static final class World implements Ground {
        private final Map<BlockPos, Signal> on = new java.util.HashMap<>();
        private final Set<PlayerId> forbidden = new java.util.HashSet<>();
        private final Set<PlayerId> buildForbidden = new java.util.HashSet<>();
        private boolean unreadable;
        private long changes;
        private long claimChanges;
        private int reads;
        private int asks;

        @Override
        public Site.Cell cell(BlockPos at) {
            return null;
        }

        @Override
        public long changes(BlockPos at) {
            return changes;
        }

        @Override
        public long claimChanges() {
            return claimChanges;
        }

        @Override
        public Site.Land land(PlayerId owner, BlockPos at) {
            return buildForbidden.contains(owner) ? Site.Land.FORBIDDEN : Site.Land.ALLOWED;
        }

        @Override
        public Site.Land use(PlayerId player, BlockPos at) {
            asks++;
            return forbidden.contains(player) ? Site.Land.FORBIDDEN : Site.Land.ALLOWED;
        }

        @Override
        public boolean claimsReadable() {
            return !unreadable;
        }

        @Override
        public Signal signal(BlockPos at) {
            reads++;
            return on.getOrDefault(at, Signal.UNKNOWN);
        }
    }
}
