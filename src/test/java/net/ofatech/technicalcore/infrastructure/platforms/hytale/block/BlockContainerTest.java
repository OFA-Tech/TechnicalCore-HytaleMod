package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import static org.assertj.core.api.Assertions.assertThat;

import com.hypixel.hytale.server.core.asset.type.item.config.Item;
import com.hypixel.hytale.server.core.inventory.ItemStack;
import com.hypixel.hytale.server.core.inventory.container.SimpleItemContainer;
import com.hypixel.hytale.server.core.inventory.transaction.ClearTransaction;
import com.hypixel.hytale.server.core.util.FillerBlockUtil;
import net.ofatech.technicalcore.application.machine.SlotMove;
import net.ofatech.technicalcore.domain.line.BlockPos;
import org.junit.jupiter.api.Test;

class BlockContainerTest {

    @Test
    void everyCellOfALargeBlockLeadsToItsMainBlock() {
        BlockPos main = new BlockPos(-3, 64, 31);

        assertThat(BlockContainer.mainBlock(main, FillerBlockUtil.NO_FILLER)).isEqualTo(main);
        assertThat(BlockContainer.mainBlock(new BlockPos(-2, 65, 30), FillerBlockUtil.pack(1, 1, -1)))
                .isEqualTo(main);
    }

    @Test
    void stockCountsAllStacksWithoutMovingAny() {
        ItemStack copper = new Stack("Ingredient_Bar_Copper", 4);
        ItemStack iron = new Stack("Ingredient_Bar_Iron", 7);
        ItemStack moreCopper = new Stack("Ingredient_Bar_Copper", 13);
        var chest = new SimpleItemContainer((short) 5) {
            {
                internal_setSlot((short) 0, copper);
                internal_setSlot((short) 2, iron);
                internal_setSlot((short) 4, moreCopper);
            }

            @Override
            public ClearTransaction clear() {
                for (short slot = 0; slot < getCapacity(); slot++) {
                    internal_removeSlot(slot);
                }
                return null;
            }
        };
        assertThat(BlockContainer.count(chest)).isEqualTo(24);
        assertThat(chest.getItemStack((short) 0) == copper)
                .as("first stack stays where it is")
                .isTrue();
        assertThat(chest.getItemStack((short) 1)).isNull();
        assertThat(chest.getItemStack((short) 2) == iron)
                .as("second stack stays where it is")
                .isTrue();
        assertThat(chest.getItemStack((short) 3)).isNull();
        assertThat(chest.getItemStack((short) 4) == moreCopper)
                .as("last stack stays where it is")
                .isTrue();
    }

    @Test
    void aCollectorStillCollectsAfterThePageProtectedItsSlots() {
        var slots = new SimpleItemContainer((short) 2);
        var bag = new SimpleItemContainer((short) 1);
        MachineSlots.move(new SlotMove(SlotMove.Side.BLOCK, 0, SlotMove.Side.BAG, SlotMove.ANYWHERE), slots, 0, bag);

        var iron = new Stack("Ingredient_Bar_Iron", 1) {
            @Override
            public Item getItem() {
                return new Item(getItemId()) {
                    {
                        maxStack = 100;
                    }
                };
            }
        };

        HytaleBlockHost.collect(slots, iron);

        assertThat(slots.getItemStack((short) 0)).isNotNull();
    }

    @Test
    void pipesFeedTheFurnaceTanneryAndCampfireButNotTheSalvageBench() {
        assertThat(BlockContainer.pipeFed("Furnace")).isTrue();
        assertThat(BlockContainer.pipeFed("Tannery")).isTrue();
        assertThat(BlockContainer.pipeFed("Campfire")).isTrue();
        assertThat(BlockContainer.pipeFed("Salvagebench")).isFalse();
        assertThat(BlockContainer.pipeFed("Workbench")).isFalse();
    }

    private static class Stack extends ItemStack {
        private Stack(String id, int count) {
            itemId = id;
            quantity = count;
        }
    }
}
