package net.ofatech.technicalcore.domain.energy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.save.SavedData;
import org.junit.jupiter.api.Test;

class CableDataTest {

    @Test
    void aCableIsReadBack() {
        CableData cable = new CableData(700, Set.of(Face.UP, Face.NORTH));

        assertThat(CableData.FORMAT.read(CableData.FORMAT.write(cable)).value().value())
                .isEqualTo(cable);
    }

    @Test
    void aCableThatMakesNoSenseIsKeptUntouched() {
        SavedData negative = new SavedData(1, Map.of("Energy", -1L, "Closed", List.of()));
        SavedData noSuchFace = new SavedData(1, Map.of("Energy", 1L, "Closed", List.of("SIDEWAYS")));

        for (SavedData saved : List.of(negative, noSuchFace)) {
            assertThat(CableData.FORMAT.read(saved).value().error().code()).isEqualTo("Save.Broken");
            assertThat(CableData.FORMAT.read(saved).saved()).isEqualTo(saved);
        }
    }

    private static final Cable SMALL = new Cable(100, 10);

    @Test
    void aHeatPipeIsNeverHotterWhenItsBlockNowTakesLessPerDegree() {
        CableData saved = new CableData(1_000, Set.of(), 200);

        assertThat(saved.shareIn(SMALL, true)).isEqualTo(500);
        assertThat(saved.shareIn(new Cable(400, 10), true)).isEqualTo(1_000);
    }

    @Test
    void heatDoesNotBecomeElectricityWhenTheBlockChangesItsKind() {
        assertThat(new CableData(1_000, Set.of(), 200).shareIn(SMALL, false)).isZero();
        assertThat(new CableData(1_000, Set.of()).shareIn(SMALL, true)).isZero();
        assertThat(new CableData(1_000, Set.of()).shareIn(SMALL, false)).isEqualTo(1_000);
    }

    @Test
    void whatAHeatPipeTakesPerDegreeIsSaved() {
        CableData saved = new CableData(1_000, Set.of(), 200);

        assertThat(CableData.FORMAT.read(CableData.FORMAT.write(saved)).value().value())
                .isEqualTo(saved);
    }
}
