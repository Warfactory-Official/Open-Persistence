package com.norwood.openpersistence.entity;

import com.norwood.openpersistence.Openpersistence;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;

public final class ModEntities {

    public static final String PERSISTENT_PLAYER_ID = "player";

    public static final ResourceKey<EntityType<?>> PERSISTENT_PLAYER_KEY = ResourceKey.create(
            Registries.ENTITY_TYPE,
            Identifier.fromNamespaceAndPath(Openpersistence.MOD_ID, PERSISTENT_PLAYER_ID));

    public static EntityType<Body> PERSISTENT_PLAYER;

    private ModEntities() {
    }
}
