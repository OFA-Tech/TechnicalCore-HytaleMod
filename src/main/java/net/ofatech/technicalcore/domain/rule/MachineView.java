package net.ofatech.technicalcore.domain.rule;

import java.util.List;
import net.ofatech.technicalcore.domain.machine.TankLine;

/**
 * What a machine rule sees of its machine. Use it only during the call.
 *
 * @param tanks its tanks as its screen shows them
 */
public record MachineView(BlockView block, List<TankLine> tanks) {

    public MachineView {
        tanks = List.copyOf(tanks);
    }
}
