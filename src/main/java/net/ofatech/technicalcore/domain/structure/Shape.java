package net.ofatech.technicalcore.domain.structure;

import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;

/** What has to stand around a main block. {@link Pattern} is the one kind there is now. */
public sealed interface Shape permits Pattern {

    /** @param facing where the front of the main block points */
    Check check(BlockPos main, Face facing, Site site);
}
