package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.Host;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.TextItems;
import net.ofatech.technicalcore.domain.energy.CableData;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.event.JobFinished;
import net.ofatech.technicalcore.domain.event.JobStarted;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.liquid.ContentAmount;
import net.ofatech.technicalcore.domain.liquid.ContentEnergy;
import net.ofatech.technicalcore.domain.liquid.TankData;
import net.ofatech.technicalcore.domain.liquid.TankType;
import net.ofatech.technicalcore.domain.machine.Access;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.MachineBlock;
import net.ofatech.technicalcore.domain.machine.MachineType;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import net.ofatech.technicalcore.domain.machine.UpgradeType;
import net.ofatech.technicalcore.domain.pipe.ContentKind;
import net.ofatech.technicalcore.domain.pipe.FaceMode;
import net.ofatech.technicalcore.domain.pipe.Filter;
import net.ofatech.technicalcore.domain.pipe.PipeFace;
import net.ofatech.technicalcore.domain.pipe.PipeSave;
import net.ofatech.technicalcore.domain.pipe.PipeType;
import net.ofatech.technicalcore.domain.rule.Finish;
import net.ofatech.technicalcore.domain.rule.JobView;
import net.ofatech.technicalcore.domain.rule.MachineRule;
import net.ofatech.technicalcore.domain.rule.MachineView;
import net.ofatech.technicalcore.domain.rule.Next;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Random play with liquid recipes in a loop of machines, pipes and a tank. Energy is the worth of what lies in tanks,
 * the buffers and the power paid into running jobs. The test notes by itself what each running job took, so it never
 * believes the leftover a job has saved: that one must agree with its note. The sum in sight must never be above what
 * there was, with what running jobs had taken, when the round began. In every third play the machines run on a kind of
 * power of an addon, and in every third on the heat of a line beside them. Neither pays for contents: then the contents
 * alone must never grow. A heat line lies beside the machines in every play, so their recipes give heat into it.
 */
class EnergyLoopTest {

    private static final String LIQUIDS = ContentKind.LIQUIDS;
    private static final List<String> CONTENTS = List.of("test:water", "test:mud", "test:oil");
    private static final List<String> ITEMS = List.of("dirt", "sand", "clay");
    private static final List<String> UPGRADES =
            List.of("cheap", "dear", "many", "big", "lucky", "fast", "saver", "another", "roomy", "likely", "quick");
    private static final int MACHINES = 3;
    private static final int TANK = 3;
    /** Where the hosts of the heat line are, after the tank and its four pipes. */
    private static final int HEAT_LINE = 8;

    private Random random;
    private PlacedBlocks<String> blocks;
    private final Map<Integer, Host> hosts = new HashMap<>();
    private long[] values;
    /** 0 electricity, 1 the power of an addon, 2 heat. */
    private int mode;
    /** The test's own account of the jobs of each machine, in the order they are saved. */
    private final Map<Integer, List<Account>> accounts = new HashMap<>();

    private int compared;

    private final Set<BlockPos> startedNow = new HashSet<>();

    private record Account(Object kind, long paid, long taken) {}

    private int finished;
    // How often the hard cases came up.
    private int inTheTankBlock;
    private int upgradedWhileBusy;
    private int interrupted;
    private int added;
    private int cheated;
    private int heatGiven;
    private final int[] finishedIn = new int[3];
    private final List<RecordingLog> logs = new ArrayList<>();

    // The same work on every run, close to a minute of it, so the default limit fails on a busy PC.
    @Test
    @Timeout(150)
    void energyNeverGrows() {
        for (long seed = 0; seed < 60; seed++) {
            random = new Random(seed);
            mode = (int) (seed % 3);
            hosts.clear();
            accounts.clear();
            for (int round = 0; round < 15; round++) {
                play(seed, round);
            }
        }
        // Or the rule was never put to the test.
        assertThat(finished).isGreaterThan(1_000);
        assertThat(inTheTankBlock).isGreaterThan(100);
        assertThat(upgradedWhileBusy).isGreaterThan(100);
        assertThat(interrupted).isGreaterThan(100);
        cheated = (int) logs.stream()
                .flatMap(log -> log.lines.stream())
                .filter(line -> line.contains("more energy than went into"))
                .count();
        assertThat(cheated).isGreaterThan(100);
        assertThat(added).isGreaterThan(cheated * 2);
        assertThat(compared).isGreaterThan(1_000);
        assertThat(heatGiven).isGreaterThan(100);
        // Each power kind has to do its work, or its plays show nothing.
        assertThat(java.util.Arrays.stream(finishedIn).min().orElseThrow()).isGreaterThan(100);
    }

    private void play(long seed, int round) {
        newValues();
        for (int x = 0; x < MACHINES; x++) {
            Host old = hosts.get(x);
            SavedData data = old == null ? machine() : old.saved;
            Map<String, Object> filled = new HashMap<>(data.values());
            // A machine on heat has no buffer: its energy lies in the line.
            filled.put("Energy", mode == 2 ? 0L : 1_000L);
            // Or a save with jobs that names no kind holds electricity, and the machine stays off.
            filled.put("Power", power());
            List<Object> tanks = new ArrayList<>();
            tanks.add(tank(true, x, 40L * random.nextInt(1, 6)));
            ((List<?>) filled.getOrDefault("Tanks", List.of()))
                    .stream()
                            .filter(each -> !(Boolean) ((Map<?, ?>) each).get("Input"))
                            .forEach(tanks::add);
            filled.put("Tanks", tanks);
            host(x).saved = new SavedData(data.version(), filled);
        }
        for (int x = 0; x < MACHINES; x++) {
            // 6 joules are a degree of the whole line, so it starts at 220 degrees.
            host(HEAT_LINE + x).saved = CableData.FORMAT.write(new CableData(400, Set.of(), 2));
        }
        restart();
        long most = energy() + taken();
        long contents = contents() + taken();
        for (int op = 0; op < 60; op++) {
            String done = play();
            blocks.saveAll();
            if (worth(host(TANK).saved.values()) > 0) {
                inTheTankBlock++;
            }
            long now = energy();
            assertThat(now)
                    .as("seed %s round %s op %s: %s", seed, round, op, done)
                    .isLessThanOrEqualTo(most);
            if (mode != 0) {
                assertThat(contents())
                        .as("contents, seed %s round %s op %s: %s", seed, round, op, done)
                        .isLessThanOrEqualTo(contents);
            }
            // With no job running nothing is out of sight.
            if (hosts.values().stream().noneMatch(EnergyLoopTest::busy)) {
                most = now;
                contents = contents();
            }
        }
    }

    private String play() {
        int x = random.nextInt(MACHINES);
        Host host = hosts.get(x);
        switch (random.nextInt(12)) {
            case 0 -> {
                String item = UPGRADES.get(random.nextInt(UPGRADES.size()));
                boolean working = busy(host);
                if (blocks.addUpgrade(at(x), item, pocket()).isSuccess() && working) {
                    upgradedWhileBusy++;
                }
                return "upgrade " + item + " into " + x;
            }
            case 1 -> {
                blocks.removeUpgrade(at(x), random.nextInt(4), pocket());
                return "upgrade out of " + x;
            }
            case 2 -> {
                interrupted += busy(host) ? 1 : 0;
                blocks.remove(at(x));
                accounts.remove(x);
                Host placed = new Host();
                placed.saved = machine();
                hosts.put(x, placed);
                load(x);
                return "broke " + x;
            }
            case 3 -> {
                interrupted += busy(host) ? 1 : 0;
                restart();
                return "reload";
            }
            case 4 -> {
                newValues();
                restart();
                return "restart with values " + values[0] + " " + values[1] + " " + values[2];
            }
            default -> {
                for (int i = 0; i < MACHINES; i++) {
                    Host each = hosts.get(i);
                    each.outputs.clear();
                    if (each.inputs.size() < 3) {
                        each.inputs.add(ITEMS.get(i));
                    }
                }
                int steps = random.nextInt(1, 40);
                for (int i = 0; i < steps; i++) {
                    step();
                }
                return steps + " steps, " + host.inputs.size() + " items in " + x;
            }
        }
    }

    private String power() {
        return List.of(PowerKind.ELECTRICITY, "test:mana", PowerKind.HEAT).get(mode);
    }

    private void newValues() {
        values = new long[CONTENTS.size()];
        for (int i = 0; i < values.length; i++) {
            // 0 is a content nothing prices.
            values[i] = random.nextInt(8) == 0 ? 0 : random.nextInt(1, 21);
        }
    }

    /** As the server does: everything is saved, and read by lists made anew. */
    private void restart() {
        if (blocks != null) {
            blocks.saveAll();
        }
        RecordingLog log = new RecordingLog();
        logs.add(log);
        AddonLists lists = new AddonLists(new FakeClashes(), log);
        DomainEventBus bus = new DomainEventBus(log);
        bus.subscribe(JobStarted.class, event -> startedNow.add(event.at().pos()));
        bus.subscribe(JobFinished.class, event -> {
            finished++;
            finishedIn[mode]++;
        });
        lists.lines().add("test", "test:heatpipe", 0, () -> LineType.of(PowerKind.HEAT, 2, 10_000));
        lists.powerKinds().add("test", "test:mana", 0, () -> PowerKind.of("Mana", "J"));
        lists.machines()
                .add(
                        "test",
                        "test:washer",
                        0,
                        () -> MachineType.of("Furnace", List.of(MachineType.Tier.of(1_000, 500, Map.of())), 4)
                                .tanks(List.of(
                                        new MachineType.TankSlot(true, LIQUIDS, 400),
                                        new MachineType.TankSlot(false, LIQUIDS, 200)))
                                .power(power())
                                .rule(rule()));
        lists.tanks().add("test", "test:tank", 0, () -> TankType.of(LIQUIDS, 1_000));
        for (int i = 0; i < CONTENTS.size(); i++) {
            long value = values[i];
            if (value > 0) {
                lists.contentEnergies().add("test", CONTENTS.get(i), 0, () -> ContentEnergy.of(value));
            }
        }
        upgrade(lists, "cheap", UpgradeType.ENERGY, -80);
        upgrade(lists, "dear", UpgradeType.ENERGY, 100);
        upgrade(lists, "many", UpgradeType.JOBS, 2);
        upgrade(lists, "big", UpgradeType.CAPACITY, 200);
        upgrade(lists, "lucky", UpgradeType.CHANCE, 50);
        upgrade(lists, "fast", UpgradeType.SPEED, 100);
        // The strengths our own five start with.
        upgrade(lists, "saver", UpgradeType.ENERGY, -20);
        upgrade(lists, "another", UpgradeType.JOBS, 1);
        upgrade(lists, "roomy", UpgradeType.CAPACITY, 100);
        upgrade(lists, "likely", UpgradeType.CHANCE, 20);
        upgrade(lists, "quick", UpgradeType.SPEED, 50);
        for (int i = 0; i < MACHINES; i++) {
            int in = i;
            int out = (i + 1) % MACHINES;
            long takes = 40;
            long gives = random.nextInt(1, 7) * 10L;
            int needs = mode == 2 ? 50 * random.nextInt(0, 4) : 0;
            // On heat a job may give off no hotter than it needs.
            int hot = mode == 2 ? needs : 100 * random.nextInt(1, 4);
            long heat = hot > 20 && random.nextBoolean() ? random.nextInt(1, 200) : 0;
            // Half of them pay exactly what is missing, the rest anything, so some give more than they take.
            long joules = random.nextBoolean()
                    ? Math.max(1, gives * values[out] - takes * values[i] + heat)
                    : random.nextInt(1, 500);
            lists.recipes()
                    .add(
                            "technicalcore",
                            "technicalcore:r" + i,
                            0,
                            () -> heated(
                                    new RecipeType(
                                            "Furnace",
                                            joules,
                                            List.of(new RecipeType.Ingredient(ITEMS.get(in), 1)),
                                            List.of(new RecipeType.Result("bar", 1, 500)),
                                            List.of(new ContentAmount(LIQUIDS, CONTENTS.get(in), takes)),
                                            List.of(new ContentAmount(LIQUIDS, CONTENTS.get(out), gives))),
                                    needs,
                                    heat,
                                    hot));
        }
        // M0 to M1, M1 to the tank to M2, and M2 back to M0.
        int[][] ways = {{0, 1}, {1, TANK}, {TANK, 2}, {2, 0}};
        for (int i = 0; i < ways.length; i++) {
            lists.pipes().add("test", "test:pipe" + i, 0, () -> PipeType.carrying(LIQUIDS, 200));
        }
        blocks = new PlacedBlocks<>("world", "", lists, new TextItems(), bus, log);
        for (int x = 0; x < MACHINES; x++) {
            load(x);
            blocks.load(
                    beside(x),
                    BlockKind.LINE,
                    "test:heatpipe",
                    host(HEAT_LINE + x).saved,
                    Face.UP,
                    host(HEAT_LINE + x));
        }
        Host tank = host(TANK);
        if (tank.saved == null) {
            tank.saved = TankData.FORMAT.write(new MachineBlock<>("test:tank", Access.NOBODY, TankData.EMPTY));
        }
        blocks.load(at(TANK), BlockKind.TANK, "test:tank", tank.saved, Face.UP, tank);
        for (int i = 0; i < ways.length; i++) {
            Host pipe = host(TANK + 1 + i);
            pipe.own.put(Face.EAST, at(ways[i][0]));
            pipe.own.put(Face.WEST, at(ways[i][1]));
            SavedData data = PipeSave.FORMAT.write(new MachineBlock<>(
                    "test:pipe" + i,
                    Access.NOBODY,
                    PipeSave.NEW
                            .with(Face.EAST, PipeFace.of(FaceMode.PULL, Filter.NONE))
                            .with(Face.WEST, PipeFace.of(FaceMode.PUSH, Filter.NONE))));
            blocks.load(at(TANK + 1 + i), BlockKind.PIPE, "test:pipe" + i, data, Face.UP, pipe);
        }
    }

    private static RecipeType heated(RecipeType recipe, int needs, long heat, int hot) {
        RecipeType asked = needs > 0 ? recipe.needsHeat(needs) : recipe;
        return heat > 0 ? asked.givesHeat(heat, hot) : asked;
    }

    /** Addon code that makes jobs up and adds to them, often more than it may. */
    private MachineRule rule() {
        return new MachineRule() {
            @Override
            public Next next(MachineView view) {
                if (random.nextBoolean()) {
                    return Next.usual();
                }
                int x = view.block().at().pos().x();
                RecipeType job = new RecipeType(
                        "Furnace",
                        random.nextInt(1, 1_000),
                        List.of(new RecipeType.Ingredient(ITEMS.get(x), 1)),
                        List.of(),
                        List.of(new ContentAmount(LIQUIDS, CONTENTS.get(x), 40)),
                        List.of(new ContentAmount(LIQUIDS, CONTENTS.get((x + 1) % 3), 10L * random.nextInt(1, 7))));
                long heat = random.nextBoolean() ? random.nextInt(1, 500) : 0;
                return Next.job(heated(job, mode == 2 ? 100 : 0, heat, 100));
            }

            @Override
            public Finish finish(MachineView view, JobView job) {
                if (random.nextBoolean()) {
                    return Finish.giveResults();
                }
                added++;
                int x = view.block().at().pos().x();
                return Finish.add(
                        List.of(),
                        List.of(new ContentAmount(LIQUIDS, CONTENTS.get((x + 1) % 3), random.nextInt(1, 60))));
            }
        };
    }

    private void load(int x) {
        Host host = hosts.get(x);
        blocks.load(at(x), BlockKind.MACHINE, "test:washer", host.saved, Face.UP, host);
    }

    private Host host(int x) {
        return hosts.computeIfAbsent(x, any -> new Host());
    }

    private static void upgrade(AddonLists lists, String item, String value, int by) {
        lists.upgrades()
                .add("test", "test:" + item, 0, () -> UpgradeType.of(item).change(value, by));
    }

    private SavedData machine() {
        return new SavedData(
                3,
                Map.of(
                        "Type",
                        "test:washer",
                        "Private",
                        false,
                        "Tier",
                        1,
                        "Upgrades",
                        List.of(),
                        "PaidForTier",
                        List.of(),
                        "Energy",
                        0L,
                        "Jobs",
                        List.of(),
                        "Tanks",
                        List.of(),
                        "Power",
                        power()));
    }

    private Map<String, Object> tank(boolean input, int content, long amount) {
        Map<String, Object> saved = new HashMap<>(Map.of(
                "Input", input, "Index", 0, "Kind", LIQUIDS, "Content", CONTENTS.get(content), "Amount", amount));
        if (values[content] > 0) {
            saved.put("Worth", values[content]);
        }
        return saved;
    }

    private static boolean busy(Host host) {
        return host.saved != null && host.saved.values().get("Jobs") instanceof List<?> jobs && !jobs.isEmpty();
    }

    /** One step, with the account of the jobs it started and ended. */
    private void step() {
        blocks.saveAll();
        Map<Integer, List<?>> tanks = new HashMap<>();
        for (int x = 0; x < MACHINES; x++) {
            tanks.put(x, saved(hosts.get(x), "Tanks"));
        }
        long line = heatInLine();
        startedNow.clear();
        blocks.step(50);
        blocks.saveAll();
        for (int x = 0; x < MACHINES; x++) {
            note(x, tanks.get(x));
        }
        heatGiven += heatInLine() > line ? 1 : 0;
    }

    private long heatInLine() {
        long sum = 0;
        for (int x = 0; x < MACHINES; x++) {
            Host host = hosts.get(HEAT_LINE + x);
            sum += host.saved == null ? 0 : number(host.saved.values(), "Energy");
        }
        return sum;
    }

    private void note(int x, List<?> tanksBefore) {
        List<Account> old = new ArrayList<>(accounts.getOrDefault(x, List.of()));
        List<Account> now = new ArrayList<>();
        boolean started = startedNow.contains(at(x));
        for (Object each : saved(hosts.get(x), "Jobs")) {
            Map<?, ?> job = (Map<?, ?>) each;
            Object kind = List.of(job.get("Joules"), job.get("Ingredients"), job.get("Used"));
            long paid = number(job, "Paid");
            // The machine turns its job list, so place says nothing. Each job must answer for one note of the test,
            // or be the one job this step started, and each only once: the one with this leftover, if there is one.
            List<Account> may = new ArrayList<>(
                    old.stream().filter(account -> goesOn(account, kind, paid)).toList());
            Account fresh = started ? new Account(kind, -1, takes(job, tanksBefore)) : null;
            if (fresh != null) {
                may.add(fresh);
            }
            Account before = may.stream()
                    .max(Comparator.<Account, Boolean>comparing(account -> saysLeft(job, account.taken()))
                            .thenComparingLong(Account::paid))
                    .orElseThrow(() -> new AssertionError("a job from nowhere: " + job));
            if (!old.remove(before)) {
                started = false;
            }
            long taken = before.taken();
            now.add(new Account(kind, paid, taken));
            if (!Boolean.TRUE.equals(job.get("Finished"))) {
                long left = left(job, taken);
                assertThat(number(job, "Spare")).as("saved leftover of %s", job).isEqualTo(left);
                compared++;
            } else {
                assertThat(made(job) - counted(job)).as("given by %s", job).isLessThanOrEqualTo(taken);
                if (number(job, "Heat") > 0) {
                    assertThat(made(job) + number(job, "Heat") - paid(job))
                            .as("heat given by %s", job)
                            .isLessThanOrEqualTo(taken);
                }
            }
        }
        accounts.put(x, now);
    }

    private boolean saysLeft(Map<?, ?> job, long taken) {
        return number(job, "Spare") == left(job, taken);
    }

    /** What may still be added to a job in contents. */
    private long left(Map<?, ?> job, long taken) {
        long contents = counted(job) + taken - made(job);
        long heat = number(job, "Heat");
        return heat == 0 ? contents : Math.min(contents, paid(job) + taken - made(job) - heat);
    }

    /** What of the power a job pays may come out again at all. */
    private long paid(Map<?, ?> job) {
        return mode == 1 ? 0 : number(job, "Joules");
    }

    /** What of the power a job pays may come out again in contents. */
    private long counted(Map<?, ?> job) {
        return mode != 0 ? 0 : number(job, "Joules");
    }

    private static boolean goesOn(Account account, Object kind, long paid) {
        // A step pays no job more than 250: 500 W at the most the speed upgrades give.
        return account.kind().equals(kind) && paid >= account.paid() && paid <= account.paid() + 250;
    }

    /** What a job that just started took out of the input tanks, as they were before. */
    private long takes(Map<?, ?> job, List<?> tanks) {
        long sum = 0;
        for (Object each : (List<?>) job.get("Used")) {
            Map<?, ?> used = (Map<?, ?>) each;
            long worth = tanks.stream()
                    .map(tank -> (Map<?, ?>) tank)
                    .filter(tank ->
                            (Boolean) tank.get("Input") && used.get("Content").equals(tank.get("Content")))
                    .mapToLong(tank -> number(tank, "Worth"))
                    .findFirst()
                    .orElseThrow();
            sum += number(used, "Amount") * Math.min(worth, values[CONTENTS.indexOf((String) used.get("Content"))]);
        }
        return sum;
    }

    private long taken() {
        return accounts.values().stream()
                .flatMap(List::stream)
                .mapToLong(Account::taken)
                .sum();
    }

    private static long made(Map<?, ?> job) {
        return job.get("Made") instanceof List<?> made
                ? made.stream()
                        .mapToLong(each -> number((Map<?, ?>) each, "Amount") * number((Map<?, ?>) each, "Worth"))
                        .sum()
                : 0;
    }

    private static List<?> saved(Host host, String key) {
        return host.saved != null && host.saved.values().get(key) instanceof List<?> list ? list : List.of();
    }

    private long energy() {
        long sum = 0;
        for (Host host : hosts.values()) {
            if (host.saved == null) {
                continue;
            }
            Map<String, Object> saved = host.saved.values();
            // "Heat" is what a machine has still to give off.
            sum += number(saved, "Energy") + number(saved, "Heat") + worth(saved);
            if (saved.get("Tanks") instanceof List<?> tanks) {
                sum += tanks.stream().mapToLong(tank -> worth((Map<?, ?>) tank)).sum();
            }
            if (saved.get("Jobs") instanceof List<?> jobs) {
                sum += jobs.stream()
                        .mapToLong(job -> number((Map<?, ?>) job, "Paid"))
                        .sum();
            }
        }
        return sum;
    }

    /** The energy in every tank. */
    private long contents() {
        long sum = 0;
        for (Host host : hosts.values()) {
            if (host.saved == null) {
                continue;
            }
            sum += worth(host.saved.values());
            if (host.saved.values().get("Tanks") instanceof List<?> tanks) {
                sum += tanks.stream().mapToLong(tank -> worth((Map<?, ?>) tank)).sum();
            }
        }
        return sum;
    }

    private static long worth(Map<?, ?> saved) {
        return number(saved, "Amount") * number(saved, "Worth");
    }

    private static long number(Map<?, ?> saved, String key) {
        return saved.get(key) instanceof Number number ? number.longValue() : 0;
    }

    private static BlockPos at(int x) {
        return new BlockPos(x, 0, 0);
    }

    private static BlockPos beside(int x) {
        return new BlockPos(x, 0, 1);
    }

    private static MachineActions.Purse<String> pocket() {
        return new MachineActions.Purse<>() {
            @Override
            public void give(String stack) {}

            @Override
            public void giveNew(String item) {}

            @Override
            public Optional<List<String>> take(Map<String, Integer> items) {
                return Optional.of(List.copyOf(items.keySet()));
            }
        };
    }
}
