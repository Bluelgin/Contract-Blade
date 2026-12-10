package com.maidweapon.port.fox.challenge;

import com.maidweapon.port.storage.DurableNbtFile;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.RegionFileVersion;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;

/** Verify the exact stand in the entity region after the server has drained and forced its saves. */
final class BlackFoxStandCheckpoint {
    private static final int SECTOR_BYTES = 4096;
    private static final long NBT_LIMIT = 64L * 1024 * 1024;

    private BlackFoxStandCheckpoint() { }

    static void confirm(ItemFrame stand) throws IOException {
        if (!(stand.level() instanceof ServerLevel level) || stand.isRemoved() || stand.isPassenger()
                || level.getEntity(stand.getUUID()) != stand) {
            throw new IOException("Original stand is not a loaded top-level entity");
        }
        var expected = stand.saveWithoutId(new CompoundTag());
        var server = level.getServer();
        Path root = server.getWorldPath(LevelResource.ROOT);
        Path directory = DimensionType.getStorageFolder(level.dimension(), root).resolve("entities");
        level.save(null, true, false);
        if (level.getEntity(stand.getUUID()) != stand || !level.areEntitiesLoaded(stand.chunkPosition().toLong())
                || !sameStandState(expected, stand.saveWithoutId(new CompoundTag()))) {
            throw new IOException("Original stand changed or stopped tracking during the entity save");
        }
        ChunkPos position = stand.chunkPosition();
        CompoundTag chunk = readForcedChunk(directory, position);
        if (!java.util.Arrays.equals(chunk.getIntArray("Position"), new int[] {position.x, position.z})) {
            throw new IOException("Unexpected position in the saved stand entity chunk");
        }
        for (Path parent = directory; parent.startsWith(root); parent = parent.getParent()) {
            DurableNbtFile.confirmDirectory(parent);
        }
        int matches = 0;
        for (Tag entry : chunk.getList("Entities", Tag.TAG_COMPOUND)) {
            CompoundTag entity = (CompoundTag) entry;
            if (!entity.hasUUID("UUID") || !stand.getUUID().equals(entity.getUUID("UUID"))) continue;
            if (!EntityType.getKey(stand.getType()).toString().equals(entity.getString("id"))
                    || !sameStandState(expected, entity)) {
                throw new IOException("Saved stand identity, marker or blade differs from the checkpoint");
            }
            matches++;
        }
        if (matches != 1) throw new IOException("Expected exactly one original stand in the entity region");
    }

    private static boolean sameStandState(CompoundTag left, CompoundTag right) {
        return equalsField(left, right, "TileX") && equalsField(left, right, "TileY")
                && equalsField(left, right, "TileZ") && equalsField(left, right, "Item")
                && equalsField(left, right, "NeoForgeData");
    }

    private static boolean equalsField(CompoundTag expected, CompoundTag actual, String name) {
        return java.util.Objects.equals(expected.get(name), actual.get(name));
    }

    private static CompoundTag readForcedChunk(Path directory, ChunkPos chunk) throws IOException {
        Path file = directory.resolve("r." + chunk.getRegionX() + "." + chunk.getRegionZ() + ".mca");
        // Read the vanilla allocation entry directly. Opening another RegionFile would pad the live region on close.
        try (var region = FileChannel.open(file, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
            region.force(true);
            long index = (chunk.getRegionLocalX() + 32L * chunk.getRegionLocalZ()) * Integer.BYTES;
            int allocation = read(region, index, Integer.BYTES).getInt();
            int sector = allocation >>> 8;
            int sectors = allocation & 255;
            if (sector < 2 || sectors == 0) throw new IOException("Stand entity chunk has no disk allocation");
            long offset = (long) sector * SECTOR_BYTES;
            ByteBuffer header = read(region, offset, 5);
            int length = header.getInt();
            int flags = Byte.toUnsignedInt(header.get());
            RegionFileVersion compression = RegionFileVersion.fromId(flags & 127);
            if (compression == null || length < 1 || length > sectors * SECTOR_BYTES - Integer.BYTES) {
                throw new IOException("Invalid stand entity region header");
            }
            if ((flags & 128) != 0) {
                if (length != 1) throw new IOException("Invalid external entity region reference");
                Path external = directory.resolve("c." + chunk.x + "." + chunk.z + ".mcc");
                try (var channel = FileChannel.open(external, StandardOpenOption.WRITE)) {
                    channel.force(true);
                }
                try (var input = new DataInputStream(compression.wrap(Files.newInputStream(external)))) {
                    return NbtIo.read(input, NbtAccounter.create(NBT_LIMIT));
                }
            }
            byte[] compressed = read(region, offset + 5, length - 1).array();
            try (var input = new DataInputStream(compression.wrap(new ByteArrayInputStream(compressed)))) {
                return NbtIo.read(input, NbtAccounter.create(NBT_LIMIT));
            }
        }
    }

    private static ByteBuffer read(FileChannel channel, long offset, int size) throws IOException {
        ByteBuffer bytes = ByteBuffer.allocate(size);
        while (bytes.hasRemaining()) {
            int count = channel.read(bytes, offset + bytes.position());
            if (count <= 0) throw new EOFException("Truncated stand entity region");
        }
        return bytes.flip();
    }
}
