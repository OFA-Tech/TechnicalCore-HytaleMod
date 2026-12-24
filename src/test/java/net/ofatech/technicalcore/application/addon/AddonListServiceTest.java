package net.ofatech.technicalcore.application.addon;

import static org.assertj.core.api.Assertions.assertThat;

import net.ofatech.controlcore.domain.model.text.Text;
import net.ofatech.technicalcore.api.AddonList;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.fakes.FakeClashes;
import net.ofatech.technicalcore.fakes.RecordingLog;
import org.junit.jupiter.api.Test;

class AddonListServiceTest {

    private final RecordingLog log = new RecordingLog();
    private final AddonList<String> list = new AddonListService<>(
            new FakeClashes().table("technicalcore:machines", Text.of("Machines")), "machine", log, () -> {});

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
}
