package net.ofatech.technicalcore.domain.pipe;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import com.google.gson.ToNumberPolicy;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.save.SavedData;
import org.junit.jupiter.api.Test;

class PipeSaveTest {

    private static final Access PRIVATE = new Access(PlayerId.of(new UUID(1, 2)), true);

    @Test
    void keepsOwnerModesAndFilters() {
        var pipe = new MachineBlock<>(
                "test:pipe",
                PRIVATE,
                new PipeSave(Map.of(
                        Face.UP, PipeFace.of(FaceMode.PULL, Filter.of(List.of("ore", "coal"), true)),
                        Face.DOWN, PipeFace.of(FaceMode.PUSH, Filter.of(List.of("bar"), false)),
                        Face.EAST, PipeFace.of(FaceMode.CLOSED, Filter.NONE))));

        assertThat(PipeSave.FORMAT.read(PipeSave.FORMAT.write(pipe)).value().value())
                .isEqualTo(pipe);
    }

    @Test
    void keepsPrioritiesSpreadsAmountsAndEntriesOfModsThatAreGone() {
        Filter filter = Filter.of(List.of("gone:ore", "#Gone=Tag"), false)
                .withAmount("#Gone=Tag", 7)
                .withSource("#Gone=Tag", "gone:item")
                .withKind("gone:ore", "gone:kind");
        var pipe = new MachineBlock<>(
                "test:pipe",
                PRIVATE,
                new PipeSave(Map.of(
                        Face.UP, PipeFace.of(FaceMode.PULL, filter).withSpread(Spread.FURTHEST),
                        Face.DOWN,
                                PipeFace.of(FaceMode.PUSH, filter.withAllBut(true))
                                        .withPriority(-4))));

        SavedData saved = PipeSave.FORMAT.write(pipe);

        // Version 3 adds set amounts beside the leave amounts, so an older jar refuses it instead of dropping them.
        assertThat(saved.version()).isEqualTo(3);
        assertThat(PipeSave.FORMAT.read(saved).value().value()).isEqualTo(pipe);
    }

    @Test
    void thePipeExampleFromBeforeFullSetsLoadsWithTheSetsOffAndItsLeaveAmounts() throws IOException {
        // The technicalcore:pipe entry of saves/blocks.json at commit b2bf039, copied from git.
        var example = JsonParser.parseString(
                        Files.readString(Path.of("src/test/resources/saves/pipe-before-full-sets.json")))
                .getAsJsonObject();
        Map<String, Object> values = new GsonBuilder()
                .setObjectToNumberStrategy(ToNumberPolicy.LONG_OR_DOUBLE)
                .create()
                .fromJson(example.get("values"), new TypeToken<Map<String, Object>>() {}.getType());

        var read = PipeSave.FORMAT.read(new SavedData(example.get("version").getAsInt(), values));

        Filter up = read.value().value().data().face(Face.UP).filter();
        assertThat(example.get("version").getAsInt()).isEqualTo(2);
        assertThat(up.amount("ore")).isEqualTo(13);
        assertThat(up.ids())
                .isNotEmpty()
                .allSatisfy(id -> assertThat(up.setAmount(id)).isZero());
    }

    @Test
    void keepsSetAmounts() {
        var pipe = new MachineBlock<>(
                "test:pipe",
                PRIVATE,
                new PipeSave(Map.of(
                        Face.UP,
                                PipeFace.of(
                                        FaceMode.PULL,
                                        Filter.of(List.of("ore", "coal"), false)
                                                .withSetAmount("ore", 5)
                                                .withSetAmount("coal", 7)),
                        Face.DOWN,
                                PipeFace.of(
                                        FaceMode.PUSH,
                                        Filter.of(List.of("bar"), false).withSetAmount("bar", 3)))));

        assertThat(PipeSave.FORMAT.read(PipeSave.FORMAT.write(pipe)).value().value())
                .isEqualTo(pipe);
    }

    @Test
    void twoFacesKeepTheirOwnSetAmounts() {
        var pipe = new MachineBlock<>(
                "test:pipe",
                PRIVATE,
                new PipeSave(Map.of(
                        Face.UP,
                                PipeFace.of(
                                        FaceMode.PULL,
                                        Filter.of(List.of("ore"), false).withSetAmount("ore", 5)),
                        Face.DOWN,
                                PipeFace.of(
                                        FaceMode.PULL,
                                        Filter.of(List.of("coal"), false).withSetAmount("coal", 7)))));

        PipeSave saved = PipeSave.FORMAT
                .read(PipeSave.FORMAT.write(pipe))
                .value()
                .value()
                .data();

        assertThat(saved.face(Face.UP).filter().setAmount("ore")).isEqualTo(5);
        assertThat(saved.face(Face.DOWN).filter().setAmount("coal")).isEqualTo(7);
        assertThat(saved.face(Face.UP).filter().setAmount("coal")).isZero();
        assertThat(saved.face(Face.DOWN).filter().setAmount("ore")).isZero();
    }

    @Test
    void aSaveMissingSetAmountsIsBrokenAndNotLoadedWithTheSetsOff() {
        Map<String, Object> up = Map.of(
                "Kinds",
                List.of("", ""),
                "AllBut",
                false,
                "Spread",
                "ROUND_ROBIN",
                "Priority",
                0,
                "Mode",
                "PULL",
                "Ids",
                List.of("ore", "coal"),
                "Sources",
                List.of("", ""),
                "Amounts",
                List.of(3, 7));
        SavedData saved = new SavedData(
                3,
                Map.of(
                        "Type",
                        "test:pipe",
                        "Owner",
                        "00000000-0000-0001-0000-000000000002",
                        "Private",
                        true,
                        "Faces",
                        Map.of("UP", up)));

        assertThat(PipeSave.FORMAT.read(saved).value().isFailure()).isTrue();
    }

    @Test
    void aPipeSavedByVersion1WorksAsItDidThen() {
        // What PipeSave.FORMAT of version 1 wrote for one pulling face, printed by running it at commit 0ffca30.
        SavedData saved = new SavedData(
                1,
                Map.of(
                        "Owner",
                        "00000000-0000-0001-0000-000000000002",
                        "Type",
                        "test:pipe",
                        "Faces",
                        Map.of("UP", Map.of("Ids", List.of("ore", "coal"), "Mode", "PULL", "AllBut", true)),
                        "Private",
                        true));

        assertThat(PipeSave.FORMAT.read(saved).value().value())
                .isEqualTo(new MachineBlock<>(
                        "test:pipe",
                        PRIVATE,
                        new PipeSave(Map.of(
                                Face.UP, PipeFace.of(FaceMode.PULL, Filter.of(List.of("ore", "coal"), true))))));
    }

    @Test
    void aFaceNobodyChangedIsNotSaved() {
        var changed = new PipeSave(Map.of(Face.UP, PipeFace.CONNECT));

        assertThat(changed).isEqualTo(PipeSave.NEW);
        assertThat(changed.face(Face.UP)).isEqualTo(PipeFace.CONNECT);
    }

    @Test
    void aFilterOnAConnectingFaceIsKept() {
        PipeFace face = PipeFace.of(FaceMode.CONNECT, Filter.of(List.of("ore"), false));

        assertThat(PipeSave.NEW.with(Face.UP, face).face(Face.UP)).isEqualTo(face);
    }

    @Test
    void anUnknownModeIsRefusedSoThePipeIsKeptUntouched() {
        SavedData good = PipeSave.FORMAT.write(new MachineBlock<>("test:pipe", Access.NOBODY, PipeSave.NEW));
        Map<String, Object> values = new HashMap<>(good.values());
        values.put("Faces", Map.of("UP", Map.of("Mode", "TELEPORT", "Ids", List.of(), "AllBut", false)));

        assertThat(PipeSave.FORMAT.read(new SavedData(1, values)).value().isFailure())
                .isTrue();
    }
}
