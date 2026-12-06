package com.maidweapon.port.storage;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;

/** Force file data, then use the filesystem's supported rename/checkpoint boundary. */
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
            if (windowsDefault(file)) WindowsDurableMove.replace(temp, file);
            else Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            afterReplace.run();
            confirmDirectory(directory);
            confirmDirectory(directory.getParent());
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static boolean windowsDefault(Path path) {
        return com.sun.jna.Platform.isWindows() && path.getFileSystem() == java.nio.file.FileSystems.getDefault();
    }

    /**
     * Used after forcing the actual vanilla checkpoint file or completing our
     * write-through rename. On Windows the Java API cannot fsync directories:
     * validate the path, not a pretend fsync. File forcing, rename errors and
     * caller read-back checks remain mandatory. This does not promise power-loss
     * atomicity across files, particularly for directories created during a save.
     */
    public static void confirmDirectory(Path directory) throws IOException {
        if (!Files.readAttributes(directory, BasicFileAttributes.class).isDirectory())
            throw new java.nio.file.NotDirectoryException(directory.toString());
        if (windowsDefault(directory)) return;
        try (FileChannel channel = FileChannel.open(directory, StandardOpenOption.READ)) {
            channel.force(true);
        }
    }
}
