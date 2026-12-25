package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.server.core.command.system.AbstractCommand;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import net.ofatech.controlcore.domain.model.hub.HubClick;
import net.ofatech.controlcore.domain.model.hub.HubElement;
import net.ofatech.controlcore.domain.model.hub.HubPage;
import net.ofatech.technicalcore.application.component.ModCommand;
import net.ofatech.technicalcore.domain.model.PlayerId;
import org.junit.jupiter.api.Test;

/** Every command must be doable on a screen; docs/commands.md says where. */
class CommandScreensTest {

    @Test
    void everyRegisteredCommandIsInTheTableWithAScreen() throws IOException {
        List<String> registered = new ArrayList<>();
        OwnCommands.all(null, player -> true, "technicalcore.admin", null)
                .forEach(command -> walk("", command, registered));
        ServiceLoader.load(ModCommand.class).forEach(command -> {
            // The tests add commands of their own; only the ones shipped in the jar count.
            if (!command.getClass()
                    .getProtectionDomain()
                    .getCodeSource()
                    .equals(ModCommand.class.getProtectionDomain().getCodeSource())) {
                return;
            }
            StringBuilder line = new StringBuilder("/").append(command.spec().name());
            command.spec()
                    .args()
                    .forEach(arg -> line.append(arg.required() ? " <" : " [--")
                            .append(arg.name())
                            .append(arg.required() ? ">" : "]"));
            registered.add(line.toString());
        });

        assertThat(registered).contains("/tc-lines", "/tc-lines resume <id>");
        List<String> rows = Files.readAllLines(Path.of("docs/commands.md")).stream()
                .filter(row -> row.startsWith("| `/") && !row.startsWith("| `/tcprobe"))
                .toList();
        assertThat(rows.stream()
                        .map(row -> row.substring(3, row.indexOf('`', 3)))
                        .toList())
                .containsExactlyInAnyOrderElementsOf(registered);
        assertThat(rows).noneMatch(row -> row.contains("MISSING"));
    }

    /** A command registered anywhere else would not be read above. */
    @Test
    void commandsAreRegisteredOnlyWhereThisTestReadsThem() throws IOException {
        try (Stream<Path> files =
                Stream.concat(Files.walk(Path.of("src/main/java")), Files.walk(Path.of("exampleaddon/src")))) {
            assertThat(files.filter(file -> file.toString().endsWith(".java"))
                            .filter(file -> read(file).contains("registerCommand("))
                            .map(file -> file.getFileName().toString()))
                    .containsExactlyInAnyOrder("HytaleBlocks.java", "HytaleCommandRegistrar.java");
        }
        assertThat(read(Path.of(
                                "src/main/java/net/ofatech/technicalcore/infrastructure/platforms/hytale/block/HytaleBlocks.java"))
                        .split("registerCommand\\(", -1))
                .hasSize(2);
    }

    @Test
    void theHubPageOpensTheListForAnAdminOnly() {
        PlayerId admin = PlayerId.of(UUID.randomUUID());
        PlayerId other = PlayerId.of(UUID.randomUUID());
        AtomicReference<PlayerId> opened = new AtomicReference<>();
        HubPage page = AdminPages.lines(admin::equals, opened::set);
        var adminAtHub = new net.ofatech.controlcore.domain.model.PlayerId(admin.value());
        var otherAtHub = new net.ofatech.controlcore.domain.model.PlayerId(other.value());

        assertThat(page.visibleTo().test(adminAtHub)).isTrue();
        assertThat(page.visibleTo().test(otherAtHub)).isFalse();
        String button = page.content().apply(adminAtHub).stream()
                .filter(HubElement.Buttons.class::isInstance)
                .map(element ->
                        ((HubElement.Buttons) element).buttons().getFirst().id())
                .findFirst()
                .orElseThrow();

        page.onClick().apply(HubClick.of(otherAtHub, page.id(), button));
        assertThat(opened.get()).isNull();
        page.onClick().apply(HubClick.of(adminAtHub, page.id(), button));
        assertThat(opened.get()).isEqualTo(admin);
    }

    @Test
    void everyStoppedPlaceCanBeReachedByTurningPages() {
        assertThat(LinesPage.pageOf(0, 0)).isZero();
        assertThat(LinesPage.pageOf(1, 100)).isZero();
        assertThat(LinesPage.pageOf(1, 101)).isEqualTo(1);
        assertThat(LinesPage.pageOf(5, 250)).isEqualTo(2);
        assertThat(LinesPage.pageOf(-1, 250)).isZero();
    }

    private static void walk(String parent, AbstractCommand command, List<String> into) {
        StringBuilder line = new StringBuilder(parent.isEmpty() ? "/" : parent + " ").append(command.getName());
        command.getRequiredArguments()
                .forEach(arg -> line.append(" <").append(arg.getName()).append('>'));
        command.getOptionalArguments().keySet().stream()
                .sorted()
                .forEach(name -> line.append(" [--").append(name).append(']'));
        into.add(line.toString());
        command.getVariantCommands().forEach(variant -> walk(parent, variant, into));
        command.getSubCommands().values().forEach(sub -> walk("/" + command.getName(), sub, into));
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
