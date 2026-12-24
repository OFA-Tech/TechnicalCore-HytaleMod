package net.ofatech.technicalcore.api;

import java.util.Optional;

/**
 * Entry point for other mods. Available once this mod finished {@code setup()}; declare this mod
 * in your manifest {@code Dependencies} (or {@code OptionalDependencies}) so it loads first.
 *
 * <pre>{@code
 * TechnicalCoreApi.find().ifPresent(api -> api.events().subscribe(PlayerJoined.class, e -> welcome(e.player())));
 * }</pre>
 */
public interface TechnicalCoreApi {

    /** Version of this API contract (semantic versioning). */
    String VERSION = "1.0.0";

    /**
     * @return the running API
     * @throws IllegalStateException if the mod is not loaded or not set up yet
     */
    static TechnicalCoreApi get() {
        return TechnicalCoreApiProvider.get();
    }

    /** @return the running API, or empty if the mod is not loaded or not set up yet */
    static Optional<TechnicalCoreApi> find() {
        return TechnicalCoreApiProvider.find();
    }

    default String apiVersion() {
        return VERSION;
    }

    TechnicalCoreEvents events();
}
