package com.maidweapon.port.storage;

import com.sun.jna.Native;
import com.sun.jna.WString;
import com.sun.jna.win32.StdCallLibrary;
import java.io.IOException;
import java.nio.file.FileSystemException;
import java.nio.file.Path;

/** Win32 replacement for the default Windows filesystem. Never permit copy/delete fallback. */
final class WindowsDurableMove {
    private static final int REPLACE_EXISTING = 0x1;
    private static final int WRITE_THROUGH = 0x8;

    public interface Kernel extends StdCallLibrary {
        boolean MoveFileExW(WString source, WString target, int flags);
    }

    // Lazy: never load kernel32 or the Windows native mapping on a Unix server.
    private static final class Api {
        private static final Kernel KERNEL = Native.load("kernel32", Kernel.class);
    }

    static void replace(Path from, Path to) throws IOException {
        try {
            if (!Api.KERNEL.MoveFileExW(path(from), path(to), REPLACE_EXISTING | WRITE_THROUGH)) {
                int error = Native.getLastError();
                throw new FileSystemException(from.toString(), to.toString(), "MoveFileExW failed: Win32 error " + error);
            }
        } catch (LinkageError | RuntimeException unavailable) {
            throw new IOException("Windows write-through replacement unavailable", unavailable);
        }
    }

    private static WString path(Path path) {
        String absolute = path.toAbsolutePath().normalize().toString();
        if (absolute.startsWith("\\\\?\\")) return new WString(absolute);
        if (absolute.startsWith("\\\\")) return new WString("\\\\?\\UNC\\" + absolute.substring(2));
        return new WString("\\\\?\\" + absolute);
    }

    private WindowsDurableMove() {}
}
