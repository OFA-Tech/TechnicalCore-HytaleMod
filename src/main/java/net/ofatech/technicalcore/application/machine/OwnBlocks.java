package net.ofatech.technicalcore.application.machine;

import com.google.auto.service.AutoService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.ofatech.controlcore.api.SettingsApi;
import net.ofatech.controlcore.domain.model.settings.SettingDefinition;
import net.ofatech.controlcore.domain.model.settings.SettingType;
import net.ofatech.controlcore.domain.model.text.Text;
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

    /** Far above any sensible value, and low enough that a line of such blocks cannot overflow. */
    private static final int MOST = 1_000_000_000;

    private final AddonLists lists;
    private final SettingsApi settings;
    private final List<Subscription> added = new ArrayList<>();

    public OwnBlocks(AddonLists lists, SettingsApi settings) {
        this.lists = lists;
        this.settings = settings;
    }

    /** Reads the settings once, so all blocks of a kind follow the same numbers until the next restart. */
    @Override
    public void setup(ModuleContext context) {
        settings.setModName(MOD, "TechnicalCore");
        int generatorWatts = number("generator-watts", 1_000, MOST, "Generator: power (W)");
        int cableJoules = number("cable-joules", 1_000, MOST, "Cable: energy it holds (J)");
        int cableWatts = number("cable-watts", 10_000, MOST, "Cable: power it carries (W)");
        int batteryJoules = number("battery-joules", 1_000_000, MOST, "Battery: energy it holds (J)");
        int batteryWatts = number("battery-watts", 2_000, MOST, "Battery: power in or out (W)");
        int furnaceWatts = number("furnace-watts", 500, MOST, "Electric furnace: power (W)");
        int speedPercent = number("speed-percent", 50, 1_000, "Speed upgrade: extra speed (%)");

        added.add(lists.generators()
                .add(MOD, MOD + ":generator", 0, () -> new GeneratorType(buffer(generatorWatts), generatorWatts)));
        added.add(lists.cables().add(MOD, MOD + ":cable", 0, () -> new Cable(cableJoules, cableWatts)));
        added.add(lists.batteries().add(MOD, MOD + ":battery", 0, () -> new BatteryType(batteryJoules, batteryWatts)));
        added.add(lists.machines().add(MOD, MOD + ":electric_furnace", 0, () -> furnace(furnaceWatts)));
        added.add(lists.upgrades()
                .add(MOD, MOD + ":speed", 0, () -> new UpgradeType("TechnicalCore_Upgrade_Speed", speedPercent)));
    }

    private int number(String key, int byDefault, int most, String name) {
        return settings.register(SettingDefinition.server(MOD, key, SettingType.integer(1, most), byDefault)
                        .named(Text.key("technicalcore.settings." + key.replace('-', '_'), name))
                        .describedAs(Text.key(
                                "technicalcore.settings.restart",
                                "Works after the next restart. Energy already stored above a lower limit is kept."))
                        .inCategory(Text.key("technicalcore.settings.category", "Machines and electricity")))
                .value()
                .get();
    }

    /** One second of its power, so that no step needs more than it holds. */
    private static long buffer(long watts) {
        return Math.max(1_000, watts);
    }

    @Override
    public void shutdown() {
        added.forEach(Subscription::close);
        added.clear();
    }

    private static MachineType furnace(long watts) {
        return new MachineType(
                "Furnace",
                List.of(
                        new MachineType.Tier(buffer(watts), watts, Map.of()),
                        new MachineType.Tier(
                                buffer(2 * watts),
                                2 * watts,
                                Map.of("Ingredient_Bar_Copper", 5, "Ingredient_Bar_Iron", 5))),
                1);
    }
}
