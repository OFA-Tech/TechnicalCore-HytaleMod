package net.ofatech.technicalcore.domain.line;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.ofatech.technicalcore.domain.guard.DomainException;

/**
 * Finds which blocks of one grid are connected. It knows nothing about what flows through them.
 *
 * <p>Changes are collected and handled together by {@link #update}. Until then a new block has no line, and the
 * remaining blocks of a cut line still share the old one. Not thread safe: use it on the world thread.
 */
public final class Lines {

    /** Told about every line that changes during {@link #update}. */
    public interface Changes {

        /** A new line with a single block. */
        void created(Line line);

        /** {@code piece} was cut off from {@code from}. Both already hold their final blocks of this cut. */
        void split(Line from, Line piece);

        /** {@code gone} became part of {@code into}. */
        void joined(Line into, Line gone);
    }

    private static final class Node {
        /** What each open face is; only faces of the same kind connect. */
        private Map<Face, Object> open;

        private Line line;

        private Node(Map<Face, Object> open) {
            this.open = open;
        }
    }

    private final Map<BlockPos, Node> nodes = new HashMap<>();
    private final Set<BlockPos> changed = new LinkedHashSet<>();

    /** Adds a block whose open faces connect to every other open face. */
    public void add(BlockPos pos, Set<Face> openFaces) {
        add(pos, oneKind(openFaces));
    }

    /** @param kinds what each open face is; two faces connect only if theirs are equal */
    public void add(BlockPos pos, Map<Face, ?> kinds) {
        Map<Face, Object> open = new EnumMap<>(Face.class);
        open.putAll(kinds);
        if (nodes.putIfAbsent(pos, new Node(open)) != null) {
            throw new DomainException("There is already a block at " + pos);
        }
        changed.add(pos);
    }

    public void remove(BlockPos pos) {
        List<BlockPos> neighbours = connected(pos);
        Node node = nodes.remove(pos);
        if (node.line != null) {
            node.line.blocks.remove(pos);
        }
        changed.remove(pos);
        changed.addAll(neighbours);
    }

    public void setFaces(BlockPos pos, Set<Face> openFaces) {
        setFaces(pos, oneKind(openFaces));
    }

    /** Replaces the open faces and what each of them is, for example a shaft's teeth on one face. */
    public void setFaces(BlockPos pos, Map<Face, ?> kinds) {
        changed.addAll(connected(pos));
        changed.add(pos);
        Map<Face, Object> open = new EnumMap<>(Face.class);
        open.putAll(kinds);
        node(pos).open = open;
    }

    /** @return the faces that can connect, in a fixed order */
    public Set<Face> openFaces(BlockPos pos) {
        return Collections.unmodifiableSet(node(pos).open.keySet());
    }

    /** @return the blocks directly connected to this one, in position order */
    public List<BlockPos> connected(BlockPos pos) {
        List<BlockPos> result = new ArrayList<>();
        for (Face face : node(pos).open.keySet()) {
            if (connects(pos, face)) {
                result.add(pos.next(face));
            }
        }
        Collections.sort(result);
        return result;
    }

    /** @return whether this face is connected to the block beside it */
    public boolean connects(BlockPos pos, Face face) {
        Object kind = node(pos).open.get(face);
        Node other = nodes.get(pos.next(face));
        return kind != null && other != null && kind.equals(other.open.get(face.opposite()));
    }

    /** @return the block's line, or null if there is no block or it was added after the last update */
    public Line lineAt(BlockPos pos) {
        Node node = nodes.get(pos);
        return node == null ? null : node.line;
    }

    public void update(Changes changes) {
        Map<Line, Set<BlockPos>> cuts = new LinkedHashMap<>();
        for (BlockPos pos : changed) {
            Line line = lineAt(pos);
            if (line != null) {
                cuts.computeIfAbsent(line, key -> new LinkedHashSet<>()).add(pos);
            }
        }
        cuts.forEach((line, ends) -> cut(line, ends, changes));
        for (BlockPos pos : changed) {
            join(pos, changes);
        }
        changed.clear();
    }

    /** Every piece of a cut line contains at least one of the ends, so searching from those is enough. */
    private void cut(Line line, Set<BlockPos> ends, Changes changes) {
        while (ends.size() > 1) {
            Set<BlockPos> found = search(line, ends);
            if (found.containsAll(ends)) {
                return;
            }
            Line piece = new Line(found);
            line.blocks.removeAll(found);
            found.forEach(pos -> nodes.get(pos).line = piece);
            ends.removeAll(found);
            changes.split(line, piece);
        }
    }

    /** Walks from the first end and stops early once all ends are found. */
    private Set<BlockPos> search(Line line, Set<BlockPos> ends) {
        BlockPos start = ends.iterator().next();
        Set<BlockPos> found = new HashSet<>(Set.of(start));
        Deque<BlockPos> open = new ArrayDeque<>(found);
        int missing = ends.size() - 1;
        while (missing > 0 && !open.isEmpty()) {
            for (BlockPos next : connected(open.poll())) {
                if (lineAt(next) == line && found.add(next)) {
                    open.add(next);
                    if (ends.contains(next)) {
                        missing--;
                    }
                }
            }
        }
        return found;
    }

    private void join(BlockPos pos, Changes changes) {
        Node node = nodes.get(pos);
        if (node.line == null) {
            node.line = new Line(Set.of(pos));
            changes.created(node.line);
        }
        for (BlockPos next : connected(pos)) {
            Line other = lineAt(next);
            if (other == null || other == node.line) {
                continue;
            }
            boolean otherIsLarger = other.blocks.size() > node.line.blocks.size();
            Line into = otherIsLarger ? other : node.line;
            Line gone = otherIsLarger ? node.line : other;
            into.blocks.addAll(gone.blocks);
            gone.blocks.forEach(moved -> nodes.get(moved).line = into);
            changes.joined(into, gone);
        }
    }

    private Node node(BlockPos pos) {
        Node node = nodes.get(pos);
        if (node == null) {
            throw new DomainException("There is no block at " + pos);
        }
        return node;
    }

    private static Map<Face, Object> oneKind(Set<Face> faces) {
        Map<Face, Object> open = new EnumMap<>(Face.class);
        faces.forEach(face -> open.put(face, true));
        return open;
    }
}
