package com.norwood.openpersistence;

import com.mojang.authlib.GameProfile;
import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;
import java.util.function.Function;

/** Owner's {@code <uuid>.dat} through a throwaway {@link ServerPlayer}; loader attachments round-trip in its tag. */
public final class OfflineSave {

    public sealed interface Result<R> {
    }

    public record Missing<R>() implements Result<R> {
    }

    /** Save untouched; world effects of the edit stand. */
    public record Failed<R>(IOException cause) implements Result<R> {
    }

    public record Done<R>(R value) implements Result<R> {
    }

    private OfflineSave() {
    }

    /** Main thread: {@code ServerPlayer} construction loads chunks. load -> edit -> atomic replace. */
    public static <R> Result<R> edit(ServerLevel level, UUID owner, Function<ServerPlayer, R> edit) {
        MinecraftServer server = level.getServer();
        Path dir = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        File file = dir.resolve(owner + ".dat").toFile();
        if (!file.exists()) {
            return new Missing<>();
        }
        try {
            CompoundTag tag = NbtIo.readCompressed(file);
            ServerPlayer offline = new ServerPlayer(server, level, new GameProfile(owner, ""));
            offline.load(tag);
            R value = edit.apply(offline);
            CompoundTag out = offline.saveWithoutId(new CompoundTag());
            NbtUtils.addCurrentDataVersion(out);
            File tmp = File.createTempFile(owner + "-", ".dat", dir.toFile());
            NbtIo.writeCompressed(out, tmp);
            Util.safeReplaceFile(file, tmp, dir.resolve(owner + ".dat_old").toFile());
            return new Done<>(value);
        } catch (IOException e) {
            return new Failed<>(e);
        }
    }
}
