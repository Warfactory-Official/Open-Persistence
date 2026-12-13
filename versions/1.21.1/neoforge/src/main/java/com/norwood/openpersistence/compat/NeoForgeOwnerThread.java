package com.norwood.openpersistence.compat;

import com.norwood.openpersistence.platform.services.OwnerThread;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.ModList;

public class NeoForgeOwnerThread implements OwnerThread {

    @Override
    public void run(Entity entity, Runnable work) {
        if (ModList.get().isLoaded("wflib")) {
            WflibCorpseSupport.onOwner(entity, work);
        } else {
            work.run();
        }
    }
}
