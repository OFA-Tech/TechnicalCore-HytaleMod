package net.ofatech.technicalcore.domain.rotation;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.line.Line;
import net.ofatech.technicalcore.domain.line.Lines;
import net.ofatech.technicalcore.domain.rotation.Gearing.Turn;
import net.ofatech.technicalcore.domain.rotation.LineSpeed.State;

/** Picks which closed fuse opens on an overloaded line. */
public final class FuseChoice {

    /**
     * @param fuse the fuse to open
     * @param kept the face of the fuse pointing toward the side that stays joined
     */
    public record Pick(BlockPos fuse, Face kept) {}

    private record Candidate(BlockPos fuse, Face kept, long cutLoad, boolean turns) {}

    private FuseChoice() {}

    /**
     * Chooses one fuse to open on an overloaded line. A fuse is eligible only if removing it splits the line into a
     * side with engines and a side with machines and no engine. Among fuses whose removal alone lets the rest turn, the
     * one with the smallest load behind it wins; otherwise the one with the largest load behind it. Ties pick the
     * lowest position.
     */
    public static Optional<Pick> pick(ShaftLines lines, Line line, Set<BlockPos> fuses) {
        if (line == null || lines.speed(line) == null || lines.speed(line).state() != State.OVERLOADED) {
            return Optional.empty();
        }
        Set<BlockPos> engines = Set.copyOf(lines.engines(line));
        Set<BlockPos> loads = Set.copyOf(lines.loads(line));
        Candidate bestTurning = null;
        Candidate bestFallback = null;
        for (BlockPos fuse : fuses) {
            Candidate candidate = judge(lines, line, fuse, engines, loads);
            if (candidate == null) {
                continue;
            }
            if (candidate.turns()) {
                if (bestTurning == null
                        || candidate.cutLoad() < bestTurning.cutLoad()
                        || candidate.cutLoad() == bestTurning.cutLoad()
                                && candidate.fuse().compareTo(bestTurning.fuse()) < 0) {
                    bestTurning = candidate;
                }
            } else {
                if (bestFallback == null
                        || candidate.cutLoad() > bestFallback.cutLoad()
                        || candidate.cutLoad() == bestFallback.cutLoad()
                                && candidate.fuse().compareTo(bestFallback.fuse()) < 0) {
                    bestFallback = candidate;
                }
            }
        }
        Candidate chosen = bestTurning != null ? bestTurning : bestFallback;
        return Optional.ofNullable(chosen).map(candidate -> new Pick(candidate.fuse(), candidate.kept()));
    }

    private static Candidate judge(
            ShaftLines lines, Line line, BlockPos fuse, Set<BlockPos> engines, Set<BlockPos> loads) {
        Set<BlockPos> members = line.members();
        if (!members.contains(fuse)) {
            return null;
        }
        Lines graph = lines.graph();
        List<Face> faces = new ArrayList<>(2);
        for (Face face : graph.openFaces(fuse)) {
            if (graph.connects(fuse, face) && members.contains(fuse.next(face))) {
                faces.add(face);
            }
        }
        if (faces.size() != 2) {
            return null;
        }
        Face firstFace = faces.get(0);
        Face secondFace = faces.get(1);
        Set<BlockPos> firstSide = walk(graph, members, fuse.next(firstFace), fuse, fuse.next(secondFace));
        if (firstSide == null) {
            return null;
        }
        Set<BlockPos> secondSide = new HashSet<>(members);
        secondSide.remove(fuse);
        secondSide.removeAll(firstSide);
        boolean firstHasEngine = intersects(firstSide, engines);
        boolean secondHasEngine = intersects(secondSide, engines);
        if (firstHasEngine == secondHasEngine) {
            return null;
        }
        Face keptFace = firstHasEngine ? firstFace : secondFace;
        Set<BlockPos> keptSide = firstHasEngine ? firstSide : secondSide;
        Set<BlockPos> cutSide = firstHasEngine ? secondSide : firstSide;
        if (!intersects(cutSide, loads)) {
            return null;
        }
        Map<BlockPos, Turn> turns = lines.gearing(line).turns();
        long cutLoad = 0;
        for (BlockPos pos : cutSide) {
            if (loads.contains(pos)) {
                cutLoad += lines.loadOf(pos) << turns.get(pos).doublings();
            }
        }
        boolean turnsAfter = lines.speedOf(keptSide).state() == State.TURNING;
        return new Candidate(fuse, keptFace, cutLoad, turnsAfter);
    }

    /** Returns null if the walk reaches {@code other}, meaning the fuse is part of a loop. */
    private static Set<BlockPos> walk(
            Lines graph, Set<BlockPos> members, BlockPos start, BlockPos blocked, BlockPos other) {
        Set<BlockPos> seen = new HashSet<>(Set.of(start));
        Deque<BlockPos> open = new ArrayDeque<>(List.of(start));
        while (!open.isEmpty()) {
            BlockPos pos = open.poll();
            for (Face face : graph.openFaces(pos)) {
                if (!graph.connects(pos, face)) {
                    continue;
                }
                BlockPos next = pos.next(face);
                if (next.equals(blocked) || !members.contains(next)) {
                    continue;
                }
                if (next.equals(other)) {
                    return null;
                }
                if (seen.add(next)) {
                    open.add(next);
                }
            }
        }
        return seen;
    }

    private static boolean intersects(Set<BlockPos> side, Set<BlockPos> targets) {
        for (BlockPos pos : targets) {
            if (side.contains(pos)) {
                return true;
            }
        }
        return false;
    }
}
