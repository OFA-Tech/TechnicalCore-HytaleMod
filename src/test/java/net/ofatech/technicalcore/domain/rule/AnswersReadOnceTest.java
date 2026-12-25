package net.ofatech.technicalcore.domain.rule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.List;
import net.ofatech.technicalcore.domain.guard.DomainException;
import net.ofatech.technicalcore.domain.liquid.ContentAmount;
import net.ofatech.technicalcore.domain.machine.RecipeType;
import org.junit.jupiter.api.Test;

/** An addon's list may answer differently each time it is read, so what was checked has to be what is kept. */
class AnswersReadOnceTest {

    @Test
    void anAdditionKeepsWhatWasChecked() {
        var certain = new RecipeType.Result("ore", 1, 1_000);
        var chanced = new RecipeType.Result("ore", 1, 500);
        List<RecipeType.Result> shifty = new AbstractList<>() {
            private int reads;

            @Override
            public RecipeType.Result get(int index) {
                return reads++ == 0 ? certain : chanced;
            }

            @Override
            public int size() {
                return 1;
            }
        };

        assertThat(Finish.add(shifty, List.of()).items()).containsExactly(certain);
    }

    @Test
    void aJobCannotGrowPastItsLimitAfterTheCheck() {
        List<ContentAmount> many = new ArrayList<>();
        for (int i = 0; i <= RecipeType.MAX_INGREDIENTS; i++) {
            many.add(new ContentAmount("liquid", "test:" + i, 1));
        }
        List<ContentAmount> shifty = new AbstractList<>() {
            private boolean asked;

            @Override
            public ContentAmount get(int index) {
                return many.get(index);
            }

            @Override
            public int size() {
                boolean first = !asked;
                asked = true;
                return first ? 1 : many.size();
            }
        };
        var result = List.of(new RecipeType.Result("ore", 1, 1_000));

        assertThatThrownBy(() -> new RecipeType("bench", 1, List.of(), result, shifty, List.of()))
                .isInstanceOf(DomainException.class);
    }
}
