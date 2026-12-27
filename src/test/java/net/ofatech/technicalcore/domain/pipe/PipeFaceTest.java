package net.ofatech.technicalcore.domain.pipe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.machine.ItemFacts;
import org.junit.jupiter.api.Test;

class PipeFaceTest {

    @Test
    void theModesFollowEachOtherAndKeepTheFilter() {
        Filter ore = Filter.of(List.of("ore"), true);
        PipeFace face = PipeFace.of(FaceMode.CONNECT, ore);

        for (FaceMode mode : List.of(FaceMode.PULL, FaceMode.PUSH, FaceMode.CLOSED, FaceMode.CONNECT)) {
            face = face.next();
            assertThat(face).isEqualTo(PipeFace.of(mode, ore));
        }
    }

    @Test
    void theModesKeepThePriorityAndTheSpread() {
        PipeFace face = PipeFace.of(FaceMode.PUSH, Filter.NONE).withPriority(-9).withSpread(Spread.FURTHEST);

        assertThat(face.next().priority()).isEqualTo(-9);
        assertThat(face.next().spread()).isEqualTo(Spread.FURTHEST);
        assertThat(PipeFace.CONNECT.priority()).isZero();
        assertThat(PipeFace.CONNECT.spread()).isEqualTo(Spread.ROUND_ROBIN);
    }

    @Test
    void aPriorityGoesFromMinusNineToNine() {
        assertThatThrownBy(() -> PipeFace.CONNECT.withPriority(10)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> PipeFace.CONNECT.withPriority(-10)).isInstanceOf(DomainException.class);
    }

    @Test
    void anAmountBelongsToAnEntryAndGoesWithIt() {
        Filter filter = Filter.of(List.of("ore", "coal"), false).withAmount("ore", 5);

        assertThat(filter.amount("ore")).isEqualTo(5);
        assertThat(filter.amount("coal")).isZero();
        assertThat(filter.withAmount("bar", 3)).isEqualTo(filter);
        assertThat(filter.without("ore").with("ore").amount("ore")).isZero();
        assertThat(filter.withAmount("ore", 0)).isEqualTo(Filter.of(List.of("ore", "coal"), false));
        assertThatThrownBy(() -> filter.withAmount("ore", -1)).isInstanceOf(DomainException.class);
    }

    @Test
    void aSetAmountBelongsToAnEntryAndGoesWithIt() {
        Filter filter = Filter.of(List.of("ore", "coal"), false).withSetAmount("ore", 5);

        assertThat(filter.setAmount("ore")).isEqualTo(5);
        assertThat(filter.setAmount("coal")).isZero();
        assertThat(filter.withSetAmount("bar", 3)).isEqualTo(filter);
        assertThat(filter.without("ore").with("ore").setAmount("ore")).isZero();
        assertThat(filter.withSetAmount("ore", 0)).isEqualTo(Filter.of(List.of("ore", "coal"), false));
        assertThatThrownBy(() -> filter.withSetAmount("ore", -1)).isInstanceOf(DomainException.class);
    }

    @Test
    void setAmountsOfAtMostTwoHundredAndFiftySixAreAllowedAndTwoHundredAndFiftySevenAreNot() {
        Filter.of(List.of("ore", "coal"), false).withSetAmount("ore", 200).withSetAmount("coal", 56);

        assertThatThrownBy(() -> Filter.of(List.of("ore", "coal"), false)
                        .withSetAmount("ore", 200)
                        .withSetAmount("coal", 57))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void aSetAmountAboveTheLimitIsRefused() {
        assertThatThrownBy(() -> Filter.of(List.of("ore"), false).withSetAmount("ore", 1_000_000_001))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void allButKeepsSetAmountsButAnswersNone() {
        Filter filter = Filter.of(List.of("ore"), false).withSetAmount("ore", 5);

        assertThat(filter.withAllBut(true).setAmount("ore")).isZero();
        assertThat(filter.withAllBut(true).withAllBut(false)).isEqualTo(filter);
    }

    @Test
    void theModesKeepTheSetAmounts() {
        PipeFace face =
                PipeFace.of(FaceMode.PULL, Filter.of(List.of("ore"), false).withSetAmount("ore", 5));

        assertThat(face.next().next().next().next().filter().setAmount("ore")).isEqualTo(5);
    }

    @Test
    void allButHasNoAmountsAndSwitchingBackKeepsThem() {
        Filter filter = Filter.of(List.of("ore"), false).withAmount("ore", 5);

        assertThat(filter.withAllBut(true).amount("ore")).isZero();
        assertThat(filter.withAllBut(true).withAllBut(false)).isEqualTo(filter);
    }

    @Test
    void theItemATagCameFromAndTheKindOfAContentBelongToTheirEntry() {
        Filter filter = Filter.of(List.of("#Type=Ore", "mod:acid"), false)
                .withSource("#Type=Ore", "Ore_Iron")
                .withKind("mod:acid", "mod:acids");

        assertThat(filter.source("#Type=Ore")).contains("Ore_Iron");
        assertThat(filter.kind("mod:acid")).contains("mod:acids");
        assertThat(filter.kind("#Type=Ore")).isEmpty();
        assertThat(filter.withSource("bar", "Bar")).isEqualTo(filter);
        assertThat(filter.withKind("bar", "k")).isEqualTo(filter);
        assertThat(filter.withAllBut(true).with("coal").without("coal").withAllBut(false))
                .isEqualTo(filter);
        assertThat(filter.without("#Type=Ore").with("#Type=Ore").source("#Type=Ore"))
                .isEmpty();
        assertThat(filter).isNotEqualTo(Filter.of(filter.ids(), false));
    }

    @Test
    void aFilterTakesEachIdOnceAndStopsWhenFull() {
        Filter one = Filter.NONE.with("ore");
        assertThat(one.ids()).containsExactly("ore");
        assertThat(one.with("ore")).isEqualTo(one);

        Filter full = Filter.of(
                IntStream.range(0, Filter.MAX_IDS).mapToObj(i -> "id" + i).toList(), true);
        assertThat(full.with("ore")).isEqualTo(full);
    }

    @Test
    void anIdIsTakenOutAndTheSwitchStays() {
        Filter filter = Filter.of(List.of("ore", "coal"), true);

        assertThat(filter.without("ore")).isEqualTo(Filter.of(List.of("coal"), true));
        assertThat(filter.without("bar")).isEqualTo(filter);
    }

    @Test
    void aHashEntryNamesATagOrAResourceType() {
        var item = new ItemFacts("Iron", Optional::empty, Map.of("Type", new String[] {"Ore"}), List.of("Metal"));

        assertThat(Filter.tagged("#Type=Ore", item)).isTrue();
        assertThat(Filter.tagged("#Metal", item)).isTrue();
        assertThat(Filter.tagged("#Type=Ingot", item)).isFalse();
        assertThat(Filter.tagged("#Wood", item)).isFalse();
        assertThat(Filter.tagged("#=", item)).isFalse();
        assertThat(Filter.tagged("Metal", item)).isFalse();
    }

    @Test
    void addingAndRemovingAnEntryKeepsTheOtherSetAmounts() {
        Filter filter = Filter.of(List.of("ore"), false).withSetAmount("ore", 5).with("coal");

        assertThat(filter.setAmount("ore")).isEqualTo(5);
        assertThat(filter.without("coal").setAmount("ore")).isEqualTo(5);
    }
}
