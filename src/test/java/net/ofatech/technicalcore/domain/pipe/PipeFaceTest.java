package net.ofatech.technicalcore.domain.pipe;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class PipeFaceTest {

    @Test
    void theModesFollowEachOtherAndKeepTheFilter() {
        Filter ore = new Filter(List.of("ore"), true);
        PipeFace face = new PipeFace(FaceMode.CONNECT, ore);

        for (FaceMode mode : List.of(FaceMode.PULL, FaceMode.PUSH, FaceMode.CLOSED, FaceMode.CONNECT)) {
            face = face.next();
            assertThat(face).isEqualTo(new PipeFace(mode, ore));
        }
    }

    @Test
    void aFilterTakesEachIdOnceAndStopsWhenFull() {
        Filter one = Filter.NONE.with("ore");
        assertThat(one.ids()).containsExactly("ore");
        assertThat(one.with("ore")).isEqualTo(one);

        Filter full = new Filter(
                IntStream.range(0, Filter.MAX_IDS).mapToObj(i -> "id" + i).toList(), true);
        assertThat(full.with("ore")).isEqualTo(full);
    }

    @Test
    void anIdIsTakenOutAndTheSwitchStays() {
        Filter filter = new Filter(List.of("ore", "coal"), true);

        assertThat(filter.without("ore")).isEqualTo(new Filter(List.of("coal"), true));
        assertThat(filter.without("bar")).isEqualTo(filter);
    }
}
