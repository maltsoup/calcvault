package com.lody.virtual.helper.utils;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Helpers for the engine's private copies of cloned APKs.
 *
 * <p>Android 14+ (API 34+) refuses to load dex code from a file the calling app can write to
 * ({@code SecurityException: Writable dex file '...' is not allowed.}). Cloned base and split
 * APKs are therefore stored read-only. Updates are staged in a temporary read-only file in the
 * same directory and moved into place with rename(2), which checks write permission on the
 * directory rather than on the replaced (possibly read-only) file.
 */
public final class ClonedApkFiles {

    public static final String TEMP_PREFIX = ".apk-stage-";
    public static final String TEMP_SUFFIX = ".tmp";

    private static final int BUFFER_SIZE = 64 * 1024;

    private ClonedApkFiles() {
    }

    /**
     * Makes an existing regular file read-only and verifies it can no longer be written.
     * Returns true when the file is (or already was) read-only, false for missing/non-regular
     * files or if the permission change failed.
     */
    public static boolean ensureReadOnly(File file) {
        if (file == null || !file.isFile()) {
            return false;
        }
        try {
            if (!file.canWrite()) {
                return true;
            }
            file.setReadOnly();
            return !file.canWrite();
        } catch (SecurityException e) {
            return false;
        }
    }

    /**
     * Makes a base APK and all non-empty split APK paths read-only. Returns true only if every
     * listed file exists and is read-only afterwards.
     */
    public static boolean hardenCodePaths(String basePath, String[] splitPaths) {
        boolean ok = basePath != null && basePath.length() > 0
                && ensureReadOnly(new File(basePath));
        if (splitPaths != null) {
            for (String splitPath : splitPaths) {
                if (splitPath != null && splitPath.length() > 0
                        && !ensureReadOnly(new File(splitPath))) {
                    ok = false;
                }
            }
        }
        return ok;
    }

    /**
     * Copies {@code source} to a new read-only staging file next to {@code destination}.
     * The caller must either pass the returned file to {@link #replace(File, File)} or delete
     * it. No partial staging file is left behind on failure.
     */
    public static File copyToReadOnlyTemp(File source, File destination) throws IOException {
        if (source == null || !source.isFile()) {
            throw new IOException("Source APK is missing");
        }
        if (destination == null) {
            throw new IOException("Destination is missing");
        }
        File parent = destination.getParentFile();
        if (parent == null) {
            throw new IOException("Destination has no parent directory");
        }
        if (!parent.isDirectory() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IOException("Unable to create directory " + parent.getPath());
        }
        File temp = File.createTempFile(TEMP_PREFIX, TEMP_SUFFIX, parent);
        boolean keep = false;
        try {
            copy(source, temp);
            if (!ensureReadOnly(temp)) {
                throw new IOException("Could not make staged APK read-only");
            }
            keep = true;
            return temp;
        } finally {
            if (!keep && temp.exists()) {
                temp.delete();
            }
        }
    }

    /**
     * Moves a staged read-only APK over {@code destination}, replacing an existing file even
     * when that file is itself read-only.
     */
    public static void replace(File staged, File destination) throws IOException {
        if (staged == null || !staged.isFile()) {
            throw new IOException("Staged APK is missing");
        }
        if (destination == null) {
            throw new IOException("Destination is missing");
        }
        if (!staged.renameTo(destination)) {
            // Rename normally replaces an existing destination on Linux/Android, even when the
            // destination is read-only. Fall back to unlink + rename if a filesystem refuses.
            if (destination.exists() && !destination.delete()) {
                throw new IOException("Unable to replace " + destination.getName());
            }
            if (!staged.renameTo(destination)) {
                throw new IOException("Unable to move staged APK to " + destination.getName());
            }
        }
        if (!ensureReadOnly(destination)) {
            throw new IOException("Cloned APK is writable after replace: " + destination.getName());
        }
    }

    private static void copy(File source, File target) throws IOException {
        try (InputStream in = new FileInputStream(source);
             OutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[BUFFER_SIZE];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            out.flush();
        }
    }
}
