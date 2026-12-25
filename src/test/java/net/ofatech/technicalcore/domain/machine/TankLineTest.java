package net.ofatech.technicalcore.domain.machine;

import static org.assertj.core.api.Assertions.assertThat;

import net.ofatech.technicalcore.domain.liquid.Contents;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TankLineTest {

    @ParameterizedTest
    @CsvSource({
        "true, test:water, 5, 100, tankIn, false",
        "false, test:water, 5, 100, tankOut, false",
        "true, , 0, 100, tankInEmpty, false",
        "false, , 0, 100, tankOutEmpty, false",
        "true, test:water, 5, 0, tankInKept, false",
        "false, test:water, 5, 0, tankOutKept, false",
        "false, test:water, 100, 100, tankOut, false",
        "false, test:water, 101, 100, tankOut, true"
    })
    void aTankSaysItsSideAndWhetherItIsEmptyOrTooSmall(
            boolean input, String content, long amount, long capacity, String key, boolean over) {
        TankLine line = new TankLine(input, new Contents("test:liquids", content, amount, capacity, "L", 1));

        assertThat(line.textKey()).isEqualTo("technicalcore.ui." + key);
        assertThat(line.over()).isEqualTo(over);
    }
}
