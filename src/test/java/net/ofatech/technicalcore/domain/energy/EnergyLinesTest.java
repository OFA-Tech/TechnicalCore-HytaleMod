package net.ofatech.technicalcore.domain.energy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.line.Line;
import org.junit.jupiter.api.Test;

class EnergyLinesTest {

    private static final Set<Face> ALL = EnumSet.allOf(Face.class);
    private static final Cable CABLE = new Cable(1_000, 10_000);

    private final EnergyLines lines = new EnergyLines();

    @Test
    void touchingCablesShareOneStore() {
        add(0, 300);
        add(1, 0);
        lines.update();

        assertThat(lines.lineAt(at(0))).isSameAs(lines.lineAt(at(1)));
        assertThat(lines.status(lines.lineAt(at(0))).stored()).isEqualTo(300);
        assertThat(lines.status(lines.lineAt(at(0))).capacity()).isEqualTo(2_000);
    }

    @Test
    void cablesThatDoNotTouchStayApart() {
        add(0, 300);
        add(2, 100);
        lines.update();

        assertThat(lines.lineAt(at(0))).isNotSameAs(lines.lineAt(at(2)));
    }

    @Test
    void joiningTwoLinesAddsTheirStores() {
        add(0, 300);
        add(2, 100);
        lines.update();
        add(1, 0);
        lines.update();

        assertThat(lines.status(lines.lineAt(at(2))).stored()).isEqualTo(400);
        assertThat(lines.all()).hasSize(1);
    }

    @Test
    void aClosedFaceSeparatesTwoCables() {
        lines.add(at(0), CABLE, EnumSet.complementOf(EnumSet.of(Face.EAST)), 300);
        add(1, 100);
        lines.update();

        assertThat(lines.all()).hasSize(2);

        lines.setFaces(at(0), ALL);
        lines.update();

        assertThat(lines.all()).hasSize(1);
        assertThat(lines.total()).isEqualTo(400);

        lines.setFaces(at(1), EnumSet.complementOf(EnumSet.of(Face.WEST)));
        lines.update();

        assertThat(lines.all()).hasSize(2);
        assertThat(lines.total()).isEqualTo(400);
    }

    @Test
    void aBrokenCableGivesItsShareToTheCablesItTouched() {
        add(0, 100);
        add(1, 101);
        add(2, 100);
        lines.update();

        assertThat(lines.breakCable(at(1))).isZero();
        lines.update();

        assertThat(lines.status(lines.lineAt(at(0))).stored()).isEqualTo(151);
        assertThat(lines.status(lines.lineAt(at(2))).stored()).isEqualTo(150);
    }

    @Test
    void takingDownAWholeLineReportsEverythingItStillHeldAsLost() {
        add(0, 1_000);
        add(1, 1_000);
        lines.update();

        assertThat(lines.breakCable(at(0))).isZero();
        assertThat(lines.status(lines.lineAt(at(1))).stored()).isEqualTo(2_000);
        assertThat(lines.breakCable(at(1))).isEqualTo(2_000);
        assertThat(lines.total()).isZero();
    }

    @Test
    void anUnloadedCableTakesItsShareAndBringsItBack() {
        add(0, 200);
        add(1, 200);
        lines.update();

        long share = lines.unload(at(1));
        lines.update();

        assertThat(share).isEqualTo(200);
        assertThat(lines.total()).isEqualTo(200);

        add(1, share);
        lines.update();

        assertThat(lines.status(lines.lineAt(at(0))).stored()).isEqualTo(400);
    }

    @Test
    void sharesFollowTheSizeOfEachCableAfterEnergyMoved() {
        lines.add(at(0), new Cable(1_000, 10_000), ALL, 0);
        lines.add(at(1), new Cable(3_000, 10_000), ALL, 0);
        lines.step(Step.first(1_000), offering(401));

        assertThat(lines.share(at(0))).isEqualTo(101);
        assertThat(lines.share(at(1))).isEqualTo(300);
    }

    @Test
    void theWeakestCableSetsTheLimitAndIsNamed() {
        add(0, 1_000);
        lines.add(at(1), new Cable(1_000, 500), ALL, 1_000);
        lines.update();

        assertThat(lines.status(lines.lineAt(at(0))).watts()).isEqualTo(500);
        assertThat(lines.status(lines.lineAt(at(0))).weakest()).isEqualTo(at(1));

        RecordingPorts ports = new RecordingPorts(new LineLoad(List.of(5_000L), List.of(), List.of()));
        lines.step(Step.first(100), ports);

        assertThat(ports.flows).singleElement().satisfies(flow -> {
            assertThat(flow.delivered()).containsExactly(50L);
            assertThat(flow.atLimit()).isTrue();
        });
    }

    @Test
    void aLineThatFailsPausesAloneAndMovesNothing() {
        add(0, 100);
        add(5, 100);
        lines.update();
        Line bad = lines.lineAt(at(0));
        Line good = lines.lineAt(at(5));
        List<Line> asked = new ArrayList<>();
        EnergyLines.Ports ports = new EnergyLines.Ports() {
            @Override
            public LineLoad load(Line line) {
                asked.add(line);
                if (line == bad) {
                    throw new IllegalStateException("broken addon");
                }
                return new LineLoad(List.of(10L), List.of(), List.of());
            }

            @Override
            public void apply(Line line, LineFlow flow) {}
        };

        lines.step(Step.first(1_000), ports);
        lines.step(Step.first(1_000), ports);

        assertThat(lines.status(bad).stored()).isEqualTo(100);
        assertThat(lines.status(bad).pausedBy()).hasMessage("broken addon");
        assertThat(lines.status(good).stored()).isEqualTo(80);
        assertThat(asked).containsExactlyInAnyOrder(bad, good, good);

        lines.resume(bad);

        assertThat(lines.status(bad).pausedBy()).isNull();
    }

    @Test
    void changingAPausedLineLetsItTryAgain() {
        add(0, 100);
        lines.step(Step.first(1_000), failing());
        assertThat(lines.status(lines.lineAt(at(0))).pausedBy()).isNotNull();

        add(1, 0);
        lines.update();

        assertThat(lines.status(lines.lineAt(at(0))).pausedBy()).isNull();
    }

    @Test
    void aSecondCableOnTheSameSpotIsRefusedAndChangesNothing() {
        add(0, 100);

        assertThatThrownBy(() -> add(0, 500)).isInstanceOf(DomainException.class);
        assertThat(lines.total()).isEqualTo(100);
    }

    @Test
    void cablesWithImpossibleNumbersAreRefused() {
        assertThatThrownBy(() -> new Cable(0, 1)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new Cable(1, 0)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new Cable(1, 1, -1)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> new Cable(Cable.MAX + 1, 1)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> add(0, -1)).isInstanceOf(DomainException.class);
    }

    private void add(int x, long share) {
        lines.add(at(x), CABLE, ALL, share);
    }

    private static BlockPos at(int x) {
        return new BlockPos(x, 0, 0);
    }

    private static EnergyLines.Ports offering(long joules) {
        return new RecordingPorts(new LineLoad(List.of(), List.of(joules), List.of()));
    }

    private static EnergyLines.Ports failing() {
        return new EnergyLines.Ports() {
            @Override
            public LineLoad load(Line line) {
                throw new IllegalStateException("broken addon");
            }

            @Override
            public void apply(Line line, LineFlow flow) {}
        };
    }

    private static final class RecordingPorts implements EnergyLines.Ports {
        private final LineLoad load;
        private final List<LineFlow> flows = new ArrayList<>();

        RecordingPorts(LineLoad load) {
            this.load = load;
        }

        @Override
        public LineLoad load(Line line) {
            return load;
        }

        @Override
        public void apply(Line line, LineFlow flow) {
            flows.add(flow);
        }
    }
}
