package net.ofatech.technicalcore.domain.rotation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.rotation.LineSpeed.State;
import net.ofatech.technicalcore.domain.rotation.Part.Axis;
import org.junit.jupiter.api.Test;

class ShaftLinesTest {

    private static final long RPM = LineSpeed.ONE_RPM;

    private final ShaftLines lines = new ShaftLines();

    @Test
    void aShaftPassesTheSpeedOnAtItsEndsOnly() {
        engine(at(0, 0), 1, 100, 60);
        lines.add(at(1, 0), Part.shaft(Axis.X));
        lines.add(at(2, 0), Part.shaft(Axis.X));
        lines.add(at(1, 1), Part.shaft(Axis.X));
        lines.update(0);

        assertThat(lines.speedOf(at(2, 0))).isEqualTo(60 * RPM);
        assertThat(lines.lineAt(at(1, 1))).isNotSameAs(lines.lineAt(at(1, 0)));
        assertThat(lines.speedOf(at(1, 1))).isZero();
    }

    @Test
    void gearsSideBySideTurnInOppositeDirectionsAndChangeSpeedTwoToOne() {
        engine(at(0, 0), 1, 100, 60);
        lines.add(at(1, 0), Part.gear(Axis.X, true));
        lines.add(at(1, 1), Part.gear(Axis.X, false));
        lines.add(at(1, 2), Part.gear(Axis.X, false));
        lines.update(0);

        assertThat(lines.speedOf(at(1, 0))).isEqualTo(60 * RPM);
        assertThat(lines.speedOf(at(1, 1))).isEqualTo(-120 * RPM);
        assertThat(lines.speedOf(at(1, 2))).isEqualTo(120 * RPM);
    }

    @Test
    void gearsThatPointDifferentWaysDoNotTouch() {
        lines.add(at(0, 0), Part.gear(Axis.X, false));
        lines.add(at(0, 1), Part.gear(Axis.Z, false));
        lines.update(0);

        assertThat(lines.lineAt(at(0, 0))).isNotSameAs(lines.lineAt(at(0, 1)));
    }

    @Test
    void aGearboxTurnsTheCorner() {
        engine(at(0, 0), 1, 100, 60);
        lines.add(at(1, 0), Part.gearbox());
        lines.add(at(1, 1), Part.shaft(Axis.Y));
        lines.update(0);

        assertThat(lines.speedOf(at(1, 1))).isEqualTo(60 * RPM);
    }

    @Test
    void halvedSpeedsStayExact() {
        engine(at(0, 0), 1, 100, 60);
        // Small beside large halves the speed; the large one drives the next small one on its shaft.
        for (int i = 0; i < 3; i++) {
            lines.add(at(i + 1, i), Part.gear(Axis.X, false));
            lines.add(at(i + 1, i + 1), Part.gear(Axis.X, true));
        }
        lines.update(0);

        assertThat(lines.speedOf(at(3, 3))).isEqualTo(-15 * RPM / 2);
        assertThat(LineSpeed.tenths(lines.speedOf(at(3, 3)))).isEqualTo(-75);
    }

    @Test
    void aLoopThatFitsTurnsAndOneThatDoesNotStopsWithBothPositions() {
        engine(at(0, 0), 1, 100, 60);
        lines.add(at(1, 0), Part.gear(Axis.X, false));
        lines.add(at(1, 1), Part.gear(Axis.X, true));
        lines.add(new BlockPos(1, 0, 1), Part.gear(Axis.X, false));
        lines.add(new BlockPos(1, 1, 1), Part.gear(Axis.X, true));
        lines.update(0);
        assertThat(speed().state()).isEqualTo(State.TURNING);

        // Two gearboxes force both gears to turn the same way.
        lines.add(at(2, 0), Part.gearbox());
        lines.add(at(2, 1), Part.gearbox());
        lines.update(0);

        assertThat(speed().state()).isEqualTo(State.GEARS_CONTRADICT);
        assertThat(speed().at()).hasSize(2);
        assertThat(speed().at().get(0)).isNotEqualTo(speed().at().get(1));
        assertThat(lines.speedOf(at(1, 0))).isZero();

        lines.remove(at(2, 1));
        lines.update(0);
        assertThat(speed().state()).isEqualTo(State.TURNING);
    }

    @Test
    void aGearRowAtTheLimitTurnsAndOnePastItNamesItsFastestPart() {
        gearRow(20);
        assertThat(speed().state()).isEqualTo(State.TURNING);
        assertThat(Math.abs(lines.speedOf(at(20, 20)))).isEqualTo(RPM >> 20);

        lines.add(at(21, 20), Part.gear(Axis.X, false));
        lines.add(at(21, 21), Part.gear(Axis.X, true));
        lines.update(0);
        assertThat(speed().state()).isEqualTo(State.GEARS_TOO_FAR);
        assertThat(speed().at()).containsExactly(at(0, 0));
    }

    @Test
    void aHundredDoublingsStopWithAPosition() {
        gearRow(100);

        assertThat(speed().state()).isEqualTo(State.GEARS_TOO_FAR);
        assertThat(speed().at()).containsExactly(at(0, 0));
    }

    @Test
    void theFastestSpeedThatCarriesTheLoadWins() {
        engine(at(0, 0), 1, 1_000, 60);
        engine(at(1, 0), 1, 10, 200);
        load(at(2, 0), 10);
        lines.update(0);
        assertThat(speed().speed()).isEqualTo(200 * RPM);

        // A small fast engine cannot stop a strong slow line: both help at the slower speed.
        lines.remove(at(2, 0));
        load(at(2, 0), 1_005);
        lines.update(0);
        assertThat(speed().speed()).isEqualTo(60 * RPM);
        assertThat(speed().force()).isEqualTo(1_010);
    }

    @Test
    void anOverloadedLineStopsWithBothForcesAndResumesByItself() {
        engine(at(0, 0), 1, 100, 60);
        load(at(1, 0), 150);
        lines.update(0);
        assertThat(speed()).isEqualTo(new LineSpeed(State.OVERLOADED, 0, 1, 100, 150, List.of()));

        engine(at(2, 0), 1, 100, 60);
        lines.update(0);
        assertThat(speed().state()).isEqualTo(State.TURNING);
    }

    @Test
    void gearsNeverAddPower() {
        engine(at(0, 0), 1, 100, 60);
        lines.add(at(1, 0), Part.gear(Axis.X, true));
        lines.add(at(1, 1), Part.gear(Axis.X, false));
        load(at(2, 1), 51);
        lines.update(0);
        assertThat(speed().state()).isEqualTo(State.OVERLOADED);

        lines.remove(at(2, 1));
        load(at(2, 1), 50);
        lines.update(0);
        assertThat(speed().state()).isEqualTo(State.TURNING);
    }

    @Test
    void halfTheSpeedMeansTwiceTheForce() {
        engine(at(0, 0), 1, 100, 60);
        lines.add(at(1, 0), Part.gear(Axis.X, false));
        lines.add(at(1, 1), Part.gear(Axis.X, true));
        load(at(2, 1), 200);
        lines.update(0);
        assertThat(speed().state()).isEqualTo(State.TURNING);
        assertThat(speed().force()).isEqualTo(200);

        lines.remove(at(2, 1));
        load(at(2, 1), 201);
        lines.update(0);
        assertThat(speed().state()).isEqualTo(State.OVERLOADED);
    }

    @Test
    void theStrongerDirectionWinsAlsoWithoutFuel() {
        engine(at(0, 0), 1, 100, 60);
        engine(at(1, 0), -1, 99, 60);
        lines.update(0);
        assertThat(speed().direction()).isEqualTo(1);
        assertThat(speed().force()).isEqualTo(100);

        lines.setForce(at(0, 0), 0);
        lines.update(0);
        assertThat(speed().state()).isEqualTo(State.NO_FORCE);
        assertThat(speed().speed()).isZero();
        assertThat(speed().direction()).isEqualTo(1);
        assertThat(lines.isAgainst(at(0, 0))).isFalse();
        assertThat(lines.isAgainst(at(1, 0))).isTrue();
    }

    @Test
    void anExactTieNamesTheFirstEngineOfEachSide() {
        engine(at(0, 0), 1, 60, 60);
        engine(at(1, 0), 1, 40, 60);
        engine(at(2, 0), -1, 50, 60);
        engine(at(3, 0), -1, 50, 60);
        lines.update(0);

        assertThat(speed().state()).isEqualTo(State.TIED);
        assertThat(speed().at()).containsExactly(at(0, 0), at(2, 0));
    }

    @Test
    void enginesOnBothSidesOfAGearPairHelpWhenTheyTurnTheRightWay() {
        engine(at(0, 0), 1, 100, 60);
        engine(at(0, 1), -1, 100, 60);
        lines.add(at(1, 0), Part.gear(Axis.X, false));
        lines.add(at(1, 1), Part.gear(Axis.X, false));
        lines.update(0);

        assertThat(speed().force()).isEqualTo(200);
    }

    @Test
    void aSpeedThatTurnsAPartTooFastIsSkipped() {
        engine(at(0, 0), 1, 100, 1_000);
        lines.add(at(1, 0), Part.gear(Axis.X, true));
        lines.add(at(1, 1), Part.gear(Axis.X, false));
        lines.update(0);
        assertThat(speed().state()).isEqualTo(State.TOO_FAST);
        assertThat(speed().at()).containsExactly(at(1, 1));

        engine(at(-1, 0), 1, 1, 500);
        lines.update(0);
        assertThat(speed().speed()).isEqualTo(500 * RPM);
    }

    @Test
    void anEngineThatChangesOnEveryTickIsReadEveryFiveSecondsWithItsNewestForce() {
        engine(at(0, 0), 1, 1_000, 60);
        lines.update(0);
        int calculated = 0;
        for (int tick = 1; tick <= 200; tick++) {
            LineSpeed before = speed();
            lines.setForce(at(0, 0), 1_000 - tick);
            lines.update(tick * 50L);
            if (speed().force() != before.force()) {
                calculated++;
                assertThat(speed().force()).isEqualTo(1_000 - tick);
            }
        }

        // At 50 ms, because it was quiet before, and at 5,050 ms.
        assertThat(calculated).isEqualTo(2);
    }

    @Test
    void aWaitingEngineChangeIsReadLaterWithoutAnotherChange() {
        engine(at(0, 0), 1, 100, 60);
        lines.update(0);
        lines.setForce(at(0, 0), 50);
        lines.update(100);
        lines.setForce(at(0, 0), 0);
        lines.update(5_099);
        assertThat(speed().force()).isEqualTo(50);

        lines.update(5_100);
        assertThat(speed().state()).isEqualTo(State.NO_FORCE);
    }

    @Test
    void changedBlocksCountAtOnceWhileAnEngineChangeWaits() {
        engine(at(0, 0), 1, 100, 60);
        lines.update(0);
        lines.setForce(at(0, 0), 50);
        lines.update(100);

        load(at(1, 0), 80);
        lines.update(150);

        assertThat(speed().state()).isEqualTo(State.OVERLOADED);
    }

    @Test
    void aLineWithoutEnginesStandsStill() {
        load(at(0, 0), 5);
        lines.update(0);

        assertThat(speed()).isEqualTo(new LineSpeed(State.NO_FORCE, 0, 0, 0, 5, List.of()));
    }

    @Test
    void theScreenRoundsToOneDecimal() {
        assertThat(LineSpeed.tenths(15 * RPM / 2)).isEqualTo(75);
        assertThat(LineSpeed.tenths(RPM / 16)).isEqualTo(1);
        assertThat(LineSpeed.tenths(RPM >> 20)).isZero();
    }

    /** The first part is the fastest: every stage halves the speed. */
    @Test
    void behindAReversingGearTheEngineThatFacesTheSameWayIsTheOneAgainst() {
        engine(at(0, 0), 1, 100, 60);
        lines.add(at(1, 0), Part.gear(Axis.X, false));
        lines.add(at(1, 1), Part.gear(Axis.X, false));
        engine(at(2, 1), 1, 50, 60);
        lines.update(0);
        assertThat(lines.isAgainst(at(0, 0))).isFalse();
        assertThat(lines.isAgainst(at(2, 1))).isTrue();

        lines.remove(at(2, 1));
        engine(at(2, 1), -1, 50, 60);
        lines.update(0);
        assertThat(lines.isAgainst(at(2, 1))).isFalse();
    }

    @Test
    void aSpeedIsShownWithOneDecimalAndNeverAsZeroWhileItTurns() {
        assertThat(LineSpeed.text(0)).isEqualTo("0.0");
        assertThat(LineSpeed.text(-15 * RPM / 2)).isEqualTo("-7.5");
        assertThat(LineSpeed.text(60 * RPM)).isEqualTo("60.0");
        assertThat(LineSpeed.text(1)).isEqualTo("< 0.1");
        assertThat(LineSpeed.text(-1)).isEqualTo("< 0.1");
    }

    private void gearRow(int stages) {
        engine(at(0, 0), 1, 100, 1);
        for (int i = 0; i < stages; i++) {
            lines.add(at(i + 1, i), Part.gear(Axis.X, false));
            lines.add(at(i + 1, i + 1), Part.gear(Axis.X, true));
        }
        lines.update(0);
    }

    private LineSpeed speed() {
        return lines.speed(lines.lineAt(at(0, 0)));
    }

    private void engine(BlockPos pos, int direction, long force, int topSpeed) {
        lines.add(pos, Part.shaft(Axis.X));
        lines.addEngine(pos, new Engine(direction, force, topSpeed));
        lines.setForce(pos, force);
    }

    private void load(BlockPos pos, long force) {
        lines.add(pos, Part.shaft(Axis.X));
        lines.addLoad(pos, force);
    }

    private static BlockPos at(int x, int y) {
        return new BlockPos(x, y, 0);
    }
}
