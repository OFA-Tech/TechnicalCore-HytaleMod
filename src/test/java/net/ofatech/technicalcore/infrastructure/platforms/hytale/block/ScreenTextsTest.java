package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.machine.OwnBlocks;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.signal.Signal;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.FakeSettings;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** A missing text would show its key to the player. */
class ScreenTextsTest {

    private static final Path LANGUAGES = Path.of("src/main/resources/Server/Languages");
    private static final Pattern ERROR_CODE = Pattern.compile("\\(\\s*\"(Machine\\.\\w+)\"");

    private static final Pattern REASON = Pattern.compile("\"technicalcore\\.(reason\\.\\w+)\"");
    private static final Pattern UI_TEXT = Pattern.compile("technicalcore\\.((?:ui|stock)\\.\\w+)[\";]");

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

    @ParameterizedTest
    @ValueSource(strings = {"en-US", "pt-BR", "es-ES"})
    void everyTextOfTheMachinePageExists(String language) throws IOException {
        Set<String> wanted = new TreeSet<>();
        for (Face face : Face.values()) {
            wanted.add("ui.face." + face);
        }
        for (Signal signal : Signal.values()) {
            wanted.add("stock." + signal);
        }
        for (Path root : List.of(Path.of("src/main/java"), Path.of("src/main/resources/Common/UI"))) {
            try (Stream<Path> files = Files.walk(root)) {
                for (Path file : files.filter(path -> path.toString().matches(".*\\.(java|ui)"))
                        .toList()) {
                    UI_TEXT.matcher(Files.readString(file)).results().forEach(found -> wanted.add(found.group(1)));
                }
            }
        }
        assertThat(wanted).contains("ui.yourItems", "ui.energy");

        assertThat(Files.readAllLines(LANGUAGES.resolve(language).resolve("technicalcore.lang")).stream()
                        .filter(line -> line.startsWith("ui.") || line.startsWith("stock."))
                        .map(line -> line.split(" = ", 2))
                        .filter(parts -> parts.length == 2 && !parts[1].isBlank())
                        .map(parts -> parts[0]))
                .containsExactlyInAnyOrderElementsOf(wanted);
    }

    @ParameterizedTest
    @ValueSource(strings = {"en-US", "pt-BR", "es-ES"})
    void everyReasonHasAText(String language) throws IOException {
        Set<String> wanted = new TreeSet<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file :
                    files.filter(path -> path.toString().endsWith(".java")).toList()) {
                REASON.matcher(Files.readString(file)).results().forEach(found -> wanted.add(found.group(1)));
            }
        }
        assertThat(wanted).contains("reason.night", "reason.not_turned");

        assertThat(Files.readAllLines(LANGUAGES.resolve(language).resolve("technicalcore.lang")).stream()
                        .filter(line -> line.startsWith("reason."))
                        .map(line -> line.split(" = ", 2)[0]))
                .containsExactlyInAnyOrderElementsOf(wanted);
    }

    @ParameterizedTest
    @ValueSource(strings = {"en-US", "pt-BR", "es-ES"})
    void everyWaitOfABoilerAndASteamEngineHasAText(String language) throws IOException {
        Set<String> wanted = new TreeSet<>();
        Pattern waits = Pattern.compile("\"technicalcore\\.((?:boiler|engine)\\.\\w+)\"");
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file :
                    files.filter(path -> path.toString().endsWith(".java")).toList()) {
                waits.matcher(Files.readString(file)).results().forEach(found -> wanted.add(found.group(1)));
            }
        }
        assertThat(wanted).contains("boiler.tooCold", "engine.noSteam");

        assertThat(Files.readAllLines(LANGUAGES.resolve(language).resolve("technicalcore.lang")).stream()
                        .filter(line -> line.startsWith("boiler.") || line.startsWith("engine."))
                        .map(line -> line.split(" = ", 2)[0]))
                .containsExactlyInAnyOrderElementsOf(wanted);
    }

    /** ControlCore shows these. Its English text is in the code, so the file must say the same. */
    @ParameterizedTest
    @ValueSource(strings = {"en-US", "pt-BR", "es-ES"})
    void everySettingAndAddonListHasAText(String language) throws IOException {
        FakeSettings settings = new FakeSettings();
        FakeClashes clashes = new FakeClashes();
        new OwnBlocks(
                        new AddonLists(clashes, new RecordingLog()),
                        settings.api,
                        net.ofatech.technicalcore.fakes.FakeMaterials.WATER)
                .setup(null);
        Map<String, String> wanted = new TreeMap<>();
        settings.registered.values().stream()
                .flatMap(setting -> Stream.of(setting.nameText(), setting.descriptionText(), setting.categoryText()))
                .forEach(text -> wanted.put(text.key().orElseThrow(), text.fallback()));
        clashes.names.forEach(text -> wanted.put(text.key().orElseThrow(), text.fallback()));

        Map<String, String> found = new TreeMap<>();
        Files.readAllLines(LANGUAGES.resolve(language).resolve("technicalcore.lang")).stream()
                .filter(line -> line.startsWith("settings.") || line.startsWith("lists."))
                .map(line -> line.split(" = ", 2))
                .forEach(parts -> found.put("technicalcore." + parts[0], parts[1]));

        assertThat(found.keySet()).isEqualTo(wanted.keySet());
        assertThat(found.values()).noneMatch(String::isBlank);
        if (language.equals("en-US")) {
            assertThat(found).isEqualTo(wanted);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"pt-BR", "es-ES"})
    void everyLanguageHasTheKeysOfTheEnglishOne(String language) throws IOException {
        assertThat(keys(language)).containsExactlyInAnyOrderElementsOf(keys("en-US"));
    }

    private static List<String> keys(String language) throws IOException {
        return Files.readAllLines(LANGUAGES.resolve(language).resolve("technicalcore.lang")).stream()
                .filter(line -> line.contains(" = "))
                .map(line -> line.split(" = ", 2)[0])
                .toList();
    }

    /** A script once cut a text into single letters, and every key still had one. */
    @ParameterizedTest
    @ValueSource(strings = {"en-US", "pt-BR", "es-ES"})
    void noTextIsCutOff(String language) throws IOException {
        assertThat(Files.readAllLines(LANGUAGES.resolve(language).resolve("technicalcore.lang")))
                .filteredOn(line -> line.contains(" = "))
                .isNotEmpty()
                .allMatch(line -> line.split(" = ", 2)[1].matches("\\S.+\\S"));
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
