package com.taoawa.softwarebackground;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

final class BackgroundApps {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private BackgroundApps() {}

    interface LoadCallback { void onLoaded(List<Entry> entries, String error); }

    static final class Entry {
        final String packageName;
        final String label;
        final int uid;
        final Drawable icon;
        Entry(String packageName, String label, int uid, Drawable icon) {
            this.packageName = packageName;
            this.label = label;
            this.uid = uid;
            this.icon = icon;
        }
    }

    private static List<ApplicationInfo> installedUserAppInfos(Context context) {
        PackageManager pm = context.getPackageManager();
        List<ApplicationInfo> installed = pm.getInstalledApplications(0);
        List<ApplicationInfo> result = new ArrayList<>();
        for (ApplicationInfo info : installed) {
            if (info == null || info.packageName == null || info.packageName.equals(context.getPackageName())) continue;
            boolean system = (info.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            boolean updatedSystem = (info.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0;
            if (!system || updatedSystem) result.add(info);
        }
        return result;
    }

    static void load(Context context, LoadCallback callback) {
        Context app = context.getApplicationContext();
        ShizukuRunner.execute(app, BackgroundUserService.OP_LIST, null, null, result -> {
            if (!result.ok) {
                postLoaded(callback, Collections.emptyList(), nonempty(result.error, result.stderr,
                        "Shizuku 未能读取系统进程列表。"));
                return;
            }
            Thread worker = new Thread(() -> {
                try {
                    String ps = section(result.stdout, "PS");
                    String packages = section(result.stdout, "PKGS");
                    if (ps.isEmpty() || packages.isEmpty()) {
                        postLoaded(callback, Collections.emptyList(), "Shizuku 已授权，但返回的应用列表不完整。请再点一次刷新。");
                        return;
                    }
                    List<ProcessMatcher.ManagedApp> managed = ProcessMatcher.managedApps(packages);
                    String[] names = new String[managed.size()];
                    int[] uids = new int[managed.size()];
                    for (int i = 0; i < managed.size(); i++) {
                        names[i] = managed.get(i).packageName;
                        uids[i] = managed.get(i).uid;
                    }
                    Set<String> active = ProcessMatcher.runningPackages(ps, names, uids, app.getPackageName());
                    PackageManager pm = app.getPackageManager();
                    List<Entry> running = new ArrayList<>();
                    for (ProcessMatcher.ManagedApp info : managed) {
                        if (!active.contains(info.packageName) || info.packageName.equals(app.getPackageName())) continue;
                        String label = info.packageName;
                        Drawable icon = pm.getDefaultActivityIcon();
                        try {
                            ApplicationInfo applicationInfo = pm.getApplicationInfo(info.packageName, 0);
                            CharSequence resolved = pm.getApplicationLabel(applicationInfo);
                            if (resolved != null && resolved.length() > 0) label = resolved.toString();
                            icon = pm.getApplicationIcon(applicationInfo);
                        } catch (RuntimeException | PackageManager.NameNotFoundException ignored) { }
                        running.add(new Entry(info.packageName, label, info.uid, icon));
                    }
                    Collections.sort(running, Comparator.comparing((Entry entry) -> entry.label.toLowerCase())
                            .thenComparing(entry -> entry.packageName));
                    postLoaded(callback, running, null);
                } catch (RuntimeException e) {
                    postLoaded(callback, Collections.emptyList(), "整理后台应用列表失败：" + safeMessage(e));
                }
            }, "software-background-list-metadata");
            worker.start();
        });
    }

    static void clearAll(Context context, ShizukuRunner.Callback callback) {
        ShizukuRunner.execute(context.getApplicationContext(), BackgroundUserService.OP_CLEAR_RUNNING, null, null, callback);
    }

    static void clearOne(Context context, Entry entry, ShizukuRunner.Callback callback) {
        if (entry == null) {
            postResult(callback, ShizukuRunner.Result.failure("未找到要清理的应用。"));
            return;
        }
        ShizukuRunner.execute(context, BackgroundUserService.OP_FORCE_STOP,
                new String[]{entry.packageName}, null, callback);
    }

    private static String section(String stdout, String name) {
        if (stdout == null) return "";
        String start = "###" + name + "\n";
        int from = stdout.indexOf(start);
        if (from < 0) return "";
        from += start.length();
        int next = stdout.indexOf("\n###", from);
        if (next < 0) return stdout.substring(from).trim();
        return stdout.substring(from, next).trim();
    }

    private static void postLoaded(LoadCallback callback, List<Entry> entries, String error) {
        if (callback != null) MAIN.post(() -> callback.onLoaded(entries, error));
    }

    private static void postResult(ShizukuRunner.Callback callback, ShizukuRunner.Result result) {
        if (callback != null) MAIN.post(() -> callback.onResult(result));
    }

    private static String nonempty(String first, String second, String fallback) {
        if (first != null && !first.trim().isEmpty()) return first.trim();
        if (second != null && !second.trim().isEmpty()) return second.trim();
        return fallback;
    }

    private static String safeMessage(Throwable error) {
        String message = error.getMessage();
        return message == null || message.trim().isEmpty() ? error.getClass().getSimpleName() : message;
    }
}
