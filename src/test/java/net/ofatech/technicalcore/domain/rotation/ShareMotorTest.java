package net.ofatech.technicalcore.domain.rotation;

import static org.assertj.core.api.Assertions.assertThat;

import net.ofatech.technicalcore.domain.energy.Device;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.rotation.Part.Axis;
import net.ofatech.technicalcore.domain.rule.Share;
import org.junit.jupiter.api.Test;

class ShareMotorTest {

    private static final BlockPos MOTOR = new BlockPos(0, 0, 0);
    private static final BlockPos MACHINE = new BlockPos(1, 0, 0);

    private final ShaftGrid grid = new ShaftGrid();
    private final ShareMotor motor = new ShareMotor(1_000, false);
    private long now;
    private long got;

    @Test
    void standsStillUntilItsShareIsKnown() {
        assertThat(motor.force()).isZero();
        assertThat(motor.offer()).isZero();

        motor.share(Share.of(250));

        assertThat(motor.force()).isEqualTo(250);
    }

    /** The line reads forces only every 5 seconds, and must not give away what the wind no longer makes. */
    @Test
    void givesNoMoreThanItsShareAlsoBeforeTheLineReadsItAgain() {
        connect(400);
        motor.share(Share.FULL);
        run(1);
        run(20);
        assertThat(got).isEqualTo(400);

        got = 0;
        motor.share(Share.of(300));
        run(20);
        assertThat(got).isEqualTo(300);

        got = 0;
        motor.share(Share.none("calm"));
        run(20);
        assertThat(got).isZero();
    }

    @Test
    void turnsAgainWhenTheShareComesBack() {
        connect(400);
        motor.share(Share.none("calm"));
        run(200);
        assertThat(got).isZero();

        motor.share(Share.FULL);
        run(200);

        assertThat(got).isPositive();
    }

    private void connect(long force) {
        grid.add(MOTOR, Part.shaft(Axis.X));
        grid.addMotor(MOTOR, new Engine(1, 1_000, 60), motor);
        grid.add(MACHINE, Part.shaft(Axis.X));
        grid.addMachine(MACHINE, force, new Device() {
            @Override
            public long demand() {
                return 1_000_000;
            }

            @Override
            public void receive(long joules) {
                got += joules;
            }
        });
    }

    private void run(int steps) {
        for (int i = 0; i < steps; i++) {
            now += 50;
            assertThat(grid.step(50, now)).isEmpty();
        }
    }
}
