package net.ofatech.technicalcore.domain.save;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SaveFormatTest {

    /** Version 1 called it "Old", version 2 "Joules", and version 3 counts in thousands. */
    private static final SaveFormat<Long> FORMAT = new SaveFormat<>(
            value -> Map.of("Kilojoules", value),
            values -> (Long) values.get("Kilojoules"),
            List.of(
                    values -> {
                        values.put("Joules", values.remove("Old"));
                        return values;
                    },
                    values -> {
                        values.put("Kilojoules", (Long) values.remove("Joules") / 1_000);
                        return values;
                    }));

    @Test
    void whatWasWrittenIsReadBack() {
        SavedData saved = FORMAT.write(7L);

        assertThat(saved).isEqualTo(new SavedData(3, Map.of("Kilojoules", 7L)));
        assertThat(FORMAT.read(saved).value().value()).isEqualTo(7);
    }

    @Test
    void olderDataIsUpgradedStepByStep() {
        assertThat(FORMAT.read(new SavedData(1, Map.of("Old", 5_000L))).value().value())
                .isEqualTo(5);
        assertThat(FORMAT.read(new SavedData(2, Map.of("Joules", 5_000L)))
                        .value()
                        .value())
                .isEqualTo(5);
    }

    @Test
    void newerDataIsKeptUntouchedAndSaysWhy() {
        SavedData newer = new SavedData(4, Map.of("Unknown", List.of("a", "b")));

        Loaded<Long> loaded = FORMAT.read(newer);

        assertThat(loaded.value().error().code()).isEqualTo("Save.Newer");
        assertThat(loaded.saved()).isEqualTo(newer);
    }

    @Test
    void dataThatCannotBeUpgradedIsKeptAsItWasBeforeTheFirstStep() {
        SavedData broken = new SavedData(1, Map.of("Old", "text"));

        Loaded<Long> loaded = FORMAT.read(broken);

        assertThat(loaded.value().error().code()).isEqualTo("Save.Broken");
        assertThat(loaded.saved()).isEqualTo(new SavedData(1, Map.of("Old", "text")));
    }

    @Test
    void missingValuesAndImpossibleVersionsAreBroken() {
        assertThat(FORMAT.read(new SavedData(3, Map.of())).value().error().code())
                .isEqualTo("Save.Broken");
        assertThat(FORMAT.read(new SavedData(0, Map.of("Kilojoules", 1L)))
                        .value()
                        .error()
                        .code())
                .isEqualTo("Save.Broken");
    }

    @Test
    void savedDataCannotBeChangedFromOutside() {
        List<Object> list = new ArrayList<>(List.of("a"));
        SavedData saved = new SavedData(1, Map.of("List", list));

        list.add("b");

        assertThat(saved.values()).isEqualTo(Map.of("List", List.of("a")));
    }
}
