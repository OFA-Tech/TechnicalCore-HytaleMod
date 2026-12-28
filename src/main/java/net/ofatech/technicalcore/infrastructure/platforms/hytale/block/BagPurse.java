package net.ofatech.technicalcore.infrastructure.platforms.hytale.block;

import com.hypixel.hytale.server.core.inventory.container.ItemContainer;
import net.ofatech.technicalcore.application.machine.MachineActions;

/** A purse whose slots a screen can show. */
interface BagPurse<S> extends MachineActions.Purse<S> {
    ItemContainer bag();
}
