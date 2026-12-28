package com.lody.virtual.helper.crash;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * On-device store for uncaught exceptions of cloned apps.
 *
 * <p>Cloned apps run in the host app's stub processes ({@code :p0}, {@code :p1}, ...). When a guest
 * thread dies the engine records a small, bounded text report in the host app's private files
 * directory before the process exits, so the host UI can show the failure after the user returns.
 * Nothing is ever uploaded or shared unless the user copies the report.</p>
 *
 * <p>Pure Java and Android-framework free so the format and retention rules are covered by JVM
 * tests.</p>
 */
public final class GuestCrashStore {

    public static final String DIRECTORY_NAME = "guest-crashes";
    public static final int MAX_STORED_FILES = 8;
    public static final int MAX_REPORT_CHARS = 48 * 1024;
    public static final String KIND_CRASH = "crash";
    public static final String KIND_LAUNCH = "launch";

    private static final String PREFIX = "crash-";
    private static final String SUFFIX = ".txt";
    private static final String SEPARATOR = "---";
    private static final int MAX_HEADER_VALUE_CHARS = 500;

    private GuestCrashStore() {
    }

    /** One stored crash report, newest first when returned by {@link #list(File)}. */
    public static final class Entry {
        public final File file;
        public final long timeMs;
        public final String processName;
        public final String packageName;
        public final String threadName;
        public final String kind;
        public final String text;

        Entry(File file, long timeMs, String processName, String packageName,
              String threadName, String kind, String text) {
            this.file = file;
            this.timeMs = timeMs;
            this.processName = processName;
            this.packageName = packageName;
            this.threadName = threadName;
            this.kind = kind;
            this.text = text;
        }

        /** True when the engine could not start the guest instead of the guest crashing. */
        public boolean isLaunchFailure() {
            return KIND_LAUNCH.equals(kind);
        }

        /** First line of the exception (or cause) below the header separator, bounded. */
        public String headline() {
            String trace = tracePart();
            String[] lines = trace.split("\n");
            for (String line : lines) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty() && !trimmed.startsWith("at ")) {
                    return truncateLine(trimmed, 240);
                }
            }
            return "Cloned app stopped unexpectedly";
        }

        /** Everything after the header separator (the stack trace), or the whole text. */
        public String tracePart() {
            int index = text.indexOf("\n" + SEPARATOR + "\n");
            if (index < 0 || index + SEPARATOR.length() + 2 >= text.length()) {
                return text;
            }
            return text.substring(index + SEPARATOR.length() + 2);
        }

        public String guestLabel() {
            if (packageName != null && !packageName.isEmpty()) {
                return packageName;
            }
            return "Cloned app";
        }
    }

    /** Directory holding crash reports below the host app's private files directory. */
    public static File directory(File filesDir) {
        if (filesDir == null) {
            return null;
        }
        return new File(filesDir, DIRECTORY_NAME);
    }

    /**
     * Records one uncaught exception. Never throws and never blocks on anything except a small
     * local file write. Returns the created report file, or null when nothing could be written.
     */
    public static File write(File filesDir, String processName, String packageName,
                             String threadName, String[] extraLines, Throwable error) {
        return writeAt(filesDir, System.currentTimeMillis(), processName, packageName,
                threadName, extraLines, error);
    }

    /** Same as {@link #write}, with an explicit timestamp (used by tests). */
    public static File writeAt(File filesDir, long timeMs, String processName, String packageName,
                               String threadName, String[] extraLines, Throwable error) {
        if (filesDir == null || error == null) {
            return null;
        }
        File target = null;
        try {
            File dir = directory(filesDir);
            if (dir == null) {
                return null;
            }
            if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
                return null;
            }
            target = File.createTempFile(PREFIX + timeMs + "-", SUFFIX, dir);
            String report = format(timeMs, processName, packageName, threadName, extraLines, error);
            writeText(target, report);
            prune(dir);
            return target;
        } catch (Throwable ignored) {
            // Best effort only; the crashing process is about to exit.
            if (target != null) {
                try {
                    //noinspection ResultOfMethodCallIgnored
                    target.delete();
                } catch (Throwable ignored2) {
                }
            }
            return null;
        }
    }

    /** Formats a crash report. Pure function, bounded to {@link #MAX_REPORT_CHARS}. */
    public static String format(long timeMs, String processName, String packageName,
                                String threadName, String[] extraLines, Throwable error) {
        StringBuilder sb = new StringBuilder(4096);
        sb.append("Time: ").append(timeMs).append('\n');
        sb.append("When: ").append(formatUtc(timeMs)).append('\n');
        sb.append("Guest package: ").append(cleanValue(packageName)).append('\n');
        sb.append("Process: ").append(cleanValue(processName)).append('\n');
        sb.append("Thread: ").append(cleanValue(threadName)).append('\n');
        sb.append("Kind: ").append(KIND_CRASH).append('\n');
        if (extraLines != null) {
            for (String line : extraLines) {
                if (line == null) {
                    continue;
                }
                String cleaned = cleanLine(line);
                if (!cleaned.isEmpty()) {
                    sb.append(cleaned).append('\n');
                }
            }
        }
        sb.append(SEPARATOR).append('\n');
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        try {
            error.printStackTrace(pw);
            pw.flush();
        } catch (Throwable ignored) {
            try {
                pw.print(error.toString());
                pw.flush();
            } catch (Throwable ignored2) {
            }
        }
        String trace = sw.toString();
        if (trace.trim().isEmpty()) {
            trace = String.valueOf(error);
        }
        sb.append(trace);
        return truncate(sb.toString(), MAX_REPORT_CHARS);
    }

    /**
     * Records an engine-side launch failure (for example, the guest could not be resolved or
     * started). Stored alongside crash reports so the vault can offer one copyable diagnostics
     * report even when no Java stack trace was produced. Never throws.
     */
    public static File writeLaunchFailure(File filesDir, String processName, String packageName,
                                          String[] extraLines, String summary, String details) {
        return writeLaunchFailureAt(filesDir, System.currentTimeMillis(), processName, packageName,
                extraLines, summary, details);
    }

    /** Same as {@link #writeLaunchFailure}, with an explicit timestamp (used by tests). */
    public static File writeLaunchFailureAt(File filesDir, long timeMs, String processName,
                                            String packageName, String[] extraLines,
                                            String summary, String details) {
        if (filesDir == null || (summary == null && details == null)) {
            return null;
        }
        File target = null;
        try {
            File dir = directory(filesDir);
            if (dir == null) {
                return null;
            }
            if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) {
                return null;
            }
            target = File.createTempFile(PREFIX + timeMs + "-", SUFFIX, dir);
            String report = formatLaunchFailure(timeMs, processName, packageName, extraLines,
                    summary, details);
            writeText(target, report);
            prune(dir);
            return target;
        } catch (Throwable ignored) {
            if (target != null) {
                try {
                    //noinspection ResultOfMethodCallIgnored
                    target.delete();
                } catch (Throwable ignored2) {
                }
            }
            return null;
        }
    }

    /** Formats an engine-side launch failure. Pure function, bounded to {@link #MAX_REPORT_CHARS}. */
    public static String formatLaunchFailure(long timeMs, String processName, String packageName,
                                             String[] extraLines, String summary, String details) {
        StringBuilder sb = new StringBuilder(1024);
        sb.append("Time: ").append(timeMs).append('\n');
        sb.append("When: ").append(formatUtc(timeMs)).append('\n');
        sb.append("Guest package: ").append(cleanValue(packageName)).append('\n');
        sb.append("Process: ").append(cleanValue(processName)).append('\n');
        sb.append("Thread: engine\n");
        sb.append("Kind: ").append(KIND_LAUNCH).append('\n');
        if (extraLines != null) {
            for (String line : extraLines) {
                if (line == null) {
                    continue;
                }
                String cleaned = cleanLine(line);
                if (!cleaned.isEmpty()) {
                    sb.append(cleaned).append('\n');
                }
            }
        }
        sb.append(SEPARATOR).append('\n');
        String cleanSummary = summary == null ? "" : summary.trim();
        String cleanDetails = details == null ? "" : details.trim();
        if (!cleanSummary.isEmpty()) {
            sb.append(cleanSummary);
        } else {
            sb.append("The virtual space could not start this cloned app");
        }
        if (!cleanDetails.isEmpty() && !cleanDetails.equals(cleanSummary)) {
            sb.append("\n\n").append(cleanDetails);
        }
        return truncate(sb.toString(), MAX_REPORT_CHARS);
    }

    /** Lists stored reports newest first. Returns an empty list when none exist or on error. */
    public static List<Entry> list(File filesDir) {
        List<Entry> result = new ArrayList<>();
        try {
            File dir = directory(filesDir);
            if (dir == null || !dir.isDirectory()) {
                return result;
            }
            File[] files = dir.listFiles();
            if (files == null) {
                return result;
            }
            for (File file : files) {
                if (!file.isFile()) {
                    continue;
                }
                String name = file.getName();
                if (!name.startsWith(PREFIX) || !name.endsWith(SUFFIX)) {
                    continue;
                }
                Entry entry = readEntry(file);
                if (entry != null) {
                    result.add(entry);
                }
            }
            Collections.sort(result, new Comparator<Entry>() {
                @Override
                public int compare(Entry a, Entry b) {
                    if (a.timeMs != b.timeMs) {
                        return a.timeMs > b.timeMs ? -1 : 1;
                    }
                    long ma = a.file.lastModified();
                    long mb = b.file.lastModified();
                    if (ma != mb) {
                        return ma > mb ? -1 : 1;
                    }
                    return b.file.getName().compareTo(a.file.getName());
                }
            });
        } catch (Throwable ignored) {
        }
        return result;
    }

    /**
     * Returns the newest report at or after {@code sinceMs}. When {@code packageName} is
     * non-empty, reports that clearly belong to a different guest package are skipped.
     */
    public static Entry latest(File filesDir, long sinceMs, String packageName) {
        String wanted = packageName == null ? "" : packageName.trim();
        for (Entry entry : list(filesDir)) {
            if (entry.timeMs < sinceMs) {
                continue;
            }
            if (!wanted.isEmpty() && entry.packageName != null
                    && !entry.packageName.isEmpty() && !wanted.equals(entry.packageName)) {
                continue;
            }
            return entry;
        }
        return null;
    }

    /** Deletes all stored crash reports. Returns the number of report files removed. */
    public static int clear(File filesDir) {
        int removed = 0;
        try {
            File dir = directory(filesDir);
            if (dir == null || !dir.isDirectory()) {
                return 0;
            }
            File[] files = dir.listFiles();
            if (files == null) {
                return 0;
            }
            for (File file : files) {
                if (!file.isFile()) {
                    continue;
                }
                String name = file.getName();
                if ((name.startsWith(PREFIX) && name.endsWith(SUFFIX))
                        || (name.startsWith(".crash-") && name.endsWith(".tmp"))) {
                    if (file.delete()) {
                        removed++;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return removed;
    }

    private static Entry readEntry(File file) {
        try {
            String text = readText(file, MAX_REPORT_CHARS + 4096);
            if (text == null || text.isEmpty()) {
                return null;
            }
            long timeMs = -1L;
            String process = "";
            String pkg = "";
            String thread = "";
            String kind = KIND_CRASH;
            int headerEnd = text.indexOf("\n" + SEPARATOR + "\n");
            int limit = headerEnd >= 0 ? headerEnd : Math.min(text.length(), 2048);
            String[] lines = text.substring(0, limit).split("\n");
            for (String line : lines) {
                int colon = line.indexOf(':');
                if (colon <= 0) {
                    continue;
                }
                String key = line.substring(0, colon).trim();
                String value = line.substring(colon + 1).trim();
                if ("Time".equals(key)) {
                    try {
                        timeMs = Long.parseLong(value);
                    } catch (NumberFormatException ignored) {
                    }
                } else if ("Process".equals(key)) {
                    process = value;
                } else if ("Guest package".equals(key)) {
                    pkg = value;
                } else if ("Thread".equals(key)) {
                    thread = value;
                } else if ("Kind".equals(key)) {
                    kind = KIND_LAUNCH.equals(value) ? KIND_LAUNCH : KIND_CRASH;
                }
            }
            if (timeMs < 0) {
                // Fall back to the timestamp embedded in the generated file name, then mtime.
                String name = file.getName();
                String rest = name.substring(PREFIX.length());
                int dash = rest.indexOf('-');
                try {
                    timeMs = Long.parseLong(dash > 0 ? rest.substring(0, dash) : rest);
                } catch (NumberFormatException e) {
                    timeMs = file.lastModified();
                }
            }
            return new Entry(file, timeMs, process, pkg, thread, kind, text);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void prune(File dir) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        List<File> reports = new ArrayList<>();
        for (File file : files) {
            if (!file.isFile()) {
                continue;
            }
            String name = file.getName();
            if (name.startsWith(PREFIX) && name.endsWith(SUFFIX)) {
                reports.add(file);
            }
        }
        if (reports.size() <= MAX_STORED_FILES) {
            return;
        }
        Collections.sort(reports, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                long ta = timestampFromName(a);
                long tb = timestampFromName(b);
                if (ta != tb) {
                    return ta > tb ? -1 : 1;
                }
                return b.getName().compareTo(a.getName());
            }
        });
        for (int i = MAX_STORED_FILES; i < reports.size(); i++) {
            try {
                //noinspection ResultOfMethodCallIgnored
                reports.get(i).delete();
            } catch (Throwable ignored) {
            }
        }
    }

    private static long timestampFromName(File file) {
        try {
            String rest = file.getName().substring(PREFIX.length());
            int dash = rest.indexOf('-');
            if (dash > 0) {
                return Long.parseLong(rest.substring(0, dash));
            }
        } catch (Throwable ignored) {
        }
        return file.lastModified();
    }

    private static void writeText(File file, String text) throws Exception {
        FileOutputStream out = new FileOutputStream(file);
        try {
            OutputStreamWriter writer = new OutputStreamWriter(out, StandardCharsets.UTF_8);
            writer.write(text);
            writer.flush();
        } finally {
            try {
                out.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private static String readText(File file, int maxChars) {
        try {
            InputStream in = new FileInputStream(file);
            try {
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[8192];
                int remaining = maxChars * 4;
                int read;
                while (remaining > 0 && (read = in.read(chunk, 0, Math.min(chunk.length, remaining))) != -1) {
                    buffer.write(chunk, 0, read);
                    remaining -= read;
                }
                String text = new String(buffer.toByteArray(), StandardCharsets.UTF_8);
                return text.length() > maxChars ? text.substring(0, maxChars) : text;
            } finally {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String cleanValue(String value) {
        if (value == null) {
            return "";
        }
        String cleaned = cleanLine(value);
        return truncateLine(cleaned, MAX_HEADER_VALUE_CHARS);
    }

    private static String cleanLine(String value) {
        if (value == null) {
            return "";
        }
        String cleaned = value.replace('\r', ' ').replace('\n', ' ').trim();
        return truncateLine(cleaned, MAX_HEADER_VALUE_CHARS);
    }

    private static String truncateLine(String value, int max) {
        if (value.length() <= max) {
            return value;
        }
        return value.substring(0, max - 1) + "…";
    }

    private static String truncate(String text, int maxChars) {
        if (text.length() <= maxChars) {
            return text;
        }
        String marker = "\n… [truncated]";
        int keep = Math.max(0, maxChars - marker.length());
        return text.substring(0, keep) + marker;
    }

    private static String formatUtc(long timeMs) {
        try {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US);
            format.setTimeZone(TimeZone.getTimeZone("UTC"));
            return format.format(new Date(timeMs));
        } catch (Throwable ignored) {
            return String.valueOf(timeMs);
        }
    }
}
