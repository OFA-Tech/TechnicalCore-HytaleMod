package net.ofatech.technicalcore.domain.machine;

import static org.assertj.core.api.Assertions.assertThat;

import net.ofatech.technicalcore.domain.line.BlockPos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class BlockAddressTest {

    @ParameterizedTest
    @ValueSource(strings = {"default", "my world", "a:b"})
    void whatIsShownCanBeTypedBack(String world) {
        BlockAddress address = new BlockAddress(world, new BlockPos(10, 64, -3));

        assertThat(BlockAddress.parse(address.toString())).contains(address);
    }

    @Test
    void looksLikeWorldAndPosition() {
        assertThat(new BlockAddress("default", new BlockPos(10, 64, -3))).hasToString("default:10,64,-3");
    }

    @ParameterizedTest
    @ValueSource(strings = {"default", "my world", "a:b"})
    void aBlockOnSomethingThatMovesCanBeTypedBackToo(String world) {
        BlockAddress address = new BlockAddress(world, "ship-7", new BlockPos(10, 64, -3));

        assertThat(BlockAddress.parse(address.toString())).contains(address);
    }

    @Test
    void theSamePositionOnAShipIsAnotherAddress() {
        BlockPos pos = new BlockPos(10, 64, -3);

        assertThat(new BlockAddress("default", "ship-7", pos)).isNotEqualTo(new BlockAddress("default", pos));
        assertThat(new BlockAddress("default", "ship-7", pos)).hasToString("default[ship-7]:10,64,-3");
        assertThat(new BlockAddress("default", pos).grid()).isEmpty();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(
            strings = {"", "default", ":1,2,3", "default:1,2", "default:1,2,3,4", "default:a,2,3", "w:1,2,99999999999"})
    void anythingElseIsNoAddress(String text) {
        assertThat(BlockAddress.parse(text)).isEmpty();
    }
}
