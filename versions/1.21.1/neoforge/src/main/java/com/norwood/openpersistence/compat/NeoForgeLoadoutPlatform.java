package com.norwood.openpersistence.compat;

import com.norwood.openpersistence.platform.services.LoadoutPlatform;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.ArrayList;
import java.util.List;

/** Curios + wflib worn gear; both soft deps, class-guarded by mod presence. */
public class NeoForgeLoadoutPlatform implements LoadoutPlatform {

    private static boolean loaded(String mod) {
        return ModList.get().isLoaded(mod);
    }

    @Override
    public List<ItemStack> worn(LivingEntity wearer) {
        return loaded("wflib") ? WflibBodySupport.worn(wearer) : List.of();
    }

    @Override
    public void wear(LivingEntity wearer, List<ItemStack> worn) {
        if (loaded("wflib")) {
            WflibBodySupport.wear(wearer, worn);
        }
    }

    @Override
    public List<ItemStack> takeExtras(ServerPlayer owner) {
        List<ItemStack> out = new ArrayList<>();
        if (loaded("wflib")) {
            out.addAll(WflibBodySupport.worn(owner));
            WflibBodySupport.wear(owner, WflibBodySupport.NONE);
        }
        if (loaded("curios")) {
            CuriosApi.getCuriosInventory(owner).ifPresent(handler -> {
                IItemHandlerModifiable curios = handler.getEquippedCurios();
                for (int i = 0; i < curios.getSlots(); i++) {
                    out.add(curios.getStackInSlot(i).copy());
                    curios.setStackInSlot(i, ItemStack.EMPTY);
                }
            });
        }
        return out;
    }
}
