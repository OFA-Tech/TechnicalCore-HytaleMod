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
    /** Makes a place throw after the block is there. */
    public boolean throwingAfter;
    /** Makes every look throw once a place was tried. */
    public boolean blindAfterPlace;

    public boolean busy;
    /** What every look answers once a place was tried. */
    public Spot spotAfterPlace;

    public boolean lookBroken;
    public boolean claimsBroken;
    public boolean claimsUnreadable;
    public boolean prepareBroken;
    /** How often a claim was asked about. */
    public int claimAsks;
    /** What else a block at this place fills, standing there or about to be placed. */
    public final Map<BlockPos, Set<BlockPos>> large = new HashMap<>();

    private boolean tried;
    /** What every block drops, instead of itself. */
    public List<String> drops;

    @Override
    public Look look(BlockPos at) {
        if (blindAfterPlace && tried) {
            throw new IllegalStateException("blind");
        }
        if (lookBroken) {
            throw new IllegalStateException("no look");
        }
        if (spotAfterPlace != null && tried) {
            return new Look(spotAfterPlace, cells(at, ""));
        }
        Spot spot = spots.getOrDefault(at, world.containsKey(at) ? Spot.BLOCK : Spot.EMPTY);
        return new Look(spot, cells(at, ""));
    }

    @Override
    public boolean claimsReadable() {
        return !claimsUnreadable;
    }

    @Override
    public boolean owns(PlayerId owner, BlockPos at) {
        claimAsks++;
        if (claimsBroken) {
            throw new IllegalStateException("no claims");
        }
        return !others.contains(at);
    }

    @Override
    public Result<Break<String>> prepareBreak(String modId, PlayerId owner, BlockPos machine, BlockPos at) {
        asked.add("break " + at);
        if (prepareBroken) {
            throw new IllegalStateException("no prepare");
        }
        if (busy) {
            return Result.failure(Error.conflict(BlockChanger.BUSY, "busy"));
        }
        if (refusing) {
            return Result.failure(Error.forbidden("No", "no"));
        }
        List<String> dropped = drops != null ? drops : List.of(world.get(at));
        return Result.success(new Break<>() {
            @Override
            public List<String> preview() {
                return dropped;
            }

            @Override
            public Result<List<String>> finish() {
                if (throwing) {
                    throw new IllegalStateException("unclear");
                }
                world.remove(at);
                return Result.success(dropped);
            }
        });
    }

    @Override
    public Optional<String> placeable(String item) {
        return "letter".equals(item) ? Optional.empty() : Optional.of(item);
    }

    @Override
    public Set<BlockPos> cells(BlockPos at, String blockId) {
        return large.getOrDefault(at, Set.of(at));
    }

    @Override
    public Result<Void> place(String modId, PlayerId owner, BlockPos machine, BlockPos at, String blockId) {
        asked.add("place " + at);
        tried = true;
        if (throwing) {
            throw new IllegalStateException("unclear");
        }
        if (busy) {
            return Result.failure(Error.conflict(BlockChanger.BUSY, "busy"));
        }
        if (refusing) {
            return Result.failure(Error.forbidden("No", "no"));
        }
        world.put(at, blockId);
        if (throwingAfter) {
            throw new IllegalStateException("unclear");
        }
        return Result.success();
    }
}
