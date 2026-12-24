package net.ofatech.technicalcore.domain.machine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.rule.Share;
import org.junit.jupiter.api.Test;

class GeneratorTest {

    private static final long BUFFER = 1_000;
    private static final long WATTS = 1_000;

    private final Deque<Long> fuel = new ArrayDeque<>();

    @Test
    void burningFuelMakesEnergy() {
        fuel.add(5_000L);
        Generator generator = empty();

        generator.step(200, this::nextFuel);

        assertThat(generator.data()).isEqualTo(new GeneratorData(4_800, 200, 0));
    }

    @Test
    void aFullBufferPausesTheFireAndKeepsTheBurnTime() {
        fuel.add(5_000L);
        Generator generator = empty();

        generator.step(3_000, this::nextFuel);
        generator.step(3_000, this::nextFuel);

        assertThat(generator.data()).isEqualTo(new GeneratorData(4_000, 1_000, 0));

        generator.take(300);
        generator.step(3_000, this::nextFuel);

        assertThat(generator.data()).isEqualTo(new GeneratorData(3_700, 1_000, 0));
    }

    @Test
    void newFuelIsNotStartedWhileTheEnergyHasNowhereToGo() {
        fuel.add(5_000L);
        Generator generator = new Generator(BUFFER, WATTS, new GeneratorData(0, BUFFER, 0));

        generator.step(200, this::nextFuel);

        assertThat(fuel).hasSize(1);
    }

    @Test
    void theNextFuelStartsInTheSameStep() {
        fuel.addAll(List.of(100L, 500L));
        Generator generator = empty();

        generator.step(200, this::nextFuel);

        assertThat(generator.data()).isEqualTo(new GeneratorData(400, 200, 0));
    }

    @Test
    void aPausedFireContinuesAfterARestart() {
        Generator reloaded = new Generator(BUFFER, WATTS, new GeneratorData(4_000, BUFFER, 0));
        reloaded.take(BUFFER);

        reloaded.step(200, this::nextFuel);

        assertThat(reloaded.data()).isEqualTo(new GeneratorData(3_800, 200, 0));
    }

    @Test
    void shortStepsLoseNothingToRounding() {
        Generator generator = new Generator(BUFFER, 30, new GeneratorData(1_000, 0, 0));

        for (int i = 0; i < 40; i++) {
            generator.step(33, this::nextFuel);
        }

        assertThat(generator.data()).isEqualTo(new GeneratorData(0, 30, 0));
    }

    @Test
    void breakingGivesTheBurnTimeLeftOnceAndReportsTheEnergyLost() {
        Generator generator = new Generator(BUFFER, WATTS, new GeneratorData(4_000, 700, 0));

        assertThat(generator.breakUp()).isEqualTo(new Generator.Broken(4_000, 700));
        assertThat(generator.breakUp()).isEqualTo(new Generator.Broken(0, 0));

        fuel.add(5_000L);
        generator.step(200, this::nextFuel);

        assertThat(fuel).hasSize(1);
        assertThat(generator.data().energy()).isZero();
    }

    @Test
    void randomUseTurnsEveryMillisecondOfFuelIntoEnergy() {
        for (long seed = 1; seed <= 500; seed++) {
            Random random = new Random(seed);
            long watts = 1 + random.nextInt(5_000);
            Generator generator = new Generator(BUFFER, watts, new GeneratorData(0, 0, 0));
            long[] burned = {0};
            long taken = 0;
            for (int step = 1; step <= 300; step++) {
                generator.step(1 + random.nextInt(200), () -> {
                    long next = random.nextInt(3) == 0 ? 0 : 1 + random.nextInt(500);
                    burned[0] += next;
                    return next;
                });
                if (random.nextBoolean()) {
                    long some = random.nextLong(generator.data().energy() + 1);
                    generator.take(some);
                    taken += some;
                }
                generator = new Generator(BUFFER, watts, generator.data());
                GeneratorData data = generator.data();
                assertThat((data.energy() + taken) * 1_000 + data.millijoules())
                        .as("energy, seed %s, step %s", seed, step)
                        .isEqualTo((burned[0] - data.burnMillis()) * watts);
                assertThat(data.energy()).as("buffer, seed %s", seed).isBetween(0L, BUFFER);
            }
        }
    }

    @Test
    void impossibleNumbersAreRefused() {
        assertThatThrownBy(() -> new GeneratorData(-1, 0, 0)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new GeneratorData(0, 0, 1_000)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new Generator(1, 1_001, new GeneratorData(0, 0, 0)))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> empty().take(1)).isInstanceOf(DomainException.class);
    }

    @Test
    void makesAShareOfItsPowerWithoutFuel() {
        Generator sun = new Generator(1_000, 200, new GeneratorData(0, 0, 0));

        for (int i = 0; i < 20; i++) {
            sun.make(50, Share.of(333));
        }

        // 66 W for one second; the part of a watt is dropped.
        assertThat(sun.data()).isEqualTo(new GeneratorData(0, 66, 0));
    }

    @Test
    void stopsMakingWhenItsBufferIsFullAndWhenBroken() {
        Generator sun = new Generator(1_000, 200, new GeneratorData(700, 990, 0));

        sun.make(5_000, Share.FULL);
        assertThat(sun.data().energy()).isEqualTo(1_000);
        assertThat(sun.data().burnMillis()).as("its fire is not used").isEqualTo(700);
        sun.make(5_000, Share.none("night"));
        assertThat(sun.data().energy()).isEqualTo(1_000);

        sun.breakUp();
        sun.make(5_000, Share.FULL);
        assertThat(sun.offer()).isZero();
    }

    private static Generator empty() {
        return new Generator(BUFFER, WATTS, new GeneratorData(0, 0, 0));
    }

    private long nextFuel() {
        return fuel.isEmpty() ? 0 : fuel.poll();
    }
}
