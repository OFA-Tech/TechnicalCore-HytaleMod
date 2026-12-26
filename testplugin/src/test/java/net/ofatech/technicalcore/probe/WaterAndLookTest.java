package net.ofatech.technicalcore.probe;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.joml.Vector3d;
import org.joml.Vector3i;
import org.junit.jupiter.api.Test;

class WaterAndLookTest {

    @Test
    void waterGoesOnlyIntoACellWithNoBlockAndNoFluid() {
        assertThat(WaterCommands.isAir(0, 0)).isTrue();
        assertThat(WaterCommands.isAir(7, 0)).isFalse();
        assertThat(WaterCommands.isAir(0, 3)).isFalse();
    }

    @Test
    void removeTakesOnlyTheFluidTheProbePlaced() {
        assertThat(WaterCommands.isOurs(4, 4)).isTrue();
        assertThat(WaterCommands.isOurs(5, 4)).isFalse();
        assertThat(WaterCommands.isOurs(0, 4)).isFalse();
    }

    @Test
    void waterIsPutFiveBlocksAheadAtTheHeightOfTheFeet() {
        // Yaw 0 looks towards -Z.
        assertThat(WaterCommands.ahead(new Vector3d(10.5, 64.0, -2.5), 0)).isEqualTo(new Vector3i(10, 64, -8));
    }

    @Test
    void theLineNamesTheBlockAndItsPlace() {
        assertThat(LookProbe.line("Rock_Stone", new Vector3i(1, 2, 3))).isEqualTo("Ray: Rock_Stone at 1 2 3");
        assertThat(LookProbe.line(null, null)).isEqualTo("Ray: nothing within 32 blocks");
    }

    @Test
    void theLineIsSwitchedPerPlayerAndForgottenWhenThePlayerLeaves() {
        var one = UUID.randomUUID();
        var two = UUID.randomUUID();
        assertThat(LookProbe.toggle(one)).isTrue();
        assertThat(LookProbe.on(two)).isFalse();
        assertThat(LookProbe.toggle(one)).isFalse();
        LookProbe.toggle(two);
        LookProbe.forget(two);
        assertThat(LookProbe.on(two)).isFalse();
    }
}
