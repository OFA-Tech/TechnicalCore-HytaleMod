package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Only the game client reads .ui files, so no server start finds a mistake in one. */
class UiFilesTest {

    private static final Pattern TEXT_KEY = Pattern.compile("%([^;,\\s)}]+)");

    /** The client refuses a text key with an underscore, and with it every join. */
    @Test
    void textKeysHoldOnlyLettersDigitsAndDots() throws IOException {
        List<String> bad = new ArrayList<>();
        int keys = 0;
        try (Stream<Path> files = Files.walk(Path.of("src/main/resources/Common/UI"))) {
            for (Path file :
                    files.filter(path -> path.toString().endsWith(".ui")).toList()) {
                for (var found = TEXT_KEY.matcher(Files.readString(file)); found.find(); keys++) {
                    if (!found.group(1).matches("[A-Za-z0-9.]+")) {
                        bad.add(file.getFileName() + ": " + found.group(1));
                    }
                }
            }
        }

        assertThat(keys).isPositive();
        assertThat(bad).isEmpty();
    }

    /** As on Hytale's own pages: a title with no alignment sits against the window's left edge. */
    @Test
    void windowTitlesAreCentredWithPadding() throws IOException {
        for (String name : List.of("Lines", "Pipe", "Machine")) {
            String page = Files.readString(
                    Path.of("src/main/resources/Common/UI/Custom/Pages/TechnicalCore/" + name + ".ui"));
            var title = Pattern.compile("#Title \\{\\s*Label[^{]*\\{(.*?)\\n      \\}", Pattern.DOTALL)
                    .matcher(page);

            assertThat(title.find()).as(name).isTrue();
            assertThat(title.group(1))
                    .as(name)
                    .contains("...$C.@TitleStyle, HorizontalAlignment: Center", "Padding: (Horizontal: 19);");
        }
    }

    /** A label over an item grid with no gap below it is drawn under the slots. */
    @Test
    void theLabelsOverTheItemGridsKeepAGap() throws IOException {
        String page = Files.readString(Path.of("src/main/resources/Common/UI/Custom/Pages/TechnicalCore/Machine.ui"));

        for (String key : List.of("items", "yourItems")) {
            var label = Pattern.compile("Text: %technicalcore\\.ui\\." + key + ";(.*?)\\}", Pattern.DOTALL)
                    .matcher(page);

            assertThat(label.find()).as(key).isTrue();
            assertThat(label.group(1)).as(key).contains("Anchor: (Height: 24, Bottom: 8);");
        }
    }

    /** Some states are longer than one line, and a label of fixed height cuts them off. */
    @Test
    void theMachineStateLineWraps() throws IOException {
        String page = Files.readString(Path.of("src/main/resources/Common/UI/Custom/Pages/TechnicalCore/Machine.ui"));
        var label = Pattern.compile("Label #State \\{(.*?)\\}", Pattern.DOTALL).matcher(page);

        assertThat(label.find()).isTrue();
        assertThat(label.group(1)).contains("Wrap: true").doesNotContain("Height");
    }
}
