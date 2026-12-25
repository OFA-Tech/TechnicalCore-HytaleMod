package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.ports.game.Permissions;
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
    void anOpenBlockIsNotRefused() {
        Access open = new Access(owner, false);

        assertThat(refuses(open, stranger)).isFalse();
        assertThat(refuses(open, null)).isFalse();
    }
}
