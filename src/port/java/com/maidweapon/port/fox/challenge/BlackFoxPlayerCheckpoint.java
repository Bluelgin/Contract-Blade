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
        confirmPersisted(player, null);
    }

    public static void confirmPersisted(ServerPlayer player, String key) throws IOException {
        var server = player.getServer();
        if (!server.isSameThread() || player.connection == null || player.isRemoved())
            throw new IOException("No supported player data save");
        var persisted = player.getPersistentData().getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG);
        var expectedRecovery = key == null || !persisted.contains(key) ? null : persisted.get(key).copy();
        var expected = player.getInventory().save(new net.minecraft.nbt.ListTag());
        ((NativePlayerSaveInvoker) server.getPlayerList()).maidWeaponSavePlayer(player);
        var written = confirmedFile(file(player));
        if (!matches(player,expected,written) || !matchesRecovery(written,key,expectedRecovery))
            throw new IOException("Player checkpoint identity or inventory does not agree");
        if (server.isSingleplayerOwner(player.getGameProfile())) {
            // IntegratedPlayerList.save also captures the host's complete player tag in memory.
            // Integrated login reads this tag from level.dat before consulting the UUID file.
            // Use vanilla's exact level writer without saving all dimensions or unrelated players.
            var host = server.getPlayerList().getSingleplayerData();
            if (!matches(player,expected,host) || !matchesRecovery(host,key,expectedRecovery)) throw new IOException("No verified integrated host snapshot");
            ((NativeLevelStorageAccessor) server).maidWeaponLevelStorage()
                    .saveDataTag(server.registryAccess(),server.getWorldData(),host);
            var level = confirmedFile(server.getWorldPath(LevelResource.LEVEL_DATA_FILE));
            var writtenHost = level.getCompound("Data").getCompound("Player");
            if (!matches(player,expected,writtenHost) || !matchesRecovery(writtenHost,key,expectedRecovery))
                throw new IOException("Integrated host level.dat does not agree");
        }
        // A modded save callback may alter live inventory. Never confirm that transaction.
        if (!expected.equals(player.getInventory().save(new net.minecraft.nbt.ListTag()))
                || key != null && !java.util.Objects.equals(expectedRecovery,player.getPersistentData().getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG).get(key)))
            throw new IOException("Inventory changed during player checkpoint");
    }

    private static boolean matchesRecovery(CompoundTag written, String key, net.minecraft.nbt.Tag expected) {
        return key == null || java.util.Objects.equals(expected,written.getCompound("NeoForgeData")
                .getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG).get(key));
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
