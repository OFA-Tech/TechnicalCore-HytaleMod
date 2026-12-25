package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockAddress;
import net.ofatech.technicalcore.domain.machine.Surroundings;
import net.ofatech.technicalcore.domain.rule.BlockView;
import net.ofatech.technicalcore.domain.rule.Share;
import org.junit.jupiter.api.Test;

class OwnRulesTest {

    private int daylight = 1_000;
    private boolean openSky = true;
    private int height = 64;
    private final Map<Face, Surroundings.Liquid> liquids = new EnumMap<>(Face.class);

    @Test
    void theSunGivesItsLightOnlyUnderFreeSky() {
        assertThat(OwnRules.sun(view())).isEqualTo(Share.FULL);

        daylight = 300;
        assertThat(OwnRules.sun(view())).isEqualTo(Share.of(300));

        daylight = 0;
        assertThat(OwnRules.sun(view())).isEqualTo(Share.none("technicalcore.reason.night"));

        daylight = 1_000;
        openSky = false;
        assertThat(OwnRules.sun(view())).isEqualTo(Share.none("technicalcore.reason.no_sky"));
    }

    @Test
    void aDayWithoutSunlightIsNotCalledNight() {
        BlockView eclipsed = new BlockView(view().at(), view().owner(), new Sunless(view().around()));

        assertThat(OwnRules.sun(eclipsed)).isEqualTo(Share.none("technicalcore.reason.no_sunlight"));
    }

    private record Sunless(Surroundings of) implements Surroundings {
        @Override
        public int daylight() {
            return of.daylight();
        }

        @Override
        public int sunlight() {
            return 0;
        }

        @Override
        public boolean openSky() {
            return of.openSky();
        }

        @Override
        public int height() {
            return of.height();
        }

        @Override
        public Optional<Liquid> liquid(Face face) {
            return of.liquid(face);
        }
    }

    @Test
    void theWindIsStrongerHigherUpUntilItIsFull() {
        height = 100;
        assertThat(OwnRules.wind(view())).isEqualTo(Share.of(400));

        height = 250;
        assertThat(OwnRules.wind(view())).isEqualTo(Share.FULL);

        height = 5_000;
        assertThat(OwnRules.wind(view())).isEqualTo(Share.FULL);
    }

    @Test
    void thereIsNoWindUnderARoofOrAtTheBottomOfTheWorld() {
        openSky = false;
        assertThat(OwnRules.wind(view())).isEqualTo(Share.none("technicalcore.reason.no_sky"));

        openSky = true;
        for (int low : new int[] {0, -64}) {
            height = low;
            assertThat(OwnRules.wind(view())).isEqualTo(Share.none("technicalcore.reason.too_low"));
        }
    }

    @Test
    void onlyFlowingWaterTurnsTheWheelFromAnySide() {
        Share still = Share.none("technicalcore.reason.no_flowing_water");
        assertThat(OwnRules.water(view())).isEqualTo(still);

        liquids.put(Face.NORTH, new Surroundings.Liquid("sciencecore:water", false));
        liquids.put(Face.SOUTH, new Surroundings.Liquid("sciencecore:lava", true));
        assertThat(OwnRules.water(view())).isEqualTo(still);

        for (Face face : Face.values()) {
            liquids.clear();
            liquids.put(face, new Surroundings.Liquid("sciencecore:water", true));
            assertThat(OwnRules.water(view())).as(face.name()).isEqualTo(Share.FULL);
        }
    }

    private BlockView view() {
        return new BlockView(new BlockAddress("world", new BlockPos(0, 0, 0)), null, new Surroundings() {
            @Override
            public int daylight() {
                return daylight;
            }

            @Override
            public boolean openSky() {
                return openSky;
            }

            @Override
            public int height() {
                return height;
            }

            @Override
            public Optional<Liquid> liquid(Face face) {
                return Optional.ofNullable(liquids.get(face));
            }
        });
    }
}
