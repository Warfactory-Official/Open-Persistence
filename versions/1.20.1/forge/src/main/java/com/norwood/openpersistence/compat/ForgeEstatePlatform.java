package com.norwood.openpersistence.compat;

import com.norwood.openpersistence.Openpersistence;
import com.norwood.openpersistence.entity.Body;
import com.norwood.openpersistence.platform.services.EstatePlatform;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;

import java.util.List;
import java.util.function.BooleanSupplier;

/** Corpse before GraveStone. Linkage/runtime failure => next fallback. */
public class ForgeEstatePlatform implements EstatePlatform {

    @Override
    public boolean deposit(Body body, List<ItemStack> stacks) {
        ServerLevel level = (ServerLevel) body.level();
        ModList mods = ModList.get();
        return mods.isLoaded("corpse") && guarded("corpse", () -> CorpseSupport.deposit(
                level, body.getX(), body.getY(), body.getZ(), body.owner(), body.getPlayerName(), stacks))
                || mods.isLoaded("gravestone") && guarded("gravestone", () -> GravestoneSupport.deposit(
                level, body.getX(), body.getY(), body.getZ(), body.owner(), body.getPlayerName(), stacks));
    }

    private static boolean guarded(String mod, BooleanSupplier store) {
        try {
            return store.getAsBoolean();
        } catch (LinkageError | RuntimeException e) {
            Openpersistence.LOGGER.error("Could not store items in '{}' (incompatible mod version?)", mod, e);
            return false;
        }
    }
}
