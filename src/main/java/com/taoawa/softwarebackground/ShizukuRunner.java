package com.taoawa.softwarebackground;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import rikka.shizuku.Shizuku;

/** Small, asynchronous bridge to the app's narrowly-scoped Shizuku UserService. */
final class ShizukuRunner {
    static final int PERMISSION_REQUEST_CODE = 4521;
    private static final long USER_SERVICE_TIMEOUT_MS = 20000L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService WORKER = Executors.newCachedThreadPool(r -> {
        Thread thread = new Thread(r, "software-background-shizuku");
        thread.setDaemon(true);
        return thread;
    });

    private ShizukuRunner() {}

    interface Callback { void onResult(Result result); }

    static final class Result {
        final boolean ok;
        final int exitCode;
        final String stdout;
        final String stderr;
        final String error;
        final int serviceUid;
        Result(boolean ok, int exitCode, String stdout, String stderr, String error, int serviceUid) {
            this.ok = ok;
            this.exitCode = exitCode;
            this.stdout = stdout == null ? "" : stdout;
            this.stderr = stderr == null ? "" : stderr;
            this.error = error == null ? "" : error;
            this.serviceUid = serviceUid;
        }
        static Result failure(String message) { return new Result(false, -1, "", "", message, -1); }
    }

    static boolean binderAvailable() {
        try { return Shizuku.pingBinder(); } catch (RuntimeException e) { return false; }
    }

    static boolean hasPermission() {
        try { return binderAvailable() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED; }
        catch (RuntimeException e) { return false; }
    }

    static void requestPermission() {
        try {
            if (Shizuku.isPreV11()) return;
            if (binderAvailable() && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(PERMISSION_REQUEST_CODE);
            }
        } catch (RuntimeException ignored) { }
    }

    static void execute(Context context, int operation, String[] packages, int[] uids, Callback callback) {
        Context appContext = context.getApplicationContext();
        Runnable begin = () -> bindAndExecute(appContext, operation, packages, uids, callback);
        if (Looper.myLooper() == Looper.getMainLooper()) begin.run();
        else MAIN.post(begin);
    }

    private static void bindAndExecute(Context context, int operation, String[] packages, int[] uids, Callback callback) {
        if (!binderAvailable()) {
            deliver(callback, Result.failure("Shizuku 服务未运行。请先启动 Shizuku，再重试。"));
            return;
        }
        if (!hasPermission()) {
            deliver(callback, Result.failure("尚未授予 Shizuku 权限。请在应用中点“请求 Shizuku 授权”。"));
            return;
        }

        ComponentName component = new ComponentName(context, BackgroundUserService.class);
        ApplicationInfo info = context.getApplicationInfo();
        boolean debuggable = (info.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        Shizuku.UserServiceArgs args = new Shizuku.UserServiceArgs(component)
                .tag("software-background-user-service")
                .version(6)
                .daemon(false)
                .debuggable(debuggable)
                .processNameSuffix("software-background");
        AtomicBoolean completed = new AtomicBoolean(false);
        final Runnable[] timeoutHolder = new Runnable[1];
        ServiceConnection connection = new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName name, IBinder service) {
                if (service == null) {
                    finishFailure("Shizuku UserService 返回空 Binder");
                    return;
                }
                WORKER.execute(() -> {
                    Result result = transact(service, operation, packages, uids);
                    MAIN.post(() -> finish(result));
                });
            }
            @Override public void onServiceDisconnected(ComponentName name) {
                if (!completed.get()) finishFailure("Shizuku UserService 已断开");
            }
            @Override public void onBindingDied(ComponentName name) {
                if (!completed.get()) finishFailure("Shizuku UserService 绑定已失效");
            }
            @Override public void onNullBinding(ComponentName name) {
                if (!completed.get()) finishFailure("Shizuku UserService 未能启动");
            }
            private void finishFailure(String message) { finish(Result.failure(message)); }
            private void finish(Result result) {
                if (!completed.compareAndSet(false, true)) return;
                if (timeoutHolder[0] != null) MAIN.removeCallbacks(timeoutHolder[0]);
                try { Shizuku.unbindUserService(args, this, true); } catch (RuntimeException ignored) { }
                deliver(callback, result);
            }
        };
        timeoutHolder[0] = () -> {
            if (!completed.compareAndSet(false, true)) return;
            try { Shizuku.unbindUserService(args, connection, true); } catch (RuntimeException ignored) { }
            deliver(callback, Result.failure("等待 Shizuku 后台服务响应超时。请确认 Shizuku 仍在运行，然后点“刷新后台列表”重试。"));
        };
        MAIN.postDelayed(timeoutHolder[0], USER_SERVICE_TIMEOUT_MS);
        try {
            Shizuku.bindUserService(args, connection);
        } catch (RuntimeException e) {
            if (completed.compareAndSet(false, true)) {
                MAIN.removeCallbacks(timeoutHolder[0]);
                try { Shizuku.unbindUserService(args, connection, true); } catch (RuntimeException ignored) { }
                deliver(callback, Result.failure("无法启动 Shizuku 服务：" + safeMessage(e)));
            }
        }
    }

    private static Result transact(IBinder binder, int operation, String[] packages, int[] uids) {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(BackgroundUserService.DESCRIPTOR);
            data.writeInt(operation);
            if (operation == BackgroundUserService.OP_FORCE_STOP) {
                data.writeStringArray(packages == null ? new String[0] : packages);
            } else if (operation == BackgroundUserService.OP_CLEAR_RUNNING) {
                data.writeStringArray(packages == null ? new String[0] : packages);
                data.writeIntArray(uids == null ? new int[0] : uids);
            }
            boolean handled = binder.transact(BackgroundUserService.TRANSACTION_EXEC, data, reply, 0);
            if (!handled) return Result.failure("UserService 不支持此操作。请更新应用后重试。");
            reply.readException();
            int exit = reply.readInt();
            String stdout = reply.readString();
            String stderr = reply.readString();
            String error = reply.readString();
            int uid = reply.readInt();
            reply.readLong();
            boolean ok = exit == 0 && (error == null || error.isEmpty());
            return new Result(ok, exit, stdout, stderr, error, uid);
        } catch (Exception e) {
            return Result.failure("Shizuku 调用失败：" + safeMessage(e));
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private static void deliver(Callback callback, Result result) {
        if (callback == null) return;
        if (Looper.myLooper() == Looper.getMainLooper()) callback.onResult(result);
        else MAIN.post(() -> callback.onResult(result));
    }

    private static String safeMessage(Throwable error) {
        String message = error.getMessage();
        return message == null || message.trim().isEmpty() ? error.getClass().getSimpleName() : message;
    }
}
