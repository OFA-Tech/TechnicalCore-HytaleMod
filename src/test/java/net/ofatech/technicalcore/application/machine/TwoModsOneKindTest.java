package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.ofatech.controlcore.api.AddonTable;
import net.ofatech.controlcore.api.Clash;
import net.ofatech.controlcore.api.ClashesApi;
import net.ofatech.controlcore.application.clashes.ClashesService;
import net.ofatech.controlcore.application.clashes.LogClashesOnStart;
import net.ofatech.controlcore.application.settings.ModNames;
import net.ofatech.controlcore.application.text.Texts;
import net.ofatech.controlcore.domain.event.ServerStarted;
import net.ofatech.controlcore.domain.model.PlayerId;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.controlcore.domain.ports.game.Players;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.Host;
import net.ofatech.technicalcore.application.machine.PlacedBlocksTest.TextItems;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.LineType;
import net.ofatech.technicalcore.domain.machine.SourceType;
import net.ofatech.technicalcore.domain.machine.StoreType;
import net.ofatech.technicalcore.domain.rule.Share;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/**
 * Two mods add a kind of power under one id. This runs ControlCore's real clash service, past its API, because the fake
 * writes no log: the line is ControlCore's. A change inside ControlCore may break the set-up here.
 */
class TwoModsOneKindTest {

    private static final String MANA = "test:mana";

    private final List<String> serverLog = new ArrayList<>();
    private final ClashesService clashes = clashes();
    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(api(), log);
    private final PlacedBlocks<String> blocks =
            new PlacedBlocks<>("world", "", lists, new TextItems(), new DomainEventBus(log), log);
    private final PowerKind alpha = PowerKind.of("Alpha mana", "J");
    private final PowerKind beta = PowerKind.of("Beta mana", "J");

    @Test
    void theSecondModIsLoggedAndTheFirstKeepsWorking() {
        lists.powerKinds().add("alpha", MANA, 0, () -> alpha);
        build();
        run(1_000);
        lists.powerKinds().add("beta", MANA, 0, () -> beta);
        new LogClashesOnStart(clashes).handle(new ServerStarted());
        long before = stored();

        run(1_000);

        assertThat(serverLog).singleElement().asString().contains(MANA, "Alpha wins over Beta");
        assertThat(lists.powerKinds().find(MANA)).containsSame(alpha);
        assertThat(stored()).isGreaterThan(before);
    }

    /** ControlCore's rule: priority, then the mod id in the alphabet. Which came first does not count. */
    @Test
    void aLaterModThatSortsFirstTakesTheKindOverAndTheBlocksRunOn() {
        new LogClashesOnStart(clashes).handle(new ServerStarted());
        lists.powerKinds().add("beta", MANA, 0, () -> beta);
        build();
        run(1_000);
        lists.powerKinds().add("alpha", MANA, 0, () -> alpha);
        long before = stored();

        run(1_000);

        assertThat(serverLog).singleElement().asString().contains(MANA);
        assertThat(lists.powerKinds().find(MANA)).containsSame(alpha);
        assertThat(stored()).isGreaterThan(before);
    }

    private void build() {
        lists.sources()
                .add("test", "test:well", 0, () -> SourceType.of(MANA, 200).rule(view -> Share.FULL));
        lists.lines().add("test", "test:vein", 0, () -> LineType.of(MANA, 100, 10_000));
        lists.stores().add("test", "test:gem", 0, () -> StoreType.of(MANA, 100_000, 10_000));
        blocks.load(at(0), BlockKind.SOURCE, "test:well", null, Face.UP, new Host());
        blocks.load(at(1), BlockKind.LINE, "test:vein", null, Face.UP, new Host());
        blocks.load(at(2), BlockKind.STORE, "test:gem", null, Face.UP, new Host());
    }

    private long stored() {
        return blocks.readout(at(2)).orElseThrow().energy();
    }

    private void run(int millis) {
        for (int i = 0; i < millis; i += 50) {
            blocks.step(50);
        }
    }

    private static BlockPos at(int x) {
        return new BlockPos(x, 0, 0);
    }

    private ClashesService clashes() {
        Map<String, String> texts = Map.of(
                "controlcore.clashes.logged", "Clash in {table}, {clash}",
                "controlcore.clashes.line", "entry {entry}: {winner} wins over {losers}",
                "controlcore.clashes.by_mod_id", "{mod} (same priority)");
        Players players = (Players) Proxy.newProxyInstance(
                Players.class.getClassLoader(), new Class<?>[] {Players.class}, (proxy, method, args) -> null);
        return new ClashesService(
                new ModNames(),
                null,
                new Texts((language, key) -> Optional.ofNullable(texts.get(key)), players),
                new net.ofatech.controlcore.domain.ports.system.Log() {
                    @Override
                    public void debug(String message) {}

                    @Override
                    public void info(String message) {
                        serverLog.add(message);
                    }

                    @Override
                    public void warn(String message) {
                        serverLog.add(message);
                    }

                    @Override
                    public void error(String message, Throwable cause) {
                        serverLog.add(message);
                    }
                });
    }

    private ClashesApi api() {
        return new ClashesApi() {
            @Override
            public ClashesApi actingFor(PlayerId player) {
                return this;
            }

            @Override
            public <T> AddonTable<T> table(String id, Text name) {
                return clashes.table(id, name);
            }

            @Override
            public List<Clash> list() {
                return clashes.list(Optional.empty());
            }
        };
    }
}
