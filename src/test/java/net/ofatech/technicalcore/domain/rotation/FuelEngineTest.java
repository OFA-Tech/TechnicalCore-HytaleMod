package net.ofatech.technicalcore.domain.rotation;

import static org.assertj.core.api.Assertions.assertThat;

import net.ofatech.technicalcore.domain.machine.Generator;
import net.ofatech.technicalcore.domain.machine.GeneratorData;
import org.junit.jupiter.api.Test;

class FuelEngineTest {

    private static final Engine TYPE = new Engine(1, 1_000, 60);

    @Test
    void itMakesItsForceAtTopSpeed() {
        FuelEngine engine = engine(new GeneratorData(5_000, 0, 0));

        engine.step(200, () -> 0);

        assertThat(engine.data()).isEqualTo(new GeneratorData(4_800, 200, 0));
    }

    @Test
    void itStartsOnlyWhenFullAndRunsUntilEmpty() {
        FuelEngine engine = engine(new GeneratorData(5_000, 0, 0));
        assertThat(engine.force()).isZero();

        engine.step(999, () -> 0);
        assertThat(engine.force()).isZero();
        assertThat(engine.offer()).isZero();

        engine.step(1, () -> 0);
        assertThat(engine.force()).isEqualTo(1_000);

        engine.take(999);
        assertThat(engine.force()).isEqualTo(1_000);
        assertThat(engine.offer()).isEqualTo(1);

        engine.take(1);
        assertThat(engine.force()).isZero();
        engine.step(500, () -> 0);
        assertThat(engine.force()).isZero();
    }

    /** The fire adds energy before the shaft asks for the force. */
    @Test
    void aFireThatBurnsAgainDoesNotKeepAnEmptyEngineRunning() {
        FuelEngine engine = engine(new GeneratorData(5_000, 1_000, 0));
        assertThat(engine.force()).isEqualTo(1_000);
        engine.take(1_000);

        engine.step(50, () -> 0);
        assertThat(engine.force()).isZero();
        assertThat(engine.offer()).isZero();

        engine.step(950, () -> 0);
        assertThat(engine.force()).isEqualTo(1_000);
    }

    private static FuelEngine engine(GeneratorData data) {
        return new FuelEngine(TYPE, new Generator(1_000, FuelEngine.watts(TYPE), data));
    }
}
