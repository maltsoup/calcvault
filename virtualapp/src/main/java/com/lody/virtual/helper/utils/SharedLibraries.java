package com.lody.virtual.helper.utils;

/**
 * Pure-Java helper for merging framework shared-library paths into an application's metadata
 * without duplicating entries on repeated queries.
 */
public final class SharedLibraries {

    private SharedLibraries() {
    }

    public static String[] appendIfMissing(String[] current, String library) {
        if (library == null || library.isEmpty()) {
            return current;
        }
        if (current != null) {
            for (String existing : current) {
                if (library.equals(existing)) {
                    return current;
                }
            }
        }
        int oldLength = current != null ? current.length : 0;
        String[] merged = new String[oldLength + 1];
        if (current != null) {
            System.arraycopy(current, 0, merged, 0, oldLength);
        }
        merged[oldLength] = library;
        return merged;
    }
}
