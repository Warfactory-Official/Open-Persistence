package com.norwood.openpersistence.entity;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.norwood.openpersistence.Loadout;
import com.norwood.openpersistence.OpenPersistenceConfig;
import com.norwood.openpersistence.PersistentPlayerManager;
import com.norwood.openpersistence.handoff.Claim;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Must survive peaceful and {@code doMobSpawning=false}. */
public class Body extends PathfinderMob {

    private static final EntityDataAccessor<Optional<UUID>> PLAYER_UUID =
            SynchedEntityData.defineId(Body.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<String> PLAYER_NAME =
            SynchedEntityData.defineId(Body.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Byte> PLAYER_MODEL =
            SynchedEntityData.defineId(Body.class, EntityDataSerializers.BYTE);
    /** Owner's {@code textures} property; owner gone from the client tab list => only skin source. */
    private static final EntityDataAccessor<String> SKIN_TEXTURE =
            SynchedEntityData.defineId(Body.class, EntityDataSerializers.STRING);
    /** Mojang signature for {@link #SKIN_TEXTURE} ("" when unsigned, e.g. offline mode). */
    private static final EntityDataAccessor<String> SKIN_SIGNATURE =
            SynchedEntityData.defineId(Body.class, EntityDataSerializers.STRING);

    private final Claim claim = new Claim();

    public Body(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            this.setDropChance(slot, 0.0F);
        }
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.0D);
    }

    public static Body fromPlayer(Player player) {
        Body body = new Body(ModEntities.PERSISTENT_PLAYER, player.level());
        body.setPlayerName(player.getGameProfile().getName());
        body.setPlayerUUID(player.getUUID());
        captureSkin(body, player);

        body.setItemSlot(EquipmentSlot.MAINHAND, player.getMainHandItem().copy());
        body.setItemSlot(EquipmentSlot.OFFHAND, player.getOffhandItem().copy());
        Loadout.of(player).putOn(body);

        body.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
        body.yHeadRot = player.yHeadRot;
        body.yHeadRotO = player.yHeadRotO;
        body.yBodyRot = player.yBodyRot;
        body.setHealth(player.getHealth());
        body.setAirSupply(player.getAirSupply());
        body.setRemainingFireTicks(player.getRemainingFireTicks());
        for (MobEffectInstance effect : player.getActiveEffects()) {
            body.addEffect(new MobEffectInstance(effect));
        }
        body.setInvulnerable(player.isCreative());
        body.setPlayerModelByte(modelCustomisation(player));
        return body;
    }

    private static void captureSkin(Body body, Player player) {
        Collection<Property> textures = player.getGameProfile().getProperties().get("textures");
        if (!textures.isEmpty()) {
            Property texture = textures.iterator().next();
            body.setSkinTexture(texture.value(), texture.signature());
        }
    }

    private static byte modelCustomisation(Player player) {
        byte mask = 0;
        for (PlayerModelPart part : PlayerModelPart.values()) {
            if (player.isModelPartShown(part)) {
                mask |= part.getMask();
            }
        }
        return mask;
    }

    public Claim claim() {
        return claim;
    }

    public UUID owner() {
        return getPlayerUUID().orElse(null);
    }

    /** Claimed => already resolved; must not reload from disk. */
    @Override
    public boolean shouldBeSaved() {
        return !claim.taken() && super.shouldBeSaved();
    }

    /** Copies; safe to hand to another thread. */
    public State state(ServerLevel level) {
        List<MobEffectInstance> effects = new ArrayList<>();
        for (MobEffectInstance effect : getActiveEffects()) {
            effects.add(new MobEffectInstance(effect));
        }
        return new State(level, getX(), getY(), getZ(), getYRot(), getXRot(), getHealth(), getAirSupply(),
                getRemainingFireTicks(), effects, Loadout.of(this));
    }

    public record State(ServerLevel level, double x, double y, double z, float yRot, float xRot, float health,
                        int air, int fire, List<MobEffectInstance> effects, Loadout loadout) {

        public void applyTo(ServerPlayer owner) {
            owner.setHealth(health);
            loadout.putOn(owner);
            owner.setAirSupply(air);
            owner.setRemainingFireTicks(fire);
            for (MobEffectInstance effect : effects) {
                owner.addEffect(new MobEffectInstance(effect));
            }
            owner.teleportTo(level, x, y, z, yRot, xRot);
        }
    }

    public boolean isOfflineSleeping() {
        return OpenPersistenceConfig.offlinePlayersSleep;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public void checkDespawn() {
    }

    @Override
    protected boolean shouldDespawnInPeaceful() {
        return false;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        if (!OpenPersistenceConfig.offlinePlayersSleep) {
            this.goalSelector.addGoal(1, new RandomLookAroundGoal(this));
        }
    }


    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (this.isInvulnerable() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return true;
        }
        return super.isInvulnerableTo(source);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) {
            PersistentPlayerManager.onBodyTick(this);
        }
    }

    @Override
    public void die(DamageSource cause) {
        super.die(cause);
        if (!level().isClientSide) {
            PersistentPlayerManager.onBodyDeath(this);
        }
    }

    @Override
    public Component getName() {
        String name = getPlayerName();
        if (name == null || name.trim().isEmpty()) {
            return Component.literal("Player");
        }
        return Component.literal(name);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(PLAYER_UUID, Optional.empty());
        builder.define(PLAYER_NAME, "");
        builder.define(PLAYER_MODEL, (byte) 0);
        builder.define(SKIN_TEXTURE, "");
        builder.define(SKIN_SIGNATURE, "");
    }

    public Optional<UUID> getPlayerUUID() {
        return this.entityData.get(PLAYER_UUID);
    }

    public void setPlayerUUID(UUID uuid) {
        this.entityData.set(PLAYER_UUID, Optional.ofNullable(uuid));
    }

    public String getPlayerName() {
        return this.entityData.get(PLAYER_NAME);
    }

    public void setPlayerName(String name) {
        this.entityData.set(PLAYER_NAME, name == null ? "" : name);
    }

    public byte getPlayerModelByte() {
        return this.entityData.get(PLAYER_MODEL);
    }

    public void setPlayerModelByte(byte value) {
        this.entityData.set(PLAYER_MODEL, value);
    }

    public boolean isModelPartShown(PlayerModelPart part) {
        return (getPlayerModelByte() & part.getMask()) == part.getMask();
    }

    public String getSkinTexture() {
        return this.entityData.get(SKIN_TEXTURE);
    }

    public String getSkinSignature() {
        return this.entityData.get(SKIN_SIGNATURE);
    }

    public void setSkinTexture(String value, String signature) {
        this.entityData.set(SKIN_TEXTURE, value == null ? "" : value);
        this.entityData.set(SKIN_SIGNATURE, signature == null ? "" : signature);
    }

    public GameProfile profile() {
        GameProfile profile = new GameProfile(getPlayerUUID().orElse(new UUID(0L, 0L)), getPlayerName());
        String texture = getSkinTexture();
        if (!texture.isEmpty()) {
            String signature = getSkinSignature();
            profile.getProperties().put("textures", new Property("textures", texture, signature.isEmpty() ? null : signature));
        }
        return profile;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        getPlayerUUID().ifPresent(uuid -> tag.putUUID("PlayerUUID", uuid));
        tag.putString("PlayerName", getPlayerName());
        tag.putByte("PlayerModel", getPlayerModelByte());
        tag.putString("SkinTexture", getSkinTexture());
        tag.putString("SkinSignature", getSkinSignature());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("PlayerUUID")) {
            setPlayerUUID(tag.getUUID("PlayerUUID"));
        }
        setPlayerName(tag.getString("PlayerName"));
        setPlayerModelByte(tag.getByte("PlayerModel"));
        setSkinTexture(tag.getString("SkinTexture"), tag.getString("SkinSignature"));
    }
}
