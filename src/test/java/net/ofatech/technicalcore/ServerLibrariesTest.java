package net.ofatech.technicalcore;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The server gives mods its own Gson, so tests on another version can pass what fails in game. */
class ServerLibrariesTest {

    @Test
    void testsRunOnTheGsonTheServerShips() throws IOException {
        List<URL> copies = Collections.list(
                getClass().getClassLoader().getResources("com/google/gson/internal/GsonBuildConfig.class"));
        assertThat(copies)
                .as("the server jar's Gson and the one declared for tests")
                .hasSizeGreaterThan(1);
        List<String> versions = new ArrayList<>();
        for (URL copy : copies) {
            try (var in = copy.openStream()) {
                var found = java.util.regex.Pattern.compile("\\d+\\.\\d+\\.\\d+")
                        .matcher(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.ISO_8859_1));
                assertThat(found.find()).isTrue();
                versions.add(found.group());
            }
        }
        assertThat(versions).containsOnly(versions.getFirst());
    }
}
