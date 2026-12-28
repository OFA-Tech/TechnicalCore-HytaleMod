package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.FaceMode;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.bson.BsonDocument;
import org.bson.BsonInt32;
import org.bson.BsonString;
import org.junit.jupiter.api.Test;

/** Each button of the pipe screen is bound, and pressing it changes what it says. */
@SuppressWarnings({"unchecked", "rawtypes"})
class PipePageButtonsTest {

    private static final BlockPos POS = new BlockPos(0, 0, 0);
    private static final PlayerId OWNER = PlayerId.of(new UUID(1, 1));
    private static final Visitor NEAR_OWNER = new Visitor(OWNER, false, 2, 5);

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final PlacedBlocks<String> blocks =
            new PlacedBlocks<>("world", "", lists, new TextItems(), new DomainEventBus(log), log);
    private final PipePage page;
    private String held = "ore";
    private boolean mayUse = true;

    PipePageButtonsTest() {
        lists.pipes().add("test", "test:pipe", 0, () -> PipeType.carrying(ContentKind.ITEMS, 8));
        blocks.load(POS, BlockKind.PIPE, "test:pipe", null, Face.UP, new Host());
        blocks.own(POS, OWNER);
        page = new PipePage(
                null,
                (MachineActions<ItemStack>) (MachineActions) new MachineActions<>(blocks, POS),
                null,
                POS,
                player -> false,
                null,
                log);
    }

    private String press(String action, Integer slot, String amount) {
        page.shows(blocks.readout(POS).orElseThrow());
        BsonDocument sent = new BsonDocument("Action", new BsonString(action))
                .append("Face", new BsonString(Face.UP.name()))
                .append("Value", new BsonString(UUID.randomUUID().toString()));
        if (slot != null) {
            sent.append("SlotIndex", new BsonInt32(slot));
        }
        if (amount != null) {
            sent.append("@Amount", new BsonString(amount));
        }
        var done = page.act(
                PipePage.Event.CODEC.decode(sent, new ExtraInfo()),
                NEAR_OWNER,
                face -> mayUse,
                () -> held,
                item -> item);
        return done.isFailure() ? done.error().code() : "done";
    }

    private String press(String action) {
        return press(action, null, null);
    }

    private PipeFace face() {
        return blocks.readout(POS).orElseThrow().pipe().getOrDefault(Face.UP, PipeFace.CONNECT);
    }

    private void pulling() {
        while (face().mode() != FaceMode.PULL) {
            assertThat(press("Mode")).isEqualTo("done");
        }
    }

    @Test
    void landClaimedWhileTheScreenIsOpenRefusesEveryClickThatChangesSomething() {
        pulling();
        for (String action : List.of("Private", "Trust", "Untrust", "Mode")) {
            assertThat(forbidden(action)).as(action).isEqualTo("Machine.NotAllowedThere");
        }
        for (String action : List.of("Trusted", "Select")) {
            assertThat(forbidden(action)).as(action).isNotEqualTo("Machine.NotAllowedThere");
        }
    }

    private String forbidden(String action) {
        BsonDocument sent = new BsonDocument("Action", new BsonString(action)).append("Face", new BsonString("UP"));
        var done = page.dispatch(
                PipePage.Event.CODEC.decode(sent, new ExtraInfo()),
                NEAR_OWNER,
                () -> false,
                face -> true,
                () -> null,
                id -> null);
        return done.isFailure() ? done.error().code() : "done";
    }

    @Test
    void everyButtonIsBound() {
        UIEventBuilder events = new UIEventBuilder();
        PipePage.bindButtons(events);
        PipePage.drawFace(new UICommandBuilder(), events, "#Row", Face.UP, PipeFace.CONNECT);
        List<String> bound = Stream.of(events.getEvents())
                .map(binding -> binding.selector + " " + binding.data)
                .toList();
        Map.ofEntries(
                        Map.entry("#Private", "Private"),
                        Map.entry("#Trusted", "Trusted"),
                        Map.entry("#EntryKind", "EntryKind"),
                        Map.entry("#EntryRemove", "EntryRemove"),
                        Map.entry("#SetAmount", "SetAmount"),
                        Map.entry("#SetAmountApply", "SetSetAmount"),
                        Map.entry("#Row #Mode", "Mode"),
                        Map.entry("#Row #AddHeld", "AddHeld"),
                        Map.entry("#Row #AllBut", "AllBut"),
                        Map.entry("#Row #Down", "Down"),
                        Map.entry("#Row #Up", "Up"),
                        Map.entry("#Row #Spread", "Spread"))
                .forEach((selector, name) -> assertThat(bound)
                        .as(selector)
                        .anyMatch(line -> line.startsWith(selector + " ") && line.contains("\"" + name + "\"")));
        assertThat(bound)
                .anyMatch(line -> line.startsWith("#Row #Filter ") && line.contains("\"Select\""))
                .anyMatch(line -> line.startsWith("#Row #Filter ") && line.contains("\"Remove\""));
    }

    @Test
    void thePrivateAndTrustButtonsReachTheirActions() {
        assertThat(press("Trusted")).isEqualTo("Machine.NotPrivate");
        assertThat(press("Trust")).isEqualTo("Machine.NotPrivate");
        assertThat(press("Untrust")).isEqualTo("Machine.NotPrivate");
        press("Private");
        assertThat(blocks.readout(POS).orElseThrow().access().closed()).isTrue();
        press("Private");
        assertThat(blocks.readout(POS).orElseThrow().access().closed()).isFalse();
    }

    @Test
    void theModeButtonStepsTheFaceAndAsksBeforeTouchingTheBlockBeside() {
        assertThat(press("Mode")).isEqualTo("done");
        assertThat(face().mode()).isEqualTo(PipeFace.CONNECT.next().mode());
        press("Mode");
        press("Mode");
        press("Mode");
        assertThat(face().mode()).isEqualTo(PipeFace.CONNECT.mode());
        mayUse = false;
        assertThat(press("Mode")).isEqualTo("Machine.NotAllowedThere");
        assertThat(face().mode()).isEqualTo(PipeFace.CONNECT.mode());
    }

    @Test
    void thePriorityAndSpreadButtonsChangeThem() {
        press("Up");
        press("Up");
        press("Down");
        assertThat(face().priority()).isEqualTo(1);
        var spread = face().spread();
        press("Spread");
        assertThat(face().spread()).isNotEqualTo(spread);
    }

    @Test
    void theFilterButtonsAddSelectSetAndRemove() {
        pulling();
        held = null;
        assertThat(press("AddHeld")).isEqualTo("Machine.EmptyHand");
        held = "ore";
        press("AddHeld");
        assertThat(face().filter().ids()).containsExactly("ore");
        press("AllBut");
        assertThat(face().filter().allBut()).isTrue();
        press("AllBut");

        press("Select", 0, null);
        press("SetAmount", null, "5");
        assertThat(face().filter().amount("ore")).isEqualTo(5);
        press("SetSetAmount", null, "7");
        assertThat(face().filter().setAmount("ore")).isEqualTo(7);
        assertThat(press("SetSetAmount", null, "257")).isEqualTo("Machine.SetTooMuch");
        press("EntryRemove");
        assertThat(face().filter().ids()).isEmpty();

        press("AddHeld");
        press("Remove", 0, null);
        assertThat(face().filter().ids()).isEmpty();
    }
}
