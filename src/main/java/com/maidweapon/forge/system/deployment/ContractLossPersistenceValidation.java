package com.maidweapon.forge.system.deployment;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import java.nio.file.Files;
import java.util.Arrays;

/** Isolated real filesystem negative control. Only called by opt-in native fixture. */
public final class ContractLossPersistenceValidation {
    private static final class Sample extends SavedData {
        String value = "committed";
        @Override public CompoundTag save(CompoundTag root) { root.putString("State", value); return root; }
    }
    public static void run(ServerLevel level) throws java.io.IOException {
        var dir = level.getServer().getWorldPath(LevelResource.ROOT).resolve("contract_loss_atomic_fixture");
        Files.createDirectories(dir);
        var target = dir.resolve("sample.dat");
        var sample = new Sample();
        sample.setDirty();
        require(ContractAtomicSavedData.write(sample, target.toFile(), sample::save), "initial native atomically verified save");
        byte[] before = Files.readAllBytes(target);
        sample.value = "replacement";
        sample.setDirty();
        // Native save can swallow failure. Simulate return with corrupt staged
        // output, and prove the committed file's bytes and dirty state remain.
        require(!ContractAtomicSavedData.write(sample, target.toFile(), staged -> {
            try { Files.writeString(staged.toPath(), "truncated"); }
            catch (java.io.IOException failure) { throw new IllegalStateException(failure); }
        }), "truncated stage rejected");
        require(Arrays.equals(before, Files.readAllBytes(target)) && sample.isDirty(), "last committed file preserved on failed stage");
        require(ContractAtomicSavedData.write(sample, target.toFile(), sample::save)
                && "replacement".equals(NbtIo.readCompressed(target.toFile()).getCompound("data").getString("State")),
                "successful same-directory atomic replacement after failure");
        // Same virtual dispatch that DimensionDataStorage.save uses on periodic autosave.
        SavedData journal = ContractCarrierLossJournal.load(new CompoundTag());
        journal.setDirty();
        var periodic = dir.resolve("periodic_loss.dat");
        journal.save(periodic.toFile());
        require(NbtIo.readCompressed(periodic.toFile()).getCompound("data").contains("Tasks"),
                "ordinary SavedData dispatch writes own loss journal with native format");
        System.out.println("LOSS_ATOMIC_JOURNAL_PASS");
    }
    private static void require(boolean valid, String label) { if (!valid) throw new IllegalStateException(label); }
    private ContractLossPersistenceValidation() {}
}
