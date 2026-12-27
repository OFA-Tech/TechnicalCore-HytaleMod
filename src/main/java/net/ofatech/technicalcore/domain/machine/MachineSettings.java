package net.ofatech.technicalcore.domain.machine;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.signal.Run;

/**
 * What the wrench copies from a block. Never its owner, its private setting, its trusted list or its upgrades.
 *
 * @param from where it was copied; a switch is only used again in the same world
 * @param closed the closed faces, or null to leave the faces as they are
 * @param run when the machine runs, or null if the block is no machine
 * @param switchAt the place of its switch, or null
 * @param switchFrequency the ControlCore frequency its switch listens to, or null
 */
public record MachineSettings(
        BlockAddress from,
        Set<Face> closed,
        List<Readout.Channel> sides,
        Run run,
        BlockPos switchAt,
        String switchFrequency) {

    public MachineSettings(
            BlockAddress from, Set<Face> closed, List<Readout.Channel> sides, Run run, BlockPos switchAt) {
        this(from, closed, sides, run, switchAt, null);
    }

    public MachineSettings {
        Objects.requireNonNull(from, "from");
        closed = closed == null ? null : Set.copyOf(closed);
        sides = sides == null
                ? List.of()
                : sides.stream()
                        .map(channel -> new Readout.Channel(
                                channel.id(),
                                channel.oneWay(),
                                channel.faces() == null ? Map.of() : Map.copyOf(channel.faces())))
                        .toList();
    }

    /** @return the ControlCore frequency the switch listens to, or null */
    public String switchFrequency() {
        return switchFrequency;
    }
}
