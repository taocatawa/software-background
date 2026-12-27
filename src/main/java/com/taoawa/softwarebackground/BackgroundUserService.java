package com.taoawa.softwarebackground;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Process;
import android.os.RemoteException;
import android.os.SystemClock;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** Shizuku UserService endpoint; accepts only process-list and package force-stop operations. */
public final class BackgroundUserService extends Binder {
    static final String DESCRIPTOR = "com.taoawa.softwarebackground.IBackgroundUserService";
    static final int TRANSACTION_EXEC = IBinder.FIRST_CALL_TRANSACTION;
    private static final int TRANSACTION_DESTROY = 16777115;
    static final int OP_LIST = 1;
    static final int OP_FORCE_STOP = 2;
    static final int OP_CLEAR_RUNNING = 3;
    private static final int MAX_OUTPUT_BYTES = 32768;
    private static final int COMMAND_TIMEOUT_MS = 10000;
    private static final String SELF = "com.taoawa.softwarebackground";
    private static final Pattern PACKAGE_NAME = Pattern.compile("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+");
    private final long startedAt = SystemClock.elapsedRealtime();

    public BackgroundUserService() { super(); }

    @Override
    protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
        if (code == IBinder.INTERFACE_TRANSACTION) {
            if (reply != null) reply.writeString(DESCRIPTOR);
            return true;
        }
        if (code == TRANSACTION_DESTROY) {
            if (reply != null) reply.writeNoException();
            Thread shutdown = new Thread(() -> {
                SystemClock.sleep(100);
                System.exit(0);
            }, "software-background-user-service-shutdown");
            shutdown.setDaemon(true);
            shutdown.start();
            return true;
        }
        if (code != TRANSACTION_EXEC) return super.onTransact(code, data, reply, flags);
        data.enforceInterface(DESCRIPTOR);
        int operation = data.readInt();
        String[] packages = null;
        int[] uids = null;
        if (operation == OP_FORCE_STOP) {
            packages = data.createStringArray();
        } else if (operation == OP_CLEAR_RUNNING) {
            packages = data.createStringArray();
            uids = data.createIntArray();
        }
        Result result = execute(operation, packages, uids);
        reply.writeNoException();
        reply.writeInt(result.exitCode);
        reply.writeString(result.stdout);
        reply.writeString(result.stderr);
        reply.writeString(result.error);
        reply.writeInt(Process.myUid());
        reply.writeLong(startedAt);
        return true;
    }

    private static Result execute(int operation, String[] packages, int[] uids) {
        int uid = Process.myUid();
        if (uid != 2000 && uid != 0) {
            return new Result(-1, "", "", "Shizuku UserService UID=" + uid + "; expected shell UID 2000 or root UID 0");
        }
        if (operation == OP_LIST) {
            return listProcesses();
        }
        if (operation == OP_FORCE_STOP) {
            if (!validPackages(packages)) return new Result(-1, "", "", "Invalid package list");
            return forceStopPackages(packages);
        }
        if (operation == OP_CLEAR_RUNNING) {
            if (!validPackages(packages) || uids == null || uids.length != packages.length) {
                return new Result(-1, "", "", "Invalid app identity list");
            }
            Result snapshot = listProcesses();
            if (snapshot.exitCode != 0) return snapshot;
            Set<String> running = ProcessMatcher.runningPackages(snapshot.stdout, packages, uids, SELF);
            return forceStopPackages(running.toArray(new String[0]));
        }
        return new Result(-1, "", "", "Unsupported operation");
    }

    private static Result listProcesses() {
        Result detailed = run(new String[]{"/system/bin/ps", "-A", "-o", "UID,NAME"}, COMMAND_TIMEOUT_MS);
        if (usableProcessList(detailed)) return detailed;

        Result compatible = run(new String[]{"/system/bin/ps", "-A"}, COMMAND_TIMEOUT_MS);
        if (usableProcessList(compatible)) return compatible;

        String detail = "ps -A -o UID,NAME failed: " + firstNonempty(detailed.error, detailed.stderr, "no output")
                + "; ps -A failed: " + firstNonempty(compatible.error, compatible.stderr, "no output");
        return new Result(compatible.exitCode, compatible.stdout, compatible.stderr, detail);
    }

    private static boolean usableProcessList(Result result) {
        return result != null && result.exitCode == 0 && result.error.isEmpty() && !result.stdout.trim().isEmpty();
    }

    private static String firstNonempty(String first, String second, String fallback) {
        if (first != null && !first.trim().isEmpty()) return first.trim();
        if (second != null && !second.trim().isEmpty()) return second.trim();
        return fallback;
    }

    private static boolean validPackages(String[] packages) {
        if (packages == null || packages.length > 2000) return false;
        for (String packageName : packages) {
            if (packageName == null || packageName.equals(SELF) || !PACKAGE_NAME.matcher(packageName).matches()) return false;
        }
        return true;
    }

    private static Result forceStopPackages(String[] packages) {
        int succeeded = 0;
        List<String> errors = new ArrayList<>();
        for (String packageName : packages) {
            Result result = run(new String[]{"/system/bin/am", "force-stop", packageName}, COMMAND_TIMEOUT_MS);
            if (result.exitCode == 0 && result.error.isEmpty()) {
                succeeded++;
            } else {
                errors.add(packageName + ": " + (result.error.isEmpty() ? result.stderr : result.error));
            }
        }
        StringBuilder summary = new StringBuilder("清理完成：共匹配 ")
                .append(packages.length).append(" 个后台应用，成功 ").append(succeeded).append(" 个。");
        for (String packageName : packages) summary.append("\n已结束：").append(packageName);
        for (String error : errors) summary.append("\n未能结束：").append(error);
        return new Result(0, summary.toString(), "", "");
    }

    private static Result run(String[] argv, int timeoutMs) {
        java.lang.Process process = null;
        FutureTask<String> stdout = null;
        FutureTask<String> stderr = null;
        try {
            process = new ProcessBuilder(argv).start();
            final java.lang.Process child = process;
            stdout = new FutureTask<>(() -> readBounded(child.getInputStream()));
            stderr = new FutureTask<>(() -> readBounded(child.getErrorStream()));
            Thread outThread = new Thread(stdout, "software-background-stdout");
            Thread errThread = new Thread(stderr, "software-background-stderr");
            outThread.setDaemon(true);
            errThread.setDaemon(true);
            outThread.start();
            errThread.start();
            if (!process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
                return new Result(-1, output(stdout), output(stderr), "命令超时");
            }
            return new Result(process.exitValue(), output(stdout), output(stderr), "");
        } catch (IOException e) {
            if (process != null) process.destroyForcibly();
            return new Result(-1, output(stdout), output(stderr), e.getClass().getSimpleName() + ": " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (process != null) process.destroyForcibly();
            return new Result(-1, output(stdout), output(stderr), "执行被中断");
        }
    }

    private static String readBounded(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[1024];
        int count;
        while ((count = input.read(buffer)) != -1) {
            int remaining = MAX_OUTPUT_BYTES - output.size();
            if (remaining > 0) output.write(buffer, 0, Math.min(count, remaining));
        }
        return new String(output.toByteArray(), StandardCharsets.UTF_8).trim();
    }

    private static String output(FutureTask<String> task) {
        if (task == null) return "";
        try { return task.get(2, TimeUnit.SECONDS); }
        catch (Exception e) { return "<读取命令输出失败: " + e.getClass().getSimpleName() + ">"; }
    }

    private static final class Result {
        final int exitCode;
        final String stdout;
        final String stderr;
        final String error;
        Result(int exitCode, String stdout, String stderr, String error) {
            this.exitCode = exitCode;
            this.stdout = stdout == null ? "" : stdout;
            this.stderr = stderr == null ? "" : stderr;
            this.error = error == null ? "" : error;
        }
    }
}
