package net.ofatech.technicalcore.domain.event;

import net.ofatech.technicalcore.domain.machine.BlockAddress;

/**
 * Something that happened to a machine or a line. Listeners run on the thread of that world, after every machine of the
 * block grid had its turn. To place or break blocks, queue the work on the world instead of doing it in the listener.
 */
public interface BlockEvent extends DomainEvent {

    BlockAddress at();

    /** @return id of the block's entry in the addon lists */
    String type();
}
