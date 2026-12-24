package net.ofatech.technicalcore.domain.line;

import java.util.Comparator;

/** A block position inside one block grid. Its order decides who gets an indivisible remainder. */
public record BlockPos(int x, int y, int z) implements Comparable<BlockPos> {

    private static final Comparator<BlockPos> ORDER =
            Comparator.comparingInt(BlockPos::x).thenComparingInt(BlockPos::y).thenComparingInt(BlockPos::z);

    public BlockPos next(Face face) {
        return new BlockPos(x + face.x(), y + face.y(), z + face.z());
    }

    @Override
    public int compareTo(BlockPos other) {
        return ORDER.compare(this, other);
    }
}
