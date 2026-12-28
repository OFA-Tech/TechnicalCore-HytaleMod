package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.FormattedMessage;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.ui.ItemGridSlot;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;
import net.ofatech.controlcore.api.ControlCoreApi;
import net.ofatech.controlcore.api.FrequenciesApi;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.sciencecore.api.MaterialsApi;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.machine.MachineActions;
import net.ofatech.technicalcore.application.machine.MachineActions.Visitor;
import net.ofatech.technicalcore.application.machine.PlayerNames;
import net.ofatech.technicalcore.application.machine.SlotMove;
import net.ofatech.technicalcore.application.machine.SlotMove.Side;
import net.ofatech.technicalcore.application.machine.TrustList;
import net.ofatech.technicalcore.domain.energy.HeatLoad;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.Contents;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.ItemMatch;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.SideMode;
import net.ofatech.technicalcore.domain.machine.TankLine;
import net.ofatech.technicalcore.domain.machine.Turning;
import net.ofatech.technicalcore.domain.machine.UpgradeType;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.domain.result.Error;
import net.ofatech.technicalcore.domain.result.Result;
import net.ofatech.technicalcore.domain.rotation.LineSpeed;
import net.ofatech.technicalcore.domain.signal.Run;
import net.ofatech.technicalcore.domain.signal.StockReading;
import net.ofatech.technicalcore.domain.signal.SwitchChoice;
import net.ofatech.technicalcore.domain.signal.Wiring;
import net.ofatech.technicalcore.domain.structure.Offset;
import net.ofatech.technicalcore.domain.structure.Pattern;
import net.ofatech.technicalcore.domain.structure.Wrong;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.mapping.Messages;

/** The screen of a machine, generator, battery, engine, converter or tank. It only shows and asks; {@link MachineActions} checks every click. */
final class MachinePage extends InteractiveCustomUIPage<MachinePage.Event> implements WorldBlocks.Viewer {

    /** The block asset files name the page with this. */
    static final String ID = "TechnicalCore_Machine";

    private static final String LAYOUT = "Pages/TechnicalCore/Machine.ui";
    private static final String UPGRADE_LAYOUT = "Pages/TechnicalCore/Upgrade.ui";
    private static final String TANK_LAYOUT = "Pages/TechnicalCore/Tank.ui";
    private static final String BLOCK_GRID = "#BlockGrid";
    private static final String BAG_GRID = "#BagGrid";
    // Must match InventorySectionId in the layout: this is how a drop says which grid the item came from.
    private static final int BLOCK_SECTION = -1081;
    private static final int BAG_SECTION = -1082;
    /** The same distance at which Hytale closes the window of a container. */
    private static final double REACH = 7;

    /**
     * What the page works on.
     *
     * @param container the items of the block, or null if it holds none
     * @param inputs how many slots of the container are inputs
     */
    record Subject(
            MachineActions<ItemStack> actions,
            BlockPos pos,
            Item item,
            ItemContainer container,
            int inputs,
            ChunkGrid grid) {}

    /** What the player sees now, to send only changes. */
    private record Shown(
            Readout readout,
            List<ItemStack> block,
            List<ItemStack> bag,
            Wiring wiring,
            FormattedMessage source,
            List<SwitchChoice> choices,
            List<TrustList.Row> people,
            boolean canDiscardBigTank,
            boolean confirmingBigTankDiscard) {}

    /** How many switches, and how many frequencies, the list names; switches nearest first. */
    private static final int MOST_SWITCHES = 50;

    private final Subject subject;
    private final AddonLists lists;
    private final MaterialsApi materials;
    private final HytaleItems items;
    private final Predicate<PlayerId> admins;
    private final Log log;
    private Shown shown;
    /** Which channel the face buttons of a machine set. */
    private int channel;
    /** The switches and frequencies this viewer may choose now; null while the list is closed. */
    private List<SwitchChoice> choices;

    private final PlayerNames names;
    private final FrequenciesApi frequencies;
    private boolean listing;
    private StockReading shownStock;
    private boolean stockEditable;

    MachinePage(
            PlayerRef player,
            Subject subject,
            AddonLists lists,
            MaterialsApi materials,
            HytaleItems items,
            Predicate<PlayerId> admins,
            PlayerNames names,
            FrequenciesApi frequencies,
            Log log) {
        super(player, CustomPageLifetime.CanDismiss, Event.CODEC);
        this.subject = subject;
        this.lists = lists;
        this.materials = materials;
        this.items = items;
        this.admins = admins;
        this.names = names;
        this.frequencies = frequencies;
        this.log = log;
    }

    static void bindStock(UIEventBuilder events) {
        events.addEventBinding(
                CustomUIEventBindingType.Activating,
                "#SetStock",
                EventData.of("Action", "SetStock")
                        .append("@Low", "#StockLow.Value")
                        .append("@High", "#StockHigh.Value"),
                false);
    }

    static void bindButtons(UIEventBuilder events) {
        for (Face face : Face.values()) {
            click(events, "#Face" + face, "Face", face.name());
        }
        click(events, "#Channel", "Channel", "");
        click(events, "#Private", "Private", "");
        click(events, "#Trusted", "Trusted", "");
        click(events, "#Tier", "Tier", "");
        click(events, "#Mode", "Mode", "");
        click(events, "#Press", "Press", "");
        click(events, "#Reset", "Reset", "");
        click(events, "#Run", "Run", "");
        click(events, "#Source", "Source", "");
        click(events, "#SendFrequency", "Source", "");
        click(events, "#EmptyBucket", "EmptyBucket", "");
        click(events, "#FillBucket", "FillBucket", "");
        click(events, "#DiscardBigTank", "DiscardBigTank", "");
        click(events, "#ConfirmBigTankDiscard", "ConfirmBigTankDiscard", "");
        click(events, "#CancelBigTankDiscard", "CancelBigTankDiscard", "");
    }

    /** For tests: what the player sees, without a screen to draw it on. */
    void shows(Readout readout, Wiring wiring) {
        shown = new Shown(readout, List.of(), List.of(), wiring, null, null, null, false, false);
    }

    /** @return whether the player may see the block now */
    Result<Readout> view(Ref<EntityStore> ref, Store<EntityStore> store) {
        return subject.actions().view(visitor(ref, store));
    }

    @Override
    public void build(
            Ref<EntityStore> ref, UICommandBuilder commands, UIEventBuilder events, Store<EntityStore> store) {
        commands.append(LAYOUT);
        commands.set("#Name.TextSpans", subject.item().getTranslationMessage());
        bindButtons(events);
        if (subject.actions().isStockSensor()) {
            bindStock(events);
        }
        for (String grid : List.of(BLOCK_GRID, BAG_GRID)) {
            events.addEventBinding(
                    CustomUIEventBindingType.Dropped,
                    grid,
                    EventData.of("Action", "Drop").append("Value", grid),
                    false);
            events.addEventBinding(
                    CustomUIEventBindingType.SlotDoubleClicking,
                    grid,
                    EventData.of("Action", "Quick").append("Value", grid),
                    false);
        }
        shown = null;
        view(ref, store).onSuccess(readout -> {
            draw(commands, events, readout, visitor(ref, store), people(ref, store), purse(ref, store));
            drawStock(commands, ref, store, readout, true);
        });
    }

    @Override
    public BlockPos pos() {
        return subject.pos();
    }

    @Override
    public void close() {
        super.close();
    }

    @Override
    public boolean refresh() {
        Ref<EntityStore> ref = playerRef.getReference();
        if (ref == null || !ref.isValid()) {
            return false;
        }
        Store<EntityStore> store = ref.getStore();
        Player player = store.getComponent(ref, Player.getComponentType());
        if (player == null || player.getPageManager().getCustomPage() != this) {
            return false;
        }
        return show(ref, store, null);
    }

    @Override
    public void handleDataEvent(Ref<EntityStore> ref, Store<EntityStore> store, Event event) {
        try {
            Result<Void> done = dispatch(
                    event,
                    visitor(ref, store),
                    purse(ref, store),
                    () -> UseQuestion.mayUse(subject.grid(), subject.pos(), ref, store));
            // Everything is sent again, because after a refused drag the client may show the item in the wrong slot.
            shown = null;
            show(ref, store, done.isFailure() ? Messages.error(done.error()) : Message.raw(""));
        } catch (RuntimeException e) {
            log.error("The screen of the block at " + subject.pos() + " failed", e);
            close();
        }
    }

    Result<Void> dispatch(Event event, Visitor visitor, BagPurse<ItemStack> purse, BooleanSupplier mayUse) {
        if ("SetStock".equals(event.action)) {
            return setStock(event, visitor, mayUse);
        }
        // Land may have been claimed since the screen opened. Looking stays allowed.
        if (event.action != null && !LOOKING.contains(event.action) && !mayUse.getAsBoolean()) {
            return Result.failure(BlockCalls.BLOCK_USE);
        }
        return act(event, visitor, purse);
    }

    private static final Set<String> LOOKING = Set.of("Channel", "Trusted", "Source", "CancelBigTankDiscard");

    Result<Void> act(Event event, Visitor visitor, BagPurse<ItemStack> purse) {
        MachineActions<ItemStack> actions = subject.actions();
        if (event.action == null || shown == null) {
            return Result.success();
        }
        Readout seen = shown.readout();
        if (heatPipe(seen)) {
            return Result.success();
        }
        return switch (event.action) {
            case "Face" -> {
                for (Face face : Face.values()) {
                    if (face.name().equals(event.value)) {
                        if (!seen.sides().isEmpty()) {
                            Readout.Channel set = selected(seen);
                            yield actions.setSide(
                                    visitor,
                                    face,
                                    set.id(),
                                    set.faces().get(face).next(set.oneWay()));
                        }
                        yield actions.setFace(visitor, face, seen.closed().contains(face));
                    }
                }
                yield Result.success();
            }
            case "Channel" -> {
                channel++;
                yield Result.success();
            }
            case "Private" -> actions.setPrivate(visitor, !seen.access().closed());
            case "Trusted" -> {
                if (listing) {
                    listing = false;
                    yield Result.success();
                }
                var rows = actions.trustList(visitor, names);
                rows.onSuccess(list -> listing = true);
                yield rows.map(list -> null);
            }
            case "Trust", "Untrust" -> trust(actions, visitor, names, event.action, event.value);
            case "Tier" -> actions.raiseTier(visitor, seen.tier(), purse);
            case "Mode" -> actions.setMode(visitor, other(seen.mode()));
            case "Press" -> actions.press(visitor);
            case "Reset" -> actions.resetFuse(visitor);
            case "Run" ->
                shown.wiring() == null
                        ? Result.success()
                        : actions.setRun(visitor, next(shown.wiring().run()));
            case "Source" -> {
                if (choices != null) {
                    choices = null;
                    yield Result.success();
                }
                var found = choices(seen, visitor);
                found.onSuccess(list -> choices = list);
                yield found.map(list -> null);
            }
            case "Pick" -> {
                choices = null;
                String value = event.value;
                if (shown.readout().kind().tuned()) {
                    yield actions.setFrequency(visitor, value);
                }
                BlockPos chosen = position(value);
                if (chosen != null) {
                    yield actions.link(visitor, chosen);
                }
                if (value == null || value.isEmpty()) {
                    yield actions.unlink(visitor);
                }
                yield actions.linkFrequency(visitor, value);
            }
            case "EmptyBucket" -> actions.emptyBucket(visitor, Buckets.all(), purse);
            case "FillBucket" -> actions.fillBucket(visitor, Buckets.all(), purse);
            case "DiscardBigTank" -> actions.prepareBigTankDiscard(visitor, this::knownMaterial);
            case "ConfirmBigTankDiscard" ->
                actions.confirmBigTankDiscard(
                        visitor, this::knownMaterial, loss -> recordBigTankDiscard(visitor, loss));
            case "CancelBigTankDiscard" -> {
                actions.cancelBigTankDiscard();
                yield Result.success();
            }
            case "AddUpgrade" -> actions.addUpgrade(visitor, carriedUpgrade(purse), purse);
            case "RemoveUpgrade" -> actions.removeUpgrade(visitor, number(event.value), purse);
            case "Drop", "Quick" -> actions.view(visitor).flatMap(ok -> move(event, purse));
            default -> Result.success();
        };
    }

    private boolean knownMaterial(String id) {
        return materials.find(id).isPresent();
    }

    private boolean recordBigTankDiscard(Visitor visitor, String loss) {
        BlockPos at = subject.pos();
        String target = subject.grid().getWorld().getName() + ":" + at.x() + "," + at.y() + "," + at.z();
        return ControlCoreApi.get()
                .history()
                .record(
                        "OFATech:TechnicalCore",
                        Optional.of(net.ofatech.controlcore.domain.model.PlayerId.of(
                                visitor.player().value())),
                        target,
                        Text.key("technicalcore.history.bigTankDiscard", "Discarded invalid big tank data"),
                        loss,
                        "0 mL",
                        true)
                .isSuccess();
    }

    private Result<Void> move(Event event, BagPurse<ItemStack> purse) {
        SlotMove move = slotMove(event);
        return move == null || subject.container() == null
                ? Result.success()
                : MachineSlots.move(move, subject.container(), subject.inputs(), purse.bag());
    }

    /** @return null if the event does not name both slots, such as an item from another screen */
    private static SlotMove slotMove(Event event) {
        if (event.slot == null) {
            return null;
        }
        Side side = BLOCK_GRID.equals(event.value) ? Side.BLOCK : Side.BAG;
        if (event.action.equals("Quick")) {
            return new SlotMove(side, event.slot, side == Side.BLOCK ? Side.BAG : Side.BLOCK, SlotMove.ANYWHERE);
        }
        Integer section = event.dragSection != null ? event.dragSection : event.sourceSection;
        Integer from = event.dragSlot != null ? event.dragSlot : event.sourceSlot;
        if (section == null || from == null || (section != BLOCK_SECTION && section != BAG_SECTION)) {
            return null;
        }
        // A drop must name its slot; -1 would mean any slot.
        return new SlotMove(section == BLOCK_SECTION ? Side.BLOCK : Side.BAG, from, side, Math.max(0, event.slot));
    }

    /** @return the first upgrade the player carries, or any upgrade so that the refusal says an item is missing */
    private String carriedUpgrade(BagPurse<ItemStack> purse) {
        List<String> known =
                lists.upgrades().all().values().stream().map(UpgradeType::item).toList();
        return stacks(purse.bag()).stream()
                .filter(stack -> stack != null && known.contains(stack.getItemId()))
                .map(ItemStack::getItemId)
                .findFirst()
                .orElseGet(() -> known.isEmpty() ? "" : known.getFirst());
    }

    /**
     * @param info the answer to a click, or null to leave the last one on the screen
     * @return whether the page is still open
     */
    private boolean show(Ref<EntityStore> ref, Store<EntityStore> store, Message info) {
        Result<Readout> now = view(ref, store);
        if (now.isFailure()) {
            playerRef.sendMessage(Messages.error(now.error()));
            close();
            return false;
        }
        UICommandBuilder commands = new UICommandBuilder();
        UIEventBuilder events = new UIEventBuilder();
        boolean changed =
                draw(commands, events, now.value(), visitor(ref, store), people(ref, store), purse(ref, store));
        changed |= drawStock(commands, ref, store, now.value(), info != null || changed);
        if (info != null) {
            commands.set("#Info.TextSpans", info);
        }
        if (info != null || changed) {
            sendUpdate(commands, events, false);
        }
        return true;
    }

    private Result<Void> setStock(Event event, Visitor visitor, BooleanSupplier mayUse) {
        if (!subject.actions().isStockSensor() || !mayUse.getAsBoolean()) {
            return Result.failure(Error.forbidden("Machine.StockNotAllowed", "You may not use this stock sensor here"));
        }
        return subject.actions().setStockThresholds(visitor, number(event.low), number(event.high));
    }

    private boolean drawStock(
            UICommandBuilder commands, Ref<EntityStore> ref, Store<EntityStore> store, Readout readout, boolean reset) {
        if (!subject.actions().isStockSensor() && shownStock == null) {
            return false;
        }
        var visitor = visitor(ref, store);
        var reading = subject.actions().stockSensor(visitor);
        StockReading now = reading.isSuccess() ? reading.value() : null;
        boolean editable = now != null
                && readout.access().change(visitor.player(), visitor.admin()).isSuccess();
        StockReading before = shownStock;
        if (!reset && Objects.equals(before, now) && editable == stockEditable) {
            return false;
        }
        shownStock = now;
        stockEditable = editable;
        commands.set("#Stock.Visible", now != null);
        if (now == null) {
            return true;
        }
        commands.set("#StockSettings.Visible", editable);
        commands.set("#State.TextSpans", Message.translation("technicalcore.stock." + now.signal()));
        commands.set("#Power.Visible", false);
        commands.set("#StockTarget.TextSpans", stockTarget(now));
        commands.set(
                "#StockThresholds.TextSpans",
                Message.translation("technicalcore.stock.thresholds")
                        .param("low", Long.toString(now.low()))
                        .param("high", Long.toString(now.high())));
        if (reset || before == null || now.low() != before.low() || now.high() != before.high()) {
            commands.set("#StockLow.Value", Long.toString(now.low()));
            commands.set("#StockHigh.Value", Long.toString(now.high()));
        }
        return true;
    }

    private static Message stockTarget(StockReading now) {
        if (now.face() == null) {
            return Message.translation("technicalcore.stock.none");
        }
        Message face = Message.translation("technicalcore.ui.face." + now.face());
        if (now.amount() == null) {
            return Message.translation("technicalcore.stock.unreadable").param("face", face);
        }
        return Message.translation(now.tank() ? "technicalcore.stock.tank" : "technicalcore.stock.chest")
                .param("face", face)
                .param("amount", Contents.shown(now.amount(), now.perUnit()))
                .param("unit", now.unit());
    }

    private Result<List<SwitchChoice>> choices(Readout readout, Visitor visitor) {
        var actions = subject.actions();
        var wireless = actions.frequencySwitches(visitor);
        if (readout.kind().tuned() || wireless.isFailure()) {
            return wireless;
        }
        return actions.switches(visitor).map(wired -> {
            List<SwitchChoice> combined = new ArrayList<>(wired);
            combined.addAll(wireless.value());
            return combined;
        });
    }

    /** @return the trusted list, or null while it is closed or the player may no longer change it */
    private List<TrustList.Row> people(Ref<EntityStore> ref, Store<EntityStore> store) {
        if (!listing) {
            return null;
        }
        var rows = subject.actions().trustList(visitor(ref, store), names);
        listing = rows.isSuccess();
        return listing ? rows.value() : null;
    }

    /** @return whether anything is different from what the player sees */
    private boolean draw(
            UICommandBuilder commands,
            UIEventBuilder events,
            Readout now,
            Visitor visitor,
            List<TrustList.Row> people,
            HytalePurse purse) {
        var settings = subject.actions().wiring(visitor);
        Wiring wiring = settings.isSuccess() ? settings.value().orElse(null) : null;
        boolean sender = now.kind().tuned();
        Message source = sourceLabel(now.kind(), wiring, visitor);
        if (choices != null) {
            var current = choices(now, visitor);
            choices = current.isSuccess() ? current.value() : null;
        }
        List<ItemStack> block = subject.container() == null ? List.of() : stacks(subject.container());
        boolean canDiscard = subject.actions().canDiscardBigTank(visitor, this::knownMaterial);
        boolean confirming = canDiscard && subject.actions().bigTankDiscardPending(visitor, this::knownMaterial);
        Shown next = new Shown(
                now,
                block,
                subject.container() == null ? List.of() : stacks(purse.bag()),
                wiring,
                source == null ? null : source.getFormattedMessage(),
                choices,
                people,
                canDiscard,
                confirming);
        Shown before = shown;
        if (next.equals(before)) {
            return false;
        }
        shown = next;
        commands.set("#DiscardBigTank.Visible", canDiscard && !confirming);
        commands.set("#BigTankDiscardConfirmation.Visible", confirming);
        if (before == null || !before.readout().equals(now)) {
            drawReadout(commands, now);
        }
        if (before == null || !before.readout().upgrades().equals(now.upgrades())) {
            drawUpgrades(commands, events, now, MachinePage::name);
        }
        if (before == null || !before.readout().tanks().equals(now.tanks())) {
            drawTanks(commands, now);
        }
        if (before == null || !Objects.equals(before.wiring(), wiring)) {
            drawWiring(commands, wiring);
        }
        if (before == null
                || before.readout().kind() != now.kind()
                || !Objects.equals(before.source(), next.source())) {
            drawSource(commands, sender, source);
        }
        if (before == null || !Objects.equals(before.choices(), choices)) {
            drawChoices(commands, events, visitor);
        }
        // The list takes the place of the items, so that the page does not grow past the screen.
        if (before == null || !Objects.equals(before.people(), people)) {
            drawPeople(commands, events, people);
        }
        commands.set("#Items.Visible", subject.container() != null && choices == null && people == null);
        // A grid is sent only when its items changed, because that may end a drag.
        if (before == null || !before.block().equals(next.block())) {
            commands.set(BLOCK_GRID + ".Slots", grid(next.block()));
        }
        if (before == null || !before.bag().equals(next.bag())) {
            commands.set(BAG_GRID + ".Slots", grid(next.bag()));
        }
        return true;
    }

    private Readout.Channel selected(Readout now) {
        return now.sides().get(channel % now.sides().size());
    }

    private Message channelName(String id) {
        return Message.translation(
                switch (id) {
                    case ContentKind.ITEMS -> "technicalcore.ui.channelItems";
                    case ContentKind.LIQUIDS -> "technicalcore.ui.channelLiquids";
                    case ContentKind.GASES -> "technicalcore.ui.channelGases";
                    case PowerKind.ELECTRICITY -> "technicalcore.ui.channelElectricity";
                    case PowerKind.HEAT -> "technicalcore.ui.channelHeat";
                    default -> lists.powerKinds().find(id).map(PowerKind::name).orElse(id);
                });
    }

    Message stateLine(Readout now) {
        Message state =
                Message.translation(now.reason().isEmpty() ? "technicalcore.state." + now.state() : now.reason());
        if (now.state() == Readout.State.FUSE_OPEN) {
            state = state.param("load", now.turning().load())
                    .param("force", now.turning().force());
        }
        if (now.celsius() != null && now.topCelsius() != null) {
            state = state.param("celsius", now.celsius().intValue())
                    .param("needed", now.topCelsius().intValue());
        }
        return now.missing() == null ? state : state.param("item", lacked(now.missing()));
    }

    /** The real heat of the bar being melted, or null when the block is no smelter or melts nothing. */
    Message smeltLine(Readout now) {
        var smelting = now.jobJoules() > 0 ? lists.smelting(now.type()) : null;
        if (smelting == null) {
            return null;
        }
        int pace = smelting.pace();
        return Message.translation("technicalcore.ui.smeltHeat")
                .param("heat", Math.round(now.jobJoules() * pace / 1000.0))
                .param("pace", pace)
                .param("paid", now.paidJoules())
                .param("needed", now.jobJoules());
    }

    /** The ores this smelter has no real heat values for, or null when there is nothing to say. */
    Message cannotMeltLine(Readout now, Function<String, Message> name) {
        var smelting = now.type() == null ? null : lists.smelting(now.type());
        if (smelting == null || smelting.cannotMelt().isEmpty()) {
            return null;
        }
        var metals = new ArrayList<Message>();
        for (String ore : smelting.cannotMelt()) {
            if (!metals.isEmpty()) {
                metals.add(Message.raw(", "));
            }
            metals.add(name.apply(ore));
        }
        return Message.translation("technicalcore.ui.cannotMelt")
                .param("metals", Message.join(metals.toArray(Message[]::new)));
    }

    private void drawReadout(UICommandBuilder commands, Readout now) {
        commands.set("#State.TextSpans", stateLine(now));
        drawEnergy(commands, now);
        commands.set(
                "#Power.TextSpans",
                Message.translation("technicalcore.ui.power").param("watts", now.watts()));
        commands.set("#Cooling.Visible", heatPipe(now));
        commands.set("#Lost.Visible", now.losesContents());
        commands.set("#JobBar.Visible", now.jobJoules() > 0);
        commands.set("#JobBar.Value", share(now.paidJoules(), now.jobJoules()));
        drawChances(commands, now);
        drawStructure(commands, now);
        Message smelting = smeltLine(now);
        commands.set("#SmeltHeat.Visible", smelting != null);
        if (smelting != null) {
            commands.set("#SmeltHeat.TextSpans", smelting);
        }
        Message cannotMelt = cannotMeltLine(now, MachinePage::name);
        commands.set("#CannotMelt.Visible", cannotMelt != null);
        if (cannotMelt != null) {
            commands.set("#CannotMelt.TextSpans", cannotMelt);
        }
        commands.set("#HeatGiven.Visible", now.heatGiven() > 0);
        if (now.heatGiven() > 0) {
            commands.set(
                    "#HeatGiven.TextSpans",
                    Message.translation("technicalcore.ui.heatGiven").param("joules", now.heatGiven()));
        }
        drawTurning(commands, now);
        drawContents(commands, now);
        if (heatPipe(now)) {
            commands.set("#Power.Visible", false);
        }
        commands.set(
                "#Press.Visible",
                now.kind() == BlockKind.SOURCE
                        && lists.sources()
                                .find(now.type())
                                .filter(source -> source.pressMillis() > 0)
                                .isPresent());
        commands.set("#Reset.Visible", now.state() == Readout.State.FUSE_OPEN);
        // A heat pipe's screen only shows.
        boolean faces = now.facesChange() && !heatPipe(now);
        commands.set("#FacesA.Visible", faces);
        commands.set("#FacesB.Visible", faces);
        commands.set("#ChannelRow.Visible", faces && !now.sides().isEmpty());
        if (!now.sides().isEmpty()) {
            commands.set(
                    "#Channel.TextSpans",
                    Message.translation("technicalcore.ui.channel")
                            .param("channel", channelName(selected(now).id())));
        }
        for (Face face : Face.values()) {
            String text = now.closed().contains(face) ? "technicalcore.ui.closed" : "technicalcore.ui.open";
            if (!now.sides().isEmpty()) {
                Readout.Channel set = selected(now);
                SideMode mode = set.faces().get(face);
                text = switch (mode) {
                    case OFF -> "technicalcore.ui.sideOff";
                    case IN -> set.oneWay() ? "technicalcore.ui.sideOn" : "technicalcore.ui.sideIn";
                    case OUT -> set.oneWay() ? "technicalcore.ui.sideOn" : "technicalcore.ui.sideOut";
                    case BOTH -> set.oneWay() ? "technicalcore.ui.sideOn" : "technicalcore.ui.sideBoth";
                };
            }
            commands.set(
                    "#Face" + face + ".TextSpans",
                    Message.translation(text).param("face", Message.translation("technicalcore.ui.face." + face)));
        }
        commands.set(
                "#Private.TextSpans",
                Message.translation(
                        now.access().closed() ? "technicalcore.ui.makePublic" : "technicalcore.ui.makePrivate"));
        commands.set("#Private.Visible", !heatPipe(now));
        commands.set("#Trusted.Visible", !heatPipe(now) && now.access().closed());
        commands.set("#Tier.Visible", now.tier() > 0);
        commands.set("#Tier.Disabled", now.nextPrice().isEmpty());
        commands.set("#Tier.TextSpans", tier(now));
    }

    private static void drawChances(UICommandBuilder commands, Readout now) {
        commands.set("#Chance.Visible", !now.chances().isEmpty());
        if (now.chances().isEmpty()) {
            return;
        }
        Message list = Message.raw("");
        String between = "";
        for (var chance : now.chances().entrySet()) {
            list.insert(between)
                    .insert(name(chance.getKey()))
                    .insert(" "
                            + BigDecimal.valueOf(chance.getValue(), 1)
                                    .stripTrailingZeros()
                                    .toPlainString() + "%");
            between = ", ";
        }
        commands.set(
                "#Chance.TextSpans",
                Message.translation("technicalcore.ui.chance").param("chances", list));
    }

    /** How many wrong places the page names. */
    private static final int MOST_PLACES = 10;

    private static void drawStructure(UICommandBuilder commands, Readout now) {
        commands.set("#Structure.Visible", !now.wrong().isEmpty());
        if (now.wrong().isEmpty()) {
            return;
        }
        Message list = Message.raw("");
        String between = "";
        for (Wrong wrong : now.wrong().stream().limit(MOST_PLACES).toList()) {
            list.insert(between).insert(wrongLine(wrong));
            between = "\n";
        }
        int more = now.wrong().size() - MOST_PLACES;
        if (more > 0) {
            list.insert(between)
                    .insert(Message.translation("technicalcore.structure.more").param("count", more));
        }
        commands.set("#Structure.TextSpans", list);
    }

    /** Where a wrong place is, as somebody sees it who stands in front of the main block. */
    static Message wrongLine(Wrong wrong) {
        if (wrong.why() == Wrong.Why.UPRIGHT) {
            return Message.translation("technicalcore.structure.upright");
        }
        Message blocks = Message.raw("");
        String between = "";
        for (String id : wrong.wanted().stream().sorted().toList()) {
            blocks.insert(between)
                    .insert(id.equals(Pattern.AIR) ? Message.translation("technicalcore.structure.nothing") : name(id));
            between = " / ";
        }
        Offset at = wrong.offset();
        Message place = Message.translation("technicalcore.structure.place")
                .param("blocks", blocks)
                .param("sideways", distance(at.right(), "right", "left"))
                .param("vertical", distance(at.up(), "up", "down"))
                .param("depth", distance(at.back(), "back", "front"));
        return Message.translation(
                        "technicalcore.structure." + wrong.why().name().toLowerCase(Locale.ROOT))
                .param("place", place);
    }

    private static Message distance(int blocks, String positive, String negative) {
        return Message.translation("technicalcore.structure." + (blocks < 0 ? negative : positive))
                .param("count", Math.abs(blocks));
    }

    private static boolean heatPipe(Readout readout) {
        return readout.kind() == BlockKind.LINE && readout.celsius() != null;
    }

    /** A block with heat shows its temperature in place of the energy in it. */
    private static void drawEnergy(UICommandBuilder commands, Readout now) {
        Integer celsius = now.celsius();
        Integer top = now.topCelsius();
        Message text;
        float bar = 0;
        // Only a boiler makes something from heat: it needs a temperature, the others reach at most one.
        boolean needs = now.made() != null;
        if (top != null && celsius != null) {
            text = Message.translation(needs ? "technicalcore.ui.temperatureNeeds" : "technicalcore.ui.temperatureOf")
                    .param("celsius", celsius.intValue())
                    .param("top", top.intValue());
            bar = HeatLoad.share(celsius, top);
        } else if (top != null) {
            text = Message.translation(needs ? "technicalcore.ui.needsHeatPipe" : "technicalcore.ui.noHeatPipe")
                    .param("top", top.intValue());
        } else if (celsius != null) {
            text = Message.translation("technicalcore.ui.temperature").param("celsius", celsius.intValue());
        } else {
            text = Message.translation("technicalcore.ui.energy")
                    .param("energy", now.energy())
                    .param("capacity", now.capacity());
            bar = share(now.energy(), now.capacity());
        }
        commands.set("#Energy.TextSpans", text);
        commands.set("#EnergyBar.Visible", now.showsEnergyBar());
        commands.set("#EnergyBar.Value", bar);
    }

    private static void drawTurning(UICommandBuilder commands, Readout now) {
        Turning turning = now.turning();
        // An open fuse says its numbers in the state line.
        boolean shown = turning != null && now.state() != Readout.State.FUSE_OPEN;
        commands.set("#Turning.Visible", shown);
        if (shown) {
            commands.set(
                    "#Turning.TextSpans",
                    Message.translation("technicalcore.ui.turning")
                            .param("speed", LineSpeed.text(turning.speed()))
                            .param("load", turning.load())
                            .param("force", turning.force()));
        }
        commands.set("#Mode.Visible", now.mode() != null);
        commands.set(
                "#Mode.TextSpans",
                Message.translation(
                        now.mode() == Readout.Mode.TO_SHAFT
                                ? "technicalcore.ui.makeToCable"
                                : "technicalcore.ui.makeToShaft"));
    }

    /** A tank shows its liquid in place of energy, a boiler and a steam engine show theirs below it. */
    private void drawContents(UICommandBuilder commands, Readout now) {
        boolean tank = (now.kind() == BlockKind.TANK || now.kind() == BlockKind.BIG_TANK) && now.contents() != null;
        for (String energy : List.of("#Energy", "#Power")) {
            commands.set(energy + ".Visible", !tank);
        }
        drawContent(commands, "#Liquid", now.contents());
        drawContent(commands, "#Made", now.made());
        commands.set("#Buckets.Visible", now.showsBuckets());
    }

    private void drawTanks(UICommandBuilder commands, Readout now) {
        commands.clear("#Tanks");
        for (int i = 0; i < now.tanks().size(); i++) {
            TankLine line = now.tanks().get(i);
            Contents contents = line.contents();
            String row = "#Tanks[" + i + "]";
            commands.append("#Tanks", TANK_LAYOUT);
            Message text = Message.translation(line.textKey())
                    .param("capacity", Contents.shown(contents.capacity(), contents.perUnit()))
                    .param("unit", contents.unit());
            if (contents.content() != null) {
                text = text.param("content", content(contents.content()))
                        .param("amount", Contents.shown(contents.amount(), contents.perUnit()));
            }
            commands.set(row + " #Text.TextSpans", text);
            commands.set(row + " #Over.Visible", line.over());
            commands.set(row + " #Bar.Value", share(contents.amount(), contents.capacity()));
        }
    }

    /** A content whose mod is gone is named as unknown, with its id. */
    private Message content(String id) {
        var listed = materials.find(id);
        return listed.isPresent()
                ? Messages.material(id, listed)
                : Message.translation("technicalcore.ui.unknownContent").param("id", id);
    }

    private void drawContent(UICommandBuilder commands, String row, Contents contents) {
        commands.set(row + ".Visible", contents != null);
        commands.set(row + "Bar.Visible", contents != null);
        if (contents == null) {
            return;
        }
        Message text = contents.content() == null
                ? Message.translation("technicalcore.ui.noLiquid")
                : Message.translation("technicalcore.ui.liquid")
                        .param("liquid", Messages.material(contents.content(), materials.find(contents.content())))
                        .param("amount", Contents.shown(contents.amount(), contents.perUnit()));
        commands.set(
                row + ".TextSpans",
                text.param("capacity", Contents.shown(contents.capacity(), contents.perUnit()))
                        .param("unit", contents.unit()));
        commands.set(row + "Bar.Value", share(contents.amount(), contents.capacity()));
    }

    private static Readout.Mode other(Readout.Mode mode) {
        return mode == Readout.Mode.TO_SHAFT ? Readout.Mode.TO_CABLE : Readout.Mode.TO_SHAFT;
    }

    private static Message tier(Readout now) {
        if (now.nextPrice().isEmpty()) {
            return Message.translation("technicalcore.ui.tier").param("tier", now.tier());
        }
        Message price = Message.raw("");
        String between = "";
        for (var part : now.nextPrice().entrySet()) {
            price.insert(between + part.getValue() + " ").insert(name(part.getKey()));
            between = ", ";
        }
        return Message.translation("technicalcore.ui.raiseTier")
                .param("tier", now.tier() + 1)
                .param("price", price);
    }

    private static void drawWiring(UICommandBuilder commands, Wiring wiring) {
        commands.set("#Signal.Visible", wiring != null);
        if (wiring == null) {
            return;
        }
        commands.set(
                "#Run.TextSpans",
                Message.translation(
                        switch (wiring.run()) {
                            case ALWAYS -> "technicalcore.ui.runAlways";
                            case WITH_SIGNAL -> "technicalcore.ui.runWithSignal";
                            case WITHOUT_SIGNAL -> "technicalcore.ui.runWithoutSignal";
                            case NEVER -> "technicalcore.ui.runNever";
                        }));
    }

    private Message sourceLabel(BlockKind kind, Wiring wiring, Visitor visitor) {
        if (kind.tuned()) {
            boolean receives = kind == BlockKind.RECEIVER;
            var sending = subject.actions().sendingFrequency(visitor);
            return sending.isFailure() || sending.value().isEmpty()
                    ? Message.translation(receives ? "technicalcore.ui.receivesNone" : "technicalcore.ui.sendsNone")
                    : Message.translation(receives ? "technicalcore.ui.receivesFrom" : "technicalcore.ui.sendsOn")
                            .param(
                                    "frequency",
                                    frequencyName(
                                            sending.value(), visitor.player().value()));
        }
        if (wiring == null) {
            return null;
        }
        if (wiring.source() != null) {
            return Message.translation("technicalcore.ui.source").param("place", place(wiring.source()));
        }
        return wiring.frequency() == null
                ? Message.translation("technicalcore.ui.noSource")
                : frequencyName(wiring.frequency(), visitor.player().value());
    }

    static void drawSource(UICommandBuilder commands, boolean sender, Message source) {
        commands.set("#SendFrequency.Visible", sender);
        if (source != null) {
            commands.set(sender ? "#SendFrequency.TextSpans" : "#Source.TextSpans", source);
        }
    }

    Message frequencyName(String id, UUID viewer) {
        return frequencies
                .find(id)
                .map(frequency ->
                        frequency.isPublic() || frequency.owner().value().equals(viewer)
                                ? Message.translation("technicalcore.ui.sourceFrequency")
                                        .param("name", frequency.name())
                                : Message.translation("technicalcore.ui.privateFrequency"))
                .orElseGet(() -> Message.translation("technicalcore.ui.unavailableFrequency"));
    }

    private void drawChoices(UICommandBuilder commands, UIEventBuilder events, Visitor visitor) {
        commands.clear("#Choices");
        commands.set("#Choices.Visible", choices != null);
        if (choices == null) {
            return;
        }
        boolean sender = shown.readout().kind().tuned();
        choice(
                commands,
                events,
                0,
                Message.translation(sender ? "technicalcore.ui.pickNoFrequency" : "technicalcore.ui.pickNone"),
                "");
        int row = 1;
        BlockPos linkedAt = null;
        String linkedTo = null;
        if (sender) {
            var sending = subject.actions().sendingFrequency(visitor);
            linkedTo = sending.isSuccess() ? sending.value() : null;
        } else if (shown.wiring() != null) {
            linkedTo = shown.wiring().frequency();
            BlockPos offset = shown.wiring().source();
            BlockPos here = subject.pos();
            linkedAt = offset == null
                    ? null
                    : new BlockPos(here.x() + offset.x(), here.y() + offset.y(), here.z() + offset.z());
        }
        Listed listed = listed(choices, linkedAt, linkedTo);
        for (SwitchChoice each : listed.shown()) {
            if (each.isFrequency()) {
                choice(
                        commands,
                        events,
                        row++,
                        Message.translation("technicalcore.ui.sourceFrequency").param("name", each.type()),
                        each.frequency());
                continue;
            }
            BlockPos at = each.at();
            BlockPos here = subject.pos();
            var section = BlockContainer.section(subject.grid(), at);
            BlockType type =
                    section == null ? null : BlockType.getAssetMap().getAsset(section.get(at.x(), at.y(), at.z()));
            Item item = type == null ? null : type.getItem();
            Message text = Message.raw("")
                    .insert(item == null ? name(each.type()) : item.getTranslationMessage())
                    .insert(", ")
                    .insert(place(new BlockPos(at.x() - here.x(), at.y() - here.y(), at.z() - here.z())));
            choice(commands, events, row++, text, at.x() + " " + at.y() + " " + at.z());
        }
        row = hidden(commands, row, "technicalcore.ui.moreSwitches", listed.hiddenSwitches());
        hidden(commands, row, "technicalcore.ui.moreFrequencies", listed.hiddenFrequencies());
        if (choices.isEmpty()) {
            commands.append("#Choices", UPGRADE_LAYOUT);
            commands.set(
                    "#Choices[1].TextSpans",
                    Message.translation(sender ? "technicalcore.ui.noFrequency" : "technicalcore.ui.noSwitch"));
            commands.set("#Choices[1].Disabled", true);
        }
    }

    static int hidden(UICommandBuilder commands, int row, String key, int count) {
        if (count == 0) {
            return row;
        }
        String line = "#Choices[" + row + "]";
        commands.append("#Choices", UPGRADE_LAYOUT);
        commands.set(line + ".TextSpans", Message.translation(key).param("count", count));
        commands.set(line + ".Disabled", true);
        return row + 1;
    }

    record Listed(List<SwitchChoice> shown, int hiddenSwitches, int hiddenFrequencies) {}

    /** The first of each kind, and the current link wherever it stands, so one kind never pushes out the other. */
    static Listed listed(List<SwitchChoice> all, BlockPos linkedAt, String linkedTo) {
        List<SwitchChoice> shown = new ArrayList<>();
        int switches = 0;
        int frequencies = 0;
        int hiddenSwitches = 0;
        int hiddenFrequencies = 0;
        for (SwitchChoice each : all) {
            boolean frequency = each.isFrequency();
            boolean linked =
                    frequency ? each.frequency().equals(linkedTo) : each.at().equals(linkedAt);
            if ((frequency ? frequencies++ : switches++) < MOST_SWITCHES || linked) {
                shown.add(each);
            } else if (frequency) {
                hiddenFrequencies++;
            } else {
                hiddenSwitches++;
            }
        }
        return new Listed(shown, hiddenSwitches, hiddenFrequencies);
    }

    static Result<Void> trust(
            MachineActions<ItemStack> actions, Visitor visitor, PlayerNames names, String action, String value) {
        PlayerId player;
        try {
            player = PlayerId.of(UUID.fromString(String.valueOf(value)));
        } catch (IllegalArgumentException notSentByThisPage) {
            return Result.success();
        }
        return action.equals("Trust") ? actions.trust(visitor, player, names) : actions.untrust(visitor, player);
    }

    /** @param rows null while the list is closed */
    static void drawPeople(UICommandBuilder commands, UIEventBuilder events, List<TrustList.Row> rows) {
        commands.clear("#People");
        commands.set("#People.Visible", rows != null);
        if (rows == null) {
            return;
        }
        for (int i = 0; i < rows.size(); i++) {
            TrustList.Row row = rows.get(i);
            String button = "#People[" + i + "]";
            commands.append("#People", UPGRADE_LAYOUT);
            commands.set(
                    button + ".TextSpans",
                    Message.translation(row.trusted() ? "technicalcore.ui.trustRemove" : "technicalcore.ui.trustAdd")
                            .param("name", row.name()));
            click(
                    events,
                    button,
                    row.trusted() ? "Untrust" : "Trust",
                    row.player().toString());
        }
        if (rows.isEmpty()) {
            commands.append("#People", UPGRADE_LAYOUT);
            commands.set("#People[0].TextSpans", Message.translation("technicalcore.ui.trustNobody"));
            commands.set("#People[0].Disabled", true);
        }
    }

    private static void choice(UICommandBuilder commands, UIEventBuilder events, int row, Message text, String value) {
        String button = "#Choices[" + row + "]";
        commands.append("#Choices", UPGRADE_LAYOUT);
        commands.set(button + ".TextSpans", text);
        click(events, button, "Pick", value);
    }

    /** Where a block is from the machine by the compass, such as "3 north, 1 up". North is towards -z. */
    static Message place(BlockPos offset) {
        Message place = Message.raw("");
        String between = "";
        for (Message part : new Message[] {
            part(offset.z(), "technicalcore.ui.south", "technicalcore.ui.north"),
            part(offset.x(), "technicalcore.ui.east", "technicalcore.ui.west"),
            part(offset.y(), "technicalcore.structure.up", "technicalcore.structure.down")
        }) {
            if (part != null) {
                place.insert(between).insert(part);
                between = ", ";
            }
        }
        return place;
    }

    private static Message part(int blocks, String positive, String negative) {
        return blocks == 0
                ? null
                : Message.translation(blocks < 0 ? negative : positive).param("count", Math.abs(blocks));
    }

    private static Run next(Run run) {
        return Run.values()[(run.ordinal() + 1) % Run.values().length];
    }

    /** @return null for "no switch", and for a value this page did not send */
    private static BlockPos position(String value) {
        String[] parts = value == null ? new String[0] : value.split(" ");
        try {
            return parts.length == 3
                    ? new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]))
                    : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static void drawUpgrades(
            UICommandBuilder commands, UIEventBuilder events, Readout now, Function<String, Message> name) {
        commands.clear("#Upgrades");
        for (int i = 0; i < now.upgradeSlots(); i++) {
            String button = "#Upgrades[" + i + "]";
            commands.append("#Upgrades", UPGRADE_LAYOUT);
            if (i < now.upgrades().size()) {
                commands.set(
                        button + ".TextSpans",
                        Message.translation("technicalcore.ui.removeUpgrade")
                                .param("item", name.apply(now.upgrades().get(i))));
                click(events, button, "RemoveUpgrade", Integer.toString(i));
            } else {
                commands.set(button + ".TextSpans", Message.translation("technicalcore.ui.addUpgrade"));
                click(events, button, "AddUpgrade", "");
            }
        }
    }

    private static void click(UIEventBuilder events, String button, String action, String value) {
        events.addEventBinding(
                CustomUIEventBindingType.Activating,
                button,
                EventData.of("Action", action).append("Value", value),
                false);
    }

    private Message lacked(Readout.Missing missing) {
        if (missing.content() != null) {
            // The same name the tank lines of this page give it.
            return content(missing.content().content());
        }
        // A group of items has no name of its own in the game, so its id is shown.
        return missing.item().by() == ItemMatch.By.ITEM
                ? name(missing.item().name())
                : Message.raw(missing.item().name().replace('_', ' '));
    }

    private static Message name(String itemId) {
        Item item = Item.getAssetMap().getAsset(itemId);
        return item == null ? Message.raw(itemId) : item.getTranslationMessage();
    }

    private static float share(long part, long whole) {
        return whole <= 0 ? 0 : (float) Math.min(1, (double) part / whole);
    }

    private static int number(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** An empty slot is null. */
    private static List<ItemStack> stacks(ItemContainer container) {
        List<ItemStack> stacks = new ArrayList<>();
        for (short slot = 0; slot < container.getCapacity(); slot++) {
            ItemStack stack = container.getItemStack(slot);
            stacks.add(ItemStack.isEmpty(stack) ? null : stack);
        }
        return stacks;
    }

    private static ItemGridSlot[] grid(List<ItemStack> stacks) {
        return stacks.stream()
                .map(stack -> {
                    ItemGridSlot slot = stack == null ? new ItemGridSlot() : new ItemGridSlot(stack);
                    slot.setActivatable(true);
                    return slot;
                })
                .toArray(ItemGridSlot[]::new);
    }

    private HytalePurse purse(Ref<EntityStore> ref, Store<EntityStore> store) {
        return new HytalePurse(store, ref, items);
    }

    private Visitor visitor(Ref<EntityStore> ref, Store<EntityStore> store) {
        return visitor(playerRef, ref, store, subject.pos(), admins);
    }

    /** @return the player as they are now, for the checks of {@link MachineActions} */
    static Visitor visitor(
            PlayerRef playerRef,
            Ref<EntityStore> ref,
            Store<EntityStore> store,
            BlockPos pos,
            Predicate<PlayerId> admins) {
        PlayerId player = PlayerId.of(playerRef.getUuid());
        var transform = store.getComponent(ref, TransformComponent.getComponentType());
        double distance = transform == null
                ? Double.MAX_VALUE
                : Math.sqrt(transform.getPosition().distanceSquared(pos.x() + 0.5, pos.y() + 0.5, pos.z() + 0.5));
        return new Visitor(player, admins.test(player), distance, REACH);
    }

    /** What the client sends. Every value can be missing or wrong. */
    static final class Event {

        static final BuilderCodec<Event> CODEC = BuilderCodec.builder(Event.class, Event::new)
                .append(new KeyedCodec<>("Action", Codec.STRING), (e, v) -> e.action = v, e -> e.action)
                .add()
                .append(new KeyedCodec<>("Value", Codec.STRING), (e, v) -> e.value = v, e -> e.value)
                .add()
                .append(new KeyedCodec<>("@Low", Codec.STRING), (e, v) -> e.low = v, e -> e.low)
                .add()
                .append(new KeyedCodec<>("@High", Codec.STRING), (e, v) -> e.high = v, e -> e.high)
                .add()
                .append(new KeyedCodec<>("SlotIndex", Codec.INTEGER), (e, v) -> e.slot = v, e -> e.slot)
                .add()
                .append(
                        new KeyedCodec<>("SourceInventorySectionId", Codec.INTEGER),
                        (e, v) -> e.sourceSection = v,
                        e -> e.sourceSection)
                .add()
                .append(new KeyedCodec<>("SourceSlotId", Codec.INTEGER), (e, v) -> e.sourceSlot = v, e -> e.sourceSlot)
                .add()
                .append(
                        new KeyedCodec<>("DragSourceInventorySectionId", Codec.INTEGER),
                        (e, v) -> e.dragSection = v,
                        e -> e.dragSection)
                .add()
                .append(new KeyedCodec<>("DragSourceSlotId", Codec.INTEGER), (e, v) -> e.dragSlot = v, e -> e.dragSlot)
                .add()
                .build();

        private String action;
        private String value;
        private String low;
        private String high;
        private Integer slot;
        private Integer sourceSection;
        private Integer sourceSlot;
        private Integer dragSection;
        private Integer dragSlot;
    }
}
