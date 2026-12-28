package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.server.core.Message;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.Problem;
import net.ofatech.technicalcore.domain.machine.Readout;
import org.junit.jupiter.api.Test;

class LinesCommandTest {

    private final List<String> sent = new ArrayList<>();

    private void send(Message message) {
        sent.add(message.getMessageId());
    }

    @Test
    void theConsoleListNamesEachStoppedPlaceOrSaysThereAreNone() {
        LinesCommand.print(List.of(), this::send);
        assertThat(sent).containsExactly("technicalcore.ui.noProblems");

        sent.clear();
        var entry = new Overview.Entry(
                new BlockAddress("world", "", new BlockPos(1, 2, 3)),
                new Problem(new BlockPos(1, 2, 3), "test:furnace", Readout.State.IDLE, ""));
        LinesCommand.print(List.of(entry, entry), this::send);
        assertThat(sent).containsExactly("technicalcore.ui.problem", "technicalcore.ui.problem");
    }

    @Test
    void aPlayerGetsTheScreenAndTheConsoleGetsTheList() {
        List<String> opened = new ArrayList<>();

        LinesCommand.show("admin", List.of(), to -> opened.add(to), this::send);
        assertThat(opened).containsExactly("admin");
        assertThat(sent).isEmpty();

        LinesCommand.show((String) null, List.of(), to -> opened.add(to), this::send);
        assertThat(opened).hasSize(1);
        assertThat(sent).containsExactly("technicalcore.ui.noProblems");
    }

    @Test
    void resumeRunsThePlaceNamedAndRefusesAnIdThatNamesNone() {
        List<BlockAddress> resumed = new ArrayList<>();
        var at = new BlockAddress("world", "", new BlockPos(1, 2, 3));

        LinesCommand.resume(
                        at.toString(),
                        asked -> {
                            resumed.add(asked);
                            return CompletableFuture.completedFuture(true);
                        },
                        this::send)
                .join();
        assertThat(resumed).containsExactly(at);
        assertThat(sent).containsExactly("technicalcore.ui.resumed");

        sent.clear();
        LinesCommand.resume("nonsense", asked -> CompletableFuture.completedFuture(true), this::send)
                .join();
        assertThat(sent).hasSize(1).doesNotContain("technicalcore.ui.resumed");
    }
}
