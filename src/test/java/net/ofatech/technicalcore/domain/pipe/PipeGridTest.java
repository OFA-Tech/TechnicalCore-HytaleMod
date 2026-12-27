package net.ofatech.technicalcore.domain.pipe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.model.PlayerId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PipeGridTest {

    private static final PipeType RATE = PipeType.carrying(ContentKind.ITEMS, 8).and(ContentKind.LIQUIDS, 1_000);
    private static final Filter ALL = Filter.NONE;

    private final PipeGrid grid = new PipeGrid();
    private final Map<BlockPos, Chest> chests = new HashMap<>();
    private int finds;

    /** One chest. Several positions can show the same one. */
    private static final class Chest implements Container {
        private final String[] ids;
        private final long[] counts;
        private final long room;
        private final Set<Integer> locked = new HashSet<>();
        private int looks;
        private RuntimeException failure;
        private boolean countless;

        @Override
        public boolean offeredMatches(int slot, String entry) {
            return matches(ids[slot], entry);
        }

        @Override
        public long count(String entry, boolean into, long upTo) {
            if (countless) {
                return -1;
            }
            long sum = 0;
            for (int i = 0; i < ids.length; i++) {
                sum += ids[i] != null && matches(ids[i], entry) ? counts[i] : 0;
            }
            return Math.min(sum, upTo);
        }

        private static boolean matches(String id, String entry) {
            return entry.equals(id)
                    || entry.equals("#Type=Ore") && Set.of("iron", "gold").contains(id);
        }

        private Chest(int slots, long room) {
            ids = new String[slots];
            counts = new long[slots];
            this.room = room;
        }

        private Chest with(int slot, String id, long count) {
            ids[slot] = id;
            counts[slot] = count;
            return this;
        }

        private long count(String id) {
            long sum = 0;
            for (int i = 0; i < ids.length; i++) {
                sum += id.equals(ids[i]) ? counts[i] : 0;
            }
            return sum;
        }

        @Override
        public Object identity() {
            return this;
        }

        @Override
        public String cargo() {
            return ContentKind.ITEMS;
        }

        @Override
        public int slots() {
            return ids.length;
        }

        @Override
        public String offered(int slot) {
            looks++;
            return counts[slot] == 0 || locked.contains(slot) ? null : ids[slot];
        }

        @Override
        public long held(int slot) {
            return counts[slot];
        }

        @Override
        public boolean moveAll(Map<Integer, Long> take, Container into) {
            Chest target = (Chest) into;
            String[] theirIds = target.ids.clone();
            long[] theirs = target.counts.clone();
            long[] mine = counts.clone();
            for (var entry : take.entrySet()) {
                if (move(entry.getKey(), entry.getValue(), target) != entry.getValue()) {
                    System.arraycopy(theirIds, 0, target.ids, 0, theirIds.length);
                    System.arraycopy(theirs, 0, target.counts, 0, theirs.length);
                    System.arraycopy(mine, 0, counts, 0, mine.length);
                    return false;
                }
            }
            return true;
        }

        @Override
        public long move(int slot, long most, Container into) {
            if (failure != null) {
                throw failure;
            }
            Chest target = (Chest) into;
            long left = Math.min(most, counts[slot]);
            long moved = 0;
            for (int i = 0; i < target.ids.length && left > 0; i++) {
                if (target.counts[i] == 0 || ids[slot].equals(target.ids[i])) {
                    long part = Math.min(left, target.room - target.counts[i]);
                    if (part > 0) {
                        target.ids[i] = ids[slot];
                        target.counts[i] += part;
                        left -= part;
                        moved += part;
                    }
                }
            }
            counts[slot] -= moved;
            return moved;
        }
    }

    @Test
    void movesEightItemsPerSecondFromPullToPush() {
        Chest from = chest(at(0), 100).with(0, "iron", 100);
        Chest to = chest(at(4), 100);
        row();

        seconds(1);
        assertThat(to.count("iron")).isEqualTo(8);
        seconds(4);
        assertThat(to.count("iron")).isEqualTo(40);
        assertThat(from.count("iron")).isEqualTo(60);
    }

    @Test
    void aNewPipeMovesNothing() {
        Chest from = chest(at(0), 100).with(0, "iron", 100);
        chest(at(2), 100);
        grid.add(at(1), RATE, Access.NOBODY, Map.of());

        seconds(20);

        assertThat(from.count("iron")).isEqualTo(100);
    }

    @Test
    void whatDoesNotFitStays() {
        Chest from = chest(at(0), 100).with(0, "iron", 100);
        Chest to = chest(at(4), 1, 5);
        row();

        seconds(30);

        assertThat(to.count("iron")).isEqualTo(5);
        assertThat(from.count("iron")).isEqualTo(95);
    }

    @Test
    void filtersLetThroughOnlyTheseOrAllButThese() {
        assertThat(moved(Filter.of(List.of("iron"), false), ALL)).containsExactlyInAnyOrder("iron");
        assertThat(moved(Filter.of(List.of("iron"), true), ALL)).containsExactlyInAnyOrder("gold");
        assertThat(moved(ALL, Filter.of(List.of("gold"), false))).containsExactlyInAnyOrder("gold");
        assertThat(moved(ALL, Filter.of(List.of("gold"), true))).containsExactlyInAnyOrder("iron");
        assertThat(moved(ALL, Filter.of(List.of(), true))).containsExactlyInAnyOrder("iron", "gold");
    }

    private Set<String> moved(Filter pull, Filter push) {
        PipeGridTest world = new PipeGridTest();
        world.chest(at(0), 100).with(0, "iron", 9).with(1, "gold", 9);
        Chest to = world.chest(at(2), 100);
        world.grid.add(
                at(1),
                RATE,
                Access.NOBODY,
                Map.of(Face.WEST, PipeFace.of(FaceMode.PULL, pull), Face.EAST, PipeFace.of(FaceMode.PUSH, push)));
        world.seconds(30);
        Set<String> ids = new HashSet<>();
        for (int i = 0; i < to.ids.length; i++) {
            if (to.counts[i] > 0) {
                ids.add(to.ids[i]);
            }
        }
        return ids;
    }

    @Test
    void aFilterHoldsNineIdsAtMost() {
        List<String> ten = List.of("0", "1", "2", "3", "4", "5", "6", "7", "8", "9");
        assertThatThrownBy(() -> Filter.of(ten, false)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> Filter.of(List.of(" "), false)).isInstanceOf(DomainException.class);
    }

    @Test
    void aFaceThatNamesTheItemComesFirstAndTheOthersFollowWhenItIsFull() {
        chest(at(0), 100).with(0, "iron", 100);
        Chest first = chest(at(1).next(Face.UP), 100);
        Chest named = chest(at(1).next(Face.DOWN), 1, 16);
        grid.add(
                at(1),
                RATE,
                Access.NOBODY,
                Map.of(
                        Face.WEST,
                        pull(),
                        Face.UP,
                        push(),
                        Face.DOWN,
                        PipeFace.of(FaceMode.PUSH, Filter.of(List.of("iron"), false))));

        seconds(2);
        assertThat(named.count("iron")).isEqualTo(16);
        assertThat(first.count("iron")).isZero();
        seconds(2);
        assertThat(first.count("iron")).isEqualTo(16);
    }

    @Test
    void targetsTakeTurnsAlsoWhenSeveralItemsAreNamed() {
        chest(at(0), 1_000).with(0, "iron", 800).with(1, "gold", 800);
        Filter iron = Filter.of(List.of("iron"), false);
        Filter gold = Filter.of(List.of("gold"), false);
        Chest ironA = chest(at(1).next(Face.UP), 1_000);
        Chest ironB = chest(at(1).next(Face.DOWN), 1_000);
        Chest goldA = chest(at(1).next(Face.NORTH), 1_000);
        Chest goldB = chest(at(1).next(Face.SOUTH), 1_000);
        grid.add(
                at(1),
                RATE,
                Access.NOBODY,
                Map.of(
                        Face.WEST,
                        pull(),
                        Face.UP,
                        PipeFace.of(FaceMode.PUSH, iron),
                        Face.DOWN,
                        PipeFace.of(FaceMode.PUSH, iron),
                        Face.NORTH,
                        PipeFace.of(FaceMode.PUSH, gold),
                        Face.SOUTH,
                        PipeFace.of(FaceMode.PUSH, gold)));

        seconds(8);

        assertThat(List.of(ironA.count("iron"), ironB.count("iron"), goldA.count("gold"), goldB.count("gold")))
                .containsOnly(16L);
    }

    @Test
    void neverDeliversIntoItsOwnSourceAlsoThroughAnotherBlockOfALargeChest() {
        Chest large = chest(at(0), 100).with(1, "iron", 50);
        chests.put(at(4), large);
        row();

        seconds(20);

        assertThat(large.counts[1]).isEqualTo(50);
        assertThat(large.counts[0]).isZero();
    }

    @Test
    void aSlotThatDoesNotAllowTakingOutIsSkipped() {
        Chest from = chest(at(0), 100).with(0, "iron", 10).with(1, "gold", 10);
        from.locked.add(0);
        Chest to = chest(at(4), 100);
        row();

        seconds(10);

        assertThat(to.count("gold")).isEqualTo(10);
        assertThat(from.count("iron")).isEqualTo(10);
    }

    @Test
    void waitsLongerEachTimeNothingMoves() {
        Chest from = chest(at(0), 1, 100);
        Chest to = chest(at(4), 100);
        row();

        assertThat(tries(from, 40)).startsWith(0, 1, 3, 7, 15, 23, 31);

        from.with(0, "iron", 16);
        seconds(9);
        assertThat(to.count("iron"))
                .as("noticed after at most 8 seconds, then every second")
                .isEqualTo(16);
    }

    @Test
    void pullsStayApartAfterALongStep() {
        for (int x = 0; x < 40; x++) {
            grid.add(at(x), RATE, Access.NOBODY, Map.of(Face.UP, pull()));
        }
        seconds(20);

        grid.step(10_000, this::find);
        assertThat(mostTriesInAStep(20)).isLessThanOrEqualTo(4);

        // The same when the line changes in the long step.
        grid.add(at(40), RATE, Access.NOBODY, Map.of());
        grid.step(10_000, this::find);
        assertThat(mostTriesInAStep(20)).isLessThanOrEqualTo(4);
    }

    /** Each try of a pull asks for its source once per content kind. */
    private int mostTriesInAStep(int seconds) {
        int most = 0;
        for (int i = 0; i < seconds * 20; i++) {
            finds = 0;
            grid.step(50, this::find);
            most = Math.max(most, finds);
        }
        return most;
    }

    @Test
    void aChangedSettingOrLineEndsALongWait() {
        Chest from = chest(at(0), 100).with(0, "iron", 100);
        grid.add(at(1), RATE, Access.NOBODY, Map.of(Face.WEST, pull()));
        seconds(16);
        Chest to = chest(at(3), 100);
        grid.add(at(2), RATE, Access.NOBODY, Map.of(Face.EAST, push()));

        seconds(2);

        assertThat(to.count("iron")).isGreaterThanOrEqualTo(8);
        assertThat(from.count("iron") + to.count("iron")).isEqualTo(100);
    }

    @Test
    void oneTryStaysInsideTheLimitAndTheNextOneGoesOnFromThere() {
        Chest from = chest(at(0), 200, 100);
        for (int i = 0; i < 199; i++) {
            from.with(i, "junk" + i, 1);
        }
        from.with(199, "iron", 8);
        Chest to = chest(at(4), 100);
        grid.add(at(1), RATE, Access.NOBODY, Map.of(Face.WEST, pull()));
        grid.add(at(2), RATE, Access.NOBODY, Map.of());
        grid.add(
                at(3),
                RATE,
                Access.NOBODY,
                Map.of(Face.EAST, PipeFace.of(FaceMode.PUSH, Filter.of(List.of("iron"), false))));

        int most = 0;
        for (int i = 0; i < 20 * 20; i++) {
            from.looks = 0;
            finds = 0;
            grid.step(50, this::find);
            most = Math.max(most, Math.max(from.looks, finds));
        }

        assertThat(most).isLessThanOrEqualTo(PipeGrid.LOOKS_PER_TRY + 1);
        assertThat(to.count("iron")).isEqualTo(8);
    }

    @Test
    void manyTargetsStayInsideTheLimitAndAreAllReached() {
        chest(at(0), 100).with(0, "iron", 8);
        grid.add(at(1), RATE, Access.NOBODY, Map.of(Face.WEST, pull()));
        for (int x = 2; x < 152; x++) {
            grid.add(at(x), RATE, Access.NOBODY, Map.of(Face.UP, push()));
            chest(at(x).next(Face.UP), 1, 100).with(0, "full", 100);
        }
        Chest last = chest(at(151).next(Face.UP), 100);

        int most = 0;
        for (int i = 0; i < 20 * 10; i++) {
            finds = 0;
            grid.step(50, this::find);
            most = Math.max(most, finds);
        }

        assertThat(most).isLessThanOrEqualTo(PipeGrid.LOOKS_PER_TRY + 1);
        assertThat(last.count("iron")).isEqualTo(8);
    }

    @Test
    void twoChestsThatFeedEachOtherNeitherLoseNorDoubleItems() {
        Chest left = chest(at(0), 3, 20).with(0, "iron", 20).with(1, "gold", 7);
        Chest right = chest(at(3), 3, 20).with(0, "iron", 3);
        BlockPos leftUp = at(0).next(Face.UP);
        BlockPos rightUp = at(3).next(Face.UP);
        grid.add(at(1), RATE, Access.NOBODY, Map.of(Face.WEST, pull(), Face.UP, connect()));
        grid.add(at(2), RATE, Access.NOBODY, Map.of(Face.EAST, pull()));
        grid.add(leftUp, RATE, Access.NOBODY, Map.of(Face.DOWN, push()));
        grid.add(rightUp, RATE, Access.NOBODY, Map.of(Face.DOWN, push()));
        grid.add(at(1).next(Face.UP), RATE, Access.NOBODY, Map.of());
        grid.add(at(2).next(Face.UP), RATE, Access.NOBODY, Map.of());

        boolean leftGot = false;
        boolean rightGot = false;
        for (int i = 0; i < 20 * 60; i++) {
            long before = left.count("iron");
            left.looks = 0;
            right.looks = 0;
            grid.step(50, this::find);
            leftGot |= left.count("iron") > before;
            rightGot |= left.count("iron") < before;
            assertThat(left.count("iron") + right.count("iron")).isEqualTo(23);
            assertThat(left.count("gold") + right.count("gold")).isEqualTo(7);
            assertThat(Math.max(left.looks, right.looks)).isLessThanOrEqualTo(PipeGrid.LOOKS_PER_TRY);
        }
        assertThat(leftGot && rightGot).as("items go both ways").isTrue();
    }

    @Test
    void aPrivatePipeJoinsOnlyPrivatePipesOfItsOwner() {
        PlayerId owner = PlayerId.of(new UUID(0, 1));
        PlayerId stranger = PlayerId.of(new UUID(0, 2));
        assertThat(joined(new Access(owner, true), new Access(owner, true))).isTrue();
        assertThat(joined(new Access(owner, false), new Access(stranger, false)))
                .isTrue();
        assertThat(joined(new Access(owner, true), new Access(stranger, true))).isFalse();
        assertThat(joined(new Access(owner, true), new Access(stranger, false))).isFalse();
        assertThat(joined(new Access(owner, true), new Access(owner, false))).isFalse();
    }

    private static boolean joined(Access a, Access b) {
        PipeGrid grid = new PipeGrid();
        grid.add(at(0), RATE, a, Map.of());
        grid.add(at(1), RATE, b, Map.of());
        grid.step(50, (pipe, face) -> null);
        return grid.lineAt(at(0)) == grid.lineAt(at(1));
    }

    @Test
    void aClosedFaceJoinsNothing() {
        grid.add(at(0), RATE, Access.NOBODY, Map.of(Face.EAST, PipeFace.of(FaceMode.CLOSED, ALL)));
        grid.add(at(1), RATE, Access.NOBODY, Map.of());
        seconds(1);
        assertThat(grid.lineAt(at(0))).isNotSameAs(grid.lineAt(at(1)));
    }

    @Test
    void anErrorPausesOnlyItsLineUntilItIsResumed() {
        Chest from = chest(at(0), 100).with(0, "iron", 100);
        Chest to = chest(at(4), 100);
        row();
        BlockPos other = new BlockPos(1, 0, 9);
        chest(other.next(Face.WEST), 100).with(0, "iron", 100);
        Chest otherTo = chest(other.next(Face.EAST), 100);
        grid.add(other, RATE, Access.NOBODY, Map.of(Face.WEST, pull(), Face.EAST, push()));
        from.failure = new IllegalStateException("broken chest");

        int paused = 0;
        for (int i = 0; i < 60; i++) {
            paused += grid.step(50, this::find).size();
        }

        assertThat(paused).isEqualTo(1);
        assertThat(grid.pausedBy(grid.lineAt(at(1)))).hasMessage("broken chest");
        assertThat(otherTo.count("iron")).isGreaterThan(0);
        from.failure = null;
        seconds(3);
        assertThat(from.count("iron")).isEqualTo(100);
        grid.resume(grid.lineAt(at(1)));
        seconds(3);
        assertThat(to.count("iron")).isGreaterThan(0);
        assertThat(from.count("iron") + to.count("iron")).isEqualTo(100);
    }

    @Test
    void randomLinesNeverLoseOrDoubleAnything() {
        for (long seed = 1; seed <= 200; seed++) {
            Random random = new Random(seed);
            PipeGridTest world = new PipeGridTest();
            long total = 0;
            for (int i = 0; i < 8; i++) {
                int count = random.nextInt(60);
                world.chest(randomPos(random), 3, 20 + random.nextInt(80)).with(0, "iron", Math.min(count, 20));
            }
            total = world.total();
            List<BlockPos> pipes = new ArrayList<>();
            Set<BlockPos> away = new HashSet<>();
            for (int step = 0; step < 300; step++) {
                BlockPos pos = randomPos(random);
                if (pipes.remove(pos)) {
                    world.grid.remove(pos);
                } else if (!world.chests.containsKey(pos)) {
                    Map<Face, PipeFace> faces = new HashMap<>();
                    for (Face face : Face.values()) {
                        FaceMode mode = world.chests.containsKey(pos.next(face))
                                ? FaceMode.values()[random.nextInt(4)]
                                : FaceMode.CONNECT;
                        faces.put(face, PipeFace.of(mode, ALL));
                    }
                    world.grid.add(
                            pos,
                            PipeType.carrying(ContentKind.ITEMS, 1 + random.nextInt(20))
                                    .and(ContentKind.LIQUIDS, 1),
                            Access.NOBODY,
                            faces);
                    pipes.add(pos);
                }
                // An unloaded chest is one the pipes do not find.
                BlockPos unloaded = randomPos(random);
                if (!away.remove(unloaded) && world.chests.containsKey(unloaded)) {
                    away.add(unloaded);
                }
                assertThat(world.grid.step(
                                random.nextInt(1, 2_000),
                                (pipe, face) -> away.contains(pipe.next(face)) ? null : world.find(pipe, face)))
                        .as("seed %s, step %s", seed, step)
                        .isEmpty();
                assertThat(world.total()).as("seed %s, step %s", seed, step).isEqualTo(total);
            }
        }
    }

    private static BlockPos randomPos(Random random) {
        return new BlockPos(random.nextInt(4), random.nextInt(3), random.nextInt(3));
    }

    private long total() {
        return chests.values().stream().mapToLong(chest -> chest.count("iron")).sum();
    }

    /** Chest at 0, pipes at 1 to 3, chest at 4. */
    private void row() {
        grid.add(at(1), RATE, Access.NOBODY, Map.of(Face.WEST, pull()));
        grid.add(at(2), RATE, Access.NOBODY, Map.of());
        grid.add(at(3), RATE, Access.NOBODY, Map.of(Face.EAST, push()));
    }

    @Test
    void aTagEntryLetsEverythingItNamesPass() {
        Chest from = chest(at(0), 100).with(0, "iron", 8).with(1, "stone", 8).with(2, "gold", 8);
        Chest to = chest(at(4), 100);
        row(pull(), push(Filter.of(List.of("#Type=Ore"), false)));

        seconds(20);

        assertThat(to.count("iron") + to.count("gold")).isEqualTo(16);
        assertThat(from.count("stone")).isEqualTo(8);
    }

    @Test
    void allButATagKeepsItBack() {
        Chest from = chest(at(0), 100).with(0, "iron", 8).with(1, "stone", 8);
        Chest to = chest(at(4), 100);
        row(pull(Filter.of(List.of("#Type=Ore"), true)), push());

        seconds(20);

        assertThat(to.count("stone")).isEqualTo(8);
        assertThat(from.count("iron")).isEqualTo(8);
    }

    @Test
    void aPushAmountFillsUpToItAndNoFurther() {
        chest(at(0), 100).with(0, "iron", 100);
        Chest to = chest(at(4), 100).with(0, "iron", 2);
        row(pull(), push(Filter.of(List.of("iron"), false).withAmount("iron", 13)));

        seconds(20);

        assertThat(to.count("iron")).isEqualTo(13);
    }

    @Test
    void aPullAmountLeavesThatManyBehind() {
        Chest from = chest(at(0), 100).with(0, "iron", 60).with(1, "iron", 40);
        Chest to = chest(at(4), 100);
        row(pull(Filter.of(List.of("iron"), false).withAmount("iron", 13)), push());

        seconds(30);

        assertThat(from.count("iron")).isEqualTo(13);
        assertThat(to.count("iron")).isEqualTo(87);
    }

    @Test
    void anItemThatSeveralEntriesMatchObeysTheStrictest() {
        chest(at(0), 100).with(0, "iron", 100);
        Chest to = chest(at(4), 100);
        Filter both = Filter.of(List.of("iron", "#Type=Ore"), false)
                .withAmount("iron", 20)
                .withAmount("#Type=Ore", 50);
        row(pull(), push(both));

        seconds(20);

        assertThat(to.count("iron")).isEqualTo(20);
    }

    @Test
    void aTagAmountCountsEverythingItMatches() {
        chest(at(0), 100).with(0, "iron", 100);
        Chest to = chest(at(4), 100).with(0, "gold", 6);
        row(pull(), push(Filter.of(List.of("#Type=Ore"), false).withAmount("#Type=Ore", 10)));

        seconds(20);

        assertThat(to.count("iron")).isEqualTo(4);
    }

    @Test
    void twoPullFacesOnOneChestNeverTakeBelowTheAmount() {
        Chest from = chest(at(0), 100).with(0, "iron", 100);
        chests.put(at(1).next(Face.DOWN), from);
        Chest to = chest(at(4), 100);
        PipeFace keep = pull(Filter.of(List.of("iron"), false).withAmount("iron", 13));
        grid.add(at(1), RATE, Access.NOBODY, Map.of(Face.WEST, keep, Face.DOWN, keep));
        grid.add(at(2), RATE, Access.NOBODY, Map.of());
        grid.add(at(3), RATE, Access.NOBODY, Map.of(Face.EAST, push()));

        seconds(30);

        assertThat(from.count("iron")).isEqualTo(13);
        assertThat(to.count("iron")).isEqualTo(87);
    }

    @Test
    void twoLinesOnOneChestNeverTakeBelowTheAmount() {
        Chest from = chest(at(0), 100).with(0, "iron", 100);
        BlockPos other = new BlockPos(0, 1, 0);
        chests.put(other, from);
        Chest one = chest(at(2), 100);
        Chest two = chest(new BlockPos(2, 1, 0), 100);
        PipeFace keep = pull(Filter.of(List.of("iron"), false).withAmount("iron", 13));
        grid.add(at(1), RATE, Access.NOBODY, Map.of(Face.WEST, keep, Face.EAST, push(), Face.UP, closed()));
        grid.add(other.next(Face.EAST), RATE, Access.NOBODY, Map.of(Face.WEST, keep, Face.EAST, push()));

        seconds(30);

        assertThat(from.count("iron")).isEqualTo(13);
        assertThat(one.count("iron") + two.count("iron")).isEqualTo(87);
    }

    @Test
    void twoPushFacesOnOneChestNeverFillPastTheAmount() {
        chest(at(0), 100).with(0, "iron", 100);
        Chest to = chest(at(4), 100);
        chests.put(at(3).next(Face.DOWN), to);
        PipeFace upTo = push(Filter.of(List.of("iron"), false).withAmount("iron", 13));
        grid.add(at(1), RATE, Access.NOBODY, Map.of(Face.WEST, pull()));
        grid.add(at(2), RATE, Access.NOBODY, Map.of());
        grid.add(at(3), RATE, Access.NOBODY, Map.of(Face.EAST, upTo, Face.DOWN, upTo));

        seconds(20);

        assertThat(to.count("iron")).isEqualTo(13);
    }

    @Test
    void aBlockThatCannotBeCountedMovesNothingWhereAnAmountIsSet() {
        Chest from = chest(at(0), 100).with(0, "iron", 100);
        Chest to = chest(at(4), 100);
        to.countless = true;
        row(pull(), push(Filter.of(List.of("iron"), false).withAmount("iron", 13)));

        seconds(20);

        assertThat(from.count("iron")).isEqualTo(100);
    }

    @Test
    void theHigherPriorityIsFilledFirstAndBeatsANamingFace() {
        chest(at(0), 100).with(0, "iron", 40);
        Chest named = chest(at(2).next(Face.DOWN), 100);
        Chest high = chest(at(4), 100);
        grid.add(at(1), RATE, Access.NOBODY, Map.of(Face.WEST, pull()));
        grid.add(at(2), RATE, Access.NOBODY, Map.of(Face.DOWN, push(Filter.of(List.of("iron"), false))));
        grid.add(at(3), RATE, Access.NOBODY, Map.of(Face.EAST, push().withPriority(1)));

        seconds(20);

        assertThat(high.count("iron")).isEqualTo(40);
        assertThat(named.count("iron")).isZero();
    }

    @Test
    void aFullTargetOfHigherPriorityLetsTheNextOneHaveTheItems() {
        chest(at(0), 100).with(0, "iron", 40);
        chest(at(4), 1, 5).with(0, "stone", 5);
        Chest low = chest(at(2).next(Face.DOWN), 100);
        grid.add(at(1), RATE, Access.NOBODY, Map.of(Face.WEST, pull()));
        grid.add(at(2), RATE, Access.NOBODY, Map.of(Face.DOWN, push().withPriority(-3)));
        grid.add(at(3), RATE, Access.NOBODY, Map.of(Face.EAST, push().withPriority(9)));

        seconds(20);

        assertThat(low.count("iron")).isEqualTo(40);
    }

    @ParameterizedTest
    @CsvSource({"NEAREST, true", "FURTHEST, false"})
    void nearestAndFurthestAreCountedAlongThePipes(Spread spread, boolean near) {
        chest(at(0), 100).with(0, "iron", 40);
        // A U of pipes: the far end is closer through the air than the near push face.
        Chest along3 = chest(new BlockPos(4, 1, 0), 100);
        Chest along6 = chest(new BlockPos(0, 2, 0), 100);
        grid.add(at(1), RATE, Access.NOBODY, Map.of(Face.WEST, pull().withSpread(spread)));
        grid.add(at(2), RATE, Access.NOBODY, Map.of());
        grid.add(at(3), RATE, Access.NOBODY, Map.of());
        grid.add(new BlockPos(3, 1, 0), RATE, Access.NOBODY, Map.of(Face.EAST, push()));
        grid.add(new BlockPos(3, 2, 0), RATE, Access.NOBODY, Map.of());
        grid.add(new BlockPos(2, 2, 0), RATE, Access.NOBODY, Map.of());
        grid.add(new BlockPos(1, 2, 0), RATE, Access.NOBODY, Map.of(Face.WEST, push()));

        seconds(20);

        assertThat((near ? along3 : along6).count("iron")).isEqualTo(40);
    }

    @Test
    void equalDistancesKeepOneOrder() {
        chest(at(0), 100).with(0, "iron", 40);
        Chest up = chest(at(2).next(Face.UP), 100);
        Chest down = chest(at(2).next(Face.DOWN), 100);
        grid.add(at(1), RATE, Access.NOBODY, Map.of(Face.WEST, pull().withSpread(Spread.NEAREST)));
        grid.add(at(2), RATE, Access.NOBODY, Map.of(Face.UP, push(), Face.DOWN, push()));

        seconds(20);

        assertThat(List.of(up.count("iron"), down.count("iron"))).containsExactlyInAnyOrder(40L, 0L);
    }

    @Test
    void inTurnSharesBetweenTheTargets() {
        chest(at(0), 100).with(0, "iron", 32);
        Chest up = chest(at(2).next(Face.UP), 100);
        Chest down = chest(at(2).next(Face.DOWN), 100);
        grid.add(at(1), RATE, Access.NOBODY, Map.of(Face.WEST, pull()));
        grid.add(at(2), RATE, Access.NOBODY, Map.of(Face.UP, push(), Face.DOWN, push()));

        seconds(20);

        assertThat(up.count("iron")).isEqualTo(16);
        assertThat(down.count("iron")).isEqualTo(16);
    }

    /** More full targets than one try looks at, in front of the only free one, in whatever order the spread has. */
    @ParameterizedTest
    @CsvSource({"ROUND_ROBIN, 0", "NEAREST, 0", "FURTHEST, 0", "ROUND_ROBIN, 1", "NEAREST, 1", "FURTHEST, 1"})
    void aFreeTargetBehindManyFullOnesIsReached(Spread spread, int priorityOfTheFull) {
        chest(at(0), 100).with(0, "iron", 40);
        int last = PipeGrid.LOOKS_PER_TRY * 2 + 5;
        // Furthest looks from the far end, so there the free one is the nearest.
        int free = spread == Spread.FURTHEST ? 1 : last;
        Chest target = null;
        for (int x = 1; x <= last; x++) {
            Chest below = chest(at(x).next(Face.DOWN), 1, 5);
            Map<Face, PipeFace> faces = new HashMap<>();
            if (x == free) {
                target = chest(at(x).next(Face.DOWN), 100);
                faces.put(Face.DOWN, push());
            } else {
                below.with(0, "stone", 5);
                faces.put(Face.DOWN, push().withPriority(priorityOfTheFull));
            }
            if (x == 1) {
                faces.put(Face.WEST, pull().withSpread(spread));
            }
            grid.add(at(x), RATE, Access.NOBODY, faces);
        }

        seconds(60);

        assertThat(target.count("iron")).isEqualTo(40);
    }

    @Test
    void withAFixedOrderANearTargetThatFreesUpIsFirstAgain() {
        chest(at(0), 200).with(0, "iron", 200);
        Chest near = chest(at(2).next(Face.DOWN), 1, 50).with(0, "stone", 50);
        Chest far = chest(at(4), 200);
        grid.add(at(1), RATE, Access.NOBODY, Map.of(Face.WEST, pull().withSpread(Spread.NEAREST)));
        grid.add(at(2), RATE, Access.NOBODY, Map.of(Face.DOWN, push()));
        grid.add(at(3), RATE, Access.NOBODY, Map.of(Face.EAST, push()));
        seconds(5);
        near.counts[0] = 0;

        seconds(3);

        assertThat(near.count("iron")).isEqualTo(24);
        assertThat(far.count("iron")).isPositive();
    }

    /** A line along x, longer than one step walks, with chests under the pipes at 1, 2 and the far end. */
    private Chest[] longLine(int length, Spread spread) {
        chest(at(0), 1_000).with(0, "iron", 1_000);
        Chest[] under = {
            chest(at(1).next(Face.DOWN), 1_000),
            chest(at(2).next(Face.DOWN), 1_000),
            chest(at(length).next(Face.DOWN), 1_000)
        };
        grid.add(at(1), RATE, Access.NOBODY, Map.of(Face.WEST, pull().withSpread(spread), Face.DOWN, push()));
        for (int x = 2; x <= length; x++) {
            grid.add(at(x), RATE, Access.NOBODY, x == 2 || x == length ? Map.of(Face.DOWN, push()) : Map.of());
        }
        return under;
    }

    @Test
    void theDistancesOfALongLineAreWorkedOutABitAtEachStep() {
        int length = PipeGrid.PIPES_WALKED_PER_STEP + 500;
        for (int x = 1; x <= length; x++) {
            PipeFace side = x <= 10 ? pull().withSpread(Spread.NEAREST) : push();
            grid.add(at(x), RATE, Access.NOBODY, Map.of(Face.DOWN, side));
            Chest chest = chest(at(x).next(Face.DOWN), 100);
            if (x <= 10) {
                chest.with(0, "iron", 100);
            }
        }
        long walked = 0;

        for (int step = 0; step < 100; step++) {
            grid.step(50, this::find);
            assertThat(grid.walked).isLessThanOrEqualTo(PipeGrid.PIPES_WALKED_PER_STEP);
            walked += grid.walked;
        }

        // Each of the ten pulls once.
        assertThat(walked).isEqualTo(10 * length);
    }

    @Test
    void untilTheDistancesAreKnownThePipeMovesInTurn() {
        Chest[] under = longLine(PipeGrid.PIPES_WALKED_PER_STEP + 100, Spread.FURTHEST);

        grid.step(50, this::find);
        assertThat(under[0].count("iron")).isEqualTo(8);

        seconds(1);
        assertThat(under[2].count("iron")).isEqualTo(8);
    }

    @Test
    void aPipeLaidElsewhereKeepsTheOrderWhileTheDistancesAreRedone() {
        int length = PipeGrid.PIPES_WALKED_PER_STEP + 100;
        Chest[] under = longLine(length, Spread.FURTHEST);
        seconds(5);
        long far = under[2].count("iron");
        long middle = under[1].count("iron");

        for (int step = 0; step < 100; step++) {
            if (step % 2 == 0) {
                grid.add(at(3).next(Face.UP), RATE, Access.NOBODY, Map.of());
            } else {
                grid.remove(at(3).next(Face.UP));
            }
            grid.step(50, this::find);
        }

        assertThat(under[2].count("iron")).isEqualTo(far + 40);
        assertThat(under[1].count("iron")).isEqualTo(middle);
    }

    @Test
    void aLineThatChangesAtEveryStepStillGetsItsDistances() {
        Chest[] under = longLine(PipeGrid.PIPES_WALKED_PER_STEP + 100, Spread.FURTHEST);

        for (int step = 0; step < 100; step++) {
            if (step % 2 == 0) {
                grid.add(at(3).next(Face.UP), RATE, Access.NOBODY, Map.of());
            } else {
                grid.remove(at(3).next(Face.UP));
            }
            grid.step(50, this::find);
        }

        // The first move comes before the walk is done, so it is taken in turn.
        assertThat(under[0].count("iron")).isEqualTo(8);
        assertThat(under[2].count("iron")).isEqualTo(32);
    }

    @Test
    void aTargetLaidWhereTheWalkAlreadyWasGetsAnotherWalk() {
        Chest[] under = longLine(PipeGrid.PIPES_WALKED_PER_STEP + 100, Spread.FURTHEST);
        grid.step(50, this::find);
        chest(at(3).next(Face.UP).next(Face.UP), 1_000);
        grid.add(at(3).next(Face.UP), RATE, Access.NOBODY, Map.of(Face.UP, push()));
        seconds(5);
        long far = under[2].count("iron");

        seconds(5);

        assertThat(under[2].count("iron")).isEqualTo(far + 40);
    }

    @Test
    void aPipeTakenOutInFrontOfTheWalkIsLeftOut() {
        longLine(PipeGrid.PIPES_WALKED_PER_STEP + 100, Spread.FURTHEST);
        grid.step(50, this::find);
        grid.remove(at(PipeGrid.PIPES_WALKED_PER_STEP + 1));

        seconds(5);

        assertThat(grid.all()).hasSize(2);
    }

    @Test
    void aNewTargetIsServedInTurnUntilItsDistanceIsKnown() {
        int length = PipeGrid.PIPES_WALKED_PER_STEP + 100;
        longLine(length, Spread.FURTHEST);
        seconds(5);
        Chest added = chest(at(length + 1).next(Face.DOWN), 1_000);

        grid.add(at(length + 1), RATE, Access.NOBODY, Map.of(Face.DOWN, push()));
        seconds(10);

        assertThat(grid.all())
                .allSatisfy(line -> assertThat(grid.pausedBy(line)).isNull());
        assertThat(added.count("iron")).isGreaterThanOrEqualTo(64);
    }

    private static Filter set(int iron, int gold) {
        return Filter.of(List.of("iron", "gold"), false)
                .withSetAmount("iron", iron)
                .withSetAmount("gold", gold);
    }

    private PipeGrid.Waiting waiting() {
        return grid.waitingAt(at(1), Face.WEST);
    }

    @Test
    void aSetOnePieceShortStaysUntilThePieceComes() {
        Chest from = chest(at(0), 100).with(0, "iron", 2);
        Chest to = chest(at(4), 100);
        row(pull(set(2, 1)), push());

        seconds(30);
        assertThat(to.count("iron")).isZero();
        assertThat(from.count("iron")).isEqualTo(2);
        assertThat(waiting()).isEqualTo(PipeGrid.Waiting.SHORT);

        from.with(1, "gold", 1);
        seconds(10);
        assertThat(to.count("iron")).isEqualTo(2);
        assertThat(to.count("gold")).isEqualTo(1);
        assertThat(waiting()).isEqualTo(PipeGrid.Waiting.SHORT);
    }

    @Test
    void aSetIsGatheredFromSeveralSlots() {
        Chest from = chest(at(0), 100).with(0, "iron", 1).with(1, "gold", 1).with(2, "iron", 1);
        Chest to = chest(at(4), 100);
        row(pull(set(2, 1)), push());

        seconds(2);

        assertThat(to.count("iron")).isEqualTo(2);
        assertThat(from.count("iron")).isZero();
    }

    @Test
    void onePieceNeverCountsForTwoEntries() {
        Chest from = chest(at(0), 100).with(0, "iron", 1);
        Chest to = chest(at(4), 100);
        row(
                pull(Filter.of(List.of("iron", "#Type=Ore"), false)
                        .withSetAmount("iron", 1)
                        .withSetAmount("#Type=Ore", 1)),
                push());

        seconds(10);

        assertThat(from.count("iron")).isEqualTo(1);
        assertThat(to.count("iron")).isZero();
    }

    @Test
    void anEntryThatTookTheOnlyPieceOfAnotherGivesItBack() {
        chest(at(0), 100).with(0, "iron", 1).with(1, "gold", 1);
        Chest to = chest(at(4), 100);
        row(
                pull(Filter.of(List.of("#Type=Ore", "iron"), false)
                        .withSetAmount("#Type=Ore", 1)
                        .withSetAmount("iron", 1)),
                push());

        seconds(2);

        assertThat(to.count("iron")).isEqualTo(1);
        assertThat(to.count("gold")).isEqualTo(1);
    }

    @Test
    void theLeaveAmountHoldsForTheWholeSet() {
        Chest from = chest(at(0), 100).with(0, "iron", 5);
        Chest to = chest(at(4), 100);
        row(pull(Filter.of(List.of("iron"), false).withSetAmount("iron", 2).withAmount("iron", 2)), push());

        seconds(30);

        assertThat(from.count("iron")).isEqualTo(3);
        assertThat(to.count("iron")).isEqualTo(2);
    }

    @Test
    void theFillAmountHoldsForTheWholeSet() {
        Chest from = chest(at(0), 100).with(0, "iron", 100);
        Chest to = chest(at(4), 100);
        row(
                pull(Filter.of(List.of("iron"), false).withSetAmount("iron", 4)),
                push(Filter.of(List.of("iron"), false).withAmount("iron", 6)));

        seconds(30);

        assertThat(to.count("iron")).isEqualTo(4);
        assertThat(from.count("iron")).isEqualTo(96);
        assertThat(waiting()).isEqualTo(PipeGrid.Waiting.NO_ROOM);
    }

    @Test
    void aTargetWithoutRoomForAllIsSkipped() {
        chest(at(0), 100).with(0, "iron", 3);
        Chest first = chest(at(2).next(Face.DOWN), 1, 5).with(0, "iron", 3);
        Chest second = chest(at(4), 100);
        grid.add(at(1), RATE, Access.NOBODY, Map.of(Face.WEST, pull(set(3, 0))));
        grid.add(at(2), RATE, Access.NOBODY, Map.of(Face.DOWN, push().withPriority(1)));
        grid.add(at(3), RATE, Access.NOBODY, Map.of(Face.EAST, push()));

        seconds(2);

        assertThat(first.count("iron")).isEqualTo(3);
        assertThat(second.count("iron")).isEqualTo(3);
    }

    @Test
    void whereNoTargetCanTakeAllNothingMoves() {
        Chest from = chest(at(0), 100).with(0, "iron", 2).with(1, "gold", 2);
        Chest to = chest(at(4), 1, 100);
        row(pull(set(2, 2)), push());

        seconds(30);

        assertThat(from.count("iron")).isEqualTo(2);
        assertThat(from.count("gold")).isEqualTo(2);
        assertThat(to.count("iron") + to.count("gold")).isZero();
        assertThat(waiting()).isEqualTo(PipeGrid.Waiting.NO_ROOM);
    }

    @Test
    void aTargetThatDoesNotAcceptOnePartGetsNothing() {
        chest(at(0), 100).with(0, "iron", 2).with(1, "gold", 2);
        Chest to = chest(at(4), 100);
        row(pull(set(1, 1)), push(Filter.of(List.of("iron"), false)));

        seconds(10);

        assertThat(to.count("iron")).isZero();
    }

    @Test
    void twoFacesOnOneChestSendWholeSetsOnly() {
        Chest from = chest(at(0), 100).with(0, "iron", 7);
        chests.put(at(1).next(Face.DOWN), from);
        Chest to = chest(at(4), 100);
        grid.add(at(1), RATE, Access.NOBODY, Map.of(Face.WEST, pull(set(3, 0)), Face.DOWN, pull(set(3, 0))));
        grid.add(at(2), RATE, Access.NOBODY, Map.of());
        grid.add(at(3), RATE, Access.NOBODY, Map.of(Face.EAST, push()));

        seconds(30);

        assertThat(from.count("iron")).isEqualTo(1);
        assertThat(to.count("iron")).isEqualTo(6);
    }

    @Test
    void twoChestsAreNeverPooledForOneSet() {
        chest(at(0), 100).with(0, "iron", 2);
        chest(at(1).next(Face.DOWN), 100).with(0, "gold", 1);
        Chest to = chest(at(4), 100);
        grid.add(at(1), RATE, Access.NOBODY, Map.of(Face.WEST, pull(set(2, 1)), Face.DOWN, pull(set(2, 1))));
        grid.add(at(2), RATE, Access.NOBODY, Map.of());
        grid.add(at(3), RATE, Access.NOBODY, Map.of(Face.EAST, push()));

        seconds(30);

        assertThat(to.count("iron") + to.count("gold")).isZero();
    }

    @Test
    void aBlockThatIsGoneOrRefusedIsLeftAloneAndSaidSo() {
        Chest from = chest(at(0), 100).with(0, "iron", 2);
        row(pull(set(2, 0)), push());

        seconds(10);
        assertThat(from.count("iron")).isEqualTo(2);
        assertThat(waiting()).isEqualTo(PipeGrid.Waiting.REFUSED);

        Chest to = chest(at(4), 100);
        chests.remove(at(0));
        seconds(20);
        assertThat(to.count("iron")).isZero();
        assertThat(waiting()).isEqualTo(PipeGrid.Waiting.REFUSED);

        chests.put(at(0), from);
        seconds(10);
        assertThat(to.count("iron")).isEqualTo(2);
    }

    @Test
    void aSetLargerThanTheRateGoesWholeAndThenTheFaceRests() {
        chest(at(0), 100).with(0, "iron", 100);
        Chest to = chest(at(4), 100);
        row(pull(set(16, 0)), push());

        seconds(1);
        assertThat(to.count("iron")).isEqualTo(16);
        assertThat(waiting()).isEqualTo(PipeGrid.Waiting.RESTING);
        seconds(1);
        assertThat(to.count("iron")).isEqualTo(16);
        seconds(1);
        assertThat(to.count("iron")).isEqualTo(32);
    }

    @Test
    void aChangeToTheLineDoesNotEndTheRest() {
        chest(at(0), 1_000).with(0, "iron", 1_000);
        Chest to = chest(at(4), 1_000);
        row(pull(set(80, 0)), push());

        for (int i = 0; i < 9; i++) {
            seconds(1);
            grid.add(at(2).next(Face.UP), RATE, Access.NOBODY, Map.of());
            grid.step(50, this::find);
            grid.remove(at(2).next(Face.UP));
        }

        assertThat(to.count("iron")).isEqualTo(80);
    }

    @Test
    void aSetOfExactlyTheRateDoesNotRest() {
        chest(at(0), 100).with(0, "iron", 100);
        Chest to = chest(at(4), 100);
        row(pull(set(8, 0)), push());

        seconds(3);

        assertThat(to.count("iron")).isEqualTo(24);
    }

    @Test
    void allButTheseSendsAsUsualWhateverSetAmountsAreSaved() {
        chest(at(0), 100).with(0, "stone", 5);
        Chest to = chest(at(4), 100);
        row(pull(set(9, 9).withAllBut(true)), push());

        seconds(3);

        assertThat(to.count("stone")).isEqualTo(5);
    }

    @Test
    void setsTakeTurnsBetweenTargets() {
        chest(at(0), 100).with(0, "iron", 16);
        Chest up = chest(at(2).next(Face.UP), 100);
        Chest down = chest(at(2).next(Face.DOWN), 100);
        grid.add(at(1), RATE, Access.NOBODY, Map.of(Face.WEST, pull(set(4, 0))));
        grid.add(at(2), RATE, Access.NOBODY, Map.of(Face.UP, push(), Face.DOWN, push()));

        seconds(20);

        assertThat(up.count("iron")).isEqualTo(8);
        assertThat(down.count("iron")).isEqualTo(8);
    }

    private void row(PipeFace from, PipeFace to) {
        grid.add(at(1), RATE, Access.NOBODY, Map.of(Face.WEST, from));
        grid.add(at(2), RATE, Access.NOBODY, Map.of());
        grid.add(at(3), RATE, Access.NOBODY, Map.of(Face.EAST, to));
    }

    private static PipeFace pull(Filter filter) {
        return PipeFace.of(FaceMode.PULL, filter);
    }

    private static PipeFace push(Filter filter) {
        return PipeFace.of(FaceMode.PUSH, filter);
    }

    private static PipeFace closed() {
        return PipeFace.of(FaceMode.CLOSED, ALL);
    }

    /** @return the seconds after the first try in which the chest was looked at */
    private List<Integer> tries(Chest chest, int seconds) {
        List<Integer> tries = new ArrayList<>();
        int first = -1;
        for (int i = 0; i < seconds * 20; i++) {
            chest.looks = 0;
            grid.step(50, this::find);
            if (chest.looks > 0) {
                first = first < 0 ? i : first;
                tries.add((i - first) / 20);
            }
        }
        return tries;
    }

    private void seconds(int seconds) {
        for (int i = 0; i < seconds * 20; i++) {
            grid.step(50, this::find);
        }
    }

    private Container find(BlockPos pipe, Face face) {
        finds++;
        return chests.get(pipe.next(face));
    }

    private Chest chest(BlockPos pos, long room) {
        return chest(pos, 4, room);
    }

    private Chest chest(BlockPos pos, int slots, long room) {
        Chest chest = new Chest(slots, room);
        chests.put(pos, chest);
        return chest;
    }

    private static PipeFace pull() {
        return PipeFace.of(FaceMode.PULL, ALL);
    }

    private static PipeFace push() {
        return PipeFace.of(FaceMode.PUSH, ALL);
    }

    private static PipeFace connect() {
        return PipeFace.of(FaceMode.CONNECT, ALL);
    }

    private static BlockPos at(int x) {
        return new BlockPos(x, 0, 0);
    }
}
