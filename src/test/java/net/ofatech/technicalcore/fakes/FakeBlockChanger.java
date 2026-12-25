package net.ofatech.technicalcore.fakes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.ports.game.BlockChanger;
import net.ofatech.technicalcore.domain.result.Error;
import net.ofatech.technicalcore.domain.result.Result;

/** A world of named blocks. An item places a block of its own name; "letter" has no block. */
public final class FakeBlockChanger implements BlockChanger<String> {

    public final Map<BlockPos, String> world = new HashMap<>();
    public final Map<BlockPos, Spot> spots = new HashMap<>();
    public final Set<BlockPos> others = new HashSet<>();
    public final List<String> asked = new ArrayList<>();
    public boolean refusing;
    public boolean throwing;

    @Override
    public Look look(BlockPos at) {
        Spot spot = spots.getOrDefault(at, world.containsKey(at) ? Spot.BLOCK : Spot.EMPTY);
        return new Look(spot, Set.of(at));
    }

    @Override
    public boolean owns(PlayerId owner, BlockPos at) {
        return !others.contains(at);
    }

    @Override
    public Result<Break<String>> prepareBreak(String modId, PlayerId owner, BlockPos machine, BlockPos at) {
        asked.add("break " + at);
        if (refusing) {
            return Result.failure(Error.forbidden("No", "no"));
        }
        List<String> drops = List.of(world.get(at));
        return Result.success(new Break<>() {
            @Override
            public List<String> preview() {
                return drops;
            }

            @Override
            public Result<List<String>> finish() {
                if (throwing) {
                    throw new IllegalStateException("unclear");
                }
                world.remove(at);
                return Result.success(drops);
            }
        });
    }

    @Override
    public Optional<String> placeable(String item) {
        return "letter".equals(item) ? Optional.empty() : Optional.of(item);
    }

    @Override
    public Set<BlockPos> cells(BlockPos at, String blockId) {
        return Set.of(at);
    }

    @Override
    public Result<Void> place(String modId, PlayerId owner, BlockPos machine, BlockPos at, String blockId) {
        asked.add("place " + at);
        if (throwing) {
            throw new IllegalStateException("unclear");
        }
        if (refusing) {
            return Result.failure(Error.forbidden("No", "no"));
        }
        world.put(at, blockId);
        return Result.success();
    }
}
