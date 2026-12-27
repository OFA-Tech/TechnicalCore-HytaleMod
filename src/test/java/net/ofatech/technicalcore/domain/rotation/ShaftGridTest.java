package net.ofatech.technicalcore.domain.rotation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.ofatech.technicalcore.domain.energy.Device;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.line.Line;
import net.ofatech.technicalcore.domain.rotation.LineSpeed.State;
import net.ofatech.technicalcore.domain.rotation.Part.Axis;
import net.ofatech.technicalcore.domain.rule.Share;
import org.junit.jupiter.api.Test;

class ShaftGridTest {

    private final ShaftGrid grid = new ShaftGrid();

    @Test
    void aMachineGetsForceTimesTurns() {
        TestMotor motor = motor(at(0, 0), 1, 1_000, 60, 1_000_000);
        TestMachine machine = machine(at(1, 0), 600, 1_000_000);

        steps(1, 50);
        steps(20, 50);

        // One turn per second at 600 joules per turn.
        assertThat(machine.got).isEqualTo(600);
        assertThat(motor.buffer).isEqualTo(1_000_000 - 600);
    }

    @Test
    void whatIsLeftAfterDividingComesWithLaterSteps() {
        motor(at(0, 0), 1, 7, 1, 1_000_000);
        TestMachine machine = machine(at(1, 0), 7, 1_000_000);

        steps(1, 50);
        steps(60 * 20, 50);

        assertThat(machine.got).isEqualTo(7);
    }

    @Test
    void anIdleMachineUsesNothing() {
        TestMotor motor = motor(at(0, 0), 1, 1_000, 60, 5_000);
        machine(at(1, 0), 600, 0);

        steps(100, 50);

        assertThat(motor.buffer).isEqualTo(5_000);
    }

    @Test
    void enginesShareByForceAndTheWeakerSideGivesNothing() {
        TestMotor strong = motor(at(0, 0), 1, 300, 60, 1_000_000);
        TestMotor small = motor(at(1, 0), 1, 100, 60, 1_000_000);
        TestMotor against = motor(at(2, 0), -1, 50, 60, 1_000_000);
        machine(at(3, 0), 400, 1_000_000);

        steps(1, 50);
        steps(20, 50);

        assertThat(1_000_000 - strong.buffer).isEqualTo(300);
        assertThat(1_000_000 - small.buffer).isEqualTo(100);
        assertThat(against.buffer).isEqualTo(1_000_000);
    }

    @Test
    void anEngineTooSlowForTheLineGivesNothing() {
        TestMotor fast = motor(at(0, 0), 1, 100, 200, 1_000_000);
        TestMotor slow = motor(at(1, 0), 1, 100, 60, 1_000_000);
        TestMachine machine = machine(at(2, 0), 60, 1_000_000);

        steps(21, 50);

        assertThat(machine.got).isEqualTo(200);
        assertThat(1_000_000 - fast.buffer).isEqualTo(200);
        assertThat(slow.buffer).isEqualTo(1_000_000);
    }

    @Test
    void anErrorPausesOnlyThatLineAndAChangeTriesAgain() {
        motor(at(0, 0), 1, 100, 60, 1_000_000);
        grid.add(at(1, 0), Part.shaft(Axis.X));
        grid.addMachine(at(1, 0), 50, new Device() {
            @Override
            public long demand() {
                throw new IllegalStateException("broken addon");
            }
        });
        motor(at(0, 5), 1, 100, 60, 1_000_000);
        TestMachine healthy = machine(at(1, 5), 50, 1_000_000);

        List<Line> paused = steps(41, 50);

        assertThat(paused).containsExactly(grid.lines().lineAt(at(0, 0)));
        assertThat(grid.lines().pausedBy(paused.get(0))).hasMessage("broken addon");
        assertThat(grid.lines().speedOf(at(0, 0))).isZero();
        assertThat(healthy.got).isEqualTo(100);

        grid.remove(at(1, 0));
        steps(1, 50);
        assertThat(grid.lines().pausedBy(grid.lines().lineAt(at(0, 0)))).isNull();
    }

    @Test
    void aPartCutOffFromTheEngineGetsNothing() {
        motor(at(0, 0), 1, 100, 60, 1_000_000);
        grid.add(at(1, 0), Part.shaft(Axis.X));
        TestMachine machine = machine(at(2, 0), 50, 1_000_000);
        steps(10, 50);
        assertThat(machine.got).isPositive();

        grid.remove(at(1, 0));
        machine.got = 0;
        steps(10, 50);

        assertThat(machine.got).isZero();
        assertThat(grid.lines().speed(grid.lines().lineAt(at(2, 0))).state()).isEqualTo(State.NO_FORCE);
    }

    @Test
    void aShaftThatTurnsOnWithoutForceGivesNothing() {
        ShareMotor wind = shareMotor(at(0, 0), false);
        TestMachine machine = machine(at(1, 0), 50, 1_000_000);
        wind.share(Share.FULL);
        steps(40, 50);
        assertThat(machine.got).isPositive();

        wind.share(Share.none("test.calm"));
        machine.got = 0;
        steps(20, 50);

        assertThat(grid.lines().speedOf(at(1, 0)))
                .as("read only every 5 seconds")
                .isPositive();
        assertThat(machine.got).isZero();
    }

    @Test
    void onlyAChangeByHandIsReadAtOnce() {
        ShareMotor crank = shareMotor(at(0, 0), true);
        ShareMotor wind = shareMotor(at(1, 0), false);
        steps(1, 50);
        crank.share(Share.FULL);
        wind.share(Share.of(500));
        steps(2, 50);
        assertThat(force()).isEqualTo(150);

        wind.share(Share.of(300));
        for (int i = 0; i < 20; i++) {
            crank.share(Share.FULL);
            steps(1, 50);
        }
        assertThat(force()).as("a press while it turns changes nothing").isEqualTo(150);

        crank.share(Share.none("test.resting"));
        steps(2, 50);
        assertThat(force()).isEqualTo(30);

        wind.share(Share.FULL);
        steps(20, 50);
        assertThat(force()).as("the wind still waits").isEqualTo(30);
    }

    @Test
    void aFuseOpensAfterTenSecondsOfOverloadAndNotBefore() {
        TestFuse fuse = overloadedBehindAFuse();

        steps(11, 1_000);
        assertThat(fuse.opened).as("9 seconds").isEmpty();

        steps(1, 1_000);
        assertThat(fuse.opened).as("10 seconds").hasSize(1);
    }

    @Test
    void anOpenedFuseIsToldOnceAndOnlyTheRestTurns() {
        TestFuse fuse = overloadedBehindAFuse();

        steps(60, 1_000);

        assertThat(fuse.opened).containsExactly("WEST load 110 force 100");
        assertThat(grid.lines().speedOf(at(1, 0))).isPositive();
        assertThat(grid.lines().speedOf(at(3, 0))).isZero();
    }

    @Test
    void aBreakInTheOverloadStartsTheTenSecondsAgain() {
        TestMotor motor = motor(at(0, 0), 1, 100, 60, 1_000_000);
        TestFuse fuse = behindAFuse();
        steps(8, 1_000);

        motor.buffer = 0;
        steps(6, 1_000);
        assertThat(grid.lines().speed(grid.lines().lineAt(at(0, 0))).state()).isEqualTo(State.NO_FORCE);
        motor.buffer = 1_000_000;
        steps(11, 1_000);
        assertThat(fuse.opened).isEmpty();

        steps(1, 1_000);
        assertThat(fuse.opened).hasSize(1);
    }

    @Test
    void aPausedLineOpensNoFuseAndCountsFromZeroAfterwards() {
        TestFuse fuse = overloadedBehindAFuse();
        steps(8, 1_000);

        grid.lines().pause(grid.lines().lineAt(at(0, 0)), new IllegalStateException("broken addon"));
        steps(20, 1_000);
        assertThat(fuse.opened).isEmpty();
        grid.lines().resume(grid.lines().lineAt(at(0, 0)));
        steps(10, 1_000);
        assertThat(fuse.opened).isEmpty();

        steps(1, 1_000);
        assertThat(fuse.opened).hasSize(1);
    }

    @Test
    void whenNoFuseCanHelpTheLineIsLookedAtOnlyEveryTenSeconds() {
        motor(at(0, 0), 1, 100, 60, 1_000_000);
        TestFuse fuse = fuse(at(1, 0), Axis.X);
        machine(at(2, 0), 150, 1_000_000);
        motor(at(3, 0), 1, 40, 60, 1_000_000);

        steps(32, 1_000);

        assertThat(fuse.opened).isEmpty();
        assertThat(grid.picks).isEqualTo(3);
    }

    @Test
    void theSecondFuseOpensTenSecondsAfterTheFirst() {
        motor(at(0, 0), 1, 100, 60, 1_000_000);
        grid.add(at(1, 0), Part.gearbox());
        machine(at(2, 0), 30, 1_000_000);
        TestFuse up = fuse(at(1, 1), Axis.Y);
        grid.add(at(1, 2), Part.shaft(Axis.Y));
        grid.addMachine(at(1, 2), 80, new TestMachine(1_000_000));
        TestFuse down = fuse(at(1, -1), Axis.Y);
        grid.add(at(1, -2), Part.shaft(Axis.Y));
        grid.addMachine(at(1, -2), 90, new TestMachine(1_000_000));

        steps(12, 1_000);
        assertThat(down.opened).hasSize(1);
        assertThat(up.opened).isEmpty();

        steps(10, 1_000);
        assertThat(up.opened).isEmpty();
        steps(1, 1_000);
        assertThat(up.opened).hasSize(1);
    }

    @Test
    void noFuseOpensWhileAnEndOfTheLineIsNotLoaded() {
        TestFuse fuse = overloadedBehindAFuse();
        fuse.unloaded = at(4, 0);

        steps(40, 1_000);
        assertThat(fuse.opened).isEmpty();

        fuse.unloaded = null;
        steps(10, 1_000);
        assertThat(fuse.opened).hasSize(1);
    }

    @Test
    void aSideOfAGearboxThatIsNotLoadedCountsAsAnEnd() {
        motor(at(0, 0), 1, 100, 60, 1_000_000);
        grid.add(at(1, 0), Part.gearbox());
        machine(at(2, 0), 60, 1_000_000);
        TestFuse fuse = fuse(at(1, 1), Axis.Y);
        grid.add(at(1, 2), Part.shaft(Axis.Y));
        grid.addMachine(at(1, 2), 50, new TestMachine(1_000_000));
        fuse.unloaded = at(1, -1);

        steps(40, 1_000);

        assertThat(fuse.opened).isEmpty();
    }

    private TestFuse overloadedBehindAFuse() {
        motor(at(0, 0), 1, 100, 60, 1_000_000);
        return behindAFuse();
    }

    private TestFuse behindAFuse() {
        machine(at(1, 0), 60, 1_000_000);
        TestFuse fuse = fuse(at(2, 0), Axis.X);
        machine(at(3, 0), 50, 1_000_000);
        return fuse;
    }

    private TestFuse fuse(BlockPos pos, Axis axis) {
        TestFuse fuse = new TestFuse();
        grid.add(pos, Part.shaft(axis));
        grid.addFuse(pos, fuse);
        return fuse;
    }

    private static final class TestFuse implements Fuse {
        private final List<String> opened = new ArrayList<>();
        private BlockPos unloaded;

        @Override
        public boolean loaded(BlockPos pos) {
            return !pos.equals(unloaded);
        }

        @Override
        public void open(Face kept, long load, long force) {
            opened.add(kept + " load " + load + " force " + force);
        }
    }

    private long force() {
        return grid.lines().speed(grid.lines().lineAt(at(0, 0))).force();
    }

    private ShareMotor shareMotor(BlockPos pos, boolean byHand) {
        ShareMotor motor = new ShareMotor(100, byHand);
        grid.add(pos, Part.shaft(Axis.X));
        grid.addMotor(pos, new Engine(1, 100, 60), motor);
        return motor;
    }

    @Test
    void machinesNeverGetMoreThanEnginesGave() {
        for (long seed = 1; seed <= 200; seed++) {
            Random random = new Random(seed);
            ShaftGrid world = new ShaftGrid();
            List<TestMotor> motors = new ArrayList<>();
            List<TestMachine> machines = new ArrayList<>();
            List<BlockPos> placed = new ArrayList<>();
            long now = 0;
            for (int step = 0; step < 150; step++) {
                BlockPos pos = new BlockPos(random.nextInt(4), random.nextInt(3), random.nextInt(2));
                if (placed.remove(pos)) {
                    world.remove(pos);
                } else {
                    placed.add(pos);
                    world.add(pos, randomPart(random));
                    int kind = random.nextInt(3);
                    if (kind == 0) {
                        TestMotor motor = new TestMotor(1 + random.nextInt(500), random.nextInt(2_000));
                        motors.add(motor);
                        int direction = random.nextInt(4) == 0 ? -1 : 1;
                        world.addMotor(pos, new Engine(direction, motor.force, 1 + random.nextInt(200)), motor);
                    } else if (kind == 1) {
                        TestMachine machine = new TestMachine(random.nextInt(2_000));
                        machines.add(machine);
                        world.addMachine(pos, 1 + random.nextInt(300), machine);
                    }
                }
                int millis = 1 + random.nextInt(2_000);
                now += millis;
                assertThat(world.step(millis, now)).as("paused, seed %s", seed).isEmpty();
                long given = motors.stream().mapToLong(motor -> motor.given).sum();
                long got = machines.stream().mapToLong(machine -> machine.got).sum();
                assertThat(got).as("energy, seed %s, step %s", seed, step).isEqualTo(given);
                assertThat(motors).as("seed %s", seed).allMatch(motor -> motor.buffer >= 0);
                assertThat(machines).as("seed %s", seed).allMatch(machine -> machine.wanted >= 0);
            }
        }
    }

    private static Part randomPart(Random random) {
        Axis axis = Axis.values()[random.nextInt(3)];
        return switch (random.nextInt(4)) {
            case 0 -> Part.gearbox();
            case 1 -> Part.gear(axis, random.nextBoolean());
            default -> Part.shaft(axis);
        };
    }

    private long now;

    private List<Line> steps(int count, int millis) {
        List<Line> paused = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            now += millis;
            paused.addAll(grid.step(millis, now));
        }
        return paused;
    }

    private TestMotor motor(BlockPos pos, int direction, long force, int topSpeed, long buffer) {
        TestMotor motor = new TestMotor(force, buffer);
        grid.add(pos, Part.shaft(Axis.X));
        grid.addMotor(pos, new Engine(direction, force, topSpeed), motor);
        return motor;
    }

    private TestMachine machine(BlockPos pos, long force, long wanted) {
        TestMachine machine = new TestMachine(wanted);
        grid.add(pos, Part.shaft(Axis.X));
        grid.addMachine(pos, force, machine);
        return machine;
    }

    private static BlockPos at(int x, int y) {
        return new BlockPos(x, y, 0);
    }

    private static final class TestMotor implements Motor {
        private final long force;
        private long buffer;
        private long given;

        private TestMotor(long force, long buffer) {
            this.force = force;
            this.buffer = buffer;
        }

        @Override
        public long force() {
            return buffer > 0 ? force : 0;
        }

        @Override
        public long offer() {
            return buffer;
        }

        @Override
        public void take(long joules) {
            buffer -= joules;
            given += joules;
        }
    }

    private static final class TestMachine implements Device {
        private long wanted;
        private long got;

        private TestMachine(long wanted) {
            this.wanted = wanted;
        }

        @Override
        public long demand() {
            return wanted;
        }

        @Override
        public void receive(long joules) {
            wanted -= joules;
            got += joules;
        }
    }
}
