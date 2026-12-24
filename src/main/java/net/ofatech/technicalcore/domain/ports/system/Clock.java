package net.ofatech.technicalcore.domain.ports.system;

import java.time.Instant;

@FunctionalInterface
public interface Clock {

    Instant now();
}
