package com.norwood.openpersistence.compat;

import com.wf.wflib.backpack.api.WornGear;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** wflib worn gear that is not in an equipment slot. Only loaded when {@code wflib} is present. */
final class WflibBodySupport {

    static final List<ItemStack> NONE = Collections.nCopies(WornGear.values().length, ItemStack.EMPTY);

    private WflibBodySupport() {
    }

    static List<ItemStack> worn(LivingEntity wearer) {
        List<ItemStack> out = new ArrayList<>(WornGear.values().length);
        for (WornGear gear : WornGear.values()) {
            out.add(gear.worn(wearer).copy());
        }
        return out;
    }

    /** Offline player: no connection => {@code setData}, no sync. */
    static void wear(LivingEntity wearer, List<ItemStack> worn) {
        for (WornGear gear : WornGear.values()) {
            ItemStack stack = worn.get(gear.ordinal()).copy();
            if (wearer instanceof ServerPlayer sp && sp.connection != null) {
                gear.setWorn(sp, stack);
            } else {
                wearer.setData(gear.worn, stack);
            }
        }
    }
}
