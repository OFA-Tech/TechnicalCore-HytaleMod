package net.ofatech.technicalcore.example;

import com.hypixel.hytale.server.core.plugin.JavaPlugin;
import com.hypixel.hytale.server.core.plugin.JavaPluginInit;
import java.util.List;
import java.util.Map;
import javax.annotation.Nonnull;
import net.ofatech.technicalcore.api.TechnicalCoreApi;
import net.ofatech.technicalcore.domain.event.Subscription;
import net.ofatech.technicalcore.domain.machine.MachineType;

/** Adds one machine: a tannery that works with electricity. Its block is in the asset file with the same type. */
public final class ExampleAddon extends JavaPlugin {

    private Subscription tannery;

    public ExampleAddon(@Nonnull JavaPluginInit init) {
        super(init);
    }

    /** In setup, so that the type is known before the first world loads its blocks. */
    @Override
    protected void setup() {
        tannery = TechnicalCoreApi.get()
                .machines()
                .add("technicalcoreexample", "technicalcoreexample:electric_tannery", 0, ExampleAddon::tannery);
    }

    /** Makes everything Hytale's own tannery makes. The second tier is twice as fast and costs copper. */
    private static MachineType tannery() {
        return new MachineType(
                "Tannery",
                List.of(
                        new MachineType.Tier(1_000, 250, Map.of()),
                        new MachineType.Tier(1_000, 500, Map.of("Ingredient_Bar_Copper", 5))),
                1);
    }

    @Override
    protected void shutdown() {
        if (tannery != null) {
            tannery.close();
        }
    }
}
