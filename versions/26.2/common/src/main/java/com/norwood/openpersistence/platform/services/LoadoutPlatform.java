package com.norwood.openpersistence.platform.services;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Loader slots outside vanilla equipment. */
public interface LoadoutPlatform {

    /** Worn gear (wflib {@code WornGear}), fixed order, copies. */
    default List<ItemStack> worn(LivingEntity wearer) {
        return List.of();
    }

    /** {@code wearer}'s worn gear := {@code worn} ({@link #worn} order). */
    default void wear(LivingEntity wearer, List<ItemStack> worn) {
    }

    /** Removes and returns worn gear + accessory (Curios) stacks; may contain empties. */
    default List<ItemStack> takeExtras(ServerPlayer owner) {
        return List.of();
    }
}
