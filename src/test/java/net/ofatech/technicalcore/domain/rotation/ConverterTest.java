package net.ofatech.technicalcore.domain.rotation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.energy.PowerGrid;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.rotation.Part.Axis;
import org.junit.jupiter.api.Test;

class ConverterTest {

    private static final ConverterData EMPTY = new ConverterData(0, 0);

    @Test
    void itLosesATenth() {
        Converter converter = new Converter(1_000, 1_000, 900, EMPTY);

        converter.input().receive(100);

        assertThat(converter.output().offer()).isZero();
        assertThat(converter.data()).isEqualTo(new ConverterData(90, 0));
    }

    @Test
    void singleJoulesLoseATenthToo() {
        Converter converter = new Converter(1_000, 1_000, 900, EMPTY);

        for (int i = 0; i < 100; i++) {
            converter.input().receive(1);
        }

        assertThat(converter.data()).isEqualTo(new ConverterData(90, 0));
    }

    @Test
    void aLimitCountsForAllThatArrivesInOneStep() {
        Converter converter = new Converter(1_000, 1_000, 1_000, EMPTY);

        converter.limit(250, 50);
        assertThat(converter.input().demand()).isEqualTo(12);
        converter.input().receive(10);
        assertThat(converter.input().demand()).isEqualTo(2);

        converter.limit(250, 50);
        assertThat(converter.input().demand()).as("the half joule from before").isEqualTo(13);
        converter.limit(0, 50);
        assertThat(converter.input().demand()).isZero();
        converter.noLimit();
        assertThat(converter.input().demand()).isEqualTo(990);
    }

    /** Whatever share they keep and however addon code slows them down. */
    @Test
    void randomLoopsNeverMakeEnergy() {
        for (long seed = 1; seed <= 200; seed++) {
            Random random = new Random(seed);
            List<Converter> loop = new ArrayList<>();
            for (int i = 0; i < 2 + random.nextInt(4); i++) {
                loop.add(new Converter(
                        1 + random.nextInt(2_000),
                        1_000,
                        random.nextInt(4) == 0 ? 1_000 : 1 + random.nextInt(1_000),
                        EMPTY));
            }
            long line = 10_000;
            long before = line;
            for (int step = 0; step < 500; step++) {
                Converter from = loop.get(random.nextInt(loop.size()));
                Converter to = loop.get(random.nextInt(loop.size()));
                if (random.nextBoolean()) {
                    to.limit(random.nextInt(5_000), 50);
                } else {
                    to.noLimit();
                }
                long in = Math.min(line, to.input().demand());
                line -= in;
                to.input().receive(in);
                long out = from.supply().offer();
                from.supply().take(out);
                line += out;

                long total = line
                        + loop.stream().mapToLong(one -> one.data().energy()).sum();
                assertThat(total).as("seed %s, step %s", seed, step).isLessThanOrEqualTo(before);
                before = total;
            }
        }
    }

    @Test
    void aFullOneAsksForNothing() {
        assertThat(new Converter(1_000, 1_000, 900, new ConverterData(1_000, 0))
                        .input()
                        .demand())
                .isZero();
    }

    @Test
    void whatItAsksForAlwaysFits() {
        for (long seed = 1; seed <= 500; seed++) {
            Random random = new Random(seed);
            ConverterData data = new ConverterData(random.nextInt(1_001), random.nextInt(1_000));
            Converter converter = new Converter(1_000, 1_000, 1 + random.nextInt(1_000), data);

            converter.input().receive(converter.input().demand());

            assertThat(converter.data().energy())
                    .as("seed %s, from %s", seed, data)
                    .isBetween(data.energy(), 1_000L);
        }
    }

    @Test
    void asAnEngineItStartsOnlyWhenFullAndRunsUntilEmpty() {
        Converter converter = new Converter(1_000, 700, 900, new ConverterData(999, 0));
        assertThat(converter.output().force()).isZero();

        converter.input().receive(converter.input().demand());
        assertThat(converter.output().force()).isEqualTo(700);
        converter.output().take(999);
        assertThat(converter.output().force()).isEqualTo(700);
        converter.output().take(1);
        assertThat(converter.output().force()).isZero();
    }

    @Test
    void impossibleNumbersAreRefused() {
        assertThatThrownBy(() -> new ConverterData(-1, 0)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new ConverterData(0, 1_000)).isInstanceOf(DomainException.class);
        assertThatThrownBy(
                        () -> new Converter(1_000, 1_000, 900, EMPTY).output().take(1))
                .isInstanceOf(DomainException.class);
    }

    /** Cable to shaft and back into the same cable. */
    @Test
    void aLoopOfConvertersAlwaysRunsDown() {
        PowerGrid power = PowerGrid.electricity();
        ShaftGrid shafts = new ShaftGrid();
        for (int x = 0; x < 4; x++) {
            power.lines().add(new BlockPos(x, 0, 0), new Cable(5_000, 10_000), EnumSet.allOf(Face.class), 5_000);
        }
        Converter toShaft = new Converter(1_000, 1_000, 900, EMPTY);
        Converter toCable = new Converter(1_000, 1_000, 900, EMPTY);
        BlockPos first = new BlockPos(0, 1, 0);
        BlockPos second = new BlockPos(1, 1, 0);
        power.attach(first, toShaft.input(), EnumSet.of(Face.DOWN));
        power.attach(second, toCable.supply(), EnumSet.of(Face.DOWN));
        shafts.add(first, Part.shaft(Axis.X));
        shafts.addMotor(first, new Engine(1, 1_000, 120), toShaft.output());
        shafts.add(second, Part.shaft(Axis.X));
        shafts.addMachine(second, 1_000, toCable.input());

        long before = 20_000;
        for (int tick = 1; tick <= 20 * 600; tick++) {
            power.step(50);
            shafts.step(50, tick * 50L);
            long total = power.lines().total()
                    + toShaft.data().energy()
                    + toCable.data().energy();
            assertThat(total).as("tick %s", tick).isLessThanOrEqualTo(before);
            before = total;
        }

        // It stops once there is too little left to fill the first converter.
        assertThat(before).isLessThan(3_000);
    }
}
