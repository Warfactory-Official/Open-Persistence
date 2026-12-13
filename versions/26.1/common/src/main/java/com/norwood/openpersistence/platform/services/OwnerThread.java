package com.norwood.openpersistence.platform.services;

import net.minecraft.world.entity.Entity;

/** Region-threaded hosts (Tessellate): world writes next to an entity belong to the thread ticking it. */
public interface OwnerThread {

    default void run(Entity entity, Runnable work) {
        work.run();
    }
}
