package net.ofatech.technicalcore.domain.structure;

import java.util.Set;

/** One place of a pattern, with the block ids that may stand there; {@link Pattern#AIR} for none. */
public record Part(Offset at, Set<String> blocks) {

    public Part {
        blocks = Set.copyOf(blocks);
        if (blocks.isEmpty()) {
            throw new IllegalArgumentException("A part needs a block that may stand there");
        }
    }
}
