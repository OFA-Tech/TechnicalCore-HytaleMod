package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.ofatech.technicalcore.domain.liquid.MachineTanks;
import net.ofatech.technicalcore.domain.liquid.Tank;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.pipe.Container;
import org.junit.jupiter.api.Test;

class TankSideTest {
    private static final String KIND = "test:liquids";
    private static final String WATER = "test:water";

    /** The record of one tank: each move reads it anew, and only a kept move changes it. */
    private static final class Saved {
        private long amount;
        private boolean broken;
        /** Writes that still work before it breaks. */
        private int writesLeft = Integer.MAX_VALUE;

        private int writes;
        private final List<String> lost = new ArrayList<>();

        private Saved(long amount) {
            this.amount = amount;
        }

        private MachineTanks read() {
            TankData data = amount == 0 ? TankData.EMPTY : new TankData(WATER, amount);
            List<Tank> tanks = List.of(new Tank(KIND, 1_000, data));
            return new MachineTanks(tanks, tanks, content -> 0);
        }

        private void keep(MachineTanks tanks) {
            writes++;
            if (broken || writesLeft-- == 0) {
                throw new IllegalStateException("cannot keep");
            }
            amount = tanks.inputs().get(0).data().amount();
        }

        private TankSide side(boolean input) {
            Consumer<MachineTanks> keep = this::keep;
            return new TankSide(
                    this,
                    KIND,
                    input,
                    this::read,
                    keep,
                    (content, worth, tank, all) -> true,
                    (what, cause) -> lost.add(what));
        }
    }

    private final Saved from = new Saved(500);
    private final Saved into = new Saved(0);

    private void move() {
        from.side(false).move(0, 300, into.side(true));
    }

    @Test
    void whatOneSideGivesTheOtherHas() {
        move();

        assertThat(List.of(from.amount, into.amount)).containsExactly(200L, 300L);
    }

    @Test
    void nothingMovesWhenTheSourceCannotBeWritten() {
        from.broken = true;

        assertThatThrownBy(this::move).hasMessage("cannot keep");
        assertThat(List.of(from.amount, into.amount)).containsExactly(500L, 0L);
    }

    @Test
    void nothingMovesWhenTheTargetCannotBeWritten() {
        into.broken = true;

        assertThatThrownBy(this::move).hasMessage("cannot keep");
        assertThat(List.of(from.amount, into.amount)).containsExactly(500L, 0L);
    }

    @Test
    void nothingIsWrittenWhenTheTargetTakesNothing() {
        into.amount = 1_000;

        move();

        assertThat(List.of(from.writes, into.writes)).containsExactly(0, 0);
    }

    @Test
    void whatCannotBeGivenBackIsReportedAsLost() {
        into.amount = 900;
        from.writesLeft = 1;

        assertThatThrownBy(this::move).hasMessage("cannot keep");
        assertThat(from.lost).containsExactly("lost 200 of test:water");
    }

    @Test
    void aTargetThatIsNoSinkIsLeftAlone() {
        Container other = new Container() {
            @Override
            public Object identity() {
                return this;
            }

            @Override
            public String cargo() {
                return KIND;
            }

            @Override
            public int slots() {
                return 0;
            }

            @Override
            public String offered(int slot) {
                return null;
            }

            @Override
            public long move(int slot, long most, Container target) {
                return 0;
            }
        };
        Tank tank = new Tank(KIND, 1_000, new TankData(WATER, 500));

        assertThat(from.side(false).move(0, 300, other)).isZero();
        assertThat(tank.move(0, 300, other)).isZero();
        assertThat(List.of(from.amount, tank.data().amount())).containsExactly(500L, 500L);
    }

    @Test
    void whatTheTargetDoesNotTakeStaysInTheSource() {
        into.amount = 900;

        move();

        assertThat(List.of(from.amount, into.amount)).containsExactly(400L, 1_000L);
    }
}
