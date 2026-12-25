package net.ofatech.technicalcore.domain.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.energy.PowerGrid;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import org.junit.jupiter.api.Test;

/** The real blocks on a real line, with every joule counted. */
class DevicesOnGridTest {

    private static final Set<Face> ALL = EnumSet.allOf(Face.class);
    private static final StoreType BATTERY = StoreType.of(PowerKind.ELECTRICITY, 1_000_000, 2_000);

    private final PowerGrid grid = PowerGrid.electricity();

    @Test
    void aGeneratorFillsTheMachineThenTheCableThenTheBattery() {
        Generator generator = new Generator(1_000, 1_000, new GeneratorData(10_000, 0, 0));
        Machine<String> machine = new Machine<>(1_000, new MachineData<>(1, List.of(), List.of(), 0, List.of()));
        Battery battery = new Battery(BATTERY, 0);
        grid.lines().add(new BlockPos(0, 0, 0), new Cable(1_000, 10_000), ALL, 0);
        grid.attach(new BlockPos(1, 0, 0), generator, ALL);
        grid.attach(new BlockPos(-1, 0, 0), machine, ALL);
        grid.attach(new BlockPos(0, 1, 0), battery, ALL);

        for (int i = 0; i < 210; i++) {
            generator.step(50, () -> 0);
            grid.step(50);
        }

        assertThat(machine.data().energy()).isEqualTo(1_000);
        assertThat(battery.energy()).isPositive();
        assertThat(machine.data().energy()
                        + battery.energy()
                        + generator.data().energy()
                        + grid.lines().total())
                .isEqualTo(10_000);
    }

    @Test
    void aBatteryGivesAtMostItsPower() {
        Battery battery = new Battery(BATTERY, 500_000);
        Machine<String> machine = new Machine<>(100_000, new MachineData<>(1, List.of(), List.of(), 0, List.of()));
        grid.lines().add(new BlockPos(0, 0, 0), new Cable(1_000, 10_000), ALL, 0);
        grid.attach(new BlockPos(1, 0, 0), battery, ALL);
        grid.attach(new BlockPos(-1, 0, 0), machine, ALL);

        for (int i = 0; i < 20; i++) {
            grid.step(50);
        }

        assertThat(machine.data().energy()).isEqualTo(2_000);
        assertThat(battery.energy()).isEqualTo(498_000);
    }

    @Test
    void aBatteryAboveItsLimitOnlyGives() {
        Battery battery = new Battery(StoreType.of(PowerKind.ELECTRICITY, 100, 2_000), 500);
        grid.lines().add(new BlockPos(0, 0, 0), new Cable(1_000, 10_000), ALL, 1_000);
        grid.attach(new BlockPos(1, 0, 0), battery, ALL);

        grid.step(1_000);

        assertThat(battery.energy()).isEqualTo(500);
    }
}
