package com.maidweapon.port.fox.challenge;

import com.maidweapon.port.mixin.NativePlayerSaveInvoker;
import com.maidweapon.port.mixin.NativeLevelStorageAccessor;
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

/** Native player save, with an explicit read-back of the actual login source on each server type. */
public final class BlackFoxPlayerCheckpoint {
    static final long MAX_BYTES = 32L * 1024 * 1024;
    private BlackFoxPlayerCheckpoint() { }

    static Path file(ServerPlayer player) {
        return player.getServer().getWorldPath(LevelResource.PLAYER_DATA_DIR)
                .resolve(player.getUUID().toString() + ".dat");
    }

    public static void confirm(ServerPlayer player) throws IOException {
        var server = player.getServer();
        if (!server.isSameThread() || player.connection == null || player.isRemoved())
            throw new IOException("No supported player data save");
        var expected = player.getInventory().save(new net.minecraft.nbt.ListTag());
        ((NativePlayerSaveInvoker) server.getPlayerList()).maidWeaponSavePlayer(player);
        if (!matches(player,expected,confirmedFile(file(player))))
            throw new IOException("Player checkpoint identity or inventory does not agree");
        if (server.isSingleplayerOwner(player.getGameProfile())) {
            // IntegratedPlayerList.save also captures the host's complete player tag in memory.
            // Integrated login reads this tag from level.dat before consulting the UUID file.
            // Use vanilla's exact level writer without saving all dimensions or unrelated players.
            var host = server.getPlayerList().getSingleplayerData();
            if (!matches(player,expected,host)) throw new IOException("No verified integrated host snapshot");
            ((NativeLevelStorageAccessor) server).maidWeaponLevelStorage()
                    .saveDataTag(server.registryAccess(),server.getWorldData(),host);
            var level = confirmedFile(server.getWorldPath(LevelResource.LEVEL_DATA_FILE));
            if (!matches(player,expected,level.getCompound("Data").getCompound("Player")))
                throw new IOException("Integrated host level.dat does not agree");
        }
        // A modded save callback may alter live inventory. Never confirm that transaction.
        if (!expected.equals(player.getInventory().save(new net.minecraft.nbt.ListTag())))
            throw new IOException("Inventory changed during player checkpoint");
    }

    private static boolean matches(ServerPlayer player, net.minecraft.nbt.ListTag expected, CompoundTag written) {
        return written != null && written.hasUUID("UUID") && player.getUUID().equals(written.getUUID("UUID"))
                && expected.equals(written.get("Inventory"));
    }

    private static CompoundTag confirmedFile(Path file) throws IOException {
        if (!Files.isRegularFile(file) || Files.size(file) > MAX_BYTES)
            throw new IOException("No verifiable bounded player checkpoint file");
        try (var channel = FileChannel.open(file, StandardOpenOption.WRITE)) { channel.force(true); }
        DurableNbtFile.confirmDirectory(file.getParent());
        return NbtIo.readCompressed(file, NbtAccounter.create(MAX_BYTES));
    }
}
