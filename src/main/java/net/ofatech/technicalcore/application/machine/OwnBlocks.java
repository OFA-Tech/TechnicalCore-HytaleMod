package net.ofatech.technicalcore.application.machine;

import com.google.auto.service.AutoService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.component.FeatureModule;
import net.ofatech.technicalcore.application.component.ModuleContext;
import net.ofatech.technicalcore.domain.energy.Cable;
import net.ofatech.technicalcore.domain.event.Subscription;
import net.ofatech.technicalcore.domain.machine.BatteryType;
import net.ofatech.technicalcore.domain.machine.GeneratorType;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.UpgradeType;

/** The blocks we ship. They use the same lists as any addon. The storage crate has no rules, so it needs no entry. */
@AutoService(FeatureModule.class)
public final class OwnBlocks implements FeatureModule {

    private static final String MOD = "technicalcore";

    private final AddonLists lists;
    private final List<Subscription> added = new ArrayList<>();

    public OwnBlocks(AddonLists lists) {
        this.lists = lists;
    }

    @Override
    public void setup(ModuleContext context) {
        added.add(lists.generators().add(MOD, MOD + ":generator", 0, () -> new GeneratorType(1_000, 1_000)));
        added.add(lists.cables().add(MOD, MOD + ":cable", 0, () -> new Cable(1_000, 10_000)));
        added.add(lists.batteries().add(MOD, MOD + ":battery", 0, () -> new BatteryType(1_000_000, 2_000)));
        added.add(lists.machines().add(MOD, MOD + ":electric_furnace", 0, OwnBlocks::furnace));
        added.add(
                lists.upgrades().add(MOD, MOD + ":speed", 0, () -> new UpgradeType("TechnicalCore_Upgrade_Speed", 50)));
    }

    @Override
    public void shutdown() {
        added.forEach(Subscription::close);
        added.clear();
    }

    private static MachineType furnace() {
        return new MachineType(
                "Furnace",
                List.of(
                        new MachineType.Tier(1_000, 500, Map.of()),
                        new MachineType.Tier(
                                1_000, 1_000, Map.of("Ingredient_Bar_Copper", 5, "Ingredient_Bar_Iron", 5))),
                1);
    }
}
