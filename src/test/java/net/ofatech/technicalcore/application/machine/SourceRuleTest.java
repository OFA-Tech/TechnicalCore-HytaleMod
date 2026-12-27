package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.Host;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.TextItems;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.energy.SunStrength;
import net.ofatech.technicalcore.domain.event.Subscription;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.Readout;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.Surroundings;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.rule.BlockView;
import net.ofatech.technicalcore.domain.rule.Fuel;
import net.ofatech.technicalcore.domain.rule.Share;
import net.ofatech.technicalcore.domain.rule.SourceRule;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class SourceRuleTest {

    private static final String PANEL = "test:panel";
    private static final String MILL = "test:mill";

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private long nanos;
    private final PlacedBlocks<String> blocks =
            new PlacedBlocks<>("world", "", lists, new TextItems(), new DomainEventBus(log), log, () -> nanos);

    private int daylight = 1_000;
    private boolean openSky = true;
    private int asked;
    private BlockView seen;
    private int light;
    private int seenDaylight;
    private boolean broken;

    private Share sun(BlockView view) {
        asked++;
        seen = view;
        if (broken) {
            throw new IllegalStateException("addon bug");
        }
        light = view.around().sunlight();
        seenDaylight = view.around().daylight();
        return light == 0 ? Share.none("test.night") : Share.of(light);
    }

    @Test
    void aPanelGivesItsShareOfThePower() {
        panel(this::sun);
        daylight = 500;
        load(0, PANEL, null);

        run(5_000);

        Readout readout = readout(0);
        assertThat(readout.energy()).isEqualTo(500);
        assertThat(readout.watts()).isEqualTo(100);
        assertThat(readout.state()).isEqualTo(Readout.State.WORKING);
    }

    @Test
    void theAddonSeesWhereItsBlockIsAndWhoOwnsIt() {
        panel(this::sun);
        load(3, PANEL, null);
        PlayerId owner = PlayerId.of(new UUID(1, 2));
        blocks.own(at(3), owner);

        run(50);

        assertThat(seen.at()).isEqualTo(blocks.address(at(3)));
        assertThat(seen.owner()).isEqualTo(owner);
    }

    @Test
    void theAddonIsAskedOnlyEveryFiveSeconds() {
        panel(this::sun);
        load(0, PANEL, null);

        run(20_000);

        assertThat(asked).isEqualTo(4);
    }

    @Test
    void theViewAFuelChoiceGetsAnswersOnlyDuringTheCall() {
        SourceRule choosing = new SourceRule() {
            @Override
            public Share share(BlockView view) {
                return Share.FULL;
            }

            @Override
            public Optional<Fuel> nextFuel(BlockView view) {
                seen = view;
                return Optional.empty();
            }
        };
        lists.sources()
                .add(
                        "test",
                        "test:stove",
                        0,
                        () -> SourceType.of(PowerKind.ELECTRICITY, 100).burner(choosing));
        load(0, "test:stove", null);

        run(5_000);

        assertThatThrownBy(() -> seen.around().daylight()).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void theViewDoesNotAnswerAnotherThread() {
        boolean[] refused = new boolean[1];
        panel(view -> {
            Thread other = new Thread(() -> {
                try {
                    view.around().daylight();
                } catch (IllegalStateException e) {
                    refused[0] = true;
                }
            });
            other.start();
            try {
                other.join();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            return Share.FULL;
        });
        load(0, PANEL, null);

        run(50);

        assertThat(refused[0]).isTrue();
    }

    /** The daylight a panel is told, five seconds after it was placed. */
    private int lightUnder(SunStrength sun) {
        lists.sunStrengths().add("test", "test:planets", 0, () -> sun);
        panel(this::sun);
        load(0, PANEL, null);
        run(5_000);
        return light;
    }

    @Test
    void aWeakerSunGivesLessDaylight() {
        daylight = 1_000;
        assertThat(lightUnder(world -> 0.43)).isEqualTo(430);
        // The time of day alone, as documented.
        assertThat(seenDaylight).isEqualTo(1_000);
        assertThat(readout(0).energy()).isEqualTo(430);
        assertThat(blocks.problems()).isEmpty();
    }

    @Test
    void aStrongerSunNeverGivesMoreThanFullDaylight() {
        daylight = 100;
        assertThat(lightUnder(world -> 6.7)).isEqualTo(670);

        daylight = 1_000;
        run(5_000);
        assertThat(light).isEqualTo(1_000);
    }

    @Test
    void nightStaysNightUnderAnySun() {
        daylight = 0;
        assertThat(lightUnder(world -> 6.7)).isZero();
    }

    @ParameterizedTest
    @CsvSource({"1, 200", "0.43, 86", "6.7, 200"})
    void aPanelAtMidnightInAnAlwaysDayWorldGivesPower(double strength, long watts) {
        daylight = 0;
        lists.sunStrengths().add("test", "test:space", 0, () -> new PlanetSun(world -> strength, world -> true));
        panel(OwnRules::sun);
        load(0, PANEL, null);

        run(1_000);

        assertThat(readout(0).energy()).isEqualTo(watts);
        assertThat(readout(0).watts()).isEqualTo(watts);
    }

    @Test
    void anEclipseInAnAlwaysDayWorldIsNotNight() {
        daylight = 0;
        lists.sunStrengths().add("test", "test:space", 0, () -> new PlanetSun(world -> 0, world -> true));
        panel(OwnRules::sun);
        load(0, PANEL, null);

        run(1_000);

        assertThat(readout(0).energy()).isZero();
        assertThat(readout(0).reason()).isEqualTo("technicalcore.reason.no_sunlight");
    }

    @Test
    void aWorldKeepsItsNightWithoutAnEntryOrWithTheDefault() throws NoSuchMethodException {
        daylight = 0;
        panel(OwnRules::sun);
        load(0, PANEL, null);
        run(1_000);
        assertThat(readout(0).reason()).isEqualTo("technicalcore.reason.night");

        SunStrength ordinarySun = world -> 6.7;
        lists.sunStrengths().add("test", "test:ordinary", 0, () -> ordinarySun);
        run(5_000);
        assertThat(readout(0).reason()).isEqualTo("technicalcore.reason.night");
        assertThat(SunStrength.class.getMethod("alwaysDay", String.class).isDefault())
                .isTrue();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void badAlwaysDayAnswersAreLoggedOnceAndStrengthStillApplies(boolean slow) {
        daylight = 0;
        panel(OwnRules::sun);
        lists.sunStrengths()
                .add(
                        "test",
                        "test:space",
                        0,
                        () -> new PlanetSun(world -> 0.43, world -> {
                            if (slow) {
                                nanos += 11_000_000;
                                return true;
                            }
                            throw new AssertionError("broken alwaysDay");
                        }));
        load(0, PANEL, null);
        run(1_000);
        assertThat(readout(0).reason()).isEqualTo("technicalcore.reason.night");

        daylight = 1_000;
        nanos += 1_000_000_000;
        run(5_000);

        assertThat(readout(0).watts()).isEqualTo(86);
        assertThat(log.lines).filteredOn(line -> line.contains("test:space")).hasSize(1);
        assertThat(log.contains(slow ? "10 ms" : "broken alwaysDay")).isTrue();
    }

    @Test
    void aBrokenStrengthDoesNotStopAlwaysDay() {
        daylight = 0;
        assertThat(lightUnder(new PlanetSun(
                        world -> {
                            throw new AssertionError("broken strength");
                        },
                        world -> true)))
                .isEqualTo(1_000);
        assertThat(seenDaylight).isEqualTo(1_000);
        assertThat(log.lines)
                .filteredOn(line -> line.contains("broken strength"))
                .hasSize(1);
    }

    @Test
    void aRoofStopsAPanelEvenInAnAlwaysDayWorld() {
        daylight = 0;
        openSky = false;
        lists.sunStrengths().add("test", "test:space", 0, () -> new PlanetSun(world -> 1, world -> true));
        panel(OwnRules::sun);
        load(0, PANEL, null);
        run(1_000);
        assertThat(readout(0).energy()).isZero();
        assertThat(readout(0).reason()).isEqualTo("technicalcore.reason.no_sky");

        openSky = true;
        run(5_000);
        assertThat(readout(0).watts()).isEqualTo(200);
    }

    @Test
    void theTwoSunAnswersRefreshTogetherAfterOneSecond() {
        daylight = 0;
        AtomicBoolean alwaysDay = new AtomicBoolean(false);
        List<String> calls = new ArrayList<>();
        assertThat(lightUnder(new PlanetSun(
                        world -> {
                            calls.add("strength");
                            return alwaysDay.get() ? 0.43 : 1;
                        },
                        world -> {
                            calls.add("alwaysDay");
                            return alwaysDay.get();
                        })))
                .isZero();

        alwaysDay.set(true);
        nanos = 999_999_999;
        load(2, PANEL, null);
        run(50);
        assertThat(light).isZero();
        assertThat(calls).containsExactlyInAnyOrder("strength", "alwaysDay");

        nanos = 1_000_000_000;
        load(4, PANEL, null);
        run(50);
        assertThat(light).isEqualTo(430);
        assertThat(calls).containsExactlyInAnyOrder("strength", "alwaysDay", "strength", "alwaysDay");
    }

    @Test
    void worldsKeepSeparateCachedSunAnswers() {
        daylight = 0;
        PlacedBlocks<String> station =
                new PlacedBlocks<>("station", "", lists, new TextItems(), new DomainEventBus(log), log, () -> nanos);
        lists.sunStrengths().add("test", "test:space", 0, () -> new PlanetSun(world -> 0.43, "station"::equals));
        panel(OwnRules::sun);
        load(station, 0, PANEL, null);
        load(0, PANEL, null);

        station.step(50);
        run(50);

        assertThat(station.readout(at(0)).orElseThrow().watts()).isEqualTo(86);
        assertThat(readout(0).reason()).isEqualTo("technicalcore.reason.night");
    }

    @Test
    void onlyTheHighestPriorityEntrySuppliesBothAnswers() {
        daylight = 0;
        lists.sunStrengths().add("test", "test:low", 0, () -> new PlanetSun(world -> 0.43, world -> true));
        Subscription high = lists.sunStrengths().add("test", "test:high", 5, () -> world -> 1);
        panel(OwnRules::sun);
        load(0, PANEL, null);
        run(1_000);
        assertThat(readout(0).reason()).isEqualTo("technicalcore.reason.night");

        high.close();
        run(5_000);
        assertThat(readout(0).watts()).isEqualTo(86);
    }

    @Test
    void anAnswerThatMakesNoSenseCountsAsEarthAndIsLoggedOnce() {
        for (double wrong : new double[] {-1, Double.NaN, Double.POSITIVE_INFINITY, 101}) {
            log.lines.clear();
            Subscription added = lists.sunStrengths().add("test", "test:planets", 0, () -> world -> wrong);
            panel(this::sun);
            load(0, PANEL, null);

            run(15_000);

            assertThat(light).as("%s", wrong).isEqualTo(1_000);
            assertThat(log.lines).as("%s", wrong).hasSize(1);
            blocks.unload(at(0));
            added.close();
        }
    }

    @Test
    void aSunThatThrowsOrIsSlowCountsAsEarth() {
        assertThat(lightUnder(world -> {
                    throw new AssertionError("addon");
                }))
                .isEqualTo(1_000);

        lists.sunStrengths().add("test", "test:planets", 0, () -> world -> {
            nanos += 11_000_000;
            return 0.5;
        });
        run(5_000);

        assertThat(light).isEqualTo(1_000);
        assertThat(blocks.problems()).isEmpty();
    }

    @Test
    void theSunIsAskedOnceASecondForAWorldAndNotForEachPanel() {
        List<String> worlds = new ArrayList<>();
        lightUnder(world -> {
            worlds.add(world);
            return 1;
        });
        load(2, PANEL, null);
        run(50);
        assertThat(worlds).containsExactly("world");

        nanos += 1_000_000_000;
        run(5_000);
        assertThat(worlds).hasSize(2);
    }

    @Test
    void theSunWithTheHighestPriorityCountsUntilItIsTakenOut() {
        lists.sunStrengths().add("test", "test:low", 0, () -> world -> 0.5);
        Subscription high = lists.sunStrengths().add("test", "test:high", 5, () -> world -> 0.2);
        panel(this::sun);
        load(0, PANEL, null);
        run(5_000);
        assertThat(light).isEqualTo(200);

        high.close();
        run(5_000);
        assertThat(light).isEqualTo(500);
    }

    @Test
    void aPanelThatGivesNothingSaysWhy() {
        panel(this::sun);
        daylight = 0;
        load(0, PANEL, null);

        run(5_000);

        assertThat(readout(0).energy()).isZero();
        assertThat(readout(0).state()).isEqualTo(Readout.State.NOT_NOW);
        assertThat(readout(0).reason()).isEqualTo("test.night");
        assertThat(blocks.problems()).isEmpty();
    }

    @Test
    void codeThatThrowsStopsOnlyItsOwnBlocksUntilTheyAreResumed() {
        panel(this::sun);
        lists.sources()
                .add(
                        "test",
                        "test:good",
                        0,
                        () -> SourceType.of(PowerKind.ELECTRICITY, 200).rule(view -> Share.FULL));
        broken = true;
        load(0, PANEL, null);
        load(2, "test:good", null);

        run(1_000);

        assertThat(readout(0).state()).isEqualTo(Readout.State.FAILED);
        assertThat(asked).isEqualTo(1);
        assertThat(readout(2).energy()).isEqualTo(200);

        broken = false;
        assertThat(blocks.resume(at(0))).isTrue();
        run(1_000);
        assertThat(readout(0).energy()).isEqualTo(200);
    }

    @Test
    void codeThatGivesNoAnswerStopsItsBlock() {
        panel(view -> null);
        load(0, PANEL, null);

        run(50);

        assertThat(readout(0).state()).isEqualTo(Readout.State.FAILED);
    }

    @Test
    void codeThatIsSlowFiveTimesInARowStopsItsBlock() {
        panel(view -> {
            nanos += 11_000_000;
            return Share.FULL;
        });
        load(0, PANEL, null);

        run(20_000);
        assertThat(readout(0).state()).isNotEqualTo(Readout.State.FAILED);
        run(50);
        assertThat(readout(0).state()).isEqualTo(Readout.State.FAILED);
    }

    @Test
    void aMillTurnsItsShaftUntilTheWindStops() {
        mill(this::sun);
        load(0, MILL, null);
        blocks.load(at(1), BlockKind.SHAFT, "test:shaft", null, Face.EAST, new Host());

        run(1_000);
        assertThat(speed()).isPositive();
        assertThat(readout(0).state()).isEqualTo(Readout.State.TURNING);

        daylight = 0;
        run(11_000);
        assertThat(speed()).isZero();
        assertThat(readout(0).state()).isEqualTo(Readout.State.NOT_NOW);
    }

    @Test
    void aMillWhoseCodeBreaksStopsTurning() {
        mill(this::sun);
        load(0, MILL, null);
        blocks.load(at(1), BlockKind.SHAFT, "test:shaft", null, Face.EAST, new Host());
        run(1_000);
        assertThat(speed()).isPositive();

        broken = true;
        run(11_000);

        assertThat(readout(0).state()).isEqualTo(Readout.State.FAILED);
        assertThat(speed()).isZero();
    }

    /** An addon may give a block that burned fuel a rule later. What was in it must not be lost by that. */
    @Test
    void aMillKeepsWhatItSavedAsAFuelEngine() {
        mill(this::sun);
        SavedData saved = new SavedData(
                2, Map.of("Type", MILL, "Private", false, "BurnMillis", 700L, "Energy", 30L, "Millijoules", 0L));
        load(0, MILL, saved);
        run(1_000);

        SavedData after = blocks.unload(at(0));

        assertThat(after).isEqualTo(saved);
    }

    @Test
    void aBrokenAddonIsLoggedOnceForAllItsBlocks() {
        panel(this::sun);
        broken = true;
        load(0, PANEL, null);
        load(2, PANEL, null);

        run(100);

        assertThat(readout(2).state()).isEqualTo(Readout.State.FAILED);
        assertThat(log.lines).filteredOn(line -> line.contains("addon bug")).hasSize(1);
    }

    @Test
    void anErrorIsLoggedAgainAfterTheAddonChangedItsEntry() {
        panel(this::sun);
        broken = true;
        load(0, PANEL, null);
        run(100);

        panel(this::sun);
        run(100);

        assertThat(asked).isEqualTo(2);
        assertThat(log.lines).filteredOn(line -> line.contains("addon bug")).hasSize(2);
    }

    private void panel(SourceRule rule) {
        lists.sources()
                .add(
                        "test",
                        PANEL,
                        0,
                        () -> SourceType.of(PowerKind.ELECTRICITY, 200).rule(rule));
    }

    private void mill(SourceRule rule) {
        lists.sources().add("test", MILL, 0, () -> SourceType.turning(1_000, 30).rule(rule));
    }

    private void load(int x, String type, SavedData saved) {
        load(blocks, x, type, saved);
    }

    private void load(PlacedBlocks<String> world, int x, String type, SavedData saved) {
        Host host = new Host();
        host.around = new Surroundings() {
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
                return 64;
            }

            @Override
            public Optional<Liquid> liquid(Face face) {
                return Optional.empty();
            }
        };
        world.load(at(x), BlockKind.SOURCE, type, saved, Face.EAST, host);
    }

    private Readout readout(int x) {
        return blocks.readout(at(x)).orElseThrow();
    }

    private long speed() {
        return blocks.shafts().lines().speedOf(at(1));
    }

    private void run(int millis) {
        for (int i = 0; i < millis; i += 50) {
            blocks.step(50);
        }
    }

    private static BlockPos at(int x) {
        return new BlockPos(x, 0, 0);
    }

    private record PlanetSun(ToDoubleFunction<String> strength, Predicate<String> day) implements SunStrength {
        @Override
        public double of(String world) {
            return strength.applyAsDouble(world);
        }

        @Override
        public boolean alwaysDay(String world) {
            return day.test(world);
        }
    }
}
