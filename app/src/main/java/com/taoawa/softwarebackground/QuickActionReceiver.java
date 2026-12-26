package com.taoawa.softwarebackground;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

public final class QuickActionReceiver extends BroadcastReceiver {
    static final String ACTION_CLEAR_ALL = "com.taoawa.softwarebackground.action.CLEAR_ALL";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION_CLEAR_ALL.equals(intent.getAction())) return;
        PendingResult pending = goAsync();
        Context app = context.getApplicationContext();
        try {
            BackgroundApps.clearAll(app, result -> {
                String title = result.ok ? "后台清理完成" : "后台清理未完成";
                String detail = result.ok ? firstLine(result.stdout) : nonempty(result.error, result.stderr);
                if (detail.isEmpty()) detail = result.ok ? "已完成" : "请先启动 Shizuku 并授权软件后台";
                NotificationHelper.showResult(app, title, detail);
                String toastText = result.ok ? detail : "软件后台：" + detail;
                MAIN.post(() -> Toast.makeText(app, toastText, Toast.LENGTH_LONG).show());
                pending.finish();
            });
        } catch (RuntimeException e) {
            NotificationHelper.showResult(app, "无法清理后台", e.getMessage() == null ? "请打开软件后台检查 Shizuku 状态" : e.getMessage());
            pending.finish();
        }
    }

    private static String firstLine(String text) {
        if (text == null || text.trim().isEmpty()) return "清理完成";
        return text.split("\\r?\\n", 2)[0].trim();
    }

    private static String nonempty(String first, String second) {
        if (first != null && !first.trim().isEmpty()) return first.trim();
        if (second != null && !second.trim().isEmpty()) return second.trim();
        return "请先启动 Shizuku 并授权软件后台";
    }
}
