package com.maidweapon.port.storage;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DurableNbtFileTest {
    @TempDir Path temp;

    @Test void writesAndReplacesJournalInUnicodeDirectory() throws IOException {
        var path = temp.resolve("测试世界").resolve("事务").resolve("日本語.nbt");
        DurableNbtFile.replace(path, record(1), 4096, () -> {});
        var boundaries = new ArrayList<String>();
        DurableNbtFile.replace(path, record(2), 4096, () -> {
            assertEquals(1, read(path));
            boundaries.add("before");
        }, () -> {
            assertEquals(2, read(path));
            boundaries.add("after");
        });
        assertEquals(List.of("before", "after"), boundaries);
        assertEquals(2, read(path));
        DurableNbtFile.confirmDirectory(path.getParent());
        try (var files = Files.list(path.getParent())) {
            assertEquals(List.of(path), files.toList());
        }
    }

    @Test void beforeReplaceFailureDoesNotAlterExistingRecord() throws IOException {
        var path = temp.resolve("contract.nbt");
        DurableNbtFile.replace(path, record(7), 4096, () -> {});
        assertThrows(IllegalStateException.class, () -> DurableNbtFile.replace(path, record(8), 4096,
                () -> { throw new IllegalStateException("injected before replace"); },
                () -> fail("failure reached the replacement callback")));
        assertEquals(7, read(path));
        assertThrows(IOException.class, () -> DurableNbtFile.confirmDirectory(path));
    }

    @Test void rejectsInvalidParentAndNeverRunsPublicationCallback() throws IOException {
        var blocker = Files.writeString(temp.resolve("not-a-folder"), "unchanged");
        assertThrows(IOException.class, () -> DurableNbtFile.replace(blocker.resolve("contract.nbt"),
                record(1), 4096, () -> fail("cannot publish below a regular file")));
        assertEquals("unchanged", Files.readString(blocker));
    }

    private static CompoundTag record(int value) {
        var result = new CompoundTag();
        result.putInt("value", value);
        return result;
    }

    private static int read(Path path) {
        return assertDoesNotThrow(() -> NbtIo.readCompressed(path, NbtAccounter.create(4096)).getInt("value"));
    }
}
