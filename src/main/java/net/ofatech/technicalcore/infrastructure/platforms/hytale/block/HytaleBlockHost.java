package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.builtin.crafting.CraftingPlugin;
import com.hypixel.hytale.builtin.crafting.component.CraftingManager;
import com.hypixel.hytale.codec.ExtraInfo;
import com.hypixel.hytale.component.ComponentType;
import com.hypixel.hytale.component.Ref;
import com.hypixel.hytale.component.RemoveReason;
import com.hypixel.hytale.component.Store;
import com.hypixel.hytale.protocol.BenchType;
import com.hypixel.hytale.protocol.ItemResourceType;
import com.hypixel.hytale.server.core.Message;
import com.hypixel.hytale.server.core.asset.type.blocktype.config.BlockType;
import com.hypixel.hytale.server.core.asset.type.item.config.CraftingRecipe;
import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.MaterialQuantity;
import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import com.hypixel.hytale.server.core.modules.block.BlockModule;
import com.hypixel.hytale.server.core.modules.block.components.ItemContainerBlock;
import com.hypixel.hytale.server.core.modules.entity.EntityModule;
import com.hypixel.hytale.server.core.modules.entity.component.TransformComponent;
import com.hypixel.hytale.server.core.modules.entity.item.ItemComponent;
import com.hypixel.hytale.server.core.universe.PlayerRef;
import com.hypixel.hytale.server.core.universe.Universe;
import com.hypixel.hytale.server.core.universe.world.chunk.section.BlockSection;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkGrid;
import com.hypixel.hytale.server.core.universe.world.storage.ChunkStore;
import com.hypixel.hytale.server.core.universe.world.storage.EntityStore;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.ofatech.sciencecore.api.MaterialsApi;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.machine.BlockHost;
import net.ofatech.technicalcore.application.machine.ItemSlots;
import net.ofatech.technicalcore.application.machine.ListedRecipes;
import net.ofatech.technicalcore.application.machine.PipeRecipes;
import net.ofatech.technicalcore.application.machine.PipeSlots;
import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.ItemFacts;
import net.ofatech.technicalcore.domain.machine.ItemMatch;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.Recipe;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import net.ofatech.technicalcore.domain.machine.Surroundings;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.domain.structure.Ground;
import org.bson.BsonString;
import org.joml.Vector3d;

/** One of our blocks in the world. Use it only while the block is there, on the world thread. */
final class HytaleBlockHost implements BlockHost<ItemStack> {

    private final OwnBlock block;
    private final Ref<ChunkStore> ref;
    private final ChunkGrid grid;
    private final BlockPos pos;
    private final ComponentType<ChunkStore, OwnBlock> own;
    private final Surroundings around;
    private final Ground ground;
    private final AddonLists lists;
    private final HytaleItems items;
    private final MaterialsApi materials;
    private final PipeRecipes.Kept<ItemStack> pipeRecipes;

    HytaleBlockHost(
            OwnBlock block,
            Ref<ChunkStore> ref,
            ChunkGrid grid,
            BlockPos pos,
            ComponentType<ChunkStore, OwnBlock> own,
            Surroundings around,
            Ground ground,
            AddonLists lists,
            HytaleItems items,
            MaterialsApi materials,
            PipeRecipes.Kept<ItemStack> pipeRecipes) {
        this.block = block;
        this.ref = ref;
        this.grid = grid;
        this.pos = pos;
        this.own = own;
        this.around = around;
        this.ground = ground;
        this.lists = lists;
        this.items = items;
        this.materials = materials;
        this.pipeRecipes = pipeRecipes;
    }

    @Override
    public void save(SavedData data) {
        block.save(data);
        var info = ref.getStore().getComponent(ref, BlockModule.BlockStateInfo.getComponentType());
        if (info != null) {
            info.markNeedsSaving();
        }
    }

    @Override
    public boolean keepUnreadableBigTankSave() {
        try {
            block.keepBigTankSave(grid.getWorld().getSavePath(), pos);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    @Override
    public void tell(PlayerId player, String key) {
        PlayerRef online = Universe.get().getPlayer(player.value());
        if (online != null) {
            online.sendMessage(Message.translation(key));
        }
    }

    @Override
    public Ground ground() {
        return ground;
    }

    @Override
    public ItemSlots<ItemStack> slots() {
        ItemContainer container = container();
        int inputs = inputs(container);
        return new ItemSlots<>(items, new Contents(container), inputs, container.getCapacity() - inputs);
    }

    /** Takes the recipe with the most ingredients, as Hytale's own furnace does. */
    @Override
    public Recipe<ItemStack> nextRecipe(MachineType type, Predicate<Recipe<ItemStack>> wanted) {
        ItemSlots<ItemStack> slots = slots();
        if (slots.empty()) {
            return null;
        }
        return recipes(type)
                .filter(recipe -> lists.attempt(AddonLists.BENCH, recipe.getId(), () -> rank(recipe))
                        .isPresent())
                .sorted(Comparator.comparing(HytaleBlockHost::rank))
                .map(recipe -> lists.attempt(
                                AddonLists.BENCH,
                                recipe.getId(),
                                () -> fill(recipe, slots, type.tier(1).watts()))
                        .orElse(null))
                .filter(recipe -> recipe != null && wanted.test(recipe))
                .findFirst()
                .orElse(null);
    }

    @Override
    public Optional<Partial> partial(MachineType type) {
        ItemSlots<ItemStack> slots = slots();
        return recipes(type)
                .map(recipe -> lists.attempt(AddonLists.BENCH, recipe.getId(), () -> partial(recipe, slots))
                        .orElse(null))
                .filter(found -> found != null)
                .reduce((best, found) -> found.closerThan(best) ? found : best);
    }

    private static Partial partial(CraftingRecipe recipe, ItemSlots<ItemStack> slots) {
        return slots.lacking(Stream.of(recipe.getInput())
                        .map(material -> new ItemSlots.Wanted<>(need(material), named(material)))
                        .toList())
                .map(lack -> new Partial(lack.met(), rank(recipe), Readout.Missing.of(lack.first())))
                .orElse(null);
    }

    static ItemMatch named(MaterialQuantity material) {
        if (material.getItemId() != null) {
            return ItemMatch.item(material.getItemId());
        }
        if (material.getResourceTypeId() != null) {
            return ItemMatch.resourceType(material.getResourceTypeId());
        }
        // The tag's text has no getter, only the codec gives it. Without "=" it is no tag we can show.
        String tag = MaterialQuantity.CODEC
                .encode(material, new ExtraInfo())
                .asDocument()
                .getString("ItemTag", new BsonString(""))
                .getValue();
        int split = tag.indexOf('=');
        return split > 0 && split < tag.length() - 1 ? ItemMatch.tag(tag) : null;
    }

    private static Recipe.Rank rank(CraftingRecipe recipe) {
        int exact = (int) Stream.of(recipe.getInput())
                .filter(material -> material.getItemId() != null)
                .count();
        return new Recipe.Rank(recipe.getInput().length, exact, recipe.getId());
    }

    @Override
    public Optional<List<ItemStack>> pick(List<RecipeType.Ingredient> ingredients) {
        return slots().pick(ingredients.stream()
                .map(ingredient ->
                        new ItemSlots.Need<ItemStack>(stack -> matches(ingredient.what(), stack), ingredient.count()))
                .toList());
    }

    @Override
    public Optional<String> preferred(String material, String form) {
        return materials.preferredItem(material, form);
    }

    @Override
    public ItemStack stack(String item, int count) {
        return Item.getAssetMap().getAsset(item) == null ? null : new ItemStack(item, count);
    }

    /** Like {@link #need}: only an item with no data of its own, so a charged battery is not used up as a plain one. */
    private boolean matches(ItemMatch what, ItemStack stack) {
        return new ItemStack(stack.getItemId(), 1).isEquivalentType(stack) && what.matches(subject(stack));
    }

    /** The game's own data of an item; {@link ItemFacts} decides what it matches. */
    private ItemFacts subject(ItemStack stack) {
        var data = stack.getItem().getData();
        ItemResourceType[] types = stack.getItem().getResourceTypes();
        return new ItemFacts(
                stack.getItemId(),
                () -> materials
                        .ofItem(stack.getItemId())
                        .map(found -> new ItemFacts.Material(found.materialId(), found.form())),
                data == null ? Map.of() : data.getRawTags(),
                types == null
                        ? List.of()
                        : Stream.of(types).map(type -> type.id).toList());
    }

    @Override
    public Object itemsNow() {
        var block = ref.getStore().getComponent(ref, ItemContainerBlock.getComponentType());
        if (block == null) {
            return null;
        }
        ItemContainer container = block.getItemContainer();
        List<ItemStack> now = new ArrayList<>(container.getCapacity());
        for (short slot = 0; slot < container.getCapacity(); slot++) {
            now.add(container.getItemStack(slot));
        }
        return now;
    }

    @Override
    public Set<String> items() {
        var block = ref.getStore().getComponent(ref, ItemContainerBlock.getComponentType());
        Set<String> ids = new HashSet<>();
        if (block != null) {
            ItemContainer container = block.getItemContainer();
            for (short slot = 0; slot < inputs(container); slot++) {
                ItemStack stack = container.getItemStack(slot);
                if (!ItemStack.isEmpty(stack)) {
                    ids.add(stack.getItemId());
                }
            }
        }
        return ids;
    }

    @Override
    public List<ItemStack> inputStacks() {
        ItemContainer container = container();
        List<ItemStack> stacks = new ArrayList<>();
        for (short slot = 0; slot < inputs(container); slot++) {
            ItemStack stack = container.getItemStack(slot);
            if (!ItemStack.isEmpty(stack)) {
                stacks.add(stack);
            }
        }
        return stacks;
    }

    @Override
    public boolean returnItem(ItemStack item) {
        ItemContainer container = container();
        Contents contents = new Contents(container);
        // The inputs alone, taken as the outputs of a box with none, so the usual stacking rules hold.
        return new ItemSlots<>(items, contents, 0, inputs(container)).add(List.of(item));
    }

    @Override
    public int freeOutputs() {
        ItemContainer container = container();
        int free = 0;
        for (short slot = (short) inputs(container); slot < container.getCapacity(); slot++) {
            free += ItemStack.isEmpty(container.getItemStack(slot)) ? 1 : 0;
        }
        return free;
    }

    @Override
    public boolean useItem(String item) {
        ItemContainer container = container();
        for (short slot = 0; slot < inputs(container); slot++) {
            ItemStack stack = container.getItemStack(slot);
            if (!ItemStack.isEmpty(stack) && stack.getItemId().equals(item)) {
                container.setItemStackForSlot(slot, stack.withQuantity(stack.getQuantity() - 1), false);
                return true;
            }
        }
        return false;
    }

    @Override
    public long useFuel() {
        ItemContainer container = container();
        for (short slot = 0; slot < container.getCapacity(); slot++) {
            ItemStack stack = container.getItemStack(slot);
            long burnMillis = ItemStack.isEmpty(stack) ? 0 : burnMillis(stack);
            if (burnMillis > 0) {
                container.setItemStackForSlot(slot, stack.withQuantity(stack.getQuantity() - 1), false);
                return burnMillis;
            }
        }
        return 0;
    }

    @Override
    public Neighbour beside(Face face, Function<BlockPos, BlockHost.Tanks> tanks) {
        BlockContainer found = BlockContainer.find(grid, pos.next(face), this.own);
        if (found == null) {
            return null;
        }
        if (found.items() == null) {
            return new Neighbour(null, found.pos(), true);
        }
        var box = new PipeBox(found.block(), found.items());
        int size = found.items().getCapacity();
        OwnBlock own = found.own();
        if (found.furnace() != null) {
            var slots = found.furnace();
            return new Neighbour(PipeSlots.furnace(items, box, slots.fuel(), slots.inputs(), size), found.pos(), false);
        }
        return own == null
                ? new Neighbour(PipeSlots.chest(items, box, size), found.pos(), false)
                : new Neighbour(
                        pipeSide(own, box, Math.min(own.inputs(), size), size, tanks.apply(found.pos())),
                        found.pos(),
                        true);
    }

    @Override
    public StockNeighbour stock(Face face) {
        return BlockContainer.stock(grid, pos.next(face), own);
    }

    @Override
    public List<Neighbour> chests(int range) {
        List<Neighbour> found = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        for (int dx = -range; dx <= range; dx++) {
            for (int dy = -range; dy <= range; dy++) {
                for (int dz = -range; dz <= range; dz++) {
                    BlockPos at = new BlockPos(pos.x() + dx, pos.y() + dy, pos.z() + dz);
                    Neighbour chest = chestAt(at);
                    if (chest != null && seen.add(chest.pos())) {
                        found.add(chest);
                    }
                }
            }
        }
        found.sort(Comparator.comparingLong(neighbour -> {
            BlockPos p = neighbour.pos();
            long x = p.x() - pos.x();
            long y = p.y() - pos.y();
            long z = p.z() - pos.z();
            return x * x + y * y + z * z;
        }));
        return found;
    }

    @Override
    public Neighbour chestAt(BlockPos at) {
        BlockContainer container = BlockContainer.find(grid, at, own);
        if (container == null || container.items() == null || container.own() != null || container.furnace() != null) {
            return null;
        }
        var box = new PipeBox(container.block(), container.items());
        int size = container.items().getCapacity();
        return new Neighbour(PipeSlots.chest(items, box, size), container.pos(), false);
    }

    @Override
    public void stockLook(boolean on) {
        var section = grid.getChunkSectionReferenceAtBlock(pos.x(), pos.y(), pos.z());
        if (section == null || !section.isValid()) {
            return;
        }
        var blocks = grid.getStore().getComponent(section, BlockSection.getComponentType());
        BlockType type =
                blocks == null ? null : BlockType.getAssetMap().getAsset(blocks.get(pos.x(), pos.y(), pos.z()));
        if (type != null && on != "On".equals(type.getStateForBlock(type))) {
            grid.getWorld().execute(() -> {
                if (ref.isValid() && section.isValid()) {
                    BlockVisuals.state(grid, section, pos, type, on ? "On" : "default");
                }
            });
        }
    }

    @Override
    public List<Lying> lying(int range) {
        Store<EntityStore> store = grid.getWorld().getEntityStore().getStore();
        var spatial = store.getResource(EntityModule.get().getItemSpatialResourceType());
        List<Ref<EntityStore>> found = new ArrayList<>();
        spatial.getSpatialStructure().ordered(new Vector3d(pos.x() + 0.5, pos.y() + 0.5, pos.z() + 0.5), range, found);
        List<Lying> lying = new ArrayList<>();
        for (Ref<EntityStore> ref : found) {
            // The spatial list is from the last entity tick, so another collector may have removed it since.
            if (!ref.isValid()) {
                continue;
            }
            ItemComponent item = store.getComponent(ref, ItemComponent.getComponentType());
            TransformComponent transform = store.getComponent(ref, TransformComponent.getComponentType());
            if (item == null || transform == null || !item.canPickUp()) {
                continue;
            }
            Vector3d at = transform.getPosition();
            BlockPos block = new BlockPos((int) Math.floor(at.x), (int) Math.floor(at.y), (int) Math.floor(at.z));
            lying.add(new Lying() {
                @Override
                public BlockPos at() {
                    return block;
                }

                @Override
                public boolean take() {
                    ItemStack stack = item.getItemStack();
                    if (!ref.isValid() || stack == null || stack.isEmpty()) {
                        return false;
                    }
                    ItemStack rest = collect(container(), stack);
                    if (rest == null || rest.isEmpty()) {
                        store.removeEntity(ref, RemoveReason.REMOVE);
                    } else if (rest.getQuantity() < stack.getQuantity()) {
                        item.setItemStack(rest);
                    } else {
                        return false;
                    }
                    return true;
                }
            });
        }
        return lying;
    }

    @Override
    public Surroundings around() {
        return around;
    }

    /**
     * @param inputs how many of the slots are input slots
     * @return the block as a pipe sees it: it takes only what it has a use for, so a pipe never clogs the inputs
     */
    private PipeSlots<ItemStack> pipeSide(OwnBlock own, PipeBox box, int inputs, int size, BlockHost.Tanks tanks) {
        MachineType machine = own.kind() == BlockKind.MACHINE
                ? lists.machines().find(own.type()).orElse(null)
                : null;
        if (own.kind() == BlockKind.MACHINE) {
            var recipes = machine == null
                    ? List.<PipeRecipes.Candidate<ItemStack>>of()
                    : pipeRecipes.get(
                            lists,
                            own.type(),
                            tanks,
                            () -> candidates(machine, tanks, new ItemSlots<>(items, null, 0, size - inputs)::couldFit));
            return PipeSlots.machine(
                    items,
                    box,
                    inputs,
                    size,
                    stack -> PipeRecipes.takes(lists, recipes, stack),
                    (stack, present) ->
                            pipeRecipes.starts(lists, own.type(), tanks, recipes, stack, present, inputs, items));
        }
        return PipeSlots.machine(
                items,
                box,
                inputs,
                size,
                stack -> own.kind() == BlockKind.DIGGER
                        || own.kind() == BlockKind.SOURCE
                                && lists.sourceTakes(own.type(), stack.getItemId(), () -> burnMillis(stack) > 0));
    }

    /** The bench recipes and the listed ones, the same way. */
    private List<PipeRecipes.Candidate<ItemStack>> candidates(
            MachineType type, BlockHost.Tanks tanks, Predicate<List<ItemStack>> couldFit) {
        return Stream.concat(
                        recipes(type)
                                .map(recipe ->
                                        new PipeRecipes.Candidate<ItemStack>(AddonLists.BENCH, recipe.getId(), () -> {
                                            var results = CraftingManager.getOutputItemStacks(recipe);
                                            if (results.isEmpty() || !couldFit.test(results)) {
                                                return null;
                                            }
                                            return Stream.of(recipe.getInput())
                                                    .map(HytaleBlockHost::pipeNeed)
                                                    .toList();
                                        })),
                        ListedRecipes.candidates(lists, type, this::matches, this, tanks, couldFit).stream())
                .toList();
    }

    private static PipeRecipes.Need<ItemStack> pipeNeed(MaterialQuantity material) {
        Object kind = material.getItemId() != null
                ? material.getItemId()
                : List.of(String.valueOf(material.getResourceTypeId()), material.getTagIndex());
        return new PipeRecipes.Need<>(
                kind,
                need(material).matches(),
                material.toItemStack(),
                material.getQuantity(),
                material.getItemId() != null);
    }

    private Stream<CraftingRecipe> recipes(MachineType type) {
        return CraftingPlugin.getBenchRecipes(BenchType.Processing, type.bench()).stream()
                .filter(recipe -> lists.attempt(
                                AddonLists.BENCH,
                                recipe.getId(),
                                () -> !recipe.isRestrictedByBenchTierLevel(type.bench(), 1))
                        .orElse(false));
    }

    private long burnMillis(ItemStack stack) {
        return lists.attempt(
                        AddonLists.ITEMS,
                        stack.getItemId(),
                        () -> lists.burnMillis(subject(stack), stack.getItem().getFuelQuality()))
                .orElse(0L);
    }

    private static Recipe<ItemStack> fill(CraftingRecipe recipe, ItemSlots<ItemStack> slots, long watts) {
        List<ItemSlots.Need<ItemStack>> needs = Stream.of(recipe.getInput())
                .sorted(Comparator.comparing((MaterialQuantity material) -> material.getItemId() == null))
                .map(HytaleBlockHost::need)
                .toList();
        List<ItemStack> results = CraftingManager.getOutputItemStacks(recipe);
        long joules = Math.clamp(Math.round((double) recipe.getTimeSeconds() * watts), 1, Cable.MAX);
        return needs.isEmpty() || results.isEmpty()
                ? null
                : slots.pick(needs)
                        .map(ingredients -> new Recipe<>(ingredients, results, joules, List.of(), rank(recipe)))
                        .orElse(null);
    }

    /** An exact item must also have the same data, so a charged battery is never used up as a plain one. */
    private static ItemSlots.Need<ItemStack> need(MaterialQuantity material) {
        ItemStack exact = material.toItemStack();
        return new ItemSlots.Need<>(
                stack -> exact == null ? CraftingManager.matches(material, stack) : exact.isEquivalentType(stack),
                material.getQuantity());
    }

    private int inputs(ItemContainer container) {
        return Math.min(block.inputs(), container.getCapacity());
    }

    /** Past the slot filter: moving an item on the page leaves every output slot refusing adds. */
    static ItemStack collect(ItemContainer into, ItemStack stack) {
        return into.addItemStack(stack, false, false, false).getRemainder();
    }

    private ItemContainer container() {
        var container = ref.getStore().getComponent(ref, ItemContainerBlock.getComponentType());
        if (container == null) {
            throw new IllegalStateException(block.type() + " has no ItemContainerBlock in its asset file");
        }
        return container.getItemContainer();
    }

    /** @param identity the block, because Hytale calls two containers with the same items equal */
    private record PipeBox(Ref<ChunkStore> identity, ItemContainer container) implements PipeSlots.Box<ItemStack> {

        @Override
        public ItemStack get(int slot) {
            return new Contents(container).get(slot);
        }

        /** With the filters on, so a slot that is locked for players is locked for pipes too. */
        @Override
        public void move(int slot, int count, PipeSlots.Box<ItemStack> into, int target) {
            container.moveItemStackFromSlotToSlot(
                    (short) slot, count, ((PipeBox) into).container, (short) target, true);
        }
    }

    /** The filters are for players, so our own changes skip them. */
    record Contents(ItemContainer container) implements ItemSlots.Store<ItemStack> {

        @Override
        public ItemStack get(int slot) {
            ItemStack stack = container.getItemStack((short) slot);
            return ItemStack.isEmpty(stack) ? null : stack;
        }

        @Override
        public void set(int slot, ItemStack stack) {
            container.setItemStackForSlot((short) slot, stack, false);
        }
    }
}
