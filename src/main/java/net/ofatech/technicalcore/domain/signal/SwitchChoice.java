package net.ofatech.technicalcore.domain.signal;

import net.ofatech.technicalcore.domain.line.BlockPos;

/** A switch a machine could take, and its block type. Either a placed block ({@code at}) or a frequency
 * ({@code frequency}, with {@code at} null). */
public record SwitchChoice(BlockPos at, String type, String frequency) {

    public SwitchChoice(BlockPos at, String type) {
        this(at, type, null);
    }

    /** @return whether this choice is a ControlCore frequency rather than a placed block */
    public boolean isFrequency() {
        return frequency != null;
    }
}
