package net.ofatech.technicalcore.domain.machine;

import java.util.Set;
import net.ofatech.technicalcore.domain.guard.Guard;
import net.ofatech.technicalcore.domain.line.Face;

/**
 * Everything a machine, generator or battery block saves.
 *
 * @param type id of its entry in the addon lists, for example {@code mymod:crusher}. It may be gone.
 * @param closed the faces that connect to no cable
 */
public record MachineBlock<D>(String type, Access access, Set<Face> closed, D data) {

    public MachineBlock {
        Guard.notBlank(type, "type");
        Guard.notNull(access, "access");
        closed = Set.copyOf(closed);
        Guard.notNull(data, "data");
    }

    /** With every face open. */
    public MachineBlock(String type, Access access, D data) {
        this(type, access, Set.of(), data);
    }
}
