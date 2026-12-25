package net.ofatech.technicalcore.domain.liquid;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class MachineTanksTest {

    private static final String LIQUIDS = "technicalcore:liquids";
    private static final String GASES = "technicalcore:gases";
    private static final String WATER = "test:water";
    private static final String OIL = "test:oil";

    @Test
    void takesFromSeveralInputTanksAndSaysWhatEnergyWentWithIt() {
        Tank first = tank(LIQUIDS, 100, new TankData(WATER, 30, 2));
        Tank second = tank(LIQUIDS, 100, new TankData(WATER, 50, 5));
        MachineTanks tanks = tanks(List.of(first, second), List.of());

        assertThat(tanks.take(List.of(water(40)))).hasValue(30 * 2 + 10 * 5);

        assertThat(first.data()).isEqualTo(TankData.EMPTY);
        assertThat(second.data().amount()).isEqualTo(40);
    }

    @Test
    void takesNothingIfOneContentIsShortAlsoWhenItIsNamedTwice() {
        Tank in = tank(LIQUIDS, 100, new TankData(WATER, 50));
        Tank out = tank(LIQUIDS, 100, new TankData(WATER, 90));
        MachineTanks tanks = tanks(List.of(in), List.of(out));

        assertThat(tanks.take(List.of(water(30), water(30)))).isEmpty();

        assertThat(in.data().amount()).isEqualTo(50);
        assertThat(out.data().amount()).isEqualTo(90);
    }

    @Test
    void resultsFitOnlyInOutputTanksOfTheirKindAllTogether() {
        Tank in = tank(LIQUIDS, 1_000, TankData.EMPTY);
        Tank liquid = tank(LIQUIDS, 100, TankData.EMPTY);
        Tank gas = tank(GASES, 100, TankData.EMPTY);
        MachineTanks tanks = tanks(List.of(in), List.of(liquid, gas));

        assertThat(tanks.fits(List.of(out(LIQUIDS, WATER, 100), out(GASES, OIL, 100))))
                .isTrue();
        assertThat(tanks.fits(List.of(out(LIQUIDS, WATER, 101)))).isFalse();
        assertThat(tanks.fits(List.of(out(LIQUIDS, WATER, 60), out(LIQUIDS, WATER, 60))))
                .isFalse();
        assertThat(tanks.fits(List.of(out(LIQUIDS, WATER, 1), out(LIQUIDS, OIL, 1))))
                .isFalse();
        assertThat(liquid.data()).isEqualTo(TankData.EMPTY);
    }

    @Test
    void addingFillsTheTankThatHasItBeforeAnEmptyOne() {
        Tank empty = tank(LIQUIDS, 100, TankData.EMPTY);
        Tank started = tank(LIQUIDS, 100, new TankData(WATER, 80));
        MachineTanks tanks = tanks(List.of(), List.of(empty, started));

        assertThat(tanks.add(List.of(out(LIQUIDS, WATER, 30)))).isTrue();

        assertThat(started.data().amount()).isEqualTo(100);
        assertThat(empty.data().amount()).isEqualTo(10);
    }

    @Test
    void addingWhatDoesNotFitAddsNothing() {
        Tank only = tank(LIQUIDS, 100, TankData.EMPTY);
        MachineTanks tanks = tanks(List.of(), List.of(only));

        assertThat(tanks.add(List.of(out(LIQUIDS, WATER, 50), out(LIQUIDS, OIL, 1))))
                .isFalse();

        assertThat(only.data()).isEqualTo(TankData.EMPTY);
    }

    @Test
    void anOutputIsAsLimitedAsWhatARecipeTakes() {
        assertThat(out(LIQUIDS, WATER, 1_000_000_000).data().amount()).isEqualTo(1_000_000_000);
        assertThatThrownBy(() -> out(LIQUIDS, WATER, 1_000_000_001))
                .isInstanceOf(net.ofatech.technicalcore.domain.guard.DomainException.class);
    }

    @Test
    void whatNoEmptyTankWouldHoldIsPouredOverOneFreeTankForEachContent() {
        Tank one = tank(LIQUIDS, 10, TankData.EMPTY);
        Tank two = tank(LIQUIDS, 10, TankData.EMPTY);
        MachineTanks tanks = tanks(List.of(), List.of(one, two));

        assertThat(tanks.add(List.of(out(LIQUIDS, WATER, 30), out(LIQUIDS, OIL, 5))))
                .isTrue();

        assertThat(List.of(one.data().content(), two.data().content())).containsExactly(WATER, OIL);
        assertThat(List.of(one.data().amount(), two.data().amount())).containsExactly(30L, 5L);
    }

    @Test
    void pouringOverWaitsUntilEveryContentHasAFreeTank() {
        Tank one = tank(LIQUIDS, 10, TankData.EMPTY);
        Tank two = tank(LIQUIDS, 10, new TankData(WATER, 1));
        MachineTanks tanks = tanks(List.of(), List.of(one, two));

        assertThat(tanks.add(List.of(out(LIQUIDS, WATER, 30), out(LIQUIDS, OIL, 5))))
                .isFalse();

        assertThat(one.data()).isEqualTo(TankData.EMPTY);
        assertThat(two.data().amount()).isEqualTo(1);
    }

    private static Tank tank(String kind, long capacity, TankData data) {
        return new Tank(kind, capacity, data);
    }

    private static ContentAmount water(long amount) {
        return new ContentAmount(LIQUIDS, WATER, amount);
    }

    private static MachineTanks.Output out(String kind, String content, long amount) {
        return new MachineTanks.Output(kind, new TankData(content, amount));
    }

    private static MachineTanks tanks(List<Tank> in, List<Tank> out) {
        return new MachineTanks(new ArrayList<>(in), new ArrayList<>(out), content -> 1_000_000);
    }
}
