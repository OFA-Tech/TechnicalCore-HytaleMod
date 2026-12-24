package net.ofatech.technicalcore.domain.machine;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.ofatech.technicalcore.domain.line.BlockPos;

/**
 * A block on the server, written as {@code world:x,y,z}, or {@code world[grid]:x,y,z} on something that moves.
 *
 * @param grid what moves, or empty for the world itself. It is another one after a restart, so do not save it.
 * @param pos the position in that grid
 */
public record BlockAddress(String world, String grid, BlockPos pos) {

    private static final Pattern TEXT = Pattern.compile("(.+?)(?:\\[([^\\[\\]]+)])?:(-?\\d+),(-?\\d+),(-?\\d+)");

    /** A block of the world itself. */
    public BlockAddress(String world, BlockPos pos) {
        this(world, "", pos);
    }

    /** @return the address, or empty if the text is not one */
    public static Optional<BlockAddress> parse(String text) {
        Matcher parts = TEXT.matcher(text == null ? "" : text.strip());
        if (!parts.matches()) {
            return Optional.empty();
        }
        try {
            return Optional.of(new BlockAddress(
                    parts.group(1),
                    parts.group(2) == null ? "" : parts.group(2),
                    new BlockPos(
                            Integer.parseInt(parts.group(3)),
                            Integer.parseInt(parts.group(4)),
                            Integer.parseInt(parts.group(5)))));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    @Override
    public String toString() {
        return world + (grid.isEmpty() ? "" : "[" + grid + "]") + ":" + pos.x() + "," + pos.y() + "," + pos.z();
    }
}
