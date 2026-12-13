package com.norwood.openpersistence.compat;

import com.norwood.openpersistence.platform.services.LoadoutPlatform;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

import java.util.ArrayList;
import java.util.List;

/** Curios; soft dep, class-guarded by mod presence. */
public class NeoForgeLoadoutPlatform implements LoadoutPlatform {

    @Override
    public List<ItemStack> takeExtras(ServerPlayer owner) {
        List<ItemStack> out = new ArrayList<>();
        if (ModList.get().isLoaded("curios")) {
            CuriosApi.getCuriosInventory(owner).ifPresent(handler -> {
                for (ICurioStacksHandler type : handler.getCurios().values()) {
                    IDynamicStackHandler curios = type.getStacks();
                    for (int i = 0; i < curios.getSlots(); i++) {
                        out.add(curios.getStackInSlot(i).copy());
                        curios.setStackInSlot(i, ItemStack.EMPTY);
                    }
                }
            });
        }
        return out;
    }
}
