package com.norwood.openpersistence.client;

import com.google.common.collect.LinkedHashMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.norwood.openpersistence.OpenPersistenceConfig;
import com.norwood.openpersistence.entity.Body;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelPart;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class BodyRenderer
        extends HumanoidMobRenderer<Body, AvatarRenderState, PlayerModel> {

    private static final Map<UUID, PlayerSkin> SKIN_CACHE = new ConcurrentHashMap<>();
    private static final Set<UUID> PENDING = ConcurrentHashMap.newKeySet();

    public BodyRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
        addLayer(new HumanoidArmorLayer<>(this,
                ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(), part -> new PlayerModel(part, false)),
                context.getEquipmentRenderer()));
    }

    @Override
    public AvatarRenderState createRenderState() {
        return new AvatarRenderState();
    }

    @Override
    public void extractRenderState(Body entity, AvatarRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.skin = resolveSkin(entity);
        state.showHat = entity.isModelPartShown(PlayerModelPart.HAT);
        state.showJacket = entity.isModelPartShown(PlayerModelPart.JACKET);
        state.showLeftPants = entity.isModelPartShown(PlayerModelPart.LEFT_PANTS_LEG);
        state.showRightPants = entity.isModelPartShown(PlayerModelPart.RIGHT_PANTS_LEG);
        state.showLeftSleeve = entity.isModelPartShown(PlayerModelPart.LEFT_SLEEVE);
        state.showRightSleeve = entity.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE);
        state.showCape = false;
    }

    @Override
    public Identifier getTextureLocation(AvatarRenderState state) {
        return state.skin.body().texturePath();
    }

    @Override
    protected void scale(AvatarRenderState state, PoseStack poseStack) {
        poseStack.scale(0.9375F, 0.9375F, 0.9375F);
    }

    @Override
    protected void setupRotations(AvatarRenderState state, PoseStack poseStack, float bodyRot, float entityScale) {
        if (OpenPersistenceConfig.offlinePlayersSleep) {
            poseStack.translate(1.0F, 0.0F, 0.0F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(90.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(270.0F));
        } else {
            super.setupRotations(state, poseStack, bodyRot, entityScale);
        }
    }

    private static PlayerSkin resolveSkin(Body entity) {
        UUID uuid = entity.getPlayerUUID().orElse(Util.NIL_UUID);
        PlayerSkin cached = SKIN_CACHE.get(uuid);
        if (cached != null) {
            return cached;
        }
        // Fetch only after textures synced: bare profile => default skin cached for good. PENDING unset => retry.
        String value = entity.getSkinTexture();
        if (!value.isEmpty() && PENDING.add(uuid)) {
            GameProfile profile = profileWithSkin(uuid, entity.getPlayerName(), value, entity.getSkinSignature());
            Minecraft.getInstance().getSkinManager().get(profile)
                    .thenAccept(opt -> opt.ifPresent(skin -> SKIN_CACHE.put(uuid, skin)));
        }
        return DefaultPlayerSkin.get(uuid);
    }

    /** No {@code textures} property => skin lookup returns the default skin. */
    private static GameProfile profileWithSkin(UUID uuid, String name, String value, String signature) {
        PropertyMap properties = new PropertyMap(LinkedHashMultimap.create());
        properties.put("textures", new Property("textures", value, signature.isEmpty() ? null : signature));
        return new GameProfile(uuid, name, properties);
    }
}
