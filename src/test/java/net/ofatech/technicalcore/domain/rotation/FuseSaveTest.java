package net.ofatech.technicalcore.domain.rotation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigInteger;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.save.SavedData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class FuseSaveTest {
    private static final PlayerId OWNER = PlayerId.of(new UUID(0, 1));
    private static final Access PRIVATE = new Access(OWNER, true, Set.of());

    @Test
    void roundTripsKeptFaceLoadAndForce() {
        FuseSave saved = new FuseSave(Face.WEST, 1_000, 2_000);
        var block = block(saved);
        SavedData written = FuseSave.FORMAT.write(block);
        assertThat(FuseSave.FORMAT.read(written).value().value()).isEqualTo(block);
        assertThat(read(written)).isEqualTo(saved);
    }

    @Test
    void newerSavesAreRefused() {
        SavedData saved = save(new FuseSave(Face.WEST, 1_000, 2_000));
        refusesSave(new SavedData(saved.version() + 1, saved.values()), "Save.Newer");
    }

    @Test
    void missingFaceIsNotAClosedFuse() {
        refusesSave(
                new SavedData(1, Map.of("Type", "test:fuse", "Private", false, "Load", 1_000L, "Force", 2_000L)),
                "Save.Broken");
    }

    @Test
    void unknownFaceIsNotAClosedFuse() {
        refusesSave(
                new SavedData(
                        1,
                        Map.of(
                                "Type",
                                "test:fuse",
                                "Private",
                                false,
                                "Kept",
                                "WRONG",
                                "Load",
                                1_000L,
                                "Force",
                                2_000L)),
                "Save.Broken");
    }

    @Test
    void missingLoadIsNotZero() {
        refusesSave(
                new SavedData(1, Map.of("Type", "test:fuse", "Private", false, "Kept", "WEST", "Force", 2_000L)),
                "Save.Broken");
    }

    @Test
    void missingForceIsNotZero() {
        refusesSave(
                new SavedData(1, Map.of("Type", "test:fuse", "Private", false, "Kept", "WEST", "Load", 1_000L)),
                "Save.Broken");
    }

    @Test
    void negativeLoadIsNotZero() {
        refusesSave(
                new SavedData(
                        1, Map.of("Type", "test:fuse", "Private", false, "Kept", "WEST", "Load", -1L, "Force", 2_000L)),
                "Save.Broken");
    }

    @Test
    void negativeForceIsNotZero() {
        refusesSave(
                new SavedData(
                        1, Map.of("Type", "test:fuse", "Private", false, "Kept", "WEST", "Load", 1_000L, "Force", -2L)),
                "Save.Broken");
    }

    @ParameterizedTest
    @MethodSource("wrongValueTypes")
    void wrongValueTypesAreRefused(String field, Object value) {
        refusesSave(save(new FuseSave(Face.WEST, 1_000, 2_000)).with(field, value), "Save.Broken");
    }

    static Stream<Arguments> wrongValueTypes() {
        return Stream.of(
                Arguments.of("Kept", 123),
                Arguments.of("Load", 1.5),
                Arguments.of("Load", "1"),
                Arguments.of("Load", BigInteger.ONE.shiftLeft(64).add(BigInteger.ONE)),
                Arguments.of("Force", 1.5),
                Arguments.of("Force", "1"));
    }

    @Test
    void anOpenFuseAlwaysNamesItsKeptFace() {
        assertThatThrownBy(() -> new FuseSave(null, 0, 0)).isInstanceOf(DomainException.class);
    }

    private static SavedData save(FuseSave data) {
        return FuseSave.FORMAT.write(block(data));
    }

    private static MachineBlock<FuseSave> block(FuseSave data) {
        return new MachineBlock<>("test:fuse", PRIVATE, data);
    }

    private static FuseSave read(SavedData saved) {
        return FuseSave.FORMAT.read(saved).value().value().data();
    }

    private static void refusesSave(SavedData saved, String problem) {
        var loaded = FuseSave.FORMAT.read(saved);
        assertThat(loaded.saved()).isEqualTo(saved);
        assertThat(loaded.value().error().code()).isEqualTo(problem);
    }
}
