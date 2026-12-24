package net.ofatech.technicalcore.domain.line;

/** One of the six sides of a block. */
public enum Face {
    EAST(1, 0, 0),
    WEST(-1, 0, 0),
    UP(0, 1, 0),
    DOWN(0, -1, 0),
    SOUTH(0, 0, 1),
    NORTH(0, 0, -1);

    private final int x;
    private final int y;
    private final int z;

    Face(int x, int y, int z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int z() {
        return z;
    }

    /** @return 1 if it points along the positive direction of its axis, otherwise -1 */
    public int sign() {
        return x + y + z;
    }

    public Face opposite() {
        return switch (this) {
            case EAST -> WEST;
            case WEST -> EAST;
            case UP -> DOWN;
            case DOWN -> UP;
            case SOUTH -> NORTH;
            case NORTH -> SOUTH;
        };
    }
}
