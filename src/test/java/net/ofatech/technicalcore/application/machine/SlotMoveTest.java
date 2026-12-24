package net.ofatech.technicalcore.application.machine;

import static net.ofatech.technicalcore.application.machine.SlotMove.ANYWHERE;
import static net.ofatech.technicalcore.application.machine.SlotMove.Side.BAG;
import static net.ofatech.technicalcore.application.machine.SlotMove.Side.BLOCK;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The block has the inputs 0 and 1 and the output 2. The bag has 4 slots. */
class SlotMoveTest {

    private static String check(SlotMove.Side from, int slot, SlotMove.Side to, int target) {
        var result = new SlotMove(from, slot, to, target).check(2, 3, 4);
        return result.isSuccess() ? "ok" : result.error().code();
    }

    @Test
    void itemsGoIntoInputsAndOutOfEverySlot() {
        assertThat(check(BAG, 3, BLOCK, 0)).isEqualTo("ok");
        assertThat(check(BAG, 0, BLOCK, 1)).isEqualTo("ok");
        assertThat(check(BLOCK, 0, BAG, 3)).isEqualTo("ok");
        assertThat(check(BLOCK, 2, BAG, 0)).isEqualTo("ok");
        assertThat(check(BLOCK, 0, BLOCK, 1)).isEqualTo("ok");
        assertThat(check(BAG, 0, BAG, 3)).isEqualTo("ok");
    }

    @Test
    void nothingGoesIntoAnOutput() {
        assertThat(check(BAG, 0, BLOCK, 2)).isEqualTo("Machine.OutputOnly");
        assertThat(check(BLOCK, 0, BLOCK, 2)).isEqualTo("Machine.OutputOnly");
    }

    @Test
    void slotsThatDoNotExistAreRefused() {
        assertThat(check(BAG, 4, BLOCK, 0)).isEqualTo("Machine.NoSuchSlot");
        assertThat(check(BAG, -1, BLOCK, 0)).isEqualTo("Machine.NoSuchSlot");
        assertThat(check(BLOCK, 3, BAG, 0)).isEqualTo("Machine.NoSuchSlot");
        assertThat(check(BAG, 0, BLOCK, 3)).isEqualTo("Machine.NoSuchSlot");
        assertThat(check(BLOCK, 0, BAG, 4)).isEqualTo("Machine.NoSuchSlot");
        assertThat(check(BLOCK, 0, BAG, -2)).isEqualTo("Machine.NoSuchSlot");
        assertThat(check(BAG, 65_536, BLOCK, 0)).isEqualTo("Machine.NoSuchSlot");
    }

    @Test
    void aDoubleClickMovesToTheFirstSlotWithRoom() {
        assertThat(check(BAG, 0, BLOCK, ANYWHERE)).isEqualTo("ok");
        assertThat(check(BLOCK, 2, BAG, ANYWHERE)).isEqualTo("ok");
        assertThat(check(BAG, 9, BLOCK, ANYWHERE)).isEqualTo("Machine.NoSuchSlot");
    }
}
