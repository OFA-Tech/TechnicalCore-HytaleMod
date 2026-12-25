package net.ofatech.technicalcore.domain.structure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PatternTest {

    private static final String CASING = "test:casing";
    private static final BlockPos MAIN = new BlockPos(10, 20, 30);

    private final World world = new World();

    private static Part casing(int right, int up, int back) {
        return new Part(new Offset(right, up, back), Set.of(CASING));
    }

    private static Pattern of(Part... parts) {
        return new Pattern(List.of(parts));
    }

    private Check check(Pattern pattern) {
        return pattern.check(MAIN, Face.SOUTH, world);
    }

    @ParameterizedTest
    @CsvSource({"SOUTH, 12, 21, 27", "NORTH, 8, 21, 33", "EAST, 7, 21, 28", "WEST, 13, 21, 32"})
    void thePatternTurnsWithTheMainBlock(Face facing, int x, int y, int z) {
        BlockPos there = new BlockPos(x, y, z);
        world.put(there, CASING);

        Check check = of(casing(2, 1, 3)).check(MAIN, facing, world);

        assertThat(check.state()).isEqualTo(Check.State.COMPLETE);
        assertThat(check.positions()).containsExactlyInAnyOrder(MAIN, there);
    }

    @Test
    void aWrongBlockSaysWhereAndWhatBelongsThere() {
        world.put(new BlockPos(11, 20, 30), "test:dirt");

        Check check = of(casing(1, 0, 0), casing(-1, 0, 0)).check(MAIN, Face.SOUTH, world);

        assertThat(check.state()).isEqualTo(Check.State.NOT_COMPLETE);
        assertThat(check.wrong())
                .containsExactly(
                        new Wrong(new BlockPos(11, 20, 30), new Offset(1, 0, 0), Set.of(CASING), Wrong.Why.BLOCK),
                        new Wrong(new BlockPos(9, 20, 30), new Offset(-1, 0, 0), Set.of(CASING), Wrong.Why.BLOCK));
    }

    @Test
    void airCanBeAsked() {
        Pattern pattern = of(new Part(new Offset(0, 1, 0), Set.of(Pattern.AIR)));

        assertThat(check(pattern).state()).isEqualTo(Check.State.COMPLETE);
        world.put(new BlockPos(10, 21, 30), CASING);
        assertThat(check(pattern).state()).isEqualTo(Check.State.NOT_COMPLETE);
    }

    @Test
    void anUnreadPositionIsCannotTellUntilSomethingReadIsWrong() {
        BlockPos far = new BlockPos(11, 20, 30);
        world.unloaded.add(far);
        world.put(new BlockPos(9, 20, 30), CASING);
        Pattern pattern = of(casing(1, 0, 0), casing(-1, 0, 0));

        assertThat(check(pattern).state()).isEqualTo(Check.State.CANNOT_TELL);
        assertThat(check(pattern).unread()).containsExactly(far);

        world.put(new BlockPos(9, 20, 30), "test:dirt");
        assertThat(check(pattern).state()).isEqualTo(Check.State.NOT_COMPLETE);
    }

    @Test
    void anotherStructuresBlockAndLandTheOwnerMayNotBuildOnAreWrong() {
        BlockPos taken = new BlockPos(11, 20, 30);
        BlockPos forbidden = new BlockPos(9, 20, 30);
        world.put(taken, CASING);
        world.put(forbidden, CASING);
        world.taken.add(taken);
        world.land.put(forbidden, Site.Land.FORBIDDEN);

        Check check = check(of(casing(1, 0, 0), casing(-1, 0, 0)));

        assertThat(check.wrong()).extracting(Wrong::why).containsExactly(Wrong.Why.TAKEN, Wrong.Why.FORBIDDEN);
    }

    @Test
    void theMainBlocksOwnPlaceIsCheckedForBoth() {
        world.taken.add(MAIN);
        assertThat(check(of()).wrong()).extracting(Wrong::why).containsExactly(Wrong.Why.TAKEN);

        world.taken.clear();
        world.land.put(MAIN, Site.Land.FORBIDDEN);
        assertThat(check(of()).wrong()).extracting(Wrong::why).containsExactly(Wrong.Why.FORBIDDEN);
    }

    @Test
    void landThatCannotBeReadIsCannotTell() {
        world.put(new BlockPos(11, 20, 30), CASING);
        world.land.put(new BlockPos(11, 20, 30), Site.Land.UNKNOWN);

        assertThat(check(of(casing(1, 0, 0))).state()).isEqualTo(Check.State.CANNOT_TELL);
    }

    @ParameterizedTest
    @CsvSource({"UP", "DOWN"})
    void aMainBlockThatDoesNotStandUprightIsNotComplete(Face facing) {
        Check check = of().check(MAIN, facing, world);

        assertThat(check.state()).isEqualTo(Check.State.NOT_COMPLETE);
        assertThat(check.wrong()).extracting(Wrong::why).containsExactly(Wrong.Why.UPRIGHT);
    }

    @Test
    void aSideCellOfAnotherLargeBlockIsAWrongBlock() {
        BlockPos origin = new BlockPos(12, 20, 30);
        BlockPos side = new BlockPos(11, 20, 30);
        world.large(CASING, origin, side);

        assertThat(check(of(casing(1, 0, 0))).wrong()).extracting(Wrong::why).containsExactly(Wrong.Why.BLOCK);
    }

    @Test
    void aLargeBlockListedAtItsMainCellTakesAllItsCells() {
        BlockPos origin = new BlockPos(11, 20, 30);
        BlockPos side = new BlockPos(12, 20, 30);
        world.large(CASING, origin, side);

        assertThat(check(of(casing(1, 0, 0))).positions()).containsExactlyInAnyOrder(MAIN, origin, side);
        // Its side cell is listed too, and is that same listed block.
        assertThat(check(of(casing(1, 0, 0), casing(2, 0, 0))).state()).isEqualTo(Check.State.COMPLETE);
    }

    @ParameterizedTest
    @CsvSource({"TAKEN", "FORBIDDEN"})
    void everyCellOfALargeBlockMustBeFreeAndAllowed(Wrong.Why why) {
        BlockPos origin = new BlockPos(11, 20, 30);
        BlockPos side = new BlockPos(12, 20, 30);
        world.large(CASING, origin, side);
        if (why == Wrong.Why.TAKEN) {
            world.taken.add(side);
        } else {
            world.land.put(side, Site.Land.FORBIDDEN);
        }

        assertThat(check(of(casing(1, 0, 0))).wrong()).extracting(Wrong::why).containsExactly(why);
    }

    @Test
    void aPatternOverTheLimitsIsRefused() {
        List<Part> many = new ArrayList<>();
        for (int x = 0; x < 6; x++) {
            for (int y = 0; y < 5; y++) {
                for (int z = 0; z < 5; z++) {
                    if (x + y + z > 0) {
                        many.add(casing(x, y, z));
                    }
                }
            }
        }
        assertThat(many).hasSize(149);
        assertThat(new Pattern(many.subList(0, 125)).parts()).hasSize(125);
        assertThatThrownBy(() -> new Pattern(many.subList(0, 126))).isInstanceOf(IllegalArgumentException.class);
        assertThat(of(casing(-8, 8, -8)).parts()).hasSize(1);
        assertThatThrownBy(() -> of(casing(9, 0, 0))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> of(casing(0, -9, 0))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> of(casing(0, 0, 9))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> of(casing(0, 0, 0))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> of(casing(1, 0, 0), casing(1, 0, 0))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Part(new Offset(1, 0, 0), Set.of())).isInstanceOf(IllegalArgumentException.class);
    }

    private static final class World implements Site {
        private final Map<BlockPos, Cell> blocks = new HashMap<>();
        private final Set<BlockPos> unloaded = new HashSet<>();
        private final Set<BlockPos> taken = new HashSet<>();
        private final Map<BlockPos, Land> land = new HashMap<>();

        void put(BlockPos at, String block) {
            blocks.put(at, new Cell(block, at, Set.of(at)));
        }

        void large(String block, BlockPos origin, BlockPos side) {
            Cell cell = new Cell(block, origin, Set.of(origin, side));
            blocks.put(origin, cell);
            blocks.put(side, cell);
        }

        @Override
        public Cell cell(BlockPos at) {
            return unloaded.contains(at) ? null : blocks.getOrDefault(at, new Cell(Pattern.AIR, at, Set.of(at)));
        }

        @Override
        public boolean taken(BlockPos at) {
            return taken.contains(at);
        }

        @Override
        public Land land(BlockPos at) {
            return land.getOrDefault(at, Land.ALLOWED);
        }
    }
}
