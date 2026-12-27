package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.ports.game.Permissions;
import net.ofatech.technicalcore.domain.result.Error;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** The rule our break, damage and place systems go by. The systems themselves need the game. */
class GuardSystemsTest {

    private static final String ADMIN = "technicalcore.admin";
    private final PlayerId owner = PlayerId.of(java.util.UUID.randomUUID());
    private final PlayerId stranger = PlayerId.of(java.util.UUID.randomUUID());
    private final PlayerId admin = PlayerId.of(java.util.UUID.randomUUID());
    private final Permissions permissions = (player, permission) -> player.equals(admin) && permission.equals(ADMIN);

    private boolean refuses(Access access, PlayerId player) {
        return GuardSystems.allowed(access, player, permissions, ADMIN).isFailure();
    }

    @Test
    void aPrivateBlockIsBrokenOnlyByItsOwnerOrAnAdmin() {
        Access closed = new Access(owner, true);

        assertThat(refuses(closed, stranger)).isTrue();
        assertThat(refuses(closed, null)).isTrue();
        assertThat(refuses(closed, owner)).isFalse();
        assertThat(refuses(closed, admin)).isFalse();
    }

    @Test
    void onlyAPlayerWhoWasRefusedIsTold() {
        List<PlayerId> told = new ArrayList<>();
        Access closed = new Access(owner, true);
        BiConsumer<PlayerId, Error> tell = (player, why) -> told.add(player);

        assertThat(GuardSystems.refuses(GuardSystems.allowed(closed, owner, permissions, ADMIN), owner, tell))
                .isFalse();
        assertThat(GuardSystems.refuses(GuardSystems.allowed(closed, null, permissions, ADMIN), null, tell))
                .isTrue();
        assertThat(told).isEmpty();
        assertThat(GuardSystems.refuses(GuardSystems.allowed(closed, stranger, permissions, ADMIN), stranger, tell))
                .isTrue();
        assertThat(told).containsExactly(stranger);
    }

    /** Learning a refused placer would make a stranger the owner of what stands there. */
    @Test
    void aRefusedPlacingIsCancelledAndItsPlacerIsNotLearnt() {
        List<String> done = new ArrayList<>();

        GuardSystems.placing(true, stranger, () -> done.add("cancelled"), player -> done.add("learnt"));

        assertThat(done).containsExactly("cancelled");
    }

    @Test
    void anAllowedPlacingLearnsThePlayerWhoPlaces() {
        List<Object> done = new ArrayList<>();

        GuardSystems.placing(false, owner, () -> done.add("cancelled"), done::add);
        GuardSystems.placing(false, null, () -> done.add("cancelled"), done::add);

        assertThat(done).containsExactly(owner);
    }

    @Test
    void anOpenBlockIsNotRefused() {
        Access open = new Access(owner, false);

        assertThat(refuses(open, stranger)).isFalse();
        assertThat(refuses(open, null)).isFalse();
    }

    @Test
    void liquidRefusesAdminsActorlessDamageAndPlacementBeforeLearningThePlacer() {
        List<String> placement = new ArrayList<>();
        assertThat(GuardSystems.allowed(Access.NOBODY, admin, permissions, ADMIN, () -> false)
                        .isFailure())
                .isTrue();
        assertThat(GuardSystems.allowed(Access.NOBODY, null, permissions, ADMIN, () -> false)
                        .isFailure())
                .isTrue();
        GuardSystems.placing(
                GuardSystems.allowed(Access.NOBODY, owner, permissions, ADMIN, () -> false)
                        .isFailure(),
                owner,
                () -> placement.add("cancelled"),
                player -> placement.add("learnt"));
        assertThat(placement).containsExactly("cancelled");
    }

    @Test
    void exceptionsReadingPossibleMainRefuseEvenAnAdmin() {
        assertThat(GuardSystems.allowed(Access.NOBODY, admin, permissions, ADMIN, () -> {
                            throw new IllegalStateException("unreadable main");
                        })
                        .isFailure())
                .isTrue();
    }

    @Test
    void failedTankReadsLogOncePerCauseWithoutRefusingOtherReads() {
        var log = new RecordingLog();
        var logger = GuardSystems.tankFailures(log);
        assertThat(GuardSystems.tankAllows(
                        () -> {
                            throw new IllegalStateException("read failed at 42");
                        },
                        logger))
                .isFalse();
        assertThat(GuardSystems.tankAllows(
                        () -> {
                            throw new IllegalStateException("read failed at 56");
                        },
                        logger))
                .isFalse();
        assertThat(GuardSystems.tankAllows(
                        () -> {
                            throw new IllegalArgumentException("bad block data");
                        },
                        logger))
                .isFalse();
        assertThat(GuardSystems.tankAllows(() -> true, logger)).isTrue();
        assertThat(log.lines).hasSize(2);
    }
}
