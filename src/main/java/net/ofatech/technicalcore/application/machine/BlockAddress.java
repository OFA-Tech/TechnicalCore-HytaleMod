package net.ofatech.technicalcore.application.machine;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.ofatech.technicalcore.domain.line.BlockPos;

/** A block on the server, written as {@code world:x,y,z}. */
public record BlockAddress(String world, BlockPos pos) {

    private static final Pattern TEXT = Pattern.compile("(.+):(-?\\d+),(-?\\d+),(-?\\d+)");

    /** @return the address, or empty if the text is not one */
    public static Optional<BlockAddress> parse(String text) {
        Matcher parts = TEXT.matcher(text == null ? "" : text.strip());
        if (!parts.matches()) {
            return Optional.empty();
        }
        try {
            return Optional.of(new BlockAddress(
                    parts.group(1),
                    new BlockPos(
                            Integer.parseInt(parts.group(2)),
                            Integer.parseInt(parts.group(3)),
                            Integer.parseInt(parts.group(4)))));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    @Override
    public String toString() {
        return world + ":" + pos.x() + "," + pos.y() + "," + pos.z();
    }
}
