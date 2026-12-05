package com.maidweapon.port.fox.challenge;

import com.maidweapon.port.storage.DurableNbtFile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/** Return-only journal, independent of sword custody. No claims or rewards are reconstructed from it. */
final class BlackFoxGuestRoute {
    private static final long MAX_BYTES = 4096;

    private static Path path(ServerPlayer player) {
        return player.getServer().getWorldPath(LevelResource.ROOT)
                .resolve("maid-weapon-black-fox-guest").resolve(player.getUUID() + ".nbt");
    }

    static void prepare(ServerPlayer player, BlackFoxReturnPoint home) throws IOException {
        DurableNbtFile.replace(path(player), home.save(), MAX_BYTES, () -> {});
    }

    static BlackFoxReturnPoint load(ServerPlayer player) {
        var file = path(player);
        try {
            if (!Files.isRegularFile(file) || Files.size(file) > MAX_BYTES) return null;
            return BlackFoxReturnPoint.load(NbtIo.readCompressed(file, NbtAccounter.create(MAX_BYTES)));
        } catch (IOException | RuntimeException malformed) {
            com.mojang.logging.LogUtils.getLogger().warn("Unreadable Black Fox guest return for {}", player.getUUID(), malformed);
            return null;
        }
    }

    private BlackFoxGuestRoute() {}
}
