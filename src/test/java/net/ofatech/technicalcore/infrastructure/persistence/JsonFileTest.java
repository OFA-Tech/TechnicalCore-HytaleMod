package net.ofatech.technicalcore.infrastructure.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JsonFileTest {

    @TempDir
    Path folder;

    @Test
    void aSaveThatGsonThrowsOnIsLoggedAndKeepsTheOldFile() throws IOException {
        Path file = folder.resolve("data.json");
        Files.writeString(file, "{\"old\":1.0}");
        RecordingLog log = new RecordingLog();

        // Gson refuses NaN by throwing, as it does with its own exception when the disk fails mid-write.
        boolean saved = new JsonFile(file, log, "numbers")
                .write(Map.of("new", Double.NaN), new TypeToken<Map<String, Double>>() {}.getType());

        assertThat(saved).isFalse();
        assertThat(log.contains("Could not save numbers")).isTrue();
        assertThat(file).hasContent("{\"old\":1.0}");
    }
}
