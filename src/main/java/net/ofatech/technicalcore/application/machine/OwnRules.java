package net.ofatech.technicalcore.application.machine;

import java.util.Arrays;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.Surroundings;
import net.ofatech.technicalcore.domain.rule.BlockView;
import net.ofatech.technicalcore.domain.rule.Share;

/** When our own sources give power. The numbers are game rules. */
final class OwnRules {

    private static final Share NO_SKY = Share.none("technicalcore.reason.no_sky");
    private static final String WATER = "controlcore:water";
    /** At this height and above the wind is at its strongest. */
    private static final int FULL_WIND_HEIGHT = 250;

    private OwnRules() {}

    static Share sun(BlockView view) {
        if (!view.around().openSky()) {
            return NO_SKY;
        }
        int light = view.around().daylight();
        return light > 0 ? Share.of(light) : Share.none("technicalcore.reason.night");
    }

    static Share wind(BlockView view) {
        if (!view.around().openSky()) {
            return NO_SKY;
        }
        int height = Math.min(view.around().height(), FULL_WIND_HEIGHT);
        return height > 0 ? Share.of(height * 1_000 / FULL_WIND_HEIGHT) : Share.none("technicalcore.reason.too_low");
    }

    static Share water(BlockView view) {
        boolean flows = Arrays.stream(Face.values())
                .flatMap(face -> view.around().liquid(face).stream())
                .anyMatch(new Surroundings.Liquid(WATER, true)::equals);
        return flows ? Share.FULL : Share.none("technicalcore.reason.no_flowing_water");
    }
}
