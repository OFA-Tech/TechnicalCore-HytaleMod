package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.component.ResourceType;
import com.hypixel.hytale.math.util.ChunkUtil;
import com.hypixel.hytale.server.core.asset.type.blockhitbox.BlockBoundingBoxes;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.World;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockComponentSection;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import net.ofatech.controlcore.api.BlockBreak;
import net.ofatech.controlcore.api.BlockChangesApi;
import net.ofatech.controlcore.api.ClaimsApi;
import net.ofatech.controlcore.domain.event.Subscription;
import net.ofatech.controlcore.domain.model.block.BlockActor;
import net.ofatech.controlcore.domain.model.block.BlockChange;
import net.ofatech.controlcore.domain.model.block.BlockDrop;
import net.ofatech.controlcore.domain.model.block.BlockSpot;
import net.ofatech.controlcore.domain.model.claim.ChunkSpot;
import net.ofatech.controlcore.domain.model.claim.Trust;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.ports.game.BlockChanger;
import net.ofatech.technicalcore.domain.ports.system.Log;
import net.ofatech.technicalcore.domain.result.Error;
import net.ofatech.technicalcore.domain.result.Result;
import net.ofatech.technicalcore.domain.structure.Pattern;
import net.ofatech.technicalcore.domain.structure.Site;

/**
 * Our only way to change a block of the world. Every change goes through ControlCore, which asks claims and other mods.
 */
final class HytaleBlockChanger implements BlockChanger<ItemStack> {

    static Subscription guardTanks(
            BlockChangesApi changes, ResourceType<ChunkStore, WorldBlocks> worldBlocks, Consumer<Throwable> failed) {
        return changes.guard("technicalcore", change -> {
            if (change.kind() == BlockChange.Kind.BREAK && !isTankPart(change.blockId())) {
                return true;
            }
            return GuardSystems.tankAllows(
                    () -> {
                        World world = Universe.get().getWorld(change.at().world());
                        if (world == null || !world.isInThread()) {
                            throw new IllegalStateException("The block change has no readable world thread");
                        }
                        var chunks = world.getChunkStore();
                        return allowsTankChange(
                                        chunks, worldBlocks, change.at(), change.kind() == BlockChange.Kind.BREAK)
                                && change.cells().stream()
                                        .filter(cell -> !cell.equals(change.at()))
                                        .allMatch(cell -> allowsTankChange(chunks, worldBlocks, cell, false));
                    },
                    failed);
        });
    }

    private static boolean allowsTankChange(
            ChunkStore chunks, ResourceType<ChunkStore, WorldBlocks> worldBlocks, BlockSpot spot, boolean knownTank) {
        BlockPos at = new BlockPos(spot.x(), spot.y(), spot.z());
        Site.Cell cell = tankCell(chunks, at);
        if (cell == null) {
            return !knownTank;
        }
        if (!isTankPart(cell.block())) {
            return true;
        }
        var blocks = chunks.getStore().getResource(worldBlocks).grid(chunks).blocks();
        return blocks.bigTankMayChange(at, pos -> pos.equals(at) ? cell : tankCell(chunks, pos));
    }

    private static boolean isTankPart(String id) {
        return "TechnicalCore_Big_Tank".equals(id) || "TechnicalCore_Big_Tank_Casing".equals(id);
    }

    static Site.Cell tankCell(ChunkGrid grid, BlockPos at) {
        if (!grid.canContainSection(
                ChunkUtil.chunkCoordinate(at.x()),
                ChunkUtil.chunkCoordinate(at.y()),
                ChunkUtil.chunkCoordinate(at.z()))) {
            return new Site.Cell(Pattern.AIR, at, Set.of(at));
        }
        BlockSection section = BlockContainer.section(grid, at);
        if (section == null) {
            return null;
        }
        int index = section.get(at.x(), at.y(), at.z());
        BlockType type =
                index == BlockType.EMPTY_ID ? null : BlockType.getAssetMap().getAsset(index);
        if (type == null && index != BlockType.EMPTY_ID) {
            return null;
        }
        return new Site.Cell(type == null ? Pattern.AIR : type.getId(), at, Set.of(at));
    }

    private final World world;
    private final BlockChangesApi changes;
    private final ClaimsApi claims;

    private final Log log;
    private final Set<String> unknownDrops;

    HytaleBlockChanger(World world, BlockChangesApi changes, ClaimsApi claims, Log log, Set<String> unknownDrops) {
        this.world = world;
        this.changes = changes;
        this.claims = claims;
        this.log = log;
        this.unknownDrops = unknownDrops;
    }

    @Override
    public Look look(BlockPos at) {
        BlockSection section = section(at);
        if (section == null) {
            return new Look(Spot.NOT_LOADED, Set.of());
        }
        if (section.get(at.x(), at.y(), at.z()) == BlockType.EMPTY_ID) {
            return new Look(Spot.EMPTY, Set.of(at));
        }
        int filler = section.getFiller(at.x(), at.y(), at.z());
        BlockPos origin = new BlockPos(
                at.x() - FillerBlockUtil.unpackX(filler),
                at.y() - FillerBlockUtil.unpackY(filler),
                at.z() - FillerBlockUtil.unpackZ(filler));
        BlockSection home = section(origin);
        BlockType type = home == null ? null : type(home, origin);
        if (type == null) {
            return new Look(Spot.NOT_LOADED, Set.of());
        }
        Set<BlockPos> cells = cells(origin, type, home.getRotationIndex(origin.x(), origin.y(), origin.z()));
        if (kept(type, origin)) {
            return new Look(Spot.KEPT, cells);
        }
        return new Look(carries(cells) ? Spot.SUPPORTS : Spot.BLOCK, cells);
    }

    /** Containers, machines and crops all have a state of their own, and some blocks can never be broken. */
    private boolean kept(BlockType type, BlockPos origin) {
        var gathering = type.getGathering();
        if (gathering == null
                || type.getFarming() != null
                || type.getBlockEntity() != null
                || gathering.getBreaking() != null
                        && "Unbreakable".equals(gathering.getBreaking().getGatherType())) {
            return true;
        }
        var ref = world.getChunkStore().getChunkSectionReferenceAtBlock(origin.x(), origin.y(), origin.z());
        BlockComponentSection states = ref.getStore().getComponent(ref, BlockComponentSection.getComponentType());
        int index = ChunkUtil.indexBlock(origin.x(), origin.y(), origin.z());
        return states != null && (states.getBlockReference(index) != null || states.getBlockHolder(index) != null);
    }

    /** Whether a block touching these, corners included, needs support and so may be resting on one of them. */
    private boolean carries(Set<BlockPos> cells) {
        for (BlockPos cell : cells) {
            for (int x = -1; x <= 1; x++) {
                for (int y = -1; y <= 1; y++) {
                    for (int z = -1; z <= 1; z++) {
                        BlockPos near = new BlockPos(cell.x() + x, cell.y() + y, cell.z() + z);
                        if (cells.contains(near)) {
                            continue;
                        }
                        BlockSection section = section(near);
                        BlockType type = section == null ? null : type(section, near);
                        if (type == null || type.hasSupport()) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    @Override
    public boolean owns(PlayerId owner, BlockPos at) {
        return owns(claims, owner, ChunkSpot.ofBlock(world.getName(), at.x(), at.z()));
    }

    /** Only the owner's own claims: asking whether he may build there would let admin mode in. */
    static boolean owns(ClaimsApi claims, PlayerId owner, ChunkSpot chunk) {
        return claims.of(their(owner)).stream().anyMatch(claim -> claim.chunks().contains(chunk));
    }

    @Override
    public boolean claimsReadable() {
        return claimsReadable(claims);
    }

    static boolean claimsReadable(ClaimsApi claims) {
        return claims.problem().isEmpty();
    }

    /**
     * Whether a structure of {@code owner}, or of nobody if null, may stand at a block. Not {@code mayBuild}, which lets
     * admin mode in and says yes while the claims cannot be read.
     */
    static Site.Land land(ClaimsApi claims, PlayerId owner, String world, int x, int z) {
        if (!claimsReadable(claims)) {
            return Site.Land.UNKNOWN;
        }
        var there = claims.at(world, x, z);
        if (there.isEmpty()) {
            return Site.Land.ALLOWED;
        }
        if (owner == null) {
            return Site.Land.FORBIDDEN;
        }
        var them = their(owner);
        boolean may = there.get().owner().equals(Optional.of(them))
                || there.get()
                        .full()
                        .map(claim -> claim.trusted().get(them) == Trust.BUILD)
                        .orElse(false);
        return may ? Site.Land.ALLOWED : Site.Land.FORBIDDEN;
    }

    /** Like {@link #land}, for using a block: trust to use or to build is enough, and so is open land. */
    static Site.Land use(ClaimsApi claims, PlayerId player, String world, int x, int z) {
        if (!claimsReadable(claims)) {
            return Site.Land.UNKNOWN;
        }
        var there = claims.at(world, x, z);
        if (there.isEmpty() || there.get().openToUse()) {
            return Site.Land.ALLOWED;
        }
        var them = their(player);
        boolean may = there.get().owner().equals(Optional.of(them))
                || there.get()
                        .full()
                        .map(claim -> claim.trusted().containsKey(them))
                        .orElse(false);
        return may ? Site.Land.ALLOWED : Site.Land.FORBIDDEN;
    }

    @Override
    public Result<Break<ItemStack>> prepareBreak(String modId, PlayerId owner, BlockPos machine, BlockPos at) {
        var prepared = changes.prepareBreak(actor(modId, owner, machine), spot(at));
        if (prepared.isFailure()) {
            return refused(prepared.error().code());
        }
        BlockBreak found = prepared.value();
        return Result.success(new Break<>() {
            @Override
            public List<ItemStack> preview() {
                return stacks(found.preview());
            }

            @Override
            public Result<List<ItemStack>> finish() {
                var done = found.finish();
                return done.isFailure() ? refused(done.error().code()) : Result.success(stacks(done.value()));
            }
        });
    }

    @Override
    @SuppressWarnings("deprecation") // the game offers no other way to see an item's own data
    public Optional<String> placeable(ItemStack stack) {
        // An item with data of its own would lose it, and a block with a state needs more than being set.
        if (stack.getMetadata() != null || stack.getDurability() != stack.getMaxDurability()) {
            return Optional.empty();
        }
        return blockOf(stack.getItem(), id -> BlockType.getAssetMap().getAsset(id));
    }

    static Optional<String> blockOf(Item item, Function<String, BlockType> types) {
        String id = item.getBlockId();
        BlockType type = item.hasBlockType() && id != null ? types.apply(id) : null;
        // A filled bucket or mug is a state of the empty item: placing it would use up what it holds.
        return type == null || item.isState() || type.getBlockEntity() != null || type.getFarming() != null
                ? Optional.empty()
                : Optional.of(id);
    }

    @Override
    public Set<BlockPos> cells(BlockPos at, String blockId) {
        BlockType type = BlockType.getAssetMap().getAsset(blockId);
        return type == null ? Set.of(at) : cells(at, type, 0);
    }

    @Override
    public Result<Void> place(String modId, PlayerId owner, BlockPos machine, BlockPos at, String blockId) {
        var placed = changes.place(actor(modId, owner, machine), spot(at), blockId, 0);
        return placed.isFailure() ? refused(placed.error().code()) : Result.success();
    }

    private static <T> Result<T> refused(String code) {
        return Result.failure(Error.conflict(code, "ControlCore refused the block change"));
    }

    private List<ItemStack> stacks(List<BlockDrop> drops) {
        return drops.stream()
                .filter(drop -> drop.amount() > 0 && known(drop.itemId()))
                .map(drop -> new ItemStack(drop.itemId(), drop.amount()))
                .toList();
    }

    private boolean known(String item) {
        boolean known = Item.getAssetMap().getAsset(item) != null;
        if (!known && unknownDrops.add(item)) {
            log.warn("Left a drop out, there is no item " + item);
        }
        return known;
    }

    /** @return what stands at a place of the grid, or null if it is not loaded */
    static Site.Cell cell(ChunkGrid grid, BlockPos at) {
        BlockSection section = BlockContainer.section(grid, at);
        if (section == null) {
            return null;
        }
        if (section.get(at.x(), at.y(), at.z()) == BlockType.EMPTY_ID) {
            return new Site.Cell(Pattern.AIR, at, Set.of(at));
        }
        int filler = section.getFiller(at.x(), at.y(), at.z());
        BlockPos origin = new BlockPos(
                at.x() - FillerBlockUtil.unpackX(filler),
                at.y() - FillerBlockUtil.unpackY(filler),
                at.z() - FillerBlockUtil.unpackZ(filler));
        BlockSection home = BlockContainer.section(grid, origin);
        BlockType type = home == null ? null : type(home, origin);
        return type == null
                ? null
                : new Site.Cell(
                        type.getId(),
                        origin,
                        cells(origin, type, home.getRotationIndex(origin.x(), origin.y(), origin.z())));
    }

    private BlockActor actor(String modId, PlayerId owner, BlockPos machine) {
        return BlockActor.machine(modId, Optional.of(their(owner)), spot(machine));
    }

    private static net.ofatech.controlcore.domain.model.PlayerId their(PlayerId id) {
        return net.ofatech.controlcore.domain.model.PlayerId.of(id.value());
    }

    private BlockSpot spot(BlockPos at) {
        return new BlockSpot(world.getName(), at.x(), at.y(), at.z());
    }

    private BlockSection section(BlockPos at) {
        var ref = world.getChunkStore().getChunkSectionReferenceAtBlock(at.x(), at.y(), at.z());
        return ref == null || !ref.isValid() ? null : ref.getStore().getComponent(ref, BlockSection.getComponentType());
    }

    private static BlockType type(BlockSection section, BlockPos at) {
        return BlockType.getAssetMap().getAsset(section.get(at.x(), at.y(), at.z()));
    }

    static Set<BlockPos> cells(BlockPos at, BlockType type, int rotation) {
        BlockBoundingBoxes boxes = BlockBoundingBoxes.getAssetMap().getAsset(type.getHitboxTypeIndex());
        if (boxes == null) {
            return Set.of(at);
        }
        Set<BlockPos> cells = new HashSet<>();
        FillerBlockUtil.forEachFillerBlock(
                boxes.get(rotation), (x, y, z) -> cells.add(new BlockPos(at.x() + x, at.y() + y, at.z() + z)));
        return cells;
    }
}
