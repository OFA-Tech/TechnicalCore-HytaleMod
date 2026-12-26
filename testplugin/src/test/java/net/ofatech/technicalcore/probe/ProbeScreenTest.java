package net.ofatech.technicalcore.probe;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.server.core.command.system.AbstractCommand;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.ofatech.controlcore.domain.model.PlayerId;
import net.ofatech.controlcore.domain.model.hub.HubClick;
import org.junit.jupiter.api.Test;

class ProbeScreenTest {

    @Test
    void everyRegisteredProbeCommandHasAButtonAndATableRow() throws IOException {
        List<String> registered = new ArrayList<>();
        walk("", new ProbeCommands(), registered);
        List<String> rows = Files.readAllLines(Path.of("../docs/commands.md")).stream()
                .filter(row -> row.startsWith("| `/tcprobe"))
                .toList();

        assertThat(rows.stream().map(row -> row.substring(3, row.indexOf('`', 3))).toList())
                .containsExactlyInAnyOrderElementsOf(registered);
        for (String command : registered) {
            List<String> words = List.of(command.substring(1).split(" "));
            if (words.size() == 1) {
                continue; // the bare /tcprobe only lists its subcommands
            }
            String typed = command.substring(1).split(" [<\\[]")[0];
            assertThat(ProbeScreen.BUTTONS.values())
                    .as(command)
                    .anyMatch(line -> (line + " ").startsWith(typed + " "));
        }
    }

    @Test
    void aPressRunsTheCommandWithTheFieldsOfThatPlayerOnly() {
        List<String> ran = new ArrayList<>();
        PlayerId admin = new PlayerId(UUID.randomUUID());
        PlayerId other = new PlayerId(UUID.randomUUID());
        var page = new ProbeScreen(admin::equals, () -> List.of("default"), (player, line) -> ran.add(line)).page();

        page.onClick().apply(click(admin, "Write block", null));
        assertThat(ran).isEmpty();
        page.onClick().apply(click(admin, "place", "1 2 3"));
        page.onClick().apply(click(admin, "values", "700 0"));
        page.onClick().apply(click(admin, "Write block", null));
        page.onClick().apply(click(admin, "world", "default"));
        page.onClick().apply(click(admin, "Read block", null));
        page.onClick().apply(click(other, "Read block", null));

        assertThat(ran).containsExactly("tcprobe write 1 2 3 700 0", "tcprobe read 1 2 3 --world=default");
        assertThat(page.content().apply(admin)).isNotEmpty();
    }

    private static HubClick click(PlayerId player, String element, String value) {
        return new HubClick(player, "technicalcoreprobe:checks", element, java.util.Optional.ofNullable(value));
    }

    private static void walk(String parent, AbstractCommand command, List<String> into) {
        StringBuilder line = new StringBuilder(parent.isEmpty() ? "/" : parent + " ").append(command.getName());
        command.getRequiredArguments().forEach(arg -> line.append(" <").append(arg.getName()).append('>'));
        command.getOptionalArguments().keySet().stream()
                .sorted()
                .forEach(name -> line.append(" [--").append(name).append(']'));
        into.add(line.toString());
        command.getVariantCommands().forEach(variant -> walk(parent, variant, into));
        command.getSubCommands().values().forEach(sub -> walk(parent.isEmpty() ? "/" + command.getName() : parent + " " + command.getName(), sub, into));
    }
}
