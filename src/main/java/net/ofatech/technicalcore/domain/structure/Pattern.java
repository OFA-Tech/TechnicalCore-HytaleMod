package net.ofatech.technicalcore.domain.structure;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;

/** A shape given place by place around its main block, which is not listed. */
public record Pattern(List<Part> parts) {

    public static final String AIR = "";

    public static final int MOST_PARTS = 125;

    /** The farthest a part may be from the main block along one axis. */
    public static final int REACH = 8;

    public Pattern {
        parts = List.copyOf(parts);
        Set<Offset> seen = new HashSet<>(Set.of(new Offset(0, 0, 0)));
        if (parts.size() > MOST_PARTS) {
            throw new IllegalArgumentException("A pattern has at most " + MOST_PARTS + " parts");
        }
        for (Part part : parts) {
            Offset at = part.at();
            if (Math.abs(at.right()) > REACH || Math.abs(at.up()) > REACH || Math.abs(at.back()) > REACH) {
                throw new IllegalArgumentException("A part is at most " + REACH + " blocks away: " + at);
            }
            if (!seen.add(at)) {
                throw new IllegalArgumentException("Two parts at one place, or one on the main block: " + at);
            }
        }
    }

    /** @param facing where the front of the main block points */
    public Check check(BlockPos main, Face facing, Site site) {
        if (facing.y() != 0) {
            Wrong lying = new Wrong(main, new Offset(0, 0, 0), Set.of(), Wrong.Why.UPRIGHT);
            return new Check(Check.State.NOT_COMPLETE, Set.of(), List.of(lying), List.of());
        }
        Map<BlockPos, Part> listed = new LinkedHashMap<>();
        for (Part part : parts) {
            listed.put(place(main, facing, part.at()), part);
        }
        Found found = new Found(site);
        found.ownership(main, new Offset(0, 0, 0), Set.of(), Set.of(main));
        listed.forEach((at, part) -> {
            Site.Cell cell = site.cell(at);
            if (cell == null) {
                found.unread.add(at);
                return;
            }
            Part home = listed.get(cell.origin());
            boolean sideCell = !cell.origin().equals(at);
            if (sideCell
                    ? home == null || !home.blocks().contains(cell.block())
                    : !part.blocks().contains(cell.block())) {
                found.wrong.add(new Wrong(at, part.at(), part.blocks(), Wrong.Why.BLOCK));
            } else if (!sideCell) {
                // Its side cells are asked about here, once, whether they are listed or not.
                found.ownership(at, part.at(), part.blocks(), cell.cells());
            }
        });
        return found.check();
    }

    private static BlockPos place(BlockPos main, Face facing, Offset at) {
        return new BlockPos(
                main.x() + at.right() * facing.z() - at.back() * facing.x(),
                main.y() + at.up(),
                main.z() - at.right() * facing.x() - at.back() * facing.z());
    }

    private static final class Found {
        private final Site site;
        private final Set<BlockPos> positions = new HashSet<>();
        private final List<Wrong> wrong = new ArrayList<>();
        private final List<BlockPos> unread = new ArrayList<>();

        private Found(Site site) {
            this.site = site;
        }

        /** Whether the cells of one right block are free and on land that allows it. */
        void ownership(BlockPos at, Offset offset, Set<String> wanted, Set<BlockPos> cells) {
            positions.addAll(cells);
            if (cells.stream().anyMatch(site::taken)) {
                wrong.add(new Wrong(at, offset, wanted, Wrong.Why.TAKEN));
                return;
            }
            List<Site.Land> land = cells.stream().map(site::land).toList();
            if (land.contains(Site.Land.FORBIDDEN)) {
                wrong.add(new Wrong(at, offset, wanted, Wrong.Why.FORBIDDEN));
            } else if (land.contains(Site.Land.UNKNOWN)) {
                unread.add(at);
            }
        }

        Check check() {
            Check.State state = !wrong.isEmpty()
                    ? Check.State.NOT_COMPLETE
                    : unread.isEmpty() ? Check.State.COMPLETE : Check.State.CANNOT_TELL;
            return new Check(state, state == Check.State.COMPLETE ? positions : Set.of(), wrong, unread);
        }
    }
}
