package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.IntStream;
import net.ofatech.technicalcore.domain.liquid.Bucket;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.FaceMode;
import net.ofatech.technicalcore.domain.pipe.Filter;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.pipe.Spread;
import org.junit.jupiter.api.Test;

class FilterEditTest {

    @Test
    void anItemOffersItselfThenItsTagsAndResourceTypes() {
        assertThat(FilterEdit.choices("Ore_Iron", Map.of("Type", new String[] {"Ore"}), List.of("Rock")))
                .containsExactly("Ore_Iron", "#Type=Ore", "#Rock");
    }

    @Test
    void theNextChoiceKeepsItsPlaceItsAmountAndTheSwitch() {
        Filter filter = Filter.of(List.of("Ore_Iron", "Stone"), false).withAmount("Ore_Iron", 5);
        List<String> choices = List.of("Ore_Iron", "#Type=Ore");

        Filter next = FilterEdit.next(filter, "Ore_Iron", choices);

        assertThat(next)
                .isEqualTo(Filter.of(List.of("#Type=Ore", "Stone"), false)
                        .withAmount("#Type=Ore", 5)
                        .withSource("#Type=Ore", "Ore_Iron"));
        assertThat(FilterEdit.next(next, "#Type=Ore", choices)).isEqualTo(filter);
        assertThat(FilterEdit.next(filter.withAllBut(true), "Ore_Iron", choices))
                .isEqualTo(next.withAllBut(true));
    }

    @Test
    void aChoiceTheFilterAlreadyHasIsSkipped() {
        Filter filter = Filter.of(List.of("Ore_Iron", "#Type=Ore"), false);

        assertThat(FilterEdit.next(filter, "Ore_Iron", List.of("Ore_Iron", "#Type=Ore", "#Rock")))
                .isEqualTo(Filter.of(List.of("#Rock", "#Type=Ore"), false).withSource("#Rock", "Ore_Iron"));
        assertThat(FilterEdit.next(filter, "Ore_Iron", List.of("Ore_Iron", "#Type=Ore")))
                .isEqualTo(filter);
    }

    @Test
    void anotherEntryKeepsWhatItCameFrom() {
        Filter filter = Filter.of(List.of("Ore_Iron", "#Rock", "mod:acid"), false)
                .withSource("#Rock", "Stone")
                .withKind("mod:acid", "mod:acids");

        Filter next = FilterEdit.next(filter, "Ore_Iron", List.of("Ore_Iron", "#Type=Ore"));

        assertThat(next.source("#Rock")).contains("Stone");
        assertThat(next.kind("mod:acid")).contains("mod:acids");
    }

    @Test
    void theUnitOfAnEntryIsThatOfItsRegisteredKind() {
        Filter filter = Filter.of(List.of("mod:acid", "other:thing", "gone:gas"), false)
                .withKind("mod:acid", "mod:acids")
                .withKind("gone:gas", "gone:kind");
        Function<String, Optional<ContentKind>> kinds =
                id -> Optional.ofNullable(id.equals("mod:acids") ? ContentKind.of("mod.acids", "kl", 1_000_000) : null);

        assertThat(FilterEdit.perUnit(filter, "mod:acid", kinds)).isEqualTo(1_000_000);
        // Without a kind, or with one whose mod is gone, amounts are shown as they are counted.
        assertThat(FilterEdit.perUnit(filter, "other:thing", kinds)).isEqualTo(1);
        assertThat(FilterEdit.perUnit(filter, "gone:gas", kinds)).isEqualTo(1);
    }

    private static final PipeFace PUSH = PipeFace.of(FaceMode.PUSH, Filter.of(List.of("Ore_Iron", "Stone"), false));

    private static PipeFace after(PipeFace seen, String action, Integer slot, String amount, String held) {
        return FilterEdit.changed(
                        seen,
                        action,
                        "Ore_Iron",
                        slot,
                        amount,
                        () -> held,
                        item -> item.equals("Bucket_Full") ? "mod:acid" : item,
                        () -> List.of("Ore_Iron", "#Type=Ore"),
                        id -> Optional.empty())
                .orElse(null);
    }

    private static PipeFace pressed(PipeFace seen, String action) {
        return after(seen, action, null, null, null);
    }

    @Test
    void eachButtonOfAFaceChangesOnlyWhatItSays() {
        assertThat(pressed(PUSH, "Mode")).isEqualTo(PUSH.next());
        assertThat(pressed(PUSH, "Up")).isEqualTo(PUSH.withPriority(1));
        assertThat(pressed(PUSH, "Down")).isEqualTo(PUSH.withPriority(-1));
        assertThat(pressed(PUSH.withPriority(PipeFace.MAX_PRIORITY), "Up").priority())
                .isEqualTo(9);
        assertThat(pressed(PUSH.withPriority(-PipeFace.MAX_PRIORITY), "Down").priority())
                .isEqualTo(-9);
        assertThat(pressed(PUSH, "Spread")).isEqualTo(PUSH.withSpread(Spread.NEAREST));
        assertThat(pressed(PUSH.withSpread(Spread.FURTHEST), "Spread").spread()).isEqualTo(Spread.ROUND_ROBIN);
        assertThat(pressed(PUSH, "AllBut"))
                .isEqualTo(PUSH.withFilter(PUSH.filter().withAllBut(true)));
        assertThat(pressed(PUSH, "Unknown")).isEqualTo(PUSH);
    }

    @Test
    void theButtonsOfTheChosenEntryWorkOnIt() {
        assertThat(pressed(PUSH, "EntryKind").filter().ids()).containsExactly("#Type=Ore", "Stone");
        assertThat(pressed(PUSH, "EntryRemove").filter().ids()).containsExactly("Stone");
        assertThat(after(PUSH, "SetAmount", null, "5", null).filter().amount("Ore_Iron"))
                .isEqualTo(5);
        assertThat(after(PUSH, "SetAmount", null, "x", null)).isNull();
    }

    @Test
    void anEntryTurnedIntoATagKeepsItsSetAmountAndSoDoTheOthers() {
        Filter filter = Filter.of(List.of("Ore_Iron", "Stone"), false)
                .withSetAmount("Ore_Iron", 5)
                .withSetAmount("Stone", 2);

        Filter next = FilterEdit.next(filter, "Ore_Iron", List.of("Ore_Iron", "#Type=Ore"));

        assertThat(next.setAmount("#Type=Ore")).isEqualTo(5);
        assertThat(next.setAmount("Stone")).isEqualTo(2);
    }

    @Test
    void aDoubleClickTakesAwayTheEntryInThatPlaceAndNothingElse() {
        assertThat(after(PUSH, "Remove", 1, null, null).filter().ids()).containsExactly("Ore_Iron");
        for (Integer wrong : new Integer[] {null, -1, 2}) {
            assertThat(after(PUSH, "Remove", wrong, null, null)).isEqualTo(PUSH);
        }
    }

    @Test
    void theHeldItemIsAddedUnlessTheHandIsEmptyOrTheFilterFull() {
        assertThat(after(PUSH, "AddHeld", null, null, "Wood").filter().ids())
                .containsExactly("Ore_Iron", "Stone", "Wood");
        assertThat(after(PUSH, "AddHeld", null, null, null)).isNull();
        List<String> many =
                IntStream.range(0, Filter.MAX_IDS).mapToObj(i -> "item" + i).toList();
        PipeFace full = PipeFace.of(FaceMode.PUSH, Filter.of(many, false));
        assertThat(after(full, "AddHeld", null, null, "Wood")).isNull();
        assertThat(after(full, "AddHeld", null, null, "item0")).isEqualTo(full);
    }

    @Test
    void aFullBucketIsAddedAsItsLiquid() {
        Filter filter = after(PUSH, "AddHeld", null, null, "Bucket_Full").filter();

        assertThat(filter.ids()).containsExactly("Ore_Iron", "Stone", "mod:acid");
        assertThat(filter.kind("mod:acid")).contains(ContentKind.LIQUIDS);
        assertThat(after(PUSH, "AddHeld", null, null, "Wood").filter().kind("Wood"))
                .isEmpty();
    }

    @Test
    void theEntryEditorClosesWhenItsEntryOrItsFaceFilterIsGone() {
        assertThat(FilterEdit.entryOpen(PUSH, "Ore_Iron")).isTrue();
        assertThat(FilterEdit.entryOpen(PipeFace.of(FaceMode.PULL, PUSH.filter()), "Ore_Iron"))
                .isTrue();
        assertThat(FilterEdit.entryOpen(PUSH, "Wood")).isFalse();
        for (FaceMode mode : new FaceMode[] {FaceMode.CONNECT, FaceMode.CLOSED}) {
            assertThat(FilterEdit.entryOpen(PipeFace.of(mode, PUSH.filter()), "Ore_Iron"))
                    .isFalse();
        }
        assertThat(FilterEdit.entryOpen(null, null)).isFalse();
    }

    @Test
    void anEntryButtonDoesNothingOnceItsEntryIsGone() {
        for (String action : new String[] {"EntryKind", "EntryRemove", "SetAmount", "SetSetAmount"}) {
            assertThat(FilterEdit.gone(action, PUSH.filter(), "Wood"))
                    .as(action)
                    .isTrue();
            assertThat(FilterEdit.gone(action, PUSH.filter(), "Stone"))
                    .as(action)
                    .isFalse();
        }
        assertThat(FilterEdit.gone("Mode", PUSH.filter(), "Wood")).isFalse();
    }

    @Test
    void theSamePlaceStaysChosenWhenItsEntryTurnsIntoAnother() {
        Filter turned = Filter.of(List.of("Ore_Iron", "#Rock"), false);

        assertThat(FilterEdit.following(PUSH.filter(), turned, "Stone")).isEqualTo("#Rock");
    }

    @Test
    void aFaceShowsOnlyTheButtonsThatWouldDoSomething() {
        for (FaceMode mode : FaceMode.values()) {
            PipeFace filled = PipeFace.of(mode, PUSH.filter());
            boolean filters = mode == FaceMode.PULL || mode == FaceMode.PUSH;
            assertThat(FilterEdit.filters(filled)).as("%s", mode).isEqualTo(filters);
            assertThat(FilterEdit.hasEntries(filled)).as("%s", mode).isEqualTo(filters);
            assertThat(FilterEdit.hasEntries(PipeFace.of(mode, Filter.NONE))).isFalse();
        }
    }

    @Test
    void aSlotIsNamedWhenItsItemDoesNotSayEnough() {
        assertThat(FilterEdit.label("Stone", 0, 1)).isNull();
        assertThat(FilterEdit.label("#Rock", 0, 1)).isEqualTo("#Rock");
        assertThat(FilterEdit.label("Stone", 5, 1)).isEqualTo("Stone (5)");
        assertThat(FilterEdit.label("mod:acid", 1_500, 1_000)).isEqualTo("mod:acid (1.5)");
    }

    @Test
    void aLiquidIsDrawnAsItsFullBucket() {
        List<Bucket> buckets = List.of(new Bucket("Bucket", "Bucket_Full", "mod:acid"));

        assertThat(FilterEdit.shownAs("mod:acid", buckets)).isEqualTo("Bucket_Full");
        assertThat(FilterEdit.shownAs("Stone", buckets)).isEqualTo("Stone");
    }

    @Test
    void anAmountIsTypedAsShownAndCountedInSmallUnits() {
        assertThat(FilterEdit.amount(" 64 ", 1)).hasValue(64);
        assertThat(FilterEdit.amount("1.5", 1_000)).hasValue(1_500);
        assertThat(FilterEdit.amount("1,5", 1_000)).hasValue(1_500);
        assertThat(FilterEdit.amount("", 1)).hasValue(0);
        assertThat(FilterEdit.amount("1000000000", 1)).hasValue(Filter.MAX_AMOUNT);
        for (String wrong : new String[] {null, "-1", "1.5", "x", "1000000001", "1e999999999"}) {
            assertThat(FilterEdit.amount(wrong, 1)).as(wrong).isEmpty();
        }
    }

    private static PipeFace setSetAmount(PipeFace seen, String entry, String amount) {
        return FilterEdit.changed(
                        seen,
                        "SetSetAmount",
                        entry,
                        null,
                        amount,
                        () -> null,
                        item -> item,
                        () -> List.of("Ore_Iron", "#Type=Ore"),
                        id -> Optional.empty())
                .orElse(null);
    }

    @Test
    void theSetAmountButtonSetsTheSetAmountNotTheLeaveAmount() {
        assertThat(setSetAmount(PUSH, "Ore_Iron", "5").filter().setAmount("Ore_Iron"))
                .isEqualTo(5);
        assertThat(setSetAmount(PUSH, "Ore_Iron", "5").filter().amount("Ore_Iron"))
                .isZero();
    }

    @Test
    void aSetTotalAboveTwoFiftySixIsRefusedAndTheOldValueStays() {
        PipeFace seen = PUSH.withFilter(PUSH.filter().withSetAmount("Ore_Iron", 200));
        assertThat(setSetAmount(seen, "Stone", "100")).isNull();
        assertThat(seen.filter().setAmount("Ore_Iron")).isEqualTo(200);
        assertThat(setSetAmount(seen, "Stone", "50").filter().setAmount("Stone"))
                .isEqualTo(50);
    }

    @Test
    void blankOrZeroTakesTheEntryOutOfTheSet() {
        PipeFace seen = PUSH.withFilter(PUSH.filter().withSetAmount("Ore_Iron", 5));
        assertThat(setSetAmount(seen, "Ore_Iron", "").filter().setAmount("Ore_Iron"))
                .isZero();
        assertThat(setSetAmount(seen, "Ore_Iron", "0").filter().setAmount("Ore_Iron"))
                .isZero();
    }

    @Test
    void nonNumbersAndNegativesAreRefusedLikeTheLeaveAmount() {
        PipeFace seen = PUSH.withFilter(PUSH.filter().withSetAmount("Ore_Iron", 5));
        for (String wrong : new String[] {"x", "-1", "1.5"}) {
            assertThat(setSetAmount(seen, "Ore_Iron", wrong)).as(wrong).isNull();
        }
        assertThat(seen.filter().setAmount("Ore_Iron")).isEqualTo(5);
    }

    @Test
    void aTagEntryCanHaveASetAmount() {
        PipeFace tag = PipeFace.of(FaceMode.PULL, Filter.of(List.of("#Type=Ore"), false));
        assertThat(setSetAmount(tag, "#Type=Ore", "7").filter().setAmount("#Type=Ore"))
                .isEqualTo(7);
    }

    @Test
    void anAllButFaceAnswersNoSetAmount() {
        PipeFace allBut = PUSH.withFilter(PUSH.filter().withAllBut(true).withSetAmount("Ore_Iron", 5));
        assertThat(allBut.filter().setAmount("Ore_Iron")).isZero();
    }
}
