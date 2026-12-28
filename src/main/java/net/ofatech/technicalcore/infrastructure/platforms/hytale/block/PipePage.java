package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.codec.Codec;
import com.hypixel.hytale.codec.KeyedCodec;
import com.hypixel.hytale.codec.builder.BuilderCodec;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.packets.interface_.CustomPageLifetime;
import com.hypixel.hytale.protocol.packets.interface_.CustomUIEventBindingType;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.entity.entities.Player;
import com.hypixel.hytale.server.core.entity.entities.player.pages.InteractiveCustomUIPage;
import com.hypixel.hytale.server.core.inventory.InventoryComponent;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.ui.ItemGridSlot;
import com.hypixel.hytale.server.core.ui.builder.EventData;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import net.ofatech.technicalcore.api.TechnicalCoreApi;
import net.ofatech.technicalcore.application.machine.MachineActions;
import net.ofatech.technicalcore.application.machine.MachineActions.Visitor;
import net.ofatech.technicalcore.application.machine.PlayerNames;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.Contents;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.FaceMode;
import net.ofatech.technicalcore.domain.pipe.Filter;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.pipe.PipeGrid.Waiting;
import net.ofatech.technicalcore.domain.pipe.Spread;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.domain.result.Result;
import net.ofatech.technicalcore.infrastructure.platforms.hytale.mapping.Messages;

/** The screen of a pipe: what each face does and what may pass it. {@link MachineActions} checks every click. */
final class PipePage extends InteractiveCustomUIPage<PipePage.Event> implements WorldBlocks.Viewer {

    /** The block asset files name the page with this. */
    static final String ID = "TechnicalCore_Pipe";

    private static final String LAYOUT = "Pages/TechnicalCore/Pipe.ui";
    private static final String ROW_LAYOUT = "Pages/TechnicalCore/PipeRow.ui";
    private static final String WAIT_LAYOUT = "Pages/TechnicalCore/PipeWait.ui";

    private final MachineActions<ItemStack> actions;
    private final ChunkGrid grid;
    private final BlockPos pos;
    private final Predicate<PlayerId> admins;
    private final Log log;
    /** What the player sees now. */
    private Readout shown;
    /** The filter entry being edited, or null for none. */
    private Face chosenFace;

    private String chosen;
    /** What the amount field was last given, so a refresh leaves what the player types. */
    private String typed;
    /** What the set amount field was last given, so a refresh leaves what the player types. */
    private String typedSet;

    private final PlayerNames names;
    private boolean listing;
    private List<Waiting> waits = List.of();

    PipePage(
            PlayerRef player,
            MachineActions<ItemStack> actions,
            ChunkGrid grid,
            BlockPos pos,
            Predicate<PlayerId> admins,
            PlayerNames names,
            Log log) {
        super(player, CustomPageLifetime.CanDismiss, Event.CODEC);
        this.actions = actions;
        this.grid = grid;
        this.pos = pos;
        this.admins = admins;
        this.names = names;
        this.log = log;
    }

    /** @return whether the player may see the pipe now */
    Result<Readout> view(Ref<EntityStore> ref, Store<EntityStore> store) {
        return actions.view(visitor(ref, store));
    }

    @Override
    public void build(
            Ref<EntityStore> ref, UICommandBuilder commands, UIEventBuilder events, Store<EntityStore> store) {
        commands.append(LAYOUT);
        bindButtons(events);
        view(ref, store).onSuccess(readout -> {
            draw(commands, events, readout);
            drawWaits(
                    commands, Stream.of(Face.values()).map(actions::pipeWaiting).toList());
            drawPeople(commands, events, visitor(ref, store));
        });
    }

    static void bindButtons(UIEventBuilder events) {
        events.addEventBinding(
                CustomUIEventBindingType.Activating, "#Private", EventData.of("Action", "Private"), false);
        events.addEventBinding(
                CustomUIEventBindingType.Activating, "#Trusted", EventData.of("Action", "Trusted"), false);
        for (String action : new String[] {"EntryKind", "EntryRemove"}) {
            events.addEventBinding(
                    CustomUIEventBindingType.Activating, "#" + action, EventData.of("Action", action), false);
        }
        events.addEventBinding(
                CustomUIEventBindingType.Activating,
                "#SetAmount",
                EventData.of("Action", "SetAmount").append("@Amount", "#Amount.Value"),
                false);
        events.addEventBinding(
                CustomUIEventBindingType.Activating,
                "#SetAmountApply",
                EventData.of("Action", "SetSetAmount").append("@Amount", "#SetAmountField.Value"),
                false);
    }

    /** For tests: what the player sees, without a screen to draw it on. */
    void shows(Readout readout) {
        shown = readout;
    }

    @Override
    public BlockPos pos() {
        return pos;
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
        return player != null && player.getPageManager().getCustomPage() == this && show(ref, store, null);
    }

    @Override
    public void handleDataEvent(Ref<EntityStore> ref, Store<EntityStore> store, Event event) {
        try {
            Result<Void> done = dispatch(
                    event,
                    visitor(ref, store),
                    () -> UseQuestion.mayUse(grid, pos, ref, store),
                    asked -> UseQuestion.mayUse(grid, pos.next(asked), ref, store),
                    () -> {
                        ItemStack held = InventoryComponent.getItemInHand(store, ref);
                        return ItemStack.isEmpty(held) ? null : held.getItemId();
                    },
                    Buckets::liquidIn);
            show(ref, store, done.isFailure() ? Messages.error(done.error()) : Message.raw(""));
        } catch (RuntimeException e) {
            log.error("The screen of the pipe at " + pos + " failed", e);
            close();
        }
    }

    private static final Set<String> LOOKING = Set.of("Trusted", "Select");

    Result<Void> dispatch(
            Event event,
            Visitor visitor,
            BooleanSupplier mayUsePipe,
            Predicate<Face> mayUse,
            Supplier<String> held,
            UnaryOperator<String> liquidIn) {
        // Land may have been claimed since the screen opened. Looking stays allowed.
        if (event.action != null && !LOOKING.contains(event.action) && !mayUsePipe.getAsBoolean()) {
            return Result.failure(BlockCalls.BLOCK_USE);
        }
        return act(event, visitor, mayUse, held, liquidIn);
    }

    Result<Void> act(
            Event event,
            Visitor visitor,
            Predicate<Face> mayUse,
            Supplier<String> held,
            UnaryOperator<String> liquidIn) {
        if (event.action == null || shown == null) {
            return Result.success();
        }
        if (event.action.equals("Private")) {
            return actions.setPrivate(visitor, !shown.access().closed());
        }
        if (event.action.equals("Trusted")) {
            var rows = actions.trustList(visitor, names);
            listing = !listing && rows.isSuccess();
            return rows.map(list -> null);
        }
        if (event.action.equals("Trust") || event.action.equals("Untrust")) {
            return MachinePage.trust(actions, visitor, names, event.action, event.value);
        }
        if (event.action.equals("Select")) {
            select(event);
            return Result.success();
        }
        Face face = FilterEdit.forEntry(event.action) ? chosenFace : face(event.face);
        if (face == null) {
            return Result.success();
        }
        PipeFace seen = shown.pipe().getOrDefault(face, PipeFace.CONNECT);
        if (FilterEdit.gone(event.action, seen.filter(), chosen)) {
            return Result.success();
        }
        return changed(seen, event, held, liquidIn).flatMap(setting -> {
            Result<Void> done = actions.setPipeFace(visitor, face, setting, mayUse);
            if (done.isSuccess() && event.action.equals("EntryKind")) {
                // The same place in the filter holds the new choice.
                chosen = FilterEdit.following(seen.filter(), setting.filter(), chosen);
            }
            return done;
        });
    }

    private void select(Event event) {
        Face face = face(event.face);
        if (face == null) {
            return;
        }
        String entry = FilterEdit.entryAt(
                shown.pipe().getOrDefault(face, PipeFace.CONNECT).filter(), event.slot);
        if (entry == null) {
            return;
        }
        chosenFace = face;
        chosen = entry;
        typed = null;
        typedSet = null;
    }

    private static Face face(String name) {
        for (Face face : Face.values()) {
            if (face.name().equals(name)) {
                return face;
            }
        }
        return null;
    }

    private static List<String> choices(Filter filter, String entry) {
        // A content has no tags; a tag entry offers those of the item it was chosen from.
        String source = filter.kind(entry).isPresent() || entry.contains(":")
                ? null
                : entry.startsWith("#") ? filter.source(entry).orElse(null) : entry;
        if (source == null) {
            return List.of();
        }
        var item = new ItemStack(source, 1).getItem();
        var data = item.getData();
        var types = item.getResourceTypes();
        return FilterEdit.choices(
                source,
                data == null ? Map.of() : data.getRawTags(),
                types == null
                        ? List.of()
                        : Stream.of(types).map(type -> type.id).toList());
    }

    private static long perUnit(Filter filter, String entry) {
        return FilterEdit.perUnit(filter, entry, PipePage::kind);
    }

    private static Optional<ContentKind> kind(String id) {
        return TechnicalCoreApi.get().contentKinds().find(id);
    }

    private Result<PipeFace> changed(
            PipeFace seen, Event event, Supplier<String> held, UnaryOperator<String> liquidIn) {
        return FilterEdit.changed(
                seen,
                event.action,
                chosen,
                event.slot,
                event.amount,
                held,
                liquidIn,
                () -> choices(seen.filter(), chosen),
                PipePage::kind);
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
        List<Waiting> waiting =
                Stream.of(Face.values()).map(actions::pipeWaiting).toList();
        boolean changed = !now.value().equals(shown);
        if (changed) {
            draw(commands, events, now.value());
        }
        boolean waitsChanged = !waiting.equals(waits);
        if (waitsChanged) {
            drawWaits(commands, waiting);
        }
        if (info != null || changed) {
            drawPeople(commands, events, visitor(ref, store));
        }
        if (info != null) {
            drawEntry(commands);
            commands.set("#Info.TextSpans", info);
        }
        if (info != null || changed || waitsChanged) {
            sendUpdate(commands, events, false);
        }
        return true;
    }

    private void draw(UICommandBuilder commands, UIEventBuilder events, Readout now) {
        shown = now;
        commands.set("#State.TextSpans", Message.translation("technicalcore.state." + now.state()));
        commands.set(
                "#Private.TextSpans",
                Message.translation(
                        now.access().closed() ? "technicalcore.ui.makePublic" : "technicalcore.ui.makePrivate"));
        commands.clear("#Faces");
        for (Face face : Face.values()) {
            commands.append("#Faces", ROW_LAYOUT);
            drawFace(
                    commands,
                    events,
                    "#Faces[" + face.ordinal() + "]",
                    face,
                    now.pipe().getOrDefault(face, PipeFace.CONNECT));
        }
        drawEntry(commands);
    }

    private void drawWaits(UICommandBuilder commands, List<Waiting> waiting) {
        waits = waiting;
        commands.clear("#Waits");
        int row = 0;
        for (Face face : Face.values()) {
            Waiting why = waiting.get(face.ordinal());
            if (why != Waiting.NONE) {
                commands.append("#Waits", WAIT_LAYOUT);
                commands.set(
                        "#Waits[" + row++ + "].TextSpans",
                        Message.translation("technicalcore.ui.pipeWaits")
                                .param("face", Message.translation("technicalcore.ui.face." + face))
                                .param("reason", waitingLine(why)));
            }
        }
    }

    private void drawPeople(UICommandBuilder commands, UIEventBuilder events, Visitor visitor) {
        var rows = listing ? actions.trustList(visitor, names) : null;
        listing = rows != null && rows.isSuccess();
        MachinePage.drawPeople(commands, events, listing ? rows.value() : null);
        // The list takes the place of the faces, so that the page does not grow past the screen.
        commands.set("#Faces.Visible", !listing);
        commands.set("#Trusted.Visible", shown.access().closed());
        if (listing) {
            commands.set("#Entry.Visible", false);
            commands.set("#SetLine.Visible", false);
        }
    }

    private void drawEntry(UICommandBuilder commands) {
        PipeFace setting = chosenFace == null ? null : shown.pipe().getOrDefault(chosenFace, PipeFace.CONNECT);
        boolean open = FilterEdit.entryOpen(setting, chosen);
        commands.set("#Entry.Visible", open);
        commands.set("#SetLine.Visible", open && setApplies(setting, chosen));
        if (!open) {
            chosenFace = null;
            return;
        }
        boolean counts = !setting.filter().allBut();
        boolean settable = setApplies(setting, chosen);
        commands.set(
                "#EntryName.TextSpans",
                Message.translation("technicalcore.ui.entry")
                        .param("face", Message.translation("technicalcore.ui.face." + chosenFace))
                        .param("entry", chosen));
        commands.set("#EntryKind.Visible", choices(setting.filter(), chosen).size() > 1);
        commands.set("#AmountLine.Visible", counts);
        commands.set(
                "#AmountHelp.TextSpans",
                Message.translation(
                        setting.mode() == FaceMode.PUSH
                                ? "technicalcore.ui.amountPush"
                                : "technicalcore.ui.amountPull"));
        String amount = Contents.shown(setting.filter().amount(chosen), perUnit(setting.filter(), chosen));
        if (!amount.equals(typed)) {
            typed = amount;
            commands.set("#Amount.Value", amount);
        }
        if (settable) {
            String setAmount = Contents.shown(setting.filter().setAmount(chosen), perUnit(setting.filter(), chosen));
            if (!setAmount.equals(typedSet)) {
                typedSet = setAmount;
                commands.set("#SetAmountField.Value", setAmount);
            }
        }
    }

    private boolean setApplies(PipeFace setting, String entry) {
        return setting != null
                && setting.mode() == FaceMode.PULL
                && !setting.filter().allBut()
                && setting.filter().kind(entry).isEmpty();
    }

    private Message waitingLine(Waiting waiting) {
        return switch (waiting) {
            case SHORT -> Message.translation("technicalcore.ui.pipeWaitsShort");
            case NO_ROOM -> Message.translation("technicalcore.ui.pipeWaitsNoRoom");
            case REFUSED -> Message.translation("technicalcore.ui.pipeWaitsRefused");
            case RESTING -> Message.translation("technicalcore.ui.pipeWaitsResting");
            case NONE -> Message.raw("");
        };
    }

    static void drawFace(UICommandBuilder commands, UIEventBuilder events, String row, Face face, PipeFace setting) {
        Filter filter = setting.filter();
        boolean filters = FilterEdit.filters(setting);
        commands.set(
                row + " #Mode.TextSpans",
                Message.translation(text(setting.mode()))
                        .param("face", Message.translation("technicalcore.ui.face." + face)));
        click(events, CustomUIEventBindingType.Activating, row + " #Mode", "Mode", face);
        commands.set(row + " #AddHeld.Visible", filters);
        click(events, CustomUIEventBindingType.Activating, row + " #AddHeld", "AddHeld", face);
        // Without items the switch would change nothing.
        commands.set(row + " #AllBut.Visible", FilterEdit.hasEntries(setting));
        commands.set(
                row + " #AllBut.TextSpans",
                Message.translation(filter.allBut() ? "technicalcore.ui.allBut" : "technicalcore.ui.onlyThese"));
        click(events, CustomUIEventBindingType.Activating, row + " #AllBut", "AllBut", face);
        commands.set(row + " #Priority.Visible", setting.mode() == FaceMode.PUSH);
        commands.set(
                row + " #Level.TextSpans",
                Message.translation("technicalcore.ui.priority").param("level", setting.priority()));
        click(events, CustomUIEventBindingType.Activating, row + " #Down", "Down", face);
        click(events, CustomUIEventBindingType.Activating, row + " #Up", "Up", face);
        commands.set(row + " #Spread.Visible", setting.mode() == FaceMode.PULL);
        commands.set(row + " #Spread.TextSpans", Message.translation(text(setting.spread())));
        click(events, CustomUIEventBindingType.Activating, row + " #Spread", "Spread", face);
        commands.set(row + " #Filter.Visible", FilterEdit.hasEntries(setting));
        commands.set(
                row + " #Filter.Slots",
                filter.ids().stream()
                        .map(id -> {
                            ItemGridSlot slot =
                                    new ItemGridSlot(new ItemStack(FilterEdit.shownAs(id, Buckets.all()), 1));
                            slot.setActivatable(true);
                            String label = FilterEdit.label(id, filter.amount(id), perUnit(filter, id));
                            if (label != null) {
                                slot.setName(label);
                            }
                            return slot;
                        })
                        .toArray(ItemGridSlot[]::new));
        click(events, CustomUIEventBindingType.SlotClicking, row + " #Filter", "Select", face);
        click(events, CustomUIEventBindingType.SlotDoubleClicking, row + " #Filter", "Remove", face);
    }

    private static String text(FaceMode mode) {
        return switch (mode) {
            case CONNECT -> "technicalcore.ui.pipeConnects";
            case PULL -> "technicalcore.ui.pipePulls";
            case PUSH -> "technicalcore.ui.pipePushes";
            case CLOSED -> "technicalcore.ui.pipeClosed";
        };
    }

    private static String text(Spread spread) {
        return switch (spread) {
            case ROUND_ROBIN -> "technicalcore.ui.spreadInTurn";
            case NEAREST -> "technicalcore.ui.spreadNearest";
            case FURTHEST -> "technicalcore.ui.spreadFurthest";
        };
    }

    private static void click(
            UIEventBuilder events, CustomUIEventBindingType type, String element, String action, Face face) {
        events.addEventBinding(type, element, EventData.of("Action", action).append("Face", face.name()), false);
    }

    private Visitor visitor(Ref<EntityStore> ref, Store<EntityStore> store) {
        return MachinePage.visitor(playerRef, ref, store, pos, admins);
    }

    /** What the client sends. Every value can be missing or wrong. */
    static final class Event {

        static final BuilderCodec<Event> CODEC = BuilderCodec.builder(Event.class, Event::new)
                .append(new KeyedCodec<>("Action", Codec.STRING), (e, v) -> e.action = v, e -> e.action)
                .add()
                .append(new KeyedCodec<>("Value", Codec.STRING), (e, v) -> e.value = v, e -> e.value)
                .add()
                .append(new KeyedCodec<>("Face", Codec.STRING), (e, v) -> e.face = v, e -> e.face)
                .add()
                .append(new KeyedCodec<>("SlotIndex", Codec.INTEGER), (e, v) -> e.slot = v, e -> e.slot)
                .add()
                .append(new KeyedCodec<>("@Amount", Codec.STRING), (e, v) -> e.amount = v, e -> e.amount)
                .add()
                .build();

        private String action;
        private String face;
        private String value;
        private Integer slot;
        private String amount;
    }
}
