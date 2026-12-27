package net.ofatech.technicalcore.domain.rotation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.rotation.FuseChoice.Pick;
import net.ofatech.technicalcore.domain.rotation.LineSpeed.State;
import net.ofatech.technicalcore.domain.rotation.Part.Axis;
import org.junit.jupiter.api.Test;

class FuseChoiceTest {

    private final ShaftLines lines = new ShaftLines();

    @Test
    void anOverloadedBranchIsCutAndTheRestTurns() {
        engine(at(0, 0), 1, 100, 60);
        load(at(1, 0), 60);
        fuse(at(2, 0), Axis.X);
        load(at(3, 0), 50);
        lines.update(0);

        assertThat(state(at(0, 0))).isEqualTo(State.OVERLOADED);
        assertThat(pick(at(0, 0), Set.of(at(2, 0)))).contains(new Pick(at(2, 0), Face.WEST));
    }

    @Test
    void nestedFusesPickTheSmallestBranchThatMakesTheRestTurn() {
        engine(at(0, 0), 1, 100, 60);
        load(at(1, 0), 50);
        fuse(at(2, 0), Axis.X);
        load(at(3, 0), 30);
        fuse(at(4, 0), Axis.X);
        load(at(5, 0), 40);
        lines.update(0);

        assertThat(state(at(0, 0))).isEqualTo(State.OVERLOADED);
        assertThat(pick(at(0, 0), Set.of(at(2, 0), at(4, 0)))).contains(new Pick(at(4, 0), Face.WEST));
    }

    @Test
    void sideBySideFusesPickTheSmallestSufficientBranch() {
        engine(at(0, 0), 1, 100, 60);
        lines.add(at(1, 0), Part.gearbox());
        fuse(at(2, 0), Axis.X);
        load(at(3, 0), 20);
        fuse(at(1, 1), Axis.Y);
        load(at(1, 2), Axis.Y, 60);
        fuse(at(1, -1), Axis.Y);
        load(at(1, -2), Axis.Y, 70);
        lines.update(0);

        assertThat(state(at(0, 0))).isEqualTo(State.OVERLOADED);
        assertThat(pick(at(0, 0), Set.of(at(2, 0), at(1, 1), at(1, -1)))).contains(new Pick(at(1, 1), Face.DOWN));
    }

    @Test
    void twoCutsNeededOpenTheLargestLoadFirstThenTheSecond() {
        engine(at(0, 0), 1, 100, 60);
        lines.add(at(1, 0), Part.gearbox());
        load(at(2, 0), 30);
        fuse(at(1, 1), Axis.Y);
        load(at(1, 2), Axis.Y, 80);
        fuse(at(1, -1), Axis.Y);
        load(at(1, -2), Axis.Y, 90);
        lines.update(0);

        assertThat(state(at(0, 0))).isEqualTo(State.OVERLOADED);
        assertThat(pick(at(0, 0), Set.of(at(1, 1), at(1, -1)))).contains(new Pick(at(1, -1), Face.UP));

        // Caller opens the chosen fuse and judges the remaining line again.
        lines.setFaces(at(1, -1), Part.end(Face.UP).joints());
        lines.update(1);
        assertThat(state(at(0, 0))).isEqualTo(State.OVERLOADED);
        assertThat(pick(at(0, 0), Set.of(at(1, 1)))).contains(new Pick(at(1, 1), Face.DOWN));

        lines.setFaces(at(1, 1), Part.end(Face.DOWN).joints());
        lines.update(2);
        assertThat(state(at(0, 0))).isEqualTo(State.TURNING);
        assertThat(pick(at(0, 0), Set.of())).isEmpty();
    }

    @Test
    void equalLoadTiePicksTheLowestPosition() {
        engine(at(0, 0), 1, 100, 60);
        lines.add(at(1, 0), Part.gearbox());
        fuse(at(1, 1), Axis.Y);
        load(at(1, 2), Axis.Y, 60);
        fuse(at(1, -1), Axis.Y);
        load(at(1, -2), Axis.Y, 60);
        lines.update(0);

        Set<BlockPos> highFirst = new LinkedHashSet<>();
        highFirst.add(at(1, 1));
        highFirst.add(at(1, -1));

        assertThat(state(at(0, 0))).isEqualTo(State.OVERLOADED);
        assertThat(pick(at(0, 0), highFirst)).contains(new Pick(at(1, -1), Face.UP));
    }

    @Test
    void aFuseInALoopNeverOpens() {
        engine(at(0, 0), 1, 100, 60);
        lines.add(at(1, 0), Part.gearbox());
        fuse(at(2, 0), Axis.X);
        lines.add(at(3, 0), Part.gearbox());
        lines.add(at(3, 1), Part.gearbox());
        load(at(2, 1), 150);
        lines.add(at(1, 1), Part.gearbox());
        lines.update(0);

        assertThat(state(at(0, 0))).isEqualTo(State.OVERLOADED);
        assertThat(pick(at(0, 0), Set.of(at(2, 0)))).isEmpty();
    }

    @Test
    void aFuseWithEnginesOnBothSidesNeverOpens() {
        engine(at(0, 0), 1, 50, 60);
        fuse(at(1, 0), Axis.X);
        load(at(2, 0), 150);
        engine(at(3, 0), 1, 50, 60);
        lines.update(0);

        assertThat(state(at(0, 0))).isEqualTo(State.OVERLOADED);
        assertThat(pick(at(0, 0), Set.of(at(1, 0)))).isEmpty();
    }

    @Test
    void gearsOnTheCutSideChangeHowLoadCounts() {
        engine(at(0, 0), 1, 150, 60);
        lines.add(at(1, 0), Part.gearbox());
        // Direct branch: 80 J/turn effective.
        fuse(at(2, 0), Axis.X);
        load(at(3, 0), 80);
        // Geared branch: 60 J/turn behind a 2x speed-up is 120 J/turn effective.
        fuse(at(1, 1), Axis.Y);
        lines.add(at(1, 2), Part.gear(Axis.Y, true));
        lines.add(at(2, 2), Part.gear(Axis.Y, false));
        load(at(2, 3), Axis.Y, 60);
        lines.update(0);

        assertThat(state(at(0, 0))).isEqualTo(State.OVERLOADED);
        assertThat(pick(at(0, 0), Set.of(at(2, 0), at(1, 1)))).contains(new Pick(at(2, 0), Face.WEST));
    }

    @Test
    void gearsOnTheEngineSideChangeHowLoadCounts() {
        engine(at(0, 0), 1, 150, 60);
        lines.add(at(1, 0), Part.gearbox());
        // Direct branch: 80 J/turn effective.
        fuse(at(2, 0), Axis.X);
        load(at(3, 0), 80);
        // Geared branch: 2x speed-up before the fuse makes 60 J/turn cost 120 J/turn.
        lines.add(at(1, 1), Part.gear(Axis.Y, true));
        lines.add(at(2, 1), Part.gear(Axis.Y, false));
        fuse(at(2, 2), Axis.Y);
        load(at(2, 3), Axis.Y, 60);
        lines.update(0);

        assertThat(state(at(0, 0))).isEqualTo(State.OVERLOADED);
        assertThat(pick(at(0, 0), Set.of(at(2, 0), at(2, 2)))).contains(new Pick(at(2, 0), Face.WEST));
    }

    @Test
    void aTurningLinePicksNothing() {
        engine(at(0, 0), 1, 100, 60);
        fuse(at(1, 0), Axis.X);
        load(at(2, 0), 50);
        lines.update(0);

        assertThat(state(at(0, 0))).isEqualTo(State.TURNING);
        assertThat(pick(at(0, 0), Set.of(at(1, 0)))).isEmpty();
    }

    @Test
    void aTiedLinePicksNothing() {
        engine(at(0, 0), 1, 100, 60);
        engine(at(1, 0), -1, 100, 60);
        fuse(at(2, 0), Axis.X);
        load(at(3, 0), 150);
        lines.update(0);

        assertThat(state(at(0, 0))).isEqualTo(State.TIED);
        assertThat(pick(at(0, 0), Set.of(at(2, 0)))).isEmpty();
    }

    @Test
    void aTooFastLinePicksNothing() {
        engine(at(0, 0), 1, 100, 1_000);
        lines.add(at(1, 0), Part.gear(Axis.X, true));
        lines.add(at(1, 1), Part.gear(Axis.X, false));
        fuse(at(2, 1), Axis.X);
        load(at(3, 1), 150);
        lines.update(0);

        assertThat(state(at(0, 0))).isEqualTo(State.TOO_FAST);
        assertThat(pick(at(0, 0), Set.of(at(2, 1)))).isEmpty();
    }

    @Test
    void contradictingGearsPickNothing() {
        engine(at(0, 0), 1, 100, 60);
        lines.add(at(1, 0), Part.gear(Axis.X, false));
        lines.add(at(1, 1), Part.gear(Axis.X, true));
        lines.add(at(2, 0), Part.gearbox());
        lines.add(at(2, 1), Part.gearbox());
        fuse(at(3, 0), Axis.X);
        load(at(4, 0), 150);
        lines.update(0);

        assertThat(state(at(0, 0))).isEqualTo(State.GEARS_CONTRADICT);
        assertThat(pick(at(0, 0), Set.of(at(3, 0)))).isEmpty();
    }

    @Test
    void gearsTooFarApartPickNothing() {
        engine(at(0, 0), 1, 100, 1);
        for (int i = 0; i < 21; i++) {
            lines.add(at(i + 1, i), Part.gear(Axis.X, false));
            lines.add(at(i + 1, i + 1), Part.gear(Axis.X, true));
        }
        fuse(at(22, 21), Axis.X);
        load(at(23, 21), 150);
        lines.update(0);

        assertThat(state(at(0, 0))).isEqualTo(State.GEARS_TOO_FAR);
        assertThat(pick(at(0, 0), Set.of(at(22, 21)))).isEmpty();
    }

    @Test
    void aLineWithNoForcePicksNothing() {
        engine(at(0, 0), 1, 100, 60);
        lines.setForce(at(0, 0), 0);
        fuse(at(1, 0), Axis.X);
        load(at(2, 0), 150);
        lines.update(0);

        assertThat(state(at(0, 0))).isEqualTo(State.NO_FORCE);
        assertThat(pick(at(0, 0), Set.of(at(1, 0)))).isEmpty();
    }

    private Optional<Pick> pick(BlockPos any, Set<BlockPos> fuses) {
        return FuseChoice.pick(lines, lines.lineAt(any), fuses);
    }

    private State state(BlockPos any) {
        return lines.speed(lines.lineAt(any)).state();
    }

    private void engine(BlockPos pos, int direction, long force, int topSpeed) {
        lines.add(pos, Part.shaft(Axis.X));
        lines.addEngine(pos, new Engine(direction, force, topSpeed));
        lines.setForce(pos, force);
    }

    private void fuse(BlockPos pos, Axis axis) {
        lines.add(pos, Part.shaft(axis));
    }

    private void load(BlockPos pos, long force) {
        load(pos, Axis.X, force);
    }

    private void load(BlockPos pos, Axis axis, long force) {
        lines.add(pos, Part.shaft(axis));
        lines.addLoad(pos, force);
    }

    private static BlockPos at(int x, int y) {
        return new BlockPos(x, y, 0);
    }
}
