package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.server.core.ui.builder.UICommandBuilder;
import com.hypixel.hytale.server.core.ui.builder.UIEventBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.Problem;
import net.ofatech.technicalcore.domain.machine.Readout;
import org.bson.BsonDocument;
import org.bson.BsonString;
import org.junit.jupiter.api.Test;

class LinesPageButtonsTest {

    private final List<BlockAddress> resumed = new ArrayList<>();
    private final List<Overview.Entry> entries = IntStream.range(0, 101)
            .mapToObj(i -> new Overview.Entry(
                    new BlockAddress("world", "", new BlockPos(i, 0, 0)),
                    new Problem(new BlockPos(i, 0, 0), "test:furnace", Readout.State.FAILED, "")))
            .toList();
    private final LinesPage page = new LinesPage(null, null, entries, player -> true, null);

    private String press(String key, String value) {
        var event = LinesPage.Event.CODEC.decode(new BsonDocument(key, new BsonString(value)), new ExtraInfo());
        return page.press(event, at -> {
                    resumed.add(at);
                    return CompletableFuture.completedFuture(true);
                })
                .join()
                .getMessageId();
    }

    /** What the page would send now: the bound buttons and the commands. */
    private List<String> drawn() {
        UICommandBuilder commands = new UICommandBuilder();
        UIEventBuilder events = new UIEventBuilder();
        page.draw(commands, events, com.hypixel.hytale.server.core.Message.raw(""));
        return Stream.concat(
                        Stream.of(events.getEvents()).map(binding -> binding.selector + " " + binding.data),
                        Stream.of(commands.getCommands()).map(command -> command.selector + " " + command.data))
                .toList();
    }

    @Test
    void theRefreshAndPageButtonsAreBound() {
        UIEventBuilder events = new UIEventBuilder();
        LinesPage.bindButtons(events);
        assertThat(Stream.of(events.getEvents()).map(binding -> binding.selector + " " + binding.data))
                .anyMatch(line -> line.startsWith("#Refresh ") && line.contains("\"Resume\""))
                .anyMatch(line -> line.startsWith("#Previous ") && line.contains("\"-1\""))
                .anyMatch(line -> line.startsWith("#Next ") && line.contains("\"1\""));
    }

    @Test
    void nextAndPreviousTurnThePage() {
        assertThat(drawn()).anyMatch(line -> line.startsWith("#List[99] #Resume "));
        press("Turn", "1");
        assertThat(drawn())
                .anyMatch(line -> line.startsWith("#List[0] #Resume ") && line.contains("100,"))
                .noneMatch(line -> line.startsWith("#List[1] "));
        press("Turn", "-1");
        assertThat(drawn()).anyMatch(line -> line.startsWith("#List[99] #Resume "));
    }

    @Test
    void aRowsResumeButtonResumesItsPlace() {
        BlockAddress at = entries.get(3).at();
        assertThat(drawn()).anyMatch(line -> line.startsWith("#List[3] #Resume ") && line.contains(at.toString()));
        assertThat(press("Resume", at.toString())).isEqualTo("technicalcore.ui.resumed");
        assertThat(resumed).containsExactly(at);
    }
}
