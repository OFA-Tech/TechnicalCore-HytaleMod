package net.ofatech.technicalcore.domain.pipe;

import static org.assertj.core.api.Assertions.assertThat;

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
