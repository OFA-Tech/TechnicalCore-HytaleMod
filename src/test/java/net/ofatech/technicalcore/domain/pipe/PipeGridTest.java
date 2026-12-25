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
