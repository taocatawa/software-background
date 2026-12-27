package com.taoawa.softwarebackground;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

final class NotificationHelper {
    static final String CHANNEL_ID = "software_background_shortcut";
    static final int NOTIFICATION_ID = 7301;

    private NotificationHelper() {}

    static void ensureChannel(Context context) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "后台清理快捷操作", NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("在通知栏快速结束正在运行的用户应用，不清除应用数据");
        channel.setShowBadge(false);
        manager.createNotificationChannel(channel);
    }

    static boolean hasPermission(Context context) {
        return Build.VERSION.SDK_INT < 33
                || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    static boolean showShortcut(Context context) {
        ensureChannel(context);
        if (!hasPermission(context)) return false;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return false;
        manager.notify(NOTIFICATION_ID, build(context,
                "点按“清理后台”结束正在运行的用户应用", "清理后台"));
        return true;
    }

    static void showResult(Context context, String title, String detail) {
        ensureChannel(context);
        if (!hasPermission(context)) return;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) return;
        manager.notify(NOTIFICATION_ID, build(context, detail, title));
    }

    private static Notification build(Context context, String detail, String actionLabel) {
        Intent open = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent content = PendingIntent.getActivity(context, 7301, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent clear = new Intent(context, QuickActionReceiver.class)
                .setAction(QuickActionReceiver.ACTION_CLEAR_ALL);
        PendingIntent action = PendingIntent.getBroadcast(context, 7302, clear,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification_clean)
                .setContentTitle("软件后台")
                .setContentText(detail)
                .setContentIntent(content)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .addAction(new Notification.Action.Builder(R.drawable.ic_notification_clean,
                        actionLabel, action).build())
                .build();
    }
}
