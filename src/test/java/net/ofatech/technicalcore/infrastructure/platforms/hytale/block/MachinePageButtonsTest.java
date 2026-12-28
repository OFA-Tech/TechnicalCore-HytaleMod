package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.EmptyItemContainer;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Stream;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.MachineActions;
import net.ofatech.technicalcore.application.machine.MachineActions.Visitor;
import net.ofatech.technicalcore.application.machine.PlacedBlocks;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.Host;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.TextItems;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.UpgradeType;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.signal.Run;
import net.ofatech.technicalcore.domain.signal.Signal;
import net.ofatech.technicalcore.domain.signal.SignalType;
import net.ofatech.technicalcore.domain.signal.Wiring;
import net.ofatech.technicalcore.domain.structure.Ground;
import net.ofatech.technicalcore.domain.structure.Site;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.bson.BsonDocument;
import org.bson.BsonString;
import org.junit.jupiter.api.Test;

/** Each button of the machine screen is bound, and pressing it reaches its own action. */
@SuppressWarnings({"unchecked", "rawtypes"})
class MachinePageButtonsTest {

    private static final BlockPos POS = new BlockPos(0, 0, 0);
    private static final PlayerId OWNER = PlayerId.of(new UUID(1, 1));
    private static final Visitor NEAR_OWNER = new Visitor(OWNER, false, 2, 5);

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final PlacedBlocks<String> blocks =
            new PlacedBlocks<>("world", "", lists, new TextItems(), new DomainEventBus(log), log);
    private final MachineActions<String> actions;
    private final MachinePage page;

    MachinePageButtonsTest() {
        lists.machines()
                .add(
                        "test",
                        "test:furnace",
                        0,
                        () -> MachineType.of("Furnace", List.of(MachineType.Tier.of(1_000, 500, Map.of())), 1));
        blocks.load(POS, BlockKind.MACHINE, "test:furnace", null, Face.UP, new Host());
        blocks.own(POS, OWNER);
        actions = new MachineActions<>(blocks, POS);
        page = new MachinePage(
                null,
                new MachinePage.Subject((MachineActions<ItemStack>) (MachineActions) actions, POS, null, null, 0, null),
                lists,
                null,
                null,
                null,
                null,
                null,
                log);
    }

    private String press(String action, String value) {
        page.shows(blocks.readout(POS).orElseThrow(), null);
        BsonDocument sent = new BsonDocument("Action", new BsonString(action)).append("Value", new BsonString(value));
        var done = page.act(MachinePage.Event.CODEC.decode(sent, new ExtraInfo()), NEAR_OWNER, null);
        return done.isFailure() ? done.error().code() : "done";
    }

    @Test
    void landClaimedWhileTheScreenIsOpenRefusesEveryClickThatChangesSomething() {
        for (String action : List.of(
                "Face",
                "Private",
                "Trust",
                "Untrust",
                "Tier",
                "Mode",
                "Press",
                "Reset",
                "Run",
                "Pick",
                "EmptyBucket",
                "FillBucket",
                "DiscardBigTank",
                "ConfirmBigTankDiscard",
                "AddUpgrade",
                "RemoveUpgrade",
                "Drop",
                "Quick")) {
            assertThat(forbidden(action)).as(action).isEqualTo("Machine.NotAllowedThere");
        }
        assertThat(blocks.readout(POS).orElseThrow().access().closed()).isFalse();
        // Looking is not changing. "Source" is left out: its list needs the running mod.
        for (String action : List.of("Channel", "Trusted")) {
            assertThat(forbidden(action)).as(action).isNotEqualTo("Machine.NotAllowedThere");
        }
    }

    private String forbidden(String action) {
        page.shows(blocks.readout(POS).orElseThrow(), null);
        BsonDocument sent = new BsonDocument("Action", new BsonString(action)).append("Value", new BsonString("UP"));
        var done = page.dispatch(MachinePage.Event.CODEC.decode(sent, new ExtraInfo()), NEAR_OWNER, null, () -> false);
        return done.isFailure() ? done.error().code() : "done";
    }

    @Test
    void everyButtonIsBound() {
        UIEventBuilder events = new UIEventBuilder();
        MachinePage.bindButtons(events);
        List<String> bound = Stream.of(events.getEvents())
                .map(binding -> binding.selector + " " + binding.data)
                .toList();
        Function<String, String> action = selector -> bound.stream()
                .filter(line -> line.startsWith(selector + " "))
                .findFirst()
                .orElse("not bound");
        Map.ofEntries(
                        Map.entry("#Channel", "Channel"),
                        Map.entry("#Private", "Private"),
                        Map.entry("#Trusted", "Trusted"),
                        Map.entry("#Tier", "Tier"),
                        Map.entry("#Mode", "Mode"),
                        Map.entry("#Press", "Press"),
                        Map.entry("#Reset", "Reset"),
                        Map.entry("#Run", "Run"),
                        Map.entry("#Source", "Source"),
                        Map.entry("#SendFrequency", "Source"),
                        Map.entry("#EmptyBucket", "EmptyBucket"),
                        Map.entry("#FillBucket", "FillBucket"),
                        Map.entry("#DiscardBigTank", "DiscardBigTank"),
                        Map.entry("#ConfirmBigTankDiscard", "ConfirmBigTankDiscard"),
                        Map.entry("#CancelBigTankDiscard", "CancelBigTankDiscard"))
                .forEach((selector, name) ->
                        assertThat(action.apply(selector)).as(selector).contains("\"" + name + "\""));
        for (Face face : Face.values()) {
            assertThat(action.apply("#Face" + face)).as(face.name()).contains("\"" + face.name() + "\"");
        }
    }

    @Test
    void theFaceButtonStepsThatSideOfTheChosenChannel() {
        var channel = blocks.readout(POS).orElseThrow().sides().getFirst();
        assertThat(press("Face", "UP")).isEqualTo("done");
        assertThat(blocks.readout(POS).orElseThrow().sides().getFirst().faces().get(Face.UP))
                .isEqualTo(channel.faces().get(Face.UP).next(channel.oneWay()));
    }

    @Test
    void thePrivateButtonTogglesWhoMayUseTheBlock() {
        press("Private", "");
        assertThat(blocks.readout(POS).orElseThrow().access().closed()).isTrue();
        press("Private", "");
        assertThat(blocks.readout(POS).orElseThrow().access().closed()).isFalse();
    }

    @Test
    void theModeCrankAndResetButtonsReachTheirActions() {
        assertThat(press("Mode", "")).isEqualTo("Machine.NoMode");
        assertThat(press("Press", "")).isEqualTo("Machine.NoCrank");
        assertThat(press("Reset", "")).isEqualTo("Machine.NoOpenFuse");
    }

    @Test
    void theChannelButtonMovesTheFaceButtonsToTheNextChannel() {
        var before = blocks.readout(POS).orElseThrow().sides();
        assertThat(before).hasSizeGreaterThan(1);
        assertThat(press("Channel", "")).isEqualTo("done");
        press("Face", "UP");
        var after = blocks.readout(POS).orElseThrow().sides();
        assertThat(after.get(0)).isEqualTo(before.get(0));
        assertThat(after.get(1)).isNotEqualTo(before.get(1));
    }

    @Test
    void theTrustButtonsReachTheList() {
        String other = UUID.randomUUID().toString();
        assertThat(press("Trusted", "")).isEqualTo("Machine.NotPrivate");
        assertThat(press("Trust", other)).isEqualTo("Machine.NotPrivate");
        assertThat(press("Untrust", other)).isEqualTo("Machine.NotPrivate");
    }

    @Test
    void theTierAndDiscardButtonsReachTheirActions() {
        assertThat(press("Tier", "")).isEqualTo("Machine.HighestTier");
        assertThat(press("DiscardBigTank", "")).isEqualTo("Machine.BigTankDiscardRefused");
    }

    @Test
    void theRunButtonStepsToTheNextRunSetting() {
        page.shows(blocks.readout(POS).orElseThrow(), new Wiring(Run.ALWAYS, null));
        var sent = new BsonDocument("Action", new BsonString("Run"));
        assertThat(page.act(MachinePage.Event.CODEC.decode(sent, new ExtraInfo()), NEAR_OWNER, null)
                        .isSuccess())
                .isTrue();
        assertThat(actions.signalSetting().value().run()).isEqualTo(Run.values()[1]);
    }

    private static final class TestBag implements BagPurse<String> {
        boolean has;
        final List<String> taken = new ArrayList<>();
        final List<String> given = new ArrayList<>();

        @Override
        public ItemContainer bag() {
            return EmptyItemContainer.INSTANCE;
        }

        @Override
        public Optional<List<String>> take(Map<String, Integer> wanted) {
            taken.addAll(wanted.keySet());
            return has ? Optional.of(List.copyOf(wanted.keySet())) : Optional.empty();
        }

        @Override
        public void give(String item) {
            given.add(item);
        }

        @Override
        public void giveNew(String item) {}
    }

    @Test
    void theUpgradeButtonsPutOneInAndTakeItOutAgain() {
        lists.upgrades().add("test", "test:speed", 0, () -> UpgradeType.of("test:speed", 100));
        var drawn = new UIEventBuilder();
        MachinePage.drawUpgrades(
                new UICommandBuilder(), drawn, blocks.readout(POS).orElseThrow(), Message::raw);
        assertThat(Stream.of(drawn.getEvents()).map(binding -> binding.data))
                .anyMatch(data -> data.contains("AddUpgrade"));
        var bag = new TestBag();
        BagPurse<ItemStack> purse = (BagPurse) bag;
        var add = new BsonDocument("Action", new BsonString("AddUpgrade"));
        var remove = new BsonDocument("Action", new BsonString("RemoveUpgrade")).append("Value", new BsonString("0"));
        page.shows(blocks.readout(POS).orElseThrow(), null);

        assertThat(page.act(MachinePage.Event.CODEC.decode(add, new ExtraInfo()), NEAR_OWNER, purse)
                        .isFailure())
                .isTrue();
        assertThat(bag.taken).containsExactly("test:speed");
        bag.has = true;
        page.act(MachinePage.Event.CODEC.decode(add, new ExtraInfo()), NEAR_OWNER, purse);
        assertThat(blocks.readout(POS).orElseThrow().upgrades()).containsExactly("test:speed");
        var full = new UIEventBuilder();
        MachinePage.drawUpgrades(
                new UICommandBuilder(), full, blocks.readout(POS).orElseThrow(), Message::raw);
        assertThat(Stream.of(full.getEvents()).map(binding -> binding.data))
                .anyMatch(data -> data.contains("RemoveUpgrade"));
        page.act(MachinePage.Event.CODEC.decode(remove, new ExtraInfo()), NEAR_OWNER, purse);
        assertThat(blocks.readout(POS).orElseThrow().upgrades()).isEmpty();
        assertThat(bag.given).containsExactly("test:speed");
        var bound = new UIEventBuilder();
        MachinePage.drawUpgrades(
                new UICommandBuilder(), bound, blocks.readout(POS).orElseThrow(), Message::raw);
        assertThat(Stream.of(bound.getEvents()).map(binding -> binding.data)).isNotEmpty();
    }

    @Test
    void theStockButtonSetsBothLimitsAndOnlyWhereThePlayerMayUseTheSensor() {
        lists.signals().add("test", "test:sensor", 0, SignalType::stockSensor);
        BlockPos at = new BlockPos(0, 0, -2);
        blocks.load(at, BlockKind.SIGNAL, "test:sensor", null, Face.NORTH, new ClaimedHost());
        blocks.own(at, OWNER);
        var sensor = new MachineActions<>(blocks, at);
        var screen = new MachinePage(
                null,
                new MachinePage.Subject((MachineActions<ItemStack>) (MachineActions) sensor, at, null, null, 0, null),
                lists,
                null,
                null,
                null,
                null,
                null,
                log);
        var stockButton = new UIEventBuilder();
        MachinePage.bindStock(stockButton);
        assertThat(Stream.of(stockButton.getEvents()).map(binding -> binding.selector + " " + binding.data))
                .anyMatch(line -> line.startsWith("#SetStock ") && line.contains("\"SetStock\""));
        var sent = MachinePage.Event.CODEC.decode(
                new BsonDocument("Action", new BsonString("SetStock"))
                        .append("@Low", new BsonString("3"))
                        .append("@High", new BsonString("5")),
                new ExtraInfo());

        assertThat(screen.dispatch(sent, NEAR_OWNER, null, () -> false).isFailure())
                .isTrue();
        assertThat(sensor.stockSensor(NEAR_OWNER).value().high()).isZero();
        assertThat(screen.dispatch(sent, NEAR_OWNER, null, () -> true).isSuccess())
                .isTrue();
        assertThat(sensor.stockSensor(NEAR_OWNER).value().low()).isEqualTo(3);
        assertThat(sensor.stockSensor(NEAR_OWNER).value().high()).isEqualTo(5);
    }

    /** Ground where claims can be read and everyone may use a block. */
    private static final class ClaimedHost extends Host {
        @Override
        public Ground ground() {
            return new Ground() {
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
                    return Signal.UNKNOWN;
                }
            };
        }
    }
}
