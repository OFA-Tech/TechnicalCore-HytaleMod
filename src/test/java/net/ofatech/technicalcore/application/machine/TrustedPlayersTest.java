package net.ofatech.technicalcore.application.machine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.ofatech.technicalcore.application.addon.AddonLists;
import net.ofatech.technicalcore.application.event.DomainEventBus;
import net.ofatech.technicalcore.domain.energy.PowerKind;
import net.ofatech.technicalcore.domain.line.BlockPos;
import net.ofatech.technicalcore.domain.line.Face;
import net.ofatech.technicalcore.domain.machine.BlockKind;
import net.ofatech.technicalcore.domain.machine.MachineFormats;
import net.ofatech.technicalcore.domain.machine.StoreType;
import net.ofatech.technicalcore.domain.model.PlayerId;
import net.ofatech.technicalcore.domain.model.PlayerInfo;
import net.ofatech.technicalcore.domain.save.SavedData;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.FakePlayerData;
import net.ofatech.technicalcore.fakes.FakePlayers;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

/** A private battery and who besides its owner may use it. */
class TrustedPlayersTest {

    private static final String BATTERY = "test:battery";
    private static final BlockPos AT = new BlockPos(0, 0, 0);
    private static final PlayerId OWNER = PlayerId.of(new UUID(1, 2));
    private static final PlayerId FRIEND = PlayerId.of(new UUID(3, 4));
    private static final PlayerId STRANGER = PlayerId.of(new UUID(5, 6));

    private final RecordingLog log = new RecordingLog();
    private final AddonLists lists = new AddonLists(new FakeClashes(), log);
    private final FakePlayers players = new FakePlayers();
    private final PlayerNames names = new PlayerNames(players, new FakePlayerData());
    private PlacedBlocks<String> blocks = grid();

    TrustedPlayersTest() {
        lists.stores().add("test", BATTERY, 0, () -> StoreType.of(PowerKind.ELECTRICITY, 1_000, 100));
        online(OWNER, "Owner");
        online(FRIEND, "Friend");
        online(STRANGER, "Stranger");
        place(null, OWNER);
        blocks.setPrivate(AT, true);
    }

    @Test
    void aTrustedPlayerMayUseButNotChangeOrBreak() {
        assertThat(trust(OWNER, FRIEND)).isNull();

        assertThat(actions().view(visitor(FRIEND, false)).isSuccess()).isTrue();
        assertThat(actions().setPrivate(visitor(FRIEND, false), false).error().code())
                .isEqualTo("Machine.NotOwner");
        assertThat(trust(FRIEND, STRANGER)).isEqualTo("Machine.NotOwner");
        assertThat(actions().untrust(visitor(FRIEND, false), FRIEND).error().code())
                .isEqualTo("Machine.NotOwner");
        assertThat(blocks.access(AT).breakBlock(FRIEND, false).error().code()).isEqualTo("Machine.PrivateBreak");
    }

    @Test
    void aStrangerStaysOut() {
        trust(OWNER, FRIEND);

        assertThat(actions().view(visitor(STRANGER, false)).error().code()).isEqualTo("Machine.Private");
    }

    @Test
    void onlyWhoMayChangeTheBlockSeesTheListScreen() {
        trust(OWNER, FRIEND);

        assertThat(actions().trustList(visitor(OWNER, false), names).value())
                .extracting(TrustList.Row::name)
                .containsExactly("Friend", "Stranger");
        assertThat(actions().trustList(visitor(FRIEND, false), names).error().code())
                .isEqualTo("Machine.NotOwner");
    }

    @Test
    void removingSomebodyCountsFromTheirNextClick() {
        trust(OWNER, FRIEND);
        var theirs = actions();

        assertThat(actions().untrust(visitor(OWNER, false), FRIEND).isSuccess()).isTrue();

        assertThat(theirs.view(visitor(FRIEND, false)).error().code()).isEqualTo("Machine.Private");
    }

    @Test
    void anAdminMayChangeTheList() {
        assertThat(actions().trust(visitor(STRANGER, true), FRIEND, names).isSuccess())
                .isTrue();

        assertThat(blocks.access(AT).trusted()).containsExactly(FRIEND);
    }

    @Test
    void onlyAPrivateBlockTakesAList() {
        blocks.setPrivate(AT, false);

        assertThat(trust(OWNER, FRIEND)).isEqualTo("Machine.NotPrivate");
        assertThat(actions().untrust(visitor(OWNER, false), FRIEND).error().code())
                .isEqualTo("Machine.NotPrivate");
    }

    @Test
    void onlySomebodyOnlineCanBeAddedAndAnyoneListedCanBeRemoved() {
        players.leave(FRIEND);
        assertThat(trust(OWNER, FRIEND)).isEqualTo("Machine.NotOnline");

        online(FRIEND, "Friend");
        trust(OWNER, FRIEND);
        players.leave(FRIEND);

        assertThat(names.name(FRIEND)).isEqualTo("Friend");
        assertThat(actions().untrust(visitor(OWNER, false), FRIEND).isSuccess()).isTrue();
        assertThat(blocks.access(AT).trusted()).isEmpty();
    }

    @Test
    void theOwnerIsNotOnTheirOwnList() {
        assertThat(trust(OWNER, OWNER)).isEqualTo("Machine.IsOwner");
    }

    @Test
    void sixteenNamesFitAndAddingOneTwiceTakesNoRoom() {
        for (int i = 0; i < 16; i++) {
            PlayerId other = player(i);
            online(other, "p" + i);
            assertThat(trust(OWNER, other)).isNull();
        }

        assertThat(trust(OWNER, player(0))).isNull();
        assertThat(trust(OWNER, FRIEND)).isEqualTo("Machine.TrustedFull");
        assertThat(blocks.access(AT).trusted()).hasSize(16);
    }

    @Test
    void theListIsStillThereAfterARestart() {
        trust(OWNER, FRIEND);

        SavedData saved = blocks.unload(AT);
        blocks = grid();
        load(saved);

        assertThat(blocks.access(AT).trusted()).containsExactly(FRIEND);
    }

    @Test
    void aBlockSavedBeforeThereWereListsTrustsNobody() {
        Map<String, Object> old = new HashMap<>();
        old.put("Type", BATTERY);
        old.put("Owner", OWNER.toString());
        old.put("Private", true);
        old.put("Energy", 0L);

        blocks = grid();
        load(new SavedData(1, old));

        assertThat(blocks.access(AT).owner()).isEqualTo(OWNER);
        assertThat(blocks.access(AT).trusted()).isEmpty();
        assertThat(MachineFormats.BATTERY.read(new SavedData(1, old)).value().isSuccess())
                .isTrue();
    }

    @Test
    void placedAgainByTheSameOwnerItKeepsTheList() {
        trust(OWNER, FRIEND);
        SavedData item = blocks.remove(AT).orElseThrow().item().orElseThrow();

        place(item, OWNER);

        assertThat(blocks.access(AT).trusted()).containsExactly(FRIEND);
    }

    /** The other way round: the game could give the block its item's data before it says who placed it. */
    @Test
    void theOwnerIsToldAfterTheDataAndTheListStays() {
        trust(OWNER, FRIEND);
        SavedData item = blocks.remove(AT).orElseThrow().item().orElseThrow();

        load(item);
        blocks.own(AT, OWNER);

        assertThat(blocks.access(AT).trusted()).containsExactly(FRIEND);
    }

    @Test
    void placedBySomebodyElseItStartsEmptyAndStaysEmpty() {
        trust(OWNER, FRIEND);
        SavedData item = blocks.remove(AT).orElseThrow().item().orElseThrow();

        place(item, STRANGER);
        assertThat(blocks.access(AT).owner()).isEqualTo(STRANGER);
        assertThat(blocks.access(AT).trusted()).isEmpty();

        var again = blocks.remove(AT).orElseThrow().item();
        place(again.orElse(null), OWNER);
        assertThat(blocks.access(AT).trusted()).isEmpty();
    }

    @Test
    void aChargedBlockPlacedBySomebodyElseKeepsItsChargeAndTrustsNobody() {
        blocks = grid();
        load(new SavedData(
                1,
                Map.of(
                        "Type",
                        BATTERY,
                        "Owner",
                        OWNER.toString(),
                        "Private",
                        true,
                        "Trusted",
                        List.of(FRIEND.toString()),
                        "Energy",
                        500L)));
        SavedData item = blocks.remove(AT).orElseThrow().item().orElseThrow();

        place(item, STRANGER);

        assertThat(blocks.access(AT).owner()).isEqualTo(STRANGER);
        assertThat(blocks.access(AT).trusted()).isEmpty();
        assertThat(blocks.remove(AT).orElseThrow().item().orElseThrow().values())
                .containsEntry("Energy", 500L)
                .doesNotContainKey("Trusted");
    }

    @Test
    void aBlockWithoutAListStillDropsAPlainItem() {
        assertThat(blocks.remove(AT).orElseThrow().item()).isEmpty();
    }

    @Test
    void theScreenListsTheTrustedFirstAndThenWhoCouldBeAdded() {
        trust(OWNER, FRIEND);

        assertThat(rows())
                .containsExactly(
                        new TrustList.Row(FRIEND, "Friend", true), new TrustList.Row(STRANGER, "Stranger", false));

        players.leave(FRIEND);
        assertThat(rows()).contains(new TrustList.Row(FRIEND, "Friend", true));
    }

    @Test
    void aFullListOffersNobodyMore() {
        for (int i = 0; i < 16; i++) {
            online(player(i), "p" + i);
            trust(OWNER, player(i));
        }

        assertThat(rows()).hasSize(16).allMatch(TrustList.Row::trusted);
    }

    @Test
    void theScreenNamesAtMostFiftyToAdd() {
        for (int i = 0; i < 60; i++) {
            online(player(i), "p" + i);
        }

        assertThat(rows()).hasSize(50);
    }

    private List<TrustList.Row> rows() {
        return new ArrayList<>(TrustList.rows(blocks.access(AT), names));
    }

    private static PlayerId player(int i) {
        return PlayerId.of(new UUID(9, i));
    }

    private void online(PlayerId id, String name) {
        players.join(new PlayerInfo(id, name));
    }

    private PlacedBlocks<String> grid() {
        return new PlacedBlocks<>("world", "", lists, new PlacedBlocksTest.TextItems(), new DomainEventBus(log), log);
    }

    private void load(SavedData saved) {
        blocks.load(AT, BlockKind.STORE, BATTERY, saved, Face.EAST, new PlacedBlocksTest.Host());
    }

    /** As the game does it: an empty block, its owner, then the data of the item. */
    private void place(SavedData item, PlayerId placer) {
        load(null);
        blocks.own(AT, placer);
        if (item != null) {
            load(blocks.replace(AT, BlockKind.STORE, BATTERY, item));
        }
    }

    /** @return the code of the refusal, or null if it was done */
    private String trust(PlayerId by, PlayerId other) {
        var done = actions().trust(visitor(by, false), other, names);
        return done.isSuccess() ? null : done.error().code();
    }

    private MachineActions<String> actions() {
        return new MachineActions<>(blocks, AT);
    }

    private static MachineActions.Visitor visitor(PlayerId player, boolean admin) {
        return new MachineActions.Visitor(player, admin, 2, 5);
    }
}
