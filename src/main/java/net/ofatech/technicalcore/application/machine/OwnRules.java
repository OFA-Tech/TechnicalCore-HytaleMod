package net.ofatech.technicalcore.application.machine;

import java.util.Arrays;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.Surroundings;
import net.ofatech.technicalcore.domain.rule.BlockView;
import net.ofatech.technicalcore.domain.rule.Share;

/** When our own sources give power. The numbers are game rules. */
final class OwnRules {

    private static final Share NO_SKY = Share.none("technicalcore.reason.no_sky");
    static final String WATER = "sciencecore:water";
    private static final String LAVA = "sciencecore:lava";
    /** At this height and above the wind is at its strongest. */
    private static final int FULL_WIND_HEIGHT = 250;

    private OwnRules() {}

    static Share sun(BlockView view) {
        if (!view.around().openSky()) {
            return NO_SKY;
        }
        int light = view.around().sunlight();
        if (light > 0) {
            return Share.of(light);
        }
        // A sun strength of 0, such as an eclipse, leaves a day dark.
        return Share.none(
                view.around().daylight() > 0 ? "technicalcore.reason.no_sunlight" : "technicalcore.reason.night");
    }

    static Share wind(BlockView view) {
        if (!view.around().openSky()) {
            return NO_SKY;
        }
        int height = Math.min(view.around().height(), FULL_WIND_HEIGHT);
        return height > 0 ? Share.of(height * 1_000 / FULL_WIND_HEIGHT) : Share.none("technicalcore.reason.too_low");
    }

    static Share lava(BlockView view) {
        boolean touches = Arrays.stream(Face.values())
                .flatMap(face -> view.around().liquid(face).stream())
                .anyMatch(liquid -> liquid.id().equals(LAVA));
        return touches ? Share.FULL : Share.none("technicalcore.reason.no_lava");
    }

    static Share water(BlockView view) {
        boolean flows = Arrays.stream(Face.values())
                .flatMap(face -> view.around().liquid(face).stream())
                .anyMatch(new Surroundings.Liquid(WATER, true)::equals);
        return flows ? Share.FULL : Share.none("technicalcore.reason.no_flowing_water");
    }
}
