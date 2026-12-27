package net.ofatech.technicalcore.domain.rotation;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.line.Line;
import net.ofatech.technicalcore.domain.line.Lines;
import net.ofatech.technicalcore.domain.rotation.LineSpeed.State;
import net.ofatech.technicalcore.domain.rotation.Part.Joint;

/**
 * How fast every part of a line turns compared with the slowest one.
 *
 * @param turns every part, or empty if the gears do not fit
 * @param fastest the fastest part, the first of them in position order
 * @param problem why the gears do not fit, or null
 */
record Gearing(Map<BlockPos, Turn> turns, BlockPos fastest, LineSpeed problem) {

    /**
     * @param doublings how often the speed of the slowest part doubles to get this one's
     * @param sign 1 if it turns like the first part of the line, -1 if the other way
     */
    record Turn(int doublings, int sign) {}

    /** Walks the line once, from its first part. */
    static Gearing of(Line line, Lines lines, Map<BlockPos, Part> parts) {
        return of(line.members(), lines, parts);
    }

    static Gearing of(Set<BlockPos> members, Lines lines, Map<BlockPos, Part> parts) {
        BlockPos start = Collections.min(members);
        Map<BlockPos, Turn> turns = new HashMap<>(Map.of(start, new Turn(0, 1)));
        Deque<BlockPos> open = new ArrayDeque<>(List.of(start));
        while (!open.isEmpty()) {
            BlockPos pos = open.poll();
            for (Face face : lines.openFaces(pos)) {
                if (!lines.connects(pos, face)) {
                    continue;
                }
                BlockPos next = pos.next(face);
                if (!members.contains(next)) {
                    continue;
                }
                Turn turn = pass(turns.get(pos), parts.get(pos), face, parts.get(next));
                Turn known = turns.putIfAbsent(next, turn);
                if (known == null) {
                    open.add(next);
                } else if (!known.equals(turn)) {
                    return broken(
                            State.GEARS_CONTRADICT,
                            List.of(pos, next).stream().sorted().toList());
                }
            }
        }
        return compared(turns);
    }

    private static Turn pass(Turn from, Part part, Face face, Part next) {
        if (part.joints().get(face) == Joint.SHAFT) {
            return from;
        }
        int faster = (part.large() ? 1 : 0) - (next.large() ? 1 : 0);
        return new Turn(from.doublings() + faster, -from.sign());
    }

    private static Gearing compared(Map<BlockPos, Turn> turns) {
        int least = turns.values().stream().mapToInt(Turn::doublings).min().orElseThrow();
        int most = turns.values().stream().mapToInt(Turn::doublings).max().orElseThrow();
        BlockPos fastest = turns.entrySet().stream()
                .filter(entry -> entry.getValue().doublings() == most)
                .map(Map.Entry::getKey)
                .min(BlockPos::compareTo)
                .orElseThrow();
        if (most - least > LineSpeed.MAX_DOUBLINGS) {
            return broken(State.GEARS_TOO_FAR, List.of(fastest));
        }
        turns.replaceAll((pos, turn) -> new Turn(turn.doublings() - least, turn.sign()));
        return new Gearing(turns, fastest, null);
    }

    private static Gearing broken(State state, List<BlockPos> at) {
        return new Gearing(Map.of(), null, LineSpeed.still(state, 0, 0, 0, at));
    }
}
