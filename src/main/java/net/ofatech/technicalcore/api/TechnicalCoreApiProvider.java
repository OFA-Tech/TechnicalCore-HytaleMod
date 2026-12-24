package net.ofatech.technicalcore.api;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/** Holds the running {@link TechnicalCoreApi}. Registration is done by this mod's runtime only. */
public final class TechnicalCoreApiProvider {

    private static final AtomicReference<TechnicalCoreApi> CURRENT = new AtomicReference<>();

    private TechnicalCoreApiProvider() {}

    static TechnicalCoreApi get() {
        TechnicalCoreApi api = CURRENT.get();
        if (api == null) {
            throw new IllegalStateException("The mod API is not available: the mod is not loaded or not set up yet");
        }
        return api;
    }

    static Optional<TechnicalCoreApi> find() {
        return Optional.ofNullable(CURRENT.get());
    }

    /** Internal: called by this mod at the end of setup. */
    public static void register(TechnicalCoreApi api) {
        if (!CURRENT.compareAndSet(null, Objects.requireNonNull(api, "api"))) {
            throw new IllegalStateException("The mod API is already registered");
        }
    }

    /** Internal: called by this mod at shutdown. */
    public static void unregister(TechnicalCoreApi api) {
        CURRENT.compareAndSet(api, null);
    }
}
