package net.ofatech.technicalcore.fakes;

import java.util.Optional;
import net.ofatech.technicalcore.domain.ports.mods.MaterialValues;

/** ScienceCore's numbers for water, written out. It has no metals. */
public record FakeMaterials(Double evaporation, Double specific, Double boiling) implements MaterialValues {

    public static final MaterialValues WATER = new FakeMaterials(2256.68, 4184.0, 373.15);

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

    @Override
    public Optional<Double> evaporationPerKg(String materialId) {
        return water(materialId, evaporation);
    }

    @Override
    public Optional<Double> specificHeat(String materialId) {
        return water(materialId, specific);
    }

    @Override
    public Optional<Double> boilingPointKelvin(String materialId) {
        return water(materialId, boiling);
    }

    private static Optional<Double> water(String materialId, Double value) {
        return "sciencecore:water".equals(materialId) ? Optional.ofNullable(value) : Optional.empty();
    }
}
