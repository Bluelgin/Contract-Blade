package com.maidweapon.forge.system.deployment;

import com.mojang.logging.LogUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.saveddata.SavedData;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.function.Consumer;

/** Same-directory staged vanilla-format save. Never truncate the committed file. */
public final class ContractAtomicSavedData {
    public static boolean write(SavedData data, File target, Consumer<File> vanillaWriter) {
        if (!data.isDirty()) return true;
        Path staged = null;
        boolean committed = false;
        try {
            Path destination = target.toPath().toAbsolutePath();
            Path directory = destination.getParent();
            Files.createDirectories(directory);
            var expected = data.save(new CompoundTag());
            staged = Files.createTempFile(directory, destination.getFileName() + ".", ".staged");
            vanillaWriter.accept(staged.toFile());
            // SavedData.save(File) may log an IOException and return. Read actual
            // native NBT back before replacing the currently committed journal.
            var written = NbtIo.readCompressed(staged.toFile());
            if (!written.contains("data", net.minecraft.nbt.Tag.TAG_COMPOUND)
                    || !expected.equals(written.getCompound("data")))
                throw new IOException("Staged SavedData payload did not match");
            // No fallback to non-atomic replacement. Unsupported providers retain
            // the previous file and leave this object dirty for a later retry.
            Files.move(staged, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            committed = true;
            return true;
        } catch (IOException | RuntimeException failure) {
            LogUtils.getLogger().error("[Contract Blade] Atomic SavedData write held: {}", target.getName(), failure);
            return false;
        } finally {
            if (!committed) data.setDirty();
            if (staged != null) try { Files.deleteIfExists(staged); }
                catch (IOException ignored) { /* unpublished same-directory staging only */ }
        }
    }
    private ContractAtomicSavedData() {}
}
