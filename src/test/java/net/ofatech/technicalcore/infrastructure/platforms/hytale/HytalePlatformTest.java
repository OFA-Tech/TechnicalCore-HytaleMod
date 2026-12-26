package net.ofatech.technicalcore.infrastructure.platforms.hytale;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.Optional;
import net.ofatech.sciencecore.api.MaterialsApi;
import net.ofatech.sciencecore.domain.model.material.MaterialValue;
import org.junit.jupiter.api.Test;

class HytalePlatformTest {

    private final MaterialsApi materials = (MaterialsApi) Proxy.newProxyInstance(
            MaterialsApi.class.getClassLoader(),
            new Class<?>[] {MaterialsApi.class},
            (proxy, method, args) ->
                    args[0].equals("test:diesel") && args[1].equals("sciencecore:higher-heating-value-volume")
                            ? Optional.of(new MaterialValue(
                                    38, 39, MaterialValue.Basis.MEASURED, "a source", "", Optional.empty()))
                            : Optional.empty());

    @Test
    void aLiquidBurnsOnlyIfScienceCoreHasItsHeatingValueByVolume() {
        assertThat(HytalePlatform.heatingValue(materials, "test:diesel")).contains(38.0);
        assertThat(HytalePlatform.heatingValue(materials, "test:water")).isEmpty();
        assertThat(HytalePlatform.heatingValue(materials, "no such id")).isEmpty();
    }
}
