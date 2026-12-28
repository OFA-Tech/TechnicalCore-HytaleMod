package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Hytale fires these two events from worker threads. Once anything listens, it forks a command buffer there, which it
 * only allows on the world thread, and the world crashes. So not even an empty listener may exist.
 */
class UnloadThreadTest {

    @Test
    void nothingOfOursListensForASectionOrChunkUnload() throws IOException {
        Pattern events = Pattern.compile("\\b(Section|Chunk)UnloadEvent\\b");
        try (Stream<Path> files =
                Stream.concat(Files.walk(Path.of("src/main/java")), Files.walk(Path.of("testplugin/src/main/java")))) {
            assertThat(files.filter(file -> file.toString().endsWith(".java")).filter(file -> {
                        try {
                            return events.matcher(Files.readString(file)).find();
                        } catch (IOException e) {
                            throw new java.io.UncheckedIOException(e);
                        }
                    }))
                    .isEmpty();
        }
    }
}
