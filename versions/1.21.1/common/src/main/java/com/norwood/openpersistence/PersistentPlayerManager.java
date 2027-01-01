package com.norwood.openpersistence;

import com.norwood.openpersistence.entity.Body;
import com.norwood.openpersistence.handoff.HandOff;
import com.norwood.openpersistence.handoff.Outcome;
import com.norwood.openpersistence.handoff.Roster;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/** Loader events -> {@link HandOff} -> outcomes on the right thread. */
public final class PersistentPlayerManager {

    private static HandOff<Body> handOff;

    private PersistentPlayerManager() {
    }

    /** Before any body ticks. */
    public static void onServerStarted(MinecraftServer server) {
        handOff = new HandOff<>(Body::owner, Body::getUUID, Body::claim,
                Roster.open(server.getWorldPath(LevelResource.ROOT).resolve("data/openpersistence-roster.txt")));
    }

    private static void onMain(MinecraftServer server, Runnable task) {
        if (server.isSameThread()) {
            task.run();
        } else {
            server.execute(task);
        }
    }

    public static void onPlayerLogin(ServerPlayer player) {
        handOff.login(player.getUUID());
    }

    public static void onPlayerLogout(ServerPlayer player) {
        handOff.logout(player.getUUID());
        if (!canPersist(player)) {
            return;
        }
        Body body = Body.fromPlayer(player);
        player.stopRiding();
        player.level().addFreshEntity(body);
        handOff.spawned(body);
        OfflineSave.edit((ServerLevel) body.level(), player.getUUID(), offline -> {
            offline.moveTo(body.getX(), body.getY(), body.getZ(), body.getYRot(), body.getXRot());
            return null;
        });
        if (OpenPersistenceConfig.debug) {
            Openpersistence.LOGGER.info("Spawned body for {}", player.getGameProfile().getName());
        }
    }

    private static boolean canPersist(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        boolean bot = player.getClass() != ServerPlayer.class;
        if (bot || server == null || server.isSingleplayer() || player.isSpectator()) {
            return false;
        }
        return !player.isCreative() || OpenPersistenceConfig.persistCreativePlayers;
    }

    /** Body thread, server side. */
    public static void onBodyTick(Body body) {
        Outcome<Body> outcome = handOff.tick(body);
        if (outcome instanceof Outcome.Discard) {
            body.discard();
        } else if (outcome instanceof Outcome.Return) {
            ServerLevel level = (ServerLevel) body.level();
            Body.State state = body.state(level);
            MinecraftServer server = level.getServer();
            onMain(server, () -> {
                if (handOff.returned(body) instanceof Outcome.Restore) {
                    state.applyTo(server.getPlayerList().getPlayer(body.owner()));
                }
            });
        }
    }

    /** Body thread, server side. */
    public static void onBodyDeath(Body body) {
        Loadout loadout = Loadout.of(body);
        onMain(((ServerLevel) body.level()).getServer(), () -> {
            if (handOff.died(body) instanceof Outcome.Dispose) {
                Estate.dispose(body, loadout);
            }
        });
    }
}
