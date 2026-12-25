package net.ofatech.technicalcore.domain.liquid;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.Random;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.save.SavedData;
import org.junit.jupiter.api.Test;

class TankTest {

    private static final String WATER = "sciencecore:water";
    private static final String OIL = "test:oil";

    @Test
    void anEmptyTankTakesAnyLiquidAndThenOnlyThatOne() {
        Tank tank = tank(TankData.EMPTY);
        assertThat(tank.offered(0)).isNull();

        assertThat(tank(new TankData(WATER, 300)).move(0, 1_000, tank)).isEqualTo(300);
        Tank oil = tank(new TankData(OIL, 300));
        assertThat(oil.move(0, 1_000, tank)).isZero();

        assertThat(tank.data()).isEqualTo(new TankData(WATER, 300));
        assertThat(oil.data()).isEqualTo(new TankData(OIL, 300));
    }

    @Test
    void aTankThatRanEmptyTakesAnotherLiquid() {
        Tank tank = tank(new TankData(WATER, 300));
        tank.move(0, 300, tank(TankData.EMPTY));
        assertThat(tank.data()).isEqualTo(TankData.EMPTY);

        tank.fill(OIL, 5);

        assertThat(tank.data()).isEqualTo(new TankData(OIL, 5));
    }

    @Test
    void movesNoMoreThanAskedAndKeepsWhatDoesNotFit() {
        Tank from = tank(new TankData(WATER, 900));
        Tank to = tank(new TankData(WATER, 700));

        assertThat(from.move(0, 100, to)).isEqualTo(100);
        assertThat(from.move(0, 900, to)).isEqualTo(200);
        assertThat(from.move(0, 900, to)).isZero();

        assertThat(from.data().amount()).isEqualTo(600);
        assertThat(to.data().amount()).isEqualTo(1_000);
    }

    /** An admin can make tanks smaller. */
    @Test
    void aTankWithMoreThanItHoldsKeepsItAndTakesNothing() {
        Tank tank = tank(new TankData(WATER, 5_000));

        assertThat(tank.room()).isZero();
        assertThat(tank(new TankData(WATER, 1)).move(0, 1, tank)).isZero();
        assertThat(tank.data().amount()).isEqualTo(5_000);
    }

    @Test
    void refusesWhatWouldMakeOrLoseLiquid() {
        Tank tank = tank(new TankData(WATER, 900));

        assertThatThrownBy(() -> tank.fill(WATER, 101)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> tank.fill(WATER, -1)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> tank.fill(OIL, 1)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> tank.drain(901)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> tank.drain(-1)).isInstanceOf(DomainException.class);
        assertThat(tank.data().amount()).isEqualTo(900);
    }

    @Test
    void randomMovesNeitherMakeNorLoseALitre() {
        long seed = System.nanoTime();
        Random random = new Random(seed);
        List<Tank> tanks = List.of(tank(new TankData(WATER, 1_000)), tank(TankData.EMPTY), tank(TankData.EMPTY));

        for (int i = 0; i < 10_000; i++) {
            Tank from = tanks.get(random.nextInt(3));
            Tank to = tanks.get(random.nextInt(3));
            if (from != to) {
                from.move(0, random.nextInt(700), to);
            }
            assertThat(tanks.stream().mapToLong(tank -> tank.data().amount()).sum())
                    .as("seed " + seed)
                    .isEqualTo(1_000);
        }
    }

    @Test
    void isSavedWithItsLiquidAlsoWhenNoModKnowsIt() {
        for (TankData data : List.of(TankData.EMPTY, new TankData("gone:goo", 7))) {
            MachineBlock<TankData> block = new MachineBlock<>("test:tank", Access.NOBODY, data);

            assertThat(TankData.FORMAT
                            .read(TankData.FORMAT.write(block))
                            .value()
                            .value())
                    .isEqualTo(block);
        }
    }

    @Test
    void brokenDataIsNotRead() {
        SavedData good = TankData.FORMAT.write(new MachineBlock<>("test:tank", Access.NOBODY, new TankData(WATER, 7)));
        for (Object millilitres : new Object[] {-1L, 0L}) {
            Map<String, Object> values = new java.util.HashMap<>(good.values());
            values.put("Amount", millilitres);
            assertThat(TankData.FORMAT
                            .read(new SavedData(good.version(), values))
                            .value()
                            .isFailure())
                    .isTrue();
        }
        assertThatThrownBy(() -> new TankData("Water", 1)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new TankData("Mod:Water", 1)).isInstanceOf(DomainException.class);
    }

    @Test
    void theValueStaysWithWhatIsLeftAndWhatIsMoved() {
        Tank from = tank(new TankData(OIL, 300, 7));
        Tank to = tank(TankData.EMPTY);

        from.move(0, 100, to);

        assertThat(from.data()).isEqualTo(new TankData(OIL, 200, 7));
        assertThat(to.data()).isEqualTo(new TankData(OIL, 100, 7));
    }

    @Test
    void mixingNeverRaisesTheValueOfWhatIsStored() {
        Tank high = tank(new TankData(OIL, 100, 4_000));
        tank(new TankData(OIL, 100, 2_000)).move(0, 100, high);
        assertThat(high.data()).isEqualTo(new TankData(OIL, 200, 2_000));

        Tank unpriced = tank(new TankData(OIL, 100));
        tank(new TankData(OIL, 100, 2_000)).move(0, 100, unpriced);
        assertThat(unpriced.data()).isEqualTo(new TankData(OIL, 200, 0));
    }

    private static Tank tank(TankData data) {
        return new Tank(ContentKind.LIQUIDS, 1_000, data);
    }

    @Test
    void anAmountCountsOnlyItsOwnLiquid() {
        Tank tank = tank(new TankData(WATER, 900));

        assertThat(tank.count(WATER, true, 1_000)).isEqualTo(900);
        assertThat(tank.count(WATER, false, 500)).isEqualTo(500);
        assertThat(tank.count(OIL, true, 1_000)).isZero();
    }
}
