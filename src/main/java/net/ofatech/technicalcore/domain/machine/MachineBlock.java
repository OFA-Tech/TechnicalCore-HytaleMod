package net.ofatech.technicalcore.domain.machine;

import net.ofatech.technicalcore.domain.guard.Guard;

/**
 * Everything a machine, generator or battery block saves.
 *
 * @param type id of its entry in the addon lists, for example {@code mymod:crusher}. It may be gone.
 */
public record MachineBlock<D>(String type, Access access, D data) {

    public MachineBlock {
        Guard.notBlank(type, "type");
        Guard.notNull(access, "access");
        Guard.notNull(data, "data");
    }
}
