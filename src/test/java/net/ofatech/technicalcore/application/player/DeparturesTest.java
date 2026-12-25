package net.ofatech.technicalcore.application.player;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DeparturesTest {

    private final Map<UUID, Object> online = new HashMap<>();
    private final UUID player = new UUID(1, 2);

    @Test
    void aLateReportOfAnOldConnectionIsNotADeparture() {
        Object first = new Object();
        online.put(player, first);
        assertThat(Departures.left(first, online.get(player))).isTrue();
        online.remove(player);
        // Nobody is there, so saying it again is better than skipping somebody's clean-up.
        assertThat(Departures.left(first, online.get(player))).isTrue();

        Object second = new Object();
        online.put(player, second);

        assertThat(Departures.left(first, online.get(player))).isFalse();
        assertThat(Departures.left(second, online.get(player))).isTrue();
    }
}
