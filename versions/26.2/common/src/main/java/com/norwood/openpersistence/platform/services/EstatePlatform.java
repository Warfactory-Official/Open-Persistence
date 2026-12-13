package com.norwood.openpersistence.platform.services;

import com.norwood.openpersistence.entity.Body;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Corpse/grave mods; killed body never fires their player-death hooks. Unhandled => loose drop. */
public interface EstatePlatform {

    /**
     * Corpse reading every slot of {@code offline} itself; whatever it removes stays removed. Returns its spawn, run
     * only after the save is written; null => not handled.
     */
    default Runnable takeWhole(Body body, ServerPlayer offline) {
        return null;
    }

    /** Grave/corpse holding {@code stacks} at {@code body}. Body owner thread. */
    default boolean deposit(Body body, List<ItemStack> stacks) {
        return false;
    }
}
