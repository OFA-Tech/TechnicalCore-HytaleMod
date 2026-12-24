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
}
