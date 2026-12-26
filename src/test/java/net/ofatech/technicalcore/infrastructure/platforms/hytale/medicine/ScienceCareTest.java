package net.ofatech.technicalcore.infrastructure.platforms.hytale.medicine;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.ofatech.sciencecore.api.RadiationApi;
import net.ofatech.sciencecore.domain.model.radiation.Dose;
import net.ofatech.sciencecore.domain.result.Error;
import net.ofatech.sciencecore.domain.result.Result;
import net.ofatech.technicalcore.domain.model.PlayerId;
import org.junit.jupiter.api.Test;

class ScienceCareTest {

    private static final PlayerId PLAYER = new PlayerId(UUID.randomUUID());

    private final List<String> calls = new ArrayList<>();
    private Result<Dose> dose = Result.success(Dose.NONE);

    private final ScienceCare care = new ScienceCare((RadiationApi) Proxy.newProxyInstance(
            RadiationApi.class.getClassLoader(), new Class<?>[] {RadiationApi.class}, (proxy, method, args) -> {
                calls.add(method.getName());
                if (method.getName().equals("treat")) {
                    calls.add(args[0] + " " + args[2]);
                    return Result.success(null);
                }
                return dose;
            }));

    @Test
    void onlyAQuickDoseNeedsMedicine() {
        assertThat(care.needsMedicine(PLAYER)).isFalse();
        dose = Result.success(new Dose(0, Dose.NONE.stage(), 0, 0, 50, false, 50));
        assertThat(care.needsMedicine(PLAYER)).as("the slow dose stays").isFalse();
        dose = Result.success(new Dose(0.4, Dose.NONE.stage(), 0, 0, 0, false, 0));
        assertThat(care.needsMedicine(PLAYER)).isTrue();
        dose = Result.failure(Error.notFound("Radiation.NotOnline", "away"));
        assertThat(care.needsMedicine(PLAYER)).isFalse();
    }

    @Test
    void treatsAsTheModWithOneMedicine() {
        assertThat(care.treat(PLAYER)).isTrue();
        assertThat(calls).containsExactly("treat", "OFATech:TechnicalCore 1");
    }
}
