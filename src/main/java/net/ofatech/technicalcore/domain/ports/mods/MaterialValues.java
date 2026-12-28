package net.ofatech.technicalcore.domain.ports.mods;

import java.util.Optional;
import java.util.function.Consumer;
import net.ofatech.technicalcore.domain.event.Subscription;

/** Reads a material's heat values from ScienceCore, if ScienceCore is installed.
 *  Temperatures are in kelvin; energies are kilojoules per kilogram. */
public interface MaterialValues {

    /** No values: every answer is empty. Useful in tests and when ScienceCore is not installed. */
    MaterialValues NONE = new MaterialValues() {
        @Override
        public Optional<Double> warmPerKg(String materialId) {
            return Optional.empty();
        }

        @Override
        public Optional<Double> meltPerKg(String materialId) {
            return Optional.empty();
        }

        @Override
        public Optional<Double> meltingPointKelvin(String materialId) {
            return Optional.empty();
        }
    };

    /** @return kilojoules per kilogram to warm the material to its melting point, or empty */
    Optional<Double> warmPerKg(String materialId);

    /** @return kilojoules per kilogram to melt the material, or empty */
    Optional<Double> meltPerKg(String materialId);

    /** @return melting point in kelvin, or empty */
    Optional<Double> meltingPointKelvin(String materialId);

    /** J per g of liquid turned to gas at its boiling point, the same number as kJ per kg. */
    default Optional<Double> evaporationPerKg(String materialId) {
        return Optional.empty();
    }

    /** J per kilogram and kelvin. */
    default Optional<Double> specificHeat(String materialId) {
        return Optional.empty();
    }

    default Optional<Double> boilingPointKelvin(String materialId) {
        return Optional.empty();
    }

    /** Tells {@code changed} the id of a material whose values changed, until the subscription is closed. */
    default Subscription watch(Consumer<String> changed) {
        return () -> {};
    }
}
