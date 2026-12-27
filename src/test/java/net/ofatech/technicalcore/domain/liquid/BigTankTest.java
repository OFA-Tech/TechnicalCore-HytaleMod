package net.ofatech.technicalcore.domain.liquid;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.result.Error;
import net.ofatech.technicalcore.domain.result.Result;
import net.ofatech.technicalcore.domain.save.SavedData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class BigTankTest {
    private static final String WATER = "test:water";
    private static final BlockPos MAIN = new BlockPos(0, 0, 0);
    private static final BlockPos OTHER_MAIN = new BlockPos(2, 0, 0);
    private static final PlayerId OWNER = PlayerId.of(new UUID(0, 1));
    private static final PlayerId TRUSTED = PlayerId.of(new UUID(0, 2));
    private static final Access PRIVATE = new Access(OWNER, true, Set.of(TRUSTED));

    @Test
    void checksTheLiveAmountEvenWhenTheLastSaveSaysOtherwise() {
        Tank tank = new BigTankSave(TankData.EMPTY, 42).tank(120_000, id -> 0);
        var at = Map.of(MAIN, Result.success(Optional.of(tank)));
        SavedData lastSave = save(new BigTankSave(tank.data(), 42));

        assertThat(BigTankBreak.allows(List.of(MAIN), at::get)).isTrue();
        tank.fill(WATER, 1);
        assertThat(lastSave.values()).containsEntry("Amount", 0L);
        assertThat(BigTankBreak.allows(List.of(MAIN), at::get)).isFalse();
        lastSave = save(new BigTankSave(tank.data(), 42));
        tank.drain(1);
        assertThat(lastSave.values()).containsEntry("Amount", 1L);
        assertThat(BigTankBreak.allows(List.of(MAIN), at::get)).isTrue();
    }

    @Test
    void adminPermissionDoesNotOverrideTheLiquidCheck() {
        Tank tank = new BigTankSave(new TankData(WATER, 1), 42).tank(120_000, id -> 0);
        var adminPermission = PRIVATE.breakBlock(TRUSTED, true);
        assertThat(adminPermission.isSuccess()).isTrue();
        assertThat(adminPermission.isSuccess()
                        && BigTankBreak.allows(List.of(MAIN), at -> Result.success(Optional.of(tank))))
                .isFalse();
    }

    @Test
    void spareCasingCanBeRemovedWhenThereIsNoPossibleMain() {
        assertThat(BigTankBreak.allows(List.of(MAIN, OTHER_MAIN), at -> Result.success(Optional.empty())))
                .isTrue();
    }

    @Test
    void anUnloadedPossibleMainRefusesEvenAfterAKnownAbsentOne() {
        var at = Map.<BlockPos, Result<Optional<Tank>>>of(
                MAIN, Result.success(Optional.empty()),
                OTHER_MAIN, Result.failure(Error.unavailable("Test.Unloaded", "Chunk unavailable")));
        assertThat(BigTankBreak.allows(List.of(MAIN, OTHER_MAIN), at::get)).isFalse();
    }

    @Test
    void eitherMainCanProtectASharedCasingInEitherOrder() {
        Tank empty = new BigTankSave(TankData.EMPTY, 42).tank(120_000, id -> 0);
        Tank full = new BigTankSave(new TankData(WATER, 120_000), 42).tank(120_000, id -> 0);
        var at = Map.of(
                MAIN, Result.success(Optional.of(empty)),
                OTHER_MAIN, Result.success(Optional.of(full)));
        assertThat(BigTankBreak.allows(List.of(MAIN, OTHER_MAIN), at::get)).isFalse();
        assertThat(BigTankBreak.allows(List.of(OTHER_MAIN, MAIN), at::get)).isFalse();
    }

    @Test
    void incompleteMainStillProtectsItselfAndAnyCasingSuppliedAsItsPart() {
        var saved = new BigTankSave(new TankData(WATER, 1), 0);
        Tank tank = read(save(saved)).tank(120_000, id -> 0);
        var at = Map.of(MAIN, Result.success(Optional.of(tank)));
        // The main's own position and a casing in its supplied footprint both resolve to this main.
        assertThat(BigTankBreak.allows(List.of(MAIN), at::get)).isFalse();
        assertThat(BigTankBreak.allows(
                        List.of(OTHER_MAIN, MAIN), pos -> at.getOrDefault(pos, Result.success(Optional.empty()))))
                .isFalse();
    }

    @Test
    void roundTripsEmptyFullAndPartFullWithBlockSettings() {
        for (TankData contents : List.of(TankData.EMPTY, new TankData(WATER, 120_000), new TankData(WATER, 817, 4))) {
            var block = block(new BigTankSave(contents, 42));
            SavedData saved = BigTankSave.FORMAT.write(block);
            assertThat(BigTankSave.FORMAT.read(saved).value().value()).isEqualTo(block);
            assertThat(read(saved).tank(120_000, id -> 0).data()).isEqualTo(contents);
        }
    }

    @Test
    void unknownLiquidAboveThePassedCapacityIsKeptAndCannotBeFilledFurther() {
        var contents = new TankData("missing:liquid", 120_001, 7);
        BigTankSave restored = read(save(new BigTankSave(contents, 42)));
        Tank tank = restored.tank(120_000, id -> 0);

        assertThat(tank.data()).isEqualTo(contents);
        assertThat(tank.room()).isZero();
        assertThat(tank.receive("missing:liquid", 10, 7)).isZero();
        assertThatThrownBy(() -> tank.fill("missing:liquid", 1)).isInstanceOf(DomainException.class);
        assertThat(tank.data()).isEqualTo(contents);
    }

    @Test
    void repricesWithTheOrdinaryTankRule() {
        var restored = read(save(new BigTankSave(new TankData(WATER, 5, 3), 42)));
        assertThat(restored.tank(120_000, id -> WATER.equals(id) ? 7 : 0).data())
                .isEqualTo(new TankData(WATER, 2, 7));
        assertThat(restored.tank(120_000, id -> 2).data()).isEqualTo(new TankData(WATER, 5, 2));
        assertThat(read(save(new BigTankSave(TankData.EMPTY, 42)))
                        .tank(120_000, id -> {
                            throw new AssertionError("An empty tank needs no liquid lookup");
                        })
                        .data())
                .isEqualTo(TankData.EMPTY);
    }

    @ParameterizedTest
    @MethodSource("damagedFields")
    void damagedSavesAreRefusedAndPreserved(String field, Object value) {
        var saved = save(new BigTankSave(new TankData(WATER, 1, 3), 42)).with(field, value);
        refusesSave(saved, "Save.Broken");
    }

    static Stream<Arguments> damagedFields() {
        return Stream.of(
                Arguments.of("Amount", 0L),
                Arguments.of("Amount", -1L),
                Arguments.of("Amount", 1_000_000_000_001L),
                Arguments.of("Amount", BigInteger.ONE.shiftLeft(64).add(BigInteger.ONE)),
                Arguments.of("Amount", 1.5),
                Arguments.of("Amount", "1"),
                Arguments.of("Content", "WRONG"),
                Arguments.of("Worth", -1L),
                Arguments.of("Worth", 1_000_001L),
                Arguments.of("Worth", "damaged"),
                Arguments.of("Completed", 0.5),
                Arguments.of("Closed", "damaged"),
                Arguments.of("Trusted", "damaged"),
                Arguments.of("Owner", 123));
    }

    @Test
    void missingAmountIsNotAnEmptyTank() {
        refusesSave(new SavedData(1, Map.of("Type", "test:main", "Private", false, "Completed", 0L)), "Save.Broken");
    }

    @Test
    void newerSavesAreRefusedAndPreserved() {
        var saved = save(new BigTankSave(TankData.EMPTY, 42));
        refusesSave(new SavedData(saved.version() + 1, saved.values()), "Save.Newer");
    }

    @Test
    void theCapacityLimitFitsEightDefaultTanksButNotEightOfTheLargestAllowedTank() {
        Tank tank = new BigTankSave(TankData.EMPTY, 0).tank(128_000_000, id -> 0);
        tank.fill(WATER, 128_000_000);
        assertThat(tank.room()).isZero();
        assertThat(read(save(new BigTankSave(tank.data(), 0))).contents().amount())
                .isEqualTo(128_000_000);
        assertThatThrownBy(() -> new BigTankSave(TankData.EMPTY, 0).tank(8_000_000_000_000L, id -> 0))
                .isInstanceOf(DomainException.class);
    }

    private static SavedData save(BigTankSave data) {
        return BigTankSave.FORMAT.write(block(data));
    }

    private static MachineBlock<BigTankSave> block(BigTankSave data) {
        return new MachineBlock<>("test:main", PRIVATE, Set.of(Face.WEST), data);
    }

    private static BigTankSave read(SavedData saved) {
        return BigTankSave.FORMAT.read(saved).value().value().data();
    }

    private static void refusesSave(SavedData saved, String problem) {
        var loaded = BigTankSave.FORMAT.read(saved);
        assertThat(loaded.saved()).isEqualTo(saved);
        assertThat(loaded.value().error().code()).isEqualTo(problem);
        var main = loaded.value().map(block -> Optional.of(block.data().tank(120_000, id -> 0)));
        assertThat(BigTankBreak.allows(List.of(MAIN), at -> main)).isFalse();
    }
}
