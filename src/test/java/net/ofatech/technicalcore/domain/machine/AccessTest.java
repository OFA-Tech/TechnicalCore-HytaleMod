package net.ofatech.technicalcore.domain.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.UUID;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.result.Result;
import org.junit.jupiter.api.Test;

class AccessTest {

    private static final PlayerId OWNER = PlayerId.of(new UUID(1, 2));
    private static final PlayerId OTHER = PlayerId.of(new UUID(3, 4));
    private static final Access OPEN = new Access(OWNER, false);
    private static final Access PRIVATE = new Access(OWNER, true);

    @Test
    void anyoneUsesAnOpenMachineLikeAChest() {
        assertThat(OPEN.use(OTHER, false).isSuccess()).isTrue();
    }

    @Test
    void onlyTheOwnerAndAdminsUseAPrivateMachine() {
        assertThat(PRIVATE.use(OWNER, false).isSuccess()).isTrue();
        assertThat(PRIVATE.use(OTHER, true).isSuccess()).isTrue();
        assertThat(code(PRIVATE.use(OTHER, false))).isEqualTo("Machine.Private");
    }

    @Test
    void onlyTheOwnerAndAdminsChangeAMachineEvenAnOpenOne() {
        assertThat(OPEN.change(OWNER, false).isSuccess()).isTrue();
        assertThat(OPEN.change(OTHER, true).isSuccess()).isTrue();
        assertThat(code(OPEN.change(OTHER, false))).isEqualTo("Machine.NotOwner");
    }

    @Test
    void aMachineWithoutAnOwnerIsUsedByAnyoneAndChangedByAdmins() {
        assertThat(Access.NOBODY.use(OTHER, false).isSuccess()).isTrue();
        assertThat(code(Access.NOBODY.change(OTHER, false))).isEqualTo("Machine.NotOwner");
        assertThat(Access.NOBODY.change(OTHER, true).isSuccess()).isTrue();
    }

    @Test
    void aStrangerCannotBreakAPrivateMachineAndIsToldWhy() {
        assertThat(PRIVATE.breakBlock(OWNER, false).isSuccess()).isTrue();
        assertThat(PRIVATE.breakBlock(OTHER, true).isSuccess()).isTrue();
        assertThat(PRIVATE.breakBlock(OTHER, false).error().code()).isEqualTo("Machine.PrivateBreak");
        assertThat(PRIVATE.breakBlock(OTHER, false).error().description()).contains("private", "owner");
    }

    @Test
    void breakingAnOpenMachineIsLeftToTheNormalRules() {
        assertThat(OPEN.breakBlock(OTHER, false).isSuccess()).isTrue();
        assertThat(Access.NOBODY.breakBlock(OTHER, false).isSuccess()).isTrue();
    }

    @Test
    void aPrivateMachineWithoutAnOwnerIsBrokenByAdminsOnly() {
        Access orphan = new Access(null, true);

        assertThat(code(orphan.breakBlock(OTHER, false))).isEqualTo("Machine.PrivateBreak");
        assertThat(orphan.breakBlock(OTHER, true).isSuccess()).isTrue();
    }

    @Test
    void somethingThatIsNoPlayerCannotBreakAPrivateMachine() {
        assertThat(code(PRIVATE.breakBlock(null, false))).isEqualTo("Machine.PrivateBreak");
        assertThat(code(new Access(null, true).breakBlock(null, false))).isEqualTo("Machine.PrivateBreak");
        assertThat(OPEN.breakBlock(null, false).isSuccess()).isTrue();
    }

    @Test
    void aTrustedPlayerUsesAPrivateMachineButDoesNotChangeOrBreakIt() {
        Access shared = new Access(OWNER, true, Set.of(OTHER));

        assertThat(shared.use(OTHER, false).isSuccess()).isTrue();
        assertThat(code(shared.use(PlayerId.of(new UUID(5, 6)), false))).isEqualTo("Machine.Private");
        assertThat(code(shared.change(OTHER, false))).isEqualTo("Machine.NotOwner");
        assertThat(code(shared.breakBlock(OTHER, false))).isEqualTo("Machine.PrivateBreak");
    }

    @Test
    void openingAndClosingAMachineKeepsItsOwnerAndTrustedPlayers() {
        Access shared = new Access(OWNER, true, Set.of(OTHER));

        assertThat(shared.withClosed(false)).isEqualTo(new Access(OWNER, false, Set.of(OTHER)));
        assertThat(shared.withClosed(false).withClosed(true)).isEqualTo(shared);
    }

    @Test
    void nobodyIsTrustedUnlessNamed() {
        assertThat(PRIVATE.trusted()).isEmpty();
    }

    @Test
    void aClickCountsOnlyOnTheSameMachineWithinReach() {
        Object opened = new Object();

        assertThat(Access.click(opened, opened, 5, 5).isSuccess()).isTrue();
        assertThat(code(Access.click(opened, new Object(), 1, 5))).isEqualTo("Machine.Gone");
        assertThat(code(Access.click(opened, null, 1, 5))).isEqualTo("Machine.Gone");
        assertThat(code(Access.click(null, null, 1, 5))).isEqualTo("Machine.Gone");
        assertThat(code(Access.click(opened, opened, 5.01, 5))).isEqualTo("Machine.TooFar");
        assertThat(code(Access.click(opened, opened, Double.NaN, 5))).isEqualTo("Machine.TooFar");
    }

    private static String code(Result<Void> result) {
        return result.error().code();
    }
}
