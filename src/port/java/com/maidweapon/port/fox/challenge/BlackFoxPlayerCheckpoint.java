package com.maidweapon.port.fox.challenge;

import com.maidweapon.port.mixin.NativePlayerSaveInvoker;
import com.maidweapon.port.storage.DurableNbtFile;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/** Invoke the normal player save, then force and read back the exact owner and inventory. */
final class BlackFoxPlayerCheckpoint {
    static final long MAX_BYTES = 32L * 1024 * 1024;
    private BlackFoxPlayerCheckpoint() { }

    static Path file(ServerPlayer player) {
        return player.getServer().getWorldPath(LevelResource.PLAYER_DATA_DIR)
                .resolve(player.getUUID().toString() + ".dat");
    }

    static void confirm(ServerPlayer player) throws IOException {
        var server = player.getServer();
        if (!server.isSameThread() || player.connection == null || player.isRemoved() || !server.isDedicatedServer())
            throw new IOException("No supported dedicated player data save");
        var expected = player.getInventory().save(new net.minecraft.nbt.ListTag());
        ((NativePlayerSaveInvoker) server.getPlayerList()).maidWeaponSavePlayer(player);
        Path file = file(player);
        if (!Files.isRegularFile(file) || Files.size(file) > MAX_BYTES)
            throw new IOException("No verifiable bounded player data file");
        try (var channel = FileChannel.open(file, StandardOpenOption.WRITE)) { channel.force(true); }
        DurableNbtFile.forceDirectory(file.getParent());
        CompoundTag written = NbtIo.readCompressed(file, NbtAccounter.create(MAX_BYTES));
        // NeoForge save callbacks can modify player state; do not commit an unproven inventory image.
        if (!written.hasUUID("UUID") || !player.getUUID().equals(written.getUUID("UUID"))
                || !expected.equals(written.get("Inventory"))
                || !expected.equals(player.getInventory().save(new net.minecraft.nbt.ListTag())))
            throw new IOException("Player checkpoint identity or inventory does not agree");
    }
}
