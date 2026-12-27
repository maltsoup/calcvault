package com.lody.virtual.helper.utils;

/**
 * Pure-Java helpers for launch failure reporting and launch metadata fallbacks.
 *
 * <p>Kept free of Android imports so the formatting and fallback rules can be exercised by
 * regular JVM unit tests.</p>
 */
public final class LaunchDiagnostics {

    private static final int MAX_DETAIL_LENGTH = 180;
    private static final int MAX_REASON_LENGTH = 260;

    private LaunchDiagnostics() {
    }

    /** Formats the failure shown when preparing a cloned activity before it is created. */
    public static String formatPrepareFailure(String step, Throwable error) {
        String where = normalizeText(step);
        if (where.isEmpty()) {
            where = "unknown step";
        }
        String reason = "The cloned app could not be prepared at step '" + where + "': "
                + describeThrowable(error);
        return truncate(reason, MAX_REASON_LENGTH);
    }

    /** Formats a failure raised by the framework while creating/opening the guest activity. */
    public static String formatOpenFailure(Throwable error) {
        return truncate("The cloned app crashed while opening: " + describeThrowable(error),
                MAX_REASON_LENGTH);
    }

    /** Returns a short, single-line description of an exception and its most useful message. */
    public static String describeThrowable(Throwable error) {
        if (error == null) {
            return "Unknown error";
        }
        String type = simpleName(error);
        String detail = bestMessage(error);
        String result = detail.isEmpty() ? type : type + ": " + detail;
        return truncate(result, MAX_DETAIL_LENGTH);
    }

    /** Converts a possibly-null task id from reflection into the framework's -1 fallback. */
    public static int resolveTaskId(Integer taskId) {
        return taskId != null ? taskId : -1;
    }

    /**
     * Resolves an activity task affinity from guest metadata. Never dereferences the
     * ApplicationInfo directly and always returns a non-null fallback when a package name exists.
     */
    public static String resolveTaskAffinity(String activityTaskAffinity,
            String applicationTaskAffinity, String packageName) {
        if (activityTaskAffinity != null) {
            return activityTaskAffinity;
        }
        if (applicationTaskAffinity != null) {
            return applicationTaskAffinity;
        }
        return packageName != null ? packageName : "";
    }

    private static String simpleName(Throwable error) {
        String simple = error.getClass().getSimpleName();
        if (!simple.isEmpty()) {
            return simple;
        }
        String name = error.getClass().getName();
        int dot = name.lastIndexOf('.');
        return dot >= 0 && dot + 1 < name.length() ? name.substring(dot + 1) : name;
    }

    private static String bestMessage(Throwable error) {
        Throwable current = error;
        String message = normalizeText(current.getMessage());
        int depth = 0;
        while (message.isEmpty() && current.getCause() != null && current.getCause() != current
                && depth < 8) {
            current = current.getCause();
            message = normalizeText(current.getMessage());
            depth++;
        }
        if (message.isEmpty() && current != error) {
            return simpleName(current);
        }
        return message;
    }

    private static String normalizeText(String value) {
        if (value == null) {
            return "";
        }
        return value.replaceAll("\\s+", " ").trim();
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        if (value.length() <= maxLength) {
            return value;
        }
        if (maxLength <= 3) {
            return value.substring(0, maxLength);
        }
        return value.substring(0, maxLength - 3) + "...";
    }
}
