package net.ofatech.technicalcore.application.addon;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.technicalcore.api.AddonList;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class AddonListServiceTest {

    private final RecordingLog log = new RecordingLog();
    private final AddonList<String> list = new AddonListService<>(
            new FakeClashes().table("technicalcore:machines", Text.of("Machines")), "machine", log, id -> {});

    @Test
    void aReplacedEntryIsWarnedAboutAgain() {
        var lists = new AddonLists(new FakeClashes(), log);
        var type = net.ofatech.technicalcore.domain.machine.RecipeType.of(
                "Press",
                1,
                List.of(new net.ofatech.technicalcore.domain.machine.RecipeType.Ingredient("rock", 1)),
                List.of(new net.ofatech.technicalcore.domain.machine.RecipeType.Result("sand", 1, 1_000)));
        var first = lists.recipes().add("mymod", "mymod:r", 0, () -> type);
        lists.warnOnce(AddonLists.RECIPES, "mymod:r", "pipes", "first");
        lists.warnOnce(AddonLists.RECIPES, "mymod:r", "pipes", "first");
        first.close();
        lists.recipes().add("mymod", "mymod:r", 0, () -> type);
        lists.warnOnce(AddonLists.RECIPES, "mymod:r", "pipes", "second");

        assertThat(log.lines)
                .filteredOn(line -> line.matches(".*(first|second)"))
                .hasSize(2);
    }

    @Test
    void anAddedEntryIsFoundUntilItIsTakenOut() {
        var added = list.add("mymod", "mymod:crusher", 0, () -> "crusher");

        assertThat(list.find("mymod:crusher")).contains("crusher");
        added.close();
        assertThat(list.find("mymod:crusher")).isEmpty();
    }

    @Test
    void aBrokenEntryIsSkippedAndReportedByNameWhileTheOthersLoad() {
        var broken = list.add("mymod", "mymod:broken", 0, () -> {
            throw new DomainException("A machine needs at least 1 W");
        });
        list.add("mymod", "mymod:crusher", 0, () -> "crusher");

        assertThat(list.all()).containsOnlyKeys("mymod:crusher");
        assertThat(log.lines)
                .containsExactly("WARN Skipped machine mymod:broken from mymod: A machine needs at least 1 W");
        broken.close();
    }

    @Test
    void anEntryOfAnAddonBuiltForAnotherVersionCostsOnlyItself() {
        list.add("mymod", "mymod:old", 0, () -> {
            throw new NoSuchMethodError("gone");
        });
        list.add("mymod", "mymod:endless", 0, () -> {
            throw new StackOverflowError();
        });
        list.add("mymod", "mymod:crusher", 0, () -> "crusher");

        assertThat(list.all()).containsOnlyKeys("mymod:crusher");
        assertThat(log.contains("Skipped machine mymod:old from mymod")).isTrue();
    }

    @Test
    void anEntryThatIsNullIsSkippedToo() {
        list.add("mymod", "mymod:nothing", 0, () -> null);

        assertThat(list.all()).isEmpty();
        assertThat(log.contains("Skipped machine mymod:nothing from mymod")).isTrue();
    }

    @Test
    void anIdWithoutItsModIsSkipped() {
        list.add("mymod", "crusher", 0, () -> "crusher");

        assertThat(list.all()).isEmpty();
        assertThat(log.contains("Skipped machine crusher from mymod")).isTrue();
    }

    @Test
    void aBrokenReplacementLeavesTheOriginalInUse() {
        list.add("mymod", "mymod:crusher", 0, () -> "original");
        list.add("other", "mymod:crusher", 5, () -> {
            throw new IllegalStateException("no config");
        });

        assertThat(list.find("mymod:crusher")).contains("original");
    }

    @Test
    void anotherErrorOfTheSameClassIsWrittenButOnlyAFewOfThem() {
        RecordingLog log = new RecordingLog();
        var lists = new net.ofatech.technicalcore.application.addon.AddonLists(new FakeClashes(), log);

        lists.skip("recipes", "test:r", new IllegalStateException("first"));
        lists.skip("recipes", "test:r", new IllegalStateException("first"));
        lists.skip("recipes", "test:r", new IllegalStateException("second"));
        assertThat(log.lines).hasSize(2);

        for (int i = 0; i < 100; i++) {
            lists.skip("recipes", "test:r", new IllegalStateException("at " + i));
        }
        assertThat(log.lines).hasSize(5);

        lists.skip("recipes", "test:long", new IllegalStateException("x".repeat(5_000)));
        assertThat(log.lines.getLast()).hasSizeLessThan(300);
    }
}
