package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.ofatech.technicalcore.application.machine.Readout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** A missing text would show its key to the player. */
class ScreenTextsTest {

    private static final Path LANGUAGES = Path.of("src/main/resources/Server/Languages");
    private static final Pattern ERROR_CODE = Pattern.compile("\\(\\s*\"(Machine\\.\\w+)\"");

    @ParameterizedTest
    @ValueSource(strings = {"en-US", "pt-BR", "es-ES"})
    void everyStateAndRefusalHasAText(String language) throws IOException {
        Set<String> wanted = new TreeSet<>();
        for (Readout.State state : Readout.State.values()) {
            wanted.add("state." + state);
        }
        Set<String> codes = errorCodes();
        assertThat(codes).contains("Machine.Private", "Machine.TooFar", "Machine.NotEnoughItems");
        codes.forEach(code -> wanted.add("error." + code));

        assertThat(texts(language)).containsExactlyInAnyOrderElementsOf(wanted);
    }

    private static Set<String> errorCodes() throws IOException {
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            Set<String> codes = new TreeSet<>();
            for (Path file :
                    files.filter(path -> path.toString().endsWith(".java")).toList()) {
                ERROR_CODE.matcher(Files.readString(file)).results().forEach(found -> codes.add(found.group(1)));
            }
            return codes;
        }
    }

    /** @return the keys of states and refusals that have a text */
    private static Set<String> texts(String language) throws IOException {
        return Files.readAllLines(LANGUAGES.resolve(language).resolve("technicalcore.lang")).stream()
                .map(line -> line.split("=", 2))
                .filter(parts -> parts.length == 2 && !parts[1].isBlank())
                .map(parts -> parts[0].strip())
                .filter(key -> key.startsWith("state.") || key.startsWith("error."))
                .collect(Collectors.toSet());
    }
}
