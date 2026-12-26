package com.taoawa.softwarebackground;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.StatusBarManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import rikka.shizuku.Shizuku;

public final class MainActivity extends Activity {
    private static final int REQUEST_NOTIFICATIONS = 3108;
    private static final int COLOR_BG = Color.rgb(10, 16, 32);
    private static final int COLOR_PANEL = Color.rgb(20, 29, 49);
    private static final int COLOR_PANEL_ALT = Color.rgb(27, 39, 63);
    private static final int COLOR_TEXT = Color.rgb(242, 246, 255);
    private static final int COLOR_MUTED = Color.rgb(162, 177, 203);
    private static final int COLOR_ACCENT = Color.rgb(124, 169, 255);
    private static final int COLOR_GREEN = Color.rgb(109, 220, 174);
    private static final int COLOR_RED = Color.rgb(255, 143, 148);

    private final AtomicBoolean loading = new AtomicBoolean(false);
    private final AtomicBoolean cleaning = new AtomicBoolean(false);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private int loadGeneration;
    private Runnable loadTimeout;
    private final List<BackgroundApps.Entry> runningEntries = new ArrayList<>();
    private LinearLayout root;
    private LinearLayout content;
    private LinearLayout appList;
    private TextView shizukuStatus;
    private TextView permissionStatus;
    private TextView countStatus;
    private TextView emptyState;
    private Button refreshButton;
    private Button clearAllButton;
    private Button grantButton;
    private Button notificationButton;
    private final Shizuku.OnBinderReceivedListener binderReceived = () -> {
        updateShizukuStatus();
        if (ShizukuRunner.hasPermission()) refreshApps();
    };
    private final Shizuku.OnBinderDeadListener binderDead = this::updateShizukuStatus;
    private final Shizuku.OnRequestPermissionResultListener permissionResult = (requestCode, grantResult) -> {
        if (requestCode == ShizukuRunner.PERMISSION_REQUEST_CODE) {
            updateShizukuStatus();
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                toast("Shizuku 已授权");
                refreshApps();
            } else {
                toast("未授予 Shizuku 权限");
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(COLOR_BG);
        getWindow().setNavigationBarColor(COLOR_BG);
        getWindow().getDecorView().setSystemUiVisibility(0);
        NotificationHelper.ensureChannel(this);
        buildInterface();
        Shizuku.addBinderReceivedListenerSticky(binderReceived);
        Shizuku.addBinderDeadListener(binderDead);
        Shizuku.addRequestPermissionResultListener(permissionResult);
        updateShizukuStatus();
        refreshApps();
    }

    @Override
    protected void onDestroy() {
        loadGeneration++;
        if (loadTimeout != null) mainHandler.removeCallbacks(loadTimeout);
        loading.set(false);
        try { Shizuku.removeBinderReceivedListener(binderReceived); } catch (RuntimeException ignored) { }
        try { Shizuku.removeBinderDeadListener(binderDead); } catch (RuntimeException ignored) { }
        try { Shizuku.removeRequestPermissionResultListener(permissionResult); } catch (RuntimeException ignored) { }
        super.onDestroy();
    }

    private void buildInterface() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(COLOR_BG);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(20), dp(18), dp(30));
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);

        TextView eyebrow = text("SHIZUKU · 后台进程管理", 12, COLOR_ACCENT, true);
        eyebrow.setLetterSpacing(0.06f);
        content.addView(eyebrow);
        TextView title = text("软件后台", 30, COLOR_TEXT, true);
        title.setPadding(0, dp(5), 0, dp(2));
        content.addView(title);
        TextView subtitle = text("查看正在运行的用户应用，并按需结束进程。", 14, COLOR_MUTED, false);
        content.addView(subtitle);

        LinearLayout shizukuCard = card();
        shizukuStatus = text("Shizuku：检查中", 15, COLOR_TEXT, true);
        permissionStatus = text("权限：检查中", 13, COLOR_MUTED, false);
        shizukuCard.addView(shizukuStatus);
        shizukuCard.addView(permissionStatus, withTop(5));
        LinearLayout shizukuButtons = row();
        grantButton = button("请求 Shizuku 授权", COLOR_PANEL_ALT, COLOR_TEXT);
        grantButton.setOnClickListener(v -> requestShizukuPermission());
        Button openShizuku = button("打开 Shizuku", COLOR_PANEL_ALT, COLOR_TEXT);
        openShizuku.setOnClickListener(v -> openShizuku());
        shizukuButtons.addView(grantButton, new LinearLayout.LayoutParams(0, dp(46), 1f));
        shizukuButtons.addView(openShizuku, withStart(9, 0, 0, 1f));
        shizukuCard.addView(shizukuButtons, withTop(12));
        content.addView(shizukuCard, withTop(18));

        LinearLayout summary = card();
        countStatus = text("正在读取后台应用…", 17, COLOR_TEXT, true);
        TextView summaryHint = text("仅结束用户安装的应用进程；不会清除应用数据或卸载应用。被结束的应用可能暂停通知与后台任务。", 13, COLOR_MUTED, false);
        summary.addView(countStatus);
        summary.addView(summaryHint, withTop(7));
        content.addView(summary, withTop(12));

        clearAllButton = button("一键清理全部后台应用", COLOR_ACCENT, Color.rgb(8, 19, 42));
        clearAllButton.setTextSize(16);
        clearAllButton.setOnClickListener(v -> clearAll());
        content.addView(clearAllButton, withTop(12));
        refreshButton = button("刷新后台列表", COLOR_PANEL_ALT, COLOR_TEXT);
        refreshButton.setOnClickListener(v -> refreshApps());
        content.addView(refreshButton, withTop(8));

        LinearLayout shortcuts = row();
        notificationButton = button("开启通知栏快捷操作", COLOR_PANEL, COLOR_TEXT);
        notificationButton.setOnClickListener(v -> enableNotificationShortcut());
        Button tileButton = button("添加快速设置磁贴", COLOR_PANEL, COLOR_TEXT);
        tileButton.setOnClickListener(v -> addQuickSettingsTile());
        shortcuts.addView(notificationButton, new LinearLayout.LayoutParams(0, dp(48), 1f));
        shortcuts.addView(tileButton, withStart(8, 0, 0, 1f));
        content.addView(shortcuts, withTop(12));

        TextView section = text("正在运行的用户应用", 18, COLOR_TEXT, true);
        section.setPadding(0, dp(25), 0, dp(8));
        content.addView(section);
        appList = new LinearLayout(this);
        appList.setOrientation(LinearLayout.VERTICAL);
        content.addView(appList);
        emptyState = text("尚未获取应用列表。请启动并授权 Shizuku 后刷新。", 14, COLOR_MUTED, false);
        emptyState.setGravity(Gravity.CENTER);
        emptyState.setPadding(dp(16), dp(24), dp(16), dp(24));
        appList.addView(emptyState);

        TextView websiteLink = text("打开 in.taoawa.me ↗", 13, COLOR_ACCENT, true);
        websiteLink.setGravity(Gravity.CENTER);
        websiteLink.setPadding(0, dp(18), 0, dp(12));
        websiteLink.setOnClickListener(v -> openWebsite());
        content.addView(websiteLink, withTop(8));
    }

    private void updateShizukuStatus() {
        if (shizukuStatus == null) return;
        boolean available = ShizukuRunner.binderAvailable();
        boolean permission = ShizukuRunner.hasPermission();
        shizukuStatus.setText(available ? "Shizuku：服务已连接" : "Shizuku：尚未启动或连接");
        shizukuStatus.setTextColor(available ? COLOR_GREEN : COLOR_RED);
        permissionStatus.setText(permission
                ? "权限：已授权，可读取后台进程并结束用户应用"
                : "权限：未授权。请在 Shizuku 服务运行后点下方授权按钮。");
        grantButton.setEnabled(available && !permission);
        grantButton.setAlpha(grantButton.isEnabled() ? 1f : 0.55f);
    }

    private void requestShizukuPermission() {
        if (!ShizukuRunner.binderAvailable()) {
            toast("请先打开 Shizuku 并启动服务");
            return;
        }
        if (ShizukuRunner.hasPermission()) {
            toast("Shizuku 已有权限");
            refreshApps();
            return;
        }
        ShizukuRunner.requestPermission();
    }

    private void openShizuku() {
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");
            if (launch != null) {
                startActivity(launch);
                return;
            }
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")));
        } catch (Exception e) {
            toast("无法打开 Shizuku 页面");
        }
    }

    private void openWebsite() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://in.taoawa.me")));
        } catch (Exception e) {
            toast("没有可用的浏览器打开网站");
        }
    }

    private void refreshApps() {
        updateShizukuStatus();
        if (!loading.compareAndSet(false, true)) return;
        int request = ++loadGeneration;
        if (loadTimeout != null) mainHandler.removeCallbacks(loadTimeout);
        setBusy(true);
        countStatus.setText("正在读取后台应用…");
        countStatus.setTextColor(COLOR_TEXT);
        loadTimeout = () -> {
            if (request != loadGeneration || !loading.compareAndSet(true, false)) return;
            setBusy(false);
            countStatus.setText("读取超时，请重试\n确认 Shizuku 正在运行后再刷新。");
            countStatus.setTextColor(COLOR_RED);
            showEmpty("如果仍无法读取，请重新打开 Shizuku 后再试。");
        };
        mainHandler.postDelayed(loadTimeout, 45000L);
        BackgroundApps.load(this, (entries, error) -> {
            if (request != loadGeneration || !loading.compareAndSet(true, false)) return;
            if (loadTimeout != null) mainHandler.removeCallbacks(loadTimeout);
            setBusy(false);
            runningEntries.clear();
            runningEntries.addAll(entries);
            if (error != null && !error.trim().isEmpty()) {
                countStatus.setText("暂时无法读取后台应用\n" + error.trim());
                countStatus.setTextColor(COLOR_RED);
                showEmpty("请确认 Shizuku 正在运行且已授权，然后点“刷新后台列表”重试。");
                return;
            }
            countStatus.setText("正在运行 " + entries.size() + " 个用户应用");
            countStatus.setTextColor(COLOR_TEXT);
            clearAllButton.setEnabled(!entries.isEmpty());
            clearAllButton.setAlpha(clearAllButton.isEnabled() ? 1f : 0.55f);
            renderApps(entries);
        });
    }

    private void clearAll() {
        if (!cleaning.compareAndSet(false, true)) return;
        setBusy(true);
        countStatus.setText("正在清理后台应用…");
        BackgroundApps.clearAll(this, result -> {
            cleaning.set(false);
            setBusy(false);
            if (result.ok) {
                toast(firstLine(result.stdout));
            } else {
                toast(nonempty(result.error, result.stderr, "请检查 Shizuku 是否正在运行并已授权"));
            }
            refreshApps();
        });
    }

    private void clearOne(BackgroundApps.Entry entry) {
        if (!cleaning.compareAndSet(false, true)) return;
        setBusy(true);
        BackgroundApps.clearOne(this, entry, result -> {
            cleaning.set(false);
            setBusy(false);
            if (result.ok) toast("已结束「" + entry.label + "」");
            else toast(nonempty(result.error, result.stderr, "清理失败"));
            refreshApps();
        });
    }

    private void renderApps(List<BackgroundApps.Entry> entries) {
        appList.removeAllViews();
        if (entries.isEmpty()) {
            showEmpty("当前没有检测到正在运行的后台用户应用。");
            return;
        }
        emptyState = null;
        for (int i = 0; i < entries.size(); i++) {
            BackgroundApps.Entry entry = entries.get(i);
            appList.addView(appRow(entry), withTop(i == 0 ? 0 : 8));
        }
    }

    private void showEmpty(String message) {
        appList.removeAllViews();
        TextView empty = text(message, 14, COLOR_MUTED, false);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(dp(16), dp(22), dp(16), dp(22));
        empty.setBackground(roundRect(COLOR_PANEL, 16));
        appList.addView(empty);
        emptyState = empty;
    }

    private View appRow(BackgroundApps.Entry entry) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(10), dp(10));
        row.setBackground(roundRect(COLOR_PANEL, 16));
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(entry.icon);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        row.addView(icon, new LinearLayout.LayoutParams(dp(46), dp(46)));
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setPadding(dp(12), 0, dp(7), 0);
        TextView name = text(entry.label, 15, COLOR_TEXT, true);
        TextView packageName = text(entry.packageName, 11, COLOR_MUTED, false);
        labels.addView(name);
        labels.addView(packageName, withTop(3));
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1f));
        Button stop = button("清理", COLOR_PANEL_ALT, COLOR_ACCENT);
        stop.setMinWidth(dp(62));
        stop.setOnClickListener(v -> clearOne(entry));
        row.addView(stop, new LinearLayout.LayoutParams(dp(66), dp(42)));
        return row;
    }

    private void setBusy(boolean busy) {
        refreshButton.setEnabled(!busy);
        clearAllButton.setEnabled(!busy && !runningEntries.isEmpty());
        refreshButton.setAlpha(refreshButton.isEnabled() ? 1f : 0.55f);
        clearAllButton.setAlpha(clearAllButton.isEnabled() ? 1f : 0.55f);
        if (appList != null) {
            for (int i = 0; i < appList.getChildCount(); i++) {
                View child = appList.getChildAt(i);
                if (child instanceof ViewGroup) {
                    ViewGroup group = (ViewGroup) child;
                    for (int j = 0; j < group.getChildCount(); j++) {
                        View nested = group.getChildAt(j);
                        if (nested instanceof Button) nested.setEnabled(!busy);
                    }
                }
            }
        }
    }

    private void enableNotificationShortcut() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
            return;
        }
        if (NotificationHelper.showShortcut(this)) toast("通知栏快捷清理已开启");
        else toast("无法创建通知栏快捷操作");
    }

    private void addQuickSettingsTile() {
        if (Build.VERSION.SDK_INT >= 34) {
            try {
                StatusBarManager manager = getSystemService(StatusBarManager.class);
                if (manager == null) throw new IllegalStateException("System tile API unavailable");
                manager.requestAddTileService(
                        new ComponentName(this, CleanupTileService.class),
                        getString(R.string.tile_label),
                        Icon.createWithResource(this, R.drawable.ic_tile_clean),
                        getMainExecutor(), result -> toast("已向系统请求添加磁贴；请在系统提示中确认"));
            } catch (RuntimeException e) {
                toast("无法弹出磁贴添加提示，请从通知栏编辑快速设置并手动添加“清理后台”");
            }
        } else {
            new AlertDialog.Builder(this)
                    .setTitle("添加快速设置磁贴")
                    .setMessage("下拉打开系统通知栏，点编辑按钮，在可用磁贴中找到“清理后台”并拖入快捷区域。")
                    .setPositiveButton("知道了", null)
                    .show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_NOTIFICATIONS) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                NotificationHelper.showShortcut(this);
                toast("通知栏快捷清理已开启");
            } else {
                toast("未开启通知权限；仍可添加快速设置磁贴");
            }
        }
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(15), dp(14), dp(15), dp(14));
        card.setBackground(roundRect(COLOR_PANEL, 18));
        return card;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private Button button(String label, int background, int foreground) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(label);
        button.setTextColor(foreground);
        button.setTextSize(13);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setBackground(roundRect(background, 14));
        button.setPadding(dp(8), 0, dp(8), 0);
        button.setMinHeight(dp(44));
        button.setStateListAnimator(null);
        return button;
    }

    private TextView text(String value, float size, int color, boolean bold) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        if (bold) text.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        text.setIncludeFontPadding(true);
        return text;
    }

    private GradientDrawable roundRect(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private LinearLayout.LayoutParams withTop(int margin) {
        return new LinearLayout.LayoutParams(-1, -2) {{ topMargin = dp(margin); }};
    }

    private LinearLayout.LayoutParams withStart(int margin, int top, int bottom, float weight) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(48), weight);
        params.leftMargin = dp(margin);
        params.topMargin = dp(top);
        params.bottomMargin = dp(bottom);
        return params;
    }

    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }

    private static String firstLine(String value) {
        if (value == null || value.trim().isEmpty()) return "清理完成";
        return value.split("\\r?\\n", 2)[0].trim();
    }

    private static String nonempty(String first, String second, String fallback) {
        if (first != null && !first.trim().isEmpty()) return first.trim();
        if (second != null && !second.trim().isEmpty()) return second.trim();
        return fallback;
    }
}
