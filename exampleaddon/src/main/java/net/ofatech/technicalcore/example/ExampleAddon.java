package net.ofatech.technicalcore.example;

import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import javax.annotation.Nonnull;
import net.ofatech.technicalcore.api.BlocksApi;
import net.ofatech.technicalcore.api.TechnicalCoreApi;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.event.Subscription;
import net.ofatech.technicalcore.domain.liquid.ContentAmount;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.UpgradeType;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.result.Error;
import net.ofatech.technicalcore.domain.result.Result;
import net.ofatech.technicalcore.domain.rule.BlockView;
import net.ofatech.technicalcore.domain.rule.Finish;
import net.ofatech.technicalcore.domain.rule.JobView;
import net.ofatech.technicalcore.domain.rule.MachineRule;
import net.ofatech.technicalcore.domain.rule.MachineView;
import net.ofatech.technicalcore.domain.rule.Memory;
import net.ofatech.technicalcore.domain.rule.Next;
import net.ofatech.technicalcore.domain.rule.Share;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.domain.signal.Run;
import net.ofatech.technicalcore.domain.structure.Offset;
import net.ofatech.technicalcore.domain.structure.Part;
import net.ofatech.technicalcore.domain.structure.Pattern;

/**
 * Adds mana, a kind of power of its own: a crystal that makes it at night, a line that carries it and a press that runs
 * on it and on water. The press works only at night and every tenth job gives one more, with an iron bar put in as an
 * upgrade every ninth. A kiln that runs on the heat of a pipe beside it shows recipes with heat, and a shape of many blocks. Each block is in the
 * asset files with the same type.
 */
public final class ExampleAddon extends JavaPlugin {

    private static final String MOD = "technicalcoreexample";
    private static final String MANA = "technicalcoreexample:mana";
    private static final String CARE = "technicalcoreexample:care";
    private static final String PRESS = "TechnicalCoreExample_Press";
    private static final String KILN = "TechnicalCoreExample_Kiln";
    private static final String DAY = "technicalcoreexample.day";
    private static final String BRICK = "Rock_Stone_Brick";

    private final List<Subscription> added = new ArrayList<>();

    public ExampleAddon(@Nonnull JavaPluginInit init) {
        super(init);
    }

    /** In setup, so that the types are known before the first world loads its blocks. */
    @Override
    protected void setup() {
        TechnicalCoreApi api = TechnicalCoreApi.get();
        added.add(api.powerKinds().add(MOD, MANA, 0, () -> PowerKind.of("Mana", "J")));
        added.add(api.lines().add(MOD, "technicalcoreexample:mana_vein", 0, () -> LineType.of(MANA, 1_000, 500)));
        added.add(api.sources()
                .add(MOD, "technicalcoreexample:mana_crystal", 0, () -> SourceType.of(MANA, 100)
                        .rule(view -> night(view))));
        added.add(api.machines().add(MOD, "technicalcoreexample:mana_press", 0, ExampleAddon::press));
        added.add(api.recipes()
                .add(MOD, "technicalcoreexample:pressed_sticks", 0, () -> new RecipeType(
                        PRESS,
                        500,
                        List.of(new RecipeType.Ingredient("Wood_Trunk", 1)),
                        List.of(new RecipeType.Result("Ingredient_Stick", 4, 1_000)),
                        List.of(new ContentAmount(ContentKind.LIQUIDS, "sciencecore:water", 100)),
                        List.of())));
        added.add(api.machines()
                .add(MOD, "technicalcoreexample:kiln", 0, () -> MachineType.of(
                                KILN, List.of(MachineType.Tier.of(1_000, 100, Map.of())), 1)
                        .power(PowerKind.HEAT)
                        .shape(kilnShape())));
        // It takes heat from a pipe hotter than 200 degrees and gives part of it back at 100.
        added.add(api.recipes()
                .add(MOD, "technicalcoreexample:charcoal", 0, () -> RecipeType.of(
                                KILN,
                                1_000,
                                List.of(new RecipeType.Ingredient("Wood_Trunk", 1)),
                                List.of(new RecipeType.Result("Ingredient_Charcoal", 2, 1_000)))
                        .needsHeat(200)
                        .givesHeat(200, 100)));
        // A value of our own. Only our rule reads it.
        added.add(api.upgrades()
                .add(MOD, CARE, 0, () -> UpgradeType.of("Ingredient_Bar_Iron").change(CARE, 1)));
    }

    /**
     * What a screen of your own would do for a player: puts a machine on the nearest switch they may use, so that it
     * runs only while that switch is on. Never wait for the answer on a world's thread.
     */
    public static CompletableFuture<Result<Void>> followNearestSwitch(PlayerId player, BlockAddress machine) {
        BlocksApi blocks = TechnicalCoreApi.get().blocks();
        return blocks.switches(player, machine).thenCompose(found -> {
            if (!found.isSuccess() || found.value().isEmpty()) {
                return CompletableFuture.completedFuture(Result.failure(
                        found.isSuccess() ? Error.notFound("Example.NoSwitch", "No switch in reach") : found.error()));
            }
            return blocks.setSwitch(player, machine, found.value().getFirst().at())
                    .thenCompose(done -> done.isSuccess()
                            ? blocks.setRun(player, machine, Run.WITH_SIGNAL)
                            : CompletableFuture.completedFuture(done));
        });
    }

    /** A stone floor of three by three under it and a brick at each side: the kiln works only with all of them. */
    private static Pattern kilnShape() {
        List<Part> parts = new ArrayList<>();
        for (int right = -1; right <= 1; right++) {
            for (int back = -1; back <= 1; back++) {
                parts.add(new Part(new Offset(right, -1, back), Set.of(BRICK)));
            }
        }
        parts.add(new Part(new Offset(-1, 0, 0), Set.of(BRICK)));
        parts.add(new Part(new Offset(1, 0, 0), Set.of(BRICK)));
        return new Pattern(parts);
    }

    private static Share night(BlockView view) {
        return view.around().daylight() == 0 ? Share.FULL : Share.none(DAY);
    }

    /** It has no Hytale bench: it makes the recipes that name it. The second tier is twice as fast and costs copper. */
    private static MachineType press() {
        return MachineType.of(
                        PRESS,
                        List.of(
                                MachineType.Tier.of(1_000, 100, Map.of()),
                                MachineType.Tier.of(1_000, 200, Map.of("Ingredient_Bar_Copper", 5))),
                        1)
                .tanks(List.of(new MachineType.TankSlot(true, ContentKind.LIQUIDS, 1_000)))
                .power(MANA)
                .rule(new Press());
    }

    /** Keeps nothing in itself: what it counts is in the block's memory. */
    private static final class Press implements MachineRule {

        @Override
        public Next next(MachineView view) {
            return Next.usual();
        }

        @Override
        public Share share(MachineView view) {
            return night(view.block());
        }

        @Override
        public Finish finish(MachineView view, JobView job) {
            Memory memory = view.block().memory();
            long done = memory.read()
                            // Written by a newer version of this addon, or not by it: start over.
                            .filter(data -> data.version() == 1)
                            .map(data -> ((Number) data.values().get("Done")).longValue())
                            .orElse(0L)
                    + 1;
            int every = Math.max(2, 10 - view.block().upgrades().getOrDefault(CARE, 0));
            boolean extra = done >= every && !job.results().isEmpty();
            memory.write(new SavedData(1, Map.of("Done", extra ? 0L : done)));
            if (!extra) {
                return Finish.giveResults();
            }
            String item = job.results().keySet().iterator().next();
            return Finish.add(List.of(new RecipeType.Result(item, 1, 1_000)), List.of());
        }
    }

    @Override
    protected void shutdown() {
        added.forEach(Subscription::close);
        added.clear();
    }
}