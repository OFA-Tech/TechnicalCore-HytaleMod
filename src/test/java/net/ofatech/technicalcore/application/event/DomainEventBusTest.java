package net.ofatech.technicalcore.application.event;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import net.ofatech.technicalcore.domain.event.DomainEvent;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class DomainEventBusTest {

    private record Ping() implements DomainEvent {}

    private final RecordingLog log = new RecordingLog();
    private final DomainEventBus bus = new DomainEventBus(log);

    @Test
    void aListenerBuiltForAnotherVersionDoesNotStopTheOthers() {
        List<DomainEvent> heard = new ArrayList<>();
        bus.subscribe(Ping.class, event -> {
            throw new NoSuchMethodError("old addon");
        });
        bus.subscribe(Ping.class, heard::add);

        bus.publish(new Ping());

        assertThat(heard).containsExactly(new Ping());
        assertThat(log.contains("old addon")).isTrue();
    }
}
