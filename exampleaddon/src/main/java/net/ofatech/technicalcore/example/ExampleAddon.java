package net.ofatech.technicalcore.example;

import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import java.util.List;
import java.util.Map;
import javax.annotation.Nonnull;
import net.ofatech.technicalcore.api.TechnicalCoreApi;
import net.ofatech.technicalcore.domain.event.Subscription;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.domain.rule.Next;
import net.ofatech.technicalcore.domain.rule.Memory;
import net.ofatech.technicalcore.domain.rule.MachineView;
import net.ofatech.technicalcore.domain.rule.MachineRule;
import net.ofatech.technicalcore.domain.rule.JobView;
import net.ofatech.technicalcore.domain.rule.Finish;
import net.ofatech.technicalcore.domain.machine.UpgradeType;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import net.ofatech.technicalcore.domain.machine.MachineType;

/**
 * Adds one machine, a tannery that works with electricity, with code of its own: every fifth job gives one more, and an
 * iron bar put in as an upgrade makes that every fourth. Its block is in the asset file with the same type.
 */
public final class ExampleAddon extends JavaPlugin {

    private static final String CARE = "technicalcoreexample:care";

    private Subscription tannery;
    private Subscription care;

    public ExampleAddon(@Nonnull JavaPluginInit init) {
        super(init);
    }

    /** In setup, so that the type is known before the first world loads its blocks. */
    @Override
    protected void setup() {
        tannery = TechnicalCoreApi.get()
                .machines()
                .add("technicalcoreexample", "technicalcoreexample:electric_tannery", 0, ExampleAddon::tannery);
        // A value of our own. Only our rule reads it.
        care = TechnicalCoreApi.get()
                .upgrades()
                .add("technicalcoreexample", "technicalcoreexample:care", 0, () -> UpgradeType.of("Ingredient_Bar_Iron")
                        .change(CARE, 1));
    }

    /** Makes everything Hytale's own tannery makes. The second tier is twice as fast and costs copper. */
    private static MachineType tannery() {
        return MachineType.of(
                "Tannery",
                List.of(
                        MachineType.Tier.of(1_000, 250, Map.of()),
                        MachineType.Tier.of(1_000, 500, Map.of("Ingredient_Bar_Copper", 5))),
                        1)
                .rule(new Careful());
    }

    /** Keeps nothing in itself: what it counts is in the block's memory. */
    private static final class Careful implements MachineRule {

        @Override
        public Next next(MachineView view) {
            return Next.usual();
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
            int every = Math.max(2, 5 - view.block().upgrades().getOrDefault(CARE, 0));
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
        if (tannery != null) {
            tannery.close();
        }
        if (care != null) {
            care.close();
        }
    }
}
