package net.ofatech.technicalcore.domain.line;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Blocks that are connected to each other. Only {@link Lines} changes it. */
public final class Line {

    final Set<BlockPos> blocks;

    Line(Set<BlockPos> blocks) {
        this.blocks = new HashSet<>(blocks);
    }

    public Set<BlockPos> members() {
        return Collections.unmodifiableSet(blocks);
    }
}
