package net.ofatech.technicalcore.application.runtime;

import com.google.auto.service.AutoService;
import net.ofatech.technicalcore.api.TechnicalCoreApi;
import net.ofatech.technicalcore.api.TechnicalCoreEvents;

@AutoService(TechnicalCoreApi.class)
public final class TechnicalCoreApiService implements TechnicalCoreApi {

    private final TechnicalCoreEvents events;

    public TechnicalCoreApiService(TechnicalCoreEvents events) {
        this.events = events;
    }

    @Override
    public TechnicalCoreEvents events() {
        return events;
    }
}
