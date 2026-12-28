package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.ofatech.controlcore.domain.model.hub.HubClick;
import net.ofatech.technicalcore.domain.model.PlayerId;
import org.junit.jupiter.api.Test;

class AdminPagesTest {

    private static final UUID ADMIN = new UUID(1, 1);
    private static final UUID OTHER = new UUID(2, 2);

    @Test
    void theModHubCardOpensTheListForAnAdminOnly() {
        List<PlayerId> opened = new ArrayList<>();
        var page = AdminPages.lines(player -> player.value().equals(ADMIN), opened::add);
        var admin = new net.ofatech.controlcore.domain.model.PlayerId(ADMIN);
        var other = new net.ofatech.controlcore.domain.model.PlayerId(OTHER);

        assertThat(page.visibleTo().test(admin)).isTrue();
        assertThat(page.visibleTo().test(other)).isFalse();
        page.onClick().apply(HubClick.of(other, page.id(), "technicalcore-open-lines"));
        page.onClick().apply(HubClick.of(admin, page.id(), "something-else"));
        assertThat(opened).isEmpty();
        page.onClick().apply(HubClick.of(admin, page.id(), "technicalcore-open-lines"));
        assertThat(opened).containsExactly(PlayerId.of(ADMIN));
        assertThat(page.content().apply(admin).toString()).contains("technicalcore-open-lines");
    }
}
