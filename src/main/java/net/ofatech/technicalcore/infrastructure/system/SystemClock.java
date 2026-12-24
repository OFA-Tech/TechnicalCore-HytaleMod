package net.ofatech.technicalcore.infrastructure.system;

import java.time.Instant;
import net.ofatech.technicalcore.domain.ports.system.Clock;

public final class SystemClock implements Clock {

    @Override
    public Instant now() {
        return Instant.now();
    }
}
