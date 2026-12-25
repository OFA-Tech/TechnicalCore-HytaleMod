package net.ofatech.technicalcore.domain.energy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.AbstractList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import org.junit.jupiter.api.Test;

class PowerGridTest {

    private static final Set<Face> ALL = EnumSet.allOf(Face.class);
    private static final Cable CABLE = new Cable(1_000, 10_000);

    private final PowerGrid grid = PowerGrid.electricity();

    /** Wants or offers a fixed amount until it is used up. */
    private static final class Fake implements Device {
        private long wants;
        private long has;
        private boolean broken;

        private Fake(long wants, long has) {
            this.wants = wants;
            this.has = has;
        }

        @Override
        public long demand() {
            if (broken) {
                throw new IllegalStateException("broken");
            }
            return wants;
        }

        @Override
        public void receive(long joules) {
            wants -= joules;
        }

        @Override
        public long offer() {
            return has;
        }

        @Override
        public void take(long joules) {
            has -= joules;
        }
    }

    private static final class FakeBattery implements Device {
        private long energy;

        @Override
        public LineLoad.Battery battery(Step step) {
            return new LineLoad.Battery(energy, 10_000, step.joules(2_000));
        }

        @Override
        public void change(long joules) {
            energy += joules;
        }
    }

    @Test
    void aRuleCannotAnswerOneThingToTheCheckAndAnotherAfterIt() {
        Fake generator = new Fake(0, 100);
        Fake machine = new Fake(1_000, 0);
        PowerGrid shifty = PowerGrid.of((load, stored, capacity, limit) -> {
            LineFlow flow = load.plan(stored, capacity, limit);
            return new LineFlow(
                    flow.stored(),
                    onceHonest(flow.delivered()),
                    flow.taken(),
                    flow.batteryChanges(),
                    flow.lost(),
                    false);
        });
        shifty.lines().add(new BlockPos(1, 0, 0), CABLE, ALL, 0);
        shifty.attach(new BlockPos(0, 0, 0), generator, ALL);
        shifty.attach(new BlockPos(2, 0, 0), machine, ALL);

        shifty.step(50);

        long received = 1_000 - machine.wants;
        assertThat(received + shifty.lines().total()).isEqualTo(100 - generator.has);
    }

    @Test
    void aRuleThatTakesADeviceAwayWhileAskedLosesNothing() {
        Fake generator = new Fake(0, 100);
        Fake machine = new Fake(1_000, 0);
        PowerGrid[] built = new PowerGrid[1];
        built[0] = PowerGrid.of((load, stored, capacity, limit) -> {
            built[0].detach(new BlockPos(2, 0, 0));
            return load.plan(stored, capacity, limit);
        });
        built[0].lines().add(new BlockPos(1, 0, 0), CABLE, ALL, 0);
        built[0].attach(new BlockPos(0, 0, 0), generator, ALL);
        built[0].attach(new BlockPos(2, 0, 0), machine, ALL);

        assertThat(built[0].step(50)).hasSize(1);

        assertThat(1_000 - machine.wants + built[0].lines().total()).isEqualTo(100 - generator.has);
    }

    @Test
    void aRuleThatTakesACableAwayWhileAskedDoublesNothing() {
        PowerGrid[] built = new PowerGrid[1];
        long[] carried = new long[1];
        built[0] = PowerGrid.of((load, stored, capacity, limit) -> {
            carried[0] += built[0].lines().unload(new BlockPos(2, 0, 0));
            return load.plan(stored, capacity, limit);
        });
        built[0].lines().add(new BlockPos(1, 0, 0), CABLE, ALL, 300);
        built[0].lines().add(new BlockPos(2, 0, 0), CABLE, ALL, 200);

        built[0].step(50);

        assertThat(built[0].lines().total() + carried[0]).isEqualTo(500);
    }

    /** Each entry is true the first time it is read and 500 more from then on. */
    private static List<Long> onceHonest(List<Long> honest) {
        Set<Integer> read = new HashSet<>();
        return new AbstractList<>() {
            @Override
            public Long get(int index) {
                return honest.get(index) + (read.add(index) ? 0 : 500);
            }

            @Override
            public int size() {
                return honest.size();
            }
        };
    }

    @Test
    void energyFlowsFromAGeneratorThroughACableToAMachine() {
        Fake generator = new Fake(0, 300);
        Fake machine = new Fake(200, 0);
        cable(1);
        grid.attach(new BlockPos(0, 0, 0), generator, ALL);
        grid.attach(new BlockPos(2, 0, 0), machine, ALL);

        steps(2);

        assertThat(machine.wants).isZero();
        assertThat(generator.has).isZero();
        assertThat(grid.lines().total()).isEqualTo(100);
    }

    @Test
    void aMachineTouchingTheSameLineTwiceIsServedOnce() {
        Fake machine = new Fake(100, 0);
        grid.lines().add(new BlockPos(0, 0, 0), CABLE, ALL, 1_000);
        grid.lines().add(new BlockPos(0, 1, 0), CABLE, ALL, 0);
        grid.lines().add(new BlockPos(1, 1, 0), CABLE, ALL, 0);
        grid.attach(new BlockPos(1, 0, 0), machine, ALL);

        steps(1);

        assertThat(machine.wants).isZero();
        assertThat(grid.lines().total()).isEqualTo(900);
    }

    @Test
    void aMachineBetweenTwoLinesNeverGetsMoreThanItWants() {
        Fake machine = new Fake(100, 0);
        grid.lines().add(new BlockPos(0, 0, 0), CABLE, ALL, 500);
        grid.lines().add(new BlockPos(2, 0, 0), CABLE, ALL, 500);
        grid.attach(new BlockPos(1, 0, 0), machine, ALL);

        steps(1);

        assertThat(machine.wants).isZero();
        assertThat(grid.lines().total()).isEqualTo(900);
    }

    @Test
    void aClosedFaceOnEitherSideCutsTheMachineOff() {
        Fake closedMachine = new Fake(100, 0);
        Fake behindClosedCable = new Fake(100, 0);
        grid.lines().add(new BlockPos(1, 0, 0), CABLE, EnumSet.of(Face.EAST), 500);
        grid.attach(new BlockPos(2, 0, 0), closedMachine, EnumSet.of(Face.UP));
        grid.attach(new BlockPos(0, 0, 0), behindClosedCable, ALL);

        steps(1);

        assertThat(closedMachine.wants).isEqualTo(100);
        assertThat(behindClosedCable.wants).isEqualTo(100);
    }

    @Test
    void machinesAndCablesCanComeAndGoBetweenSteps() {
        Fake machine = new Fake(100, 0);
        grid.lines().add(new BlockPos(1, 0, 0), CABLE, ALL, 500);
        steps(1);
        grid.attach(new BlockPos(3, 0, 0), machine, ALL);
        steps(1);
        assertThat(machine.wants).isEqualTo(100);

        cable(2);
        steps(1);
        assertThat(machine.wants).isZero();

        machine.wants = 100;
        grid.detach(new BlockPos(3, 0, 0));
        steps(1);
        assertThat(machine.wants).isEqualTo(100);
    }

    @Test
    void closingACableFaceTakesEffect() {
        Fake machine = new Fake(100, 0);
        grid.lines().add(new BlockPos(1, 0, 0), CABLE, ALL, 500);
        grid.attach(new BlockPos(2, 0, 0), machine, ALL);
        steps(1);
        machine.wants = 100;

        grid.lines().setFaces(new BlockPos(1, 0, 0), EnumSet.of(Face.WEST));
        steps(1);

        assertThat(machine.wants).isEqualTo(100);
    }

    @Test
    void aBatteryFillsWithWhatIsLeftOver() {
        FakeBattery battery = new FakeBattery();
        Fake generator = new Fake(0, 1_050);
        cable(1);
        grid.attach(new BlockPos(0, 0, 0), generator, ALL);
        grid.attach(new BlockPos(2, 0, 0), battery, ALL);

        steps(20);

        assertThat(battery.energy + grid.lines().total()).isEqualTo(1_050);
        assertThat(battery.energy).isEqualTo(50);
    }

    @Test
    void aBrokenMachinePausesOnlyItsOwnLine() {
        Fake broken = new Fake(100, 0);
        broken.broken = true;
        Fake fine = new Fake(100, 0);
        grid.lines().add(new BlockPos(0, 0, 0), CABLE, ALL, 500);
        grid.attach(new BlockPos(1, 0, 0), broken, ALL);
        grid.lines().add(new BlockPos(9, 0, 0), CABLE, ALL, 500);
        grid.attach(new BlockPos(10, 0, 0), fine, ALL);

        steps(1);

        assertThat(fine.wants).isZero();
        assertThat(grid.lines()
                        .status(grid.lines().lineAt(new BlockPos(0, 0, 0)))
                        .pausedBy())
                .hasMessage("broken");
        assertThat(grid.lines().total()).isEqualTo(900);
    }

    @Test
    void removingTheFaultyMachineStartsItsLineAgain() {
        Fake broken = new Fake(100, 0);
        broken.broken = true;
        Fake fine = new Fake(100, 0);
        grid.lines().add(new BlockPos(1, 0, 0), CABLE, ALL, 500);
        grid.attach(new BlockPos(0, 0, 0), broken, ALL);
        grid.attach(new BlockPos(2, 0, 0), fine, ALL);
        steps(1);
        assertThat(fine.wants).isEqualTo(100);

        grid.detach(new BlockPos(0, 0, 0));
        steps(1);

        assertThat(fine.wants).isZero();
    }

    private void cable(int x) {
        grid.lines().add(new BlockPos(x, 0, 0), CABLE, ALL, 0);
    }

    private void steps(int count) {
        for (int i = 0; i < count; i++) {
            grid.step(50);
        }
    }
}
