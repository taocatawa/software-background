package com.taoawa.softwarebackground;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Matches Android ps output to packages visible to the current user. */
final class ProcessMatcher {
    private static final Pattern APP_UID = Pattern.compile("u(\\d+)_a(\\d+)");
    private static final Pattern NUMERIC = Pattern.compile("\\d+");

    private ProcessMatcher() {}

    static Set<String> runningPackages(String psOutput, String[] packages, int[] uids, String excludedPackage) {
        Set<String> running = new LinkedHashSet<>();
        if (psOutput == null || packages == null || uids == null || packages.length != uids.length) return running;
        String[] lines = psOutput.split("\\r?\\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            String[] columns = trimmed.split("\\s+");
            if (columns.length < 2) continue;
            if (columns[0].equalsIgnoreCase("UID") || columns[0].equalsIgnoreCase("USER")) continue;
            String process = columns[columns.length - 1];
            if (process.equalsIgnoreCase("NAME") || process.equalsIgnoreCase("CMD")) continue;
            int processUid = decodeUid(columns[0]);
            for (int i = 0; i < packages.length; i++) {
                String packageName = packages[i];
                if (packageName == null || packageName.isEmpty() || packageName.equals(excludedPackage)) continue;
                if (processBelongsTo(process, packageName) || (processUid >= 0 && processUid == uids[i])) {
                    running.add(packageName);
                }
            }
        }
        return running;
    }

    static int decodeUid(String value) {
        if (value == null) return -1;
        String normalized = value.trim();
        if (NUMERIC.matcher(normalized).matches()) {
            try { return Integer.parseInt(normalized); } catch (NumberFormatException ignored) { return -1; }
        }
        Matcher matcher = APP_UID.matcher(normalized);
        if (!matcher.matches()) return -1;
        try {
            int userId = Integer.parseInt(matcher.group(1));
            int appId = 10000 + Integer.parseInt(matcher.group(2));
            return userId * 100000 + appId;
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }

    static boolean processBelongsTo(String process, String packageName) {
        return process.equals(packageName) || process.startsWith(packageName + ":");
    }

    static final class ManagedApp {
        final String packageName;
        final int uid;
        ManagedApp(String packageName, int uid) {
            this.packageName = packageName;
            this.uid = uid;
        }
    }

    /** Parses `pm list packages -U -f` and keeps user-installed or updated packages. */
    static List<ManagedApp> managedApps(String pmOutput) {
        List<ManagedApp> apps = new ArrayList<>();
        if (pmOutput == null || pmOutput.isEmpty()) return apps;
        String[] lines = pmOutput.split("\\r?\\n");
        for (String line : lines) {
            String trimmed = line.trim();
            if (!trimmed.startsWith("package:")) continue;
            int uidAt = trimmed.lastIndexOf(" uid:");
            if (uidAt < 0) continue;
            String left = trimmed.substring("package:".length(), uidAt);
            int split = left.lastIndexOf('=');
            if (split <= 0 || split >= left.length() - 1) continue;
            String path = left.substring(0, split);
            String packageName = left.substring(split + 1);
            if (!path.startsWith("/data/app/") && !path.startsWith("/mnt/expand/")) continue;
            if (!packageName.contains(".")) continue;
            int uid;
            try {
                uid = Integer.parseInt(trimmed.substring(uidAt + " uid:".length()).trim());
            } catch (NumberFormatException ignored) {
                continue;
            }
            apps.add(new ManagedApp(packageName, uid));
        }
        return apps;
    }
}
