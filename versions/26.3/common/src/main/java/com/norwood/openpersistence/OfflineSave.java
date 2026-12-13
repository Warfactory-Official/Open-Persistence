package com.norwood.openpersistence;

import com.mojang.authlib.GameProfile;
import net.minecraft.util.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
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
        Path file = dir.resolve(owner + ".dat");
        if (!Files.exists(file)) {
            return new Missing<>();
        }
        try {
            CompoundTag tag = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
            ServerPlayer offline = new ServerPlayer(server, level, new GameProfile(owner, ""), ClientInformation.createDefault());
            offline.load(TagValueInput.create(ProblemReporter.DISCARDING, server.registryAccess(), tag));
            R value = edit.apply(offline);
            TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, server.registryAccess());
            offline.saveWithoutId(output);
            CompoundTag out = output.buildResult();
            NbtUtils.addCurrentDataVersion(out);
            Path tmp = Files.createTempFile(dir, owner + "-", ".dat");
            NbtIo.writeCompressed(out, tmp);
            Util.safeReplaceFile(file, tmp, dir.resolve(owner + ".dat_old"));
            return new Done<>(value);
        } catch (IOException e) {
            return new Failed<>(e);
        }
    }
}
