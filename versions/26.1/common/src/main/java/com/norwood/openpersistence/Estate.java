package com.norwood.openpersistence;

import com.norwood.openpersistence.entity.Body;
import com.norwood.openpersistence.platform.Services;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Order: whole-save corpse -> grave/corpse deposit -> loose drop. */
final class Estate {

    private Estate() {
    }

    /** Main thread; {@code loadout} captured on the body thread at death. */
    static void dispose(Body body, Loadout loadout) {
        OfflineSave.Result<Taken> result = OfflineSave.edit((ServerLevel) body.level(), body.owner(), offline -> {
            offline.snapTo(body.getX(), body.getY(), body.getZ(), body.getYRot(), body.getXRot());
            offline.setHealth(0.0F);
            loadout.putOn(offline);
            Runnable corpse = Services.ESTATE.takeWhole(body, offline);
            return new Taken(corpse, corpse == null ? Loadout.strip(offline) : List.of());
        });
        if (result instanceof OfflineSave.Done<Taken> done) {
            if (done.value().corpse() != null) {
                done.value().corpse().run();
            } else {
                place(body, done.value().stacks());
            }
        } else if (result instanceof OfflineSave.Missing) {
            Openpersistence.LOGGER.warn("No offline save for {}; dropping the body's loadout only", body.getPlayerName());
            place(body, loadout.stacks());
        } else if (result instanceof OfflineSave.Failed<Taken> failed) {
            Openpersistence.LOGGER.error("Offline save of {} not written; estate stays in it", body.getPlayerName(), failed.cause());
        }
    }

    private record Taken(Runnable corpse, List<ItemStack> stacks) {
    }

    private static void place(Body body, List<ItemStack> stacks) {
        if (OpenPersistenceConfig.debug) {
            Openpersistence.LOGGER.info("Body of {} killed; {} stacks", body.getPlayerName(), stacks.size());
        }
        if (stacks.isEmpty()) {
            return;
        }
        Services.OWNER_THREAD.run(body, () -> {
            if (!Services.ESTATE.deposit(body, stacks)) {
                stacks.forEach(stack -> body.spawnAtLocation((ServerLevel) body.level(), stack));
            }
        });
    }
}
