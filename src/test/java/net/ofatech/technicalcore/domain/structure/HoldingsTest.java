package net.ofatech.technicalcore.domain.structure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import net.ofatech.technicalcore.domain.line.BlockPos;
import org.junit.jupiter.api.Test;

class HoldingsTest {

    private static final BlockPos FIRST = new BlockPos(0, 0, 0);
    private static final BlockPos SECOND = new BlockPos(4, 0, 0);
    private static final BlockPos SHARED = new BlockPos(2, 0, 0);

    private final Holdings holdings = new Holdings(0);

    private static Check complete(BlockPos main) {
        return new Check(Check.State.COMPLETE, Set.of(main, SHARED), List.of(), List.of());
    }

    private static final Check BROKEN = new Check(Check.State.NOT_COMPLETE, Set.of(), List.of(), List.of());
    private static final Check UNSEEN = new Check(Check.State.CANNOT_TELL, Set.of(), List.of(), List.of());

    @Test
    void theOneThatCompletedFirstKeepsASharedBlock() {
        long first = holdings.settle(FIRST, 0, complete(FIRST), 100);

        assertThat(first).isEqualTo(100);
        assertThat(holdings.taken(SHARED, SECOND, 0)).isTrue();
        assertThat(holdings.taken(SHARED, FIRST, first)).isFalse();
    }

    @Test
    void anOlderOneLoadingLaterTakesItBackAndTheNewerCannotReclaimIt() {
        long newer = holdings.settle(SECOND, 0, complete(SECOND), 200);

        assertThat(holdings.taken(SHARED, FIRST, 100)).isFalse();
        holdings.settle(FIRST, 100, complete(FIRST), 300);
        assertThat(holdings.taken(SHARED, SECOND, newer)).isTrue();

        // The newer one going away must not free what the older one now holds.
        holdings.settle(SECOND, newer, BROKEN, 301);
        assertThat(holdings.taken(SHARED, SECOND, 0)).isTrue();
    }

    @Test
    void theSavedTimeStaysWhileCompleteOrUnseenAndGoesWhenBroken() {
        long since = holdings.settle(FIRST, 0, complete(FIRST), 100);

        assertThat(holdings.settle(FIRST, since, complete(FIRST), 900)).isEqualTo(since);
        assertThat(holdings.settle(FIRST, since, UNSEEN, 901)).isEqualTo(since);
        assertThat(holdings.taken(SHARED, SECOND, 0)).isTrue();

        assertThat(holdings.settle(FIRST, since, BROKEN, 902)).isZero();
        assertThat(holdings.taken(SHARED, SECOND, 0)).isFalse();
    }

    @Test
    void aBrokenOrUnloadedMainBlockGivesUpItsBlocks() {
        holdings.settle(FIRST, 0, complete(FIRST), 100);

        holdings.release(FIRST);

        assertThat(holdings.taken(SHARED, SECOND, 0)).isFalse();
    }

    @Test
    void aClockThatMovedBackNeverPutsANewStructureBeforeAnOlderOne() {
        Holdings after = new Holdings(5_000);

        long since = after.settle(SECOND, 0, complete(SECOND), 100);

        assertThat(since).isEqualTo(5_001);
        assertThat(after.highest()).isEqualTo(5_001);
        // The older one loads after it and still wins.
        assertThat(after.taken(SHARED, FIRST, 4_000)).isFalse();
    }

    @Test
    void equalTimesGoToTheLowerPosition() {
        BlockPos higher = new BlockPos(0, 1, 0);
        holdings.settle(higher, 100, complete(higher), 100);
        assertThat(holdings.taken(SHARED, SECOND, 100)).isFalse();

        holdings.settle(SECOND, 100, complete(SECOND), 100);
        assertThat(holdings.taken(SHARED, higher, 100)).isTrue();
        // Same height: then by x.
        assertThat(holdings.taken(SHARED, FIRST, 100)).isFalse();
    }
}
