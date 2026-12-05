package com.maidweapon.port.storage;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;

/** Shared transaction write: force file data, atomically replace, then force directory entries. */
public final class DurableNbtFile {
    private DurableNbtFile() { }

    public static void replace(Path file, CompoundTag tag, long maxBytes, Runnable beforeReplace) throws IOException {
        replace(file, tag, maxBytes, beforeReplace, () -> { });
    }

    public static void replace(Path file, CompoundTag tag, long maxBytes, Runnable beforeReplace,
                               Runnable afterReplace) throws IOException {
        var bytes = new ByteArrayOutputStream();
        NbtIo.writeCompressed(tag, bytes);
        if (bytes.size() > maxBytes) throw new IOException("Journal file too large");
        Path directory = file.getParent();
        Files.createDirectories(directory);
        Path temp = Files.createTempFile(directory, "intent-", ".tmp");
        try {
            try (FileChannel out = FileChannel.open(temp, StandardOpenOption.WRITE)) {
                ByteBuffer buffer = ByteBuffer.wrap(bytes.toByteArray());
                while (buffer.hasRemaining()) out.write(buffer);
                out.force(true);
            }
            beforeReplace.run();
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            afterReplace.run();
            forceDirectory(directory);
            forceDirectory(directory.getParent());
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    public static void forceDirectory(Path directory) throws IOException {
        try (FileChannel channel = FileChannel.open(directory, StandardOpenOption.READ)) {
            channel.force(true);
        }
    }
}
