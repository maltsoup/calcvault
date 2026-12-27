package com.lody.virtual.server.pm.parser;

/**
 * Validation and normalization rules for cloned split APK metadata.
 *
 * <p>The framework assumes split names, split paths and split dependency metadata are mutually
 * consistent. VirtualApp copies and repackages installed splits, so it must either provide a
 * complete, consistent set of arrays or hide split metadata entirely. Pure Java so these rules
 * are covered by JVM unit tests.</p>
 */
public final class SplitApkMetadata {

    /** Hidden {@code ApplicationInfo.PRIVATE_FLAG_ISOLATED_SPLIT_LOADING} value (stable API). */
    public static final int PRIVATE_FLAG_ISOLATED_SPLIT_LOADING = 1 << 15;

    private SplitApkMetadata() {
    }

    /**
     * Result of normalizing split metadata for {@code ApplicationInfo}.
     * Arrays are null when the package should be loaded as a base-only APK.
     */
    public static final class Normalized {
        public final String[] splitNames;
        public final String[] splitSourceDirs;
        public final String[] splitClassLoaderNames;
        public final boolean isolatedSplitLoadingAllowed;
        public final String problem;

        Normalized(String[] splitNames, String[] splitSourceDirs,
                String[] splitClassLoaderNames, boolean isolatedSplitLoadingAllowed,
                String problem) {
            this.splitNames = splitNames;
            this.splitSourceDirs = splitSourceDirs;
            this.splitClassLoaderNames = splitClassLoaderNames;
            this.isolatedSplitLoadingAllowed = isolatedSplitLoadingAllowed;
            this.problem = problem;
        }

        public boolean hasSplits() {
            return splitNames != null && splitNames.length > 0;
        }
    }

    /**
     * Validates split names and paths before the installer copies split files.
     *
     * @return null when valid (including monolithic packages), otherwise a short reason.
     */
    public static String validateForInstall(String[] splitNames, String[] splitCodePaths) {
        boolean namesEmpty = isEmpty(splitNames);
        boolean pathsEmpty = isEmpty(splitCodePaths);
        if (namesEmpty && pathsEmpty) {
            return null;
        }
        if (namesEmpty) {
            return "split APK paths are present without split names";
        }
        if (pathsEmpty) {
            return "split names are present without split APK paths";
        }
        if (splitNames.length != splitCodePaths.length) {
            return "split name count (" + splitNames.length + ") does not match split path count ("
                    + splitCodePaths.length + ")";
        }
        for (int i = 0; i < splitNames.length; i++) {
            String name = splitNames[i];
            String path = splitCodePaths[i];
            String nameError = validateSplitName(name);
            if (nameError != null) {
                return "split name at index " + i + " is invalid: " + nameError;
            }
            if (path == null || path.trim().isEmpty()) {
                return "split path for '" + name + "' is missing";
            }
            for (int j = 0; j < i; j++) {
                if (name.equals(splitNames[j])) {
                    return "duplicate split name '" + name + "'";
                }
            }
        }
        return null;
    }

    /**
     * Normalizes parsed/copied split metadata for {@code ApplicationInfo}. Invalid or
     * incomplete metadata degrades safely to a base-only package instead of leaving nulls that
     * crash framework {@code LoadedApk} / resource setup.
     */
    public static Normalized normalize(String[] splitNames, String[] splitPaths,
            String[] splitClassLoaderNames, boolean isolatedRequested,
            boolean hasSplitDependencies) {
        if (isEmpty(splitNames) && isEmpty(splitPaths)) {
            return new Normalized(null, null, null, false, null);
        }
        String problem = validateForInstall(splitNames, splitPaths);
        if (problem != null) {
            return new Normalized(null, null, null, false, problem);
        }
        String[] names = splitNames.clone();
        String[] paths = splitPaths.clone();

        // Isolated split loading additionally requires sorted split names, a dependency graph
        // and one class-loader name per split. The parser does not reliably supply the latter
        // for repackaged clones, so prefer the safe non-isolated path whenever anything is off.
        boolean isolated = isolatedRequested && hasSplitDependencies
                && isSorted(names) && hasCompleteClassLoaderNames(splitClassLoaderNames, names.length);
        String[] loaderNames = isolated ? splitClassLoaderNames.clone() : null;
        return new Normalized(names, paths, loaderNames, isolated, null);
    }

    private static String validateSplitName(String name) {
        if (name == null || name.isEmpty()) {
            return "empty name";
        }
        if (".".equals(name) || "..".equals(name)) {
            return "relative path";
        }
        if ("base".equalsIgnoreCase(name)) {
            return "reserved base name";
        }
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c == '/' || c == '\\' || c == '\0') {
                return "path separator in name";
            }
        }
        return null;
    }

    private static boolean hasCompleteClassLoaderNames(String[] names, int expectedLength) {
        if (names == null || names.length != expectedLength) {
            return false;
        }
        for (String name : names) {
            if (name == null || name.trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static boolean isSorted(String[] values) {
        for (int i = 1; i < values.length; i++) {
            if (values[i - 1].compareTo(values[i]) > 0) {
                return false;
            }
        }
        return true;
    }

    private static boolean isEmpty(String[] values) {
        return values == null || values.length == 0;
    }
}
