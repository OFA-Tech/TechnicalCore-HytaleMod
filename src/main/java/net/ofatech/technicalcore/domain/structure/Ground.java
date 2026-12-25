package net.ofatech.technicalcore.domain.structure;

import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.model.PlayerId;

/** What the game tells about the places of a structure. It can change nothing. */
public interface Ground {

    /** @return what stands there, or null if it is not loaded */
    Site.Cell cell(BlockPos at);

    /** @return a number that rises when a block near {@code at} changes. A shortcut only: not every change may count */
    long changes(BlockPos at);

    /** @return a number that rises when any claim is made, changed or deleted */
    long claimChanges();

    /** @return whether {@code owner}, or nobody if null, may build there */
    Site.Land land(PlayerId owner, BlockPos at);
}
