package net.ofatech.technicalcore.domain.machine;

import net.ofatech.technicalcore.domain.liquid.Contents;

/**
 * One tank of a machine as its screen shows it.
 *
 * @param contents with a capacity of 0 if the machine's entry is gone, so no size is known
 */
public record TankLine(boolean input, Contents contents) {

    public String textKey() {
        if (contents.capacity() == 0) {
            return input ? "technicalcore.ui.tankInKept" : "technicalcore.ui.tankOutKept";
        }
        if (contents.content() == null) {
            return input ? "technicalcore.ui.tankInEmpty" : "technicalcore.ui.tankOutEmpty";
        }
        return input ? "technicalcore.ui.tankIn" : "technicalcore.ui.tankOut";
    }

    /** @return whether it holds more than its size, which an upgrade taken out or an admin can cause */
    public boolean over() {
        return contents.capacity() > 0 && contents.amount() > contents.capacity();
    }
}
