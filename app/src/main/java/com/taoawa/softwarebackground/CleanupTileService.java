package com.taoawa.softwarebackground;

import android.content.Intent;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.Toast;

public final class CleanupTileService extends TileService {
    private boolean running;

    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTileState();
    }

    @Override
    public void onClick() {
        super.onClick();
        if (running) return;
        if (!ShizukuRunner.hasPermission()) {
            Toast.makeText(this, "请先打开“软件后台”并启动、授权 Shizuku", Toast.LENGTH_LONG).show();
            Intent open = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivityAndCollapse(open);
            return;
        }
        running = true;
        updateTileState();
        BackgroundApps.clearAll(this, result -> {
            running = false;
            updateTileState();
            String message = result.ok ? firstLine(result.stdout)
                    : (result.error.isEmpty() ? result.stderr : result.error);
            if (message == null || message.trim().isEmpty()) message = result.ok ? "清理完成" : "操作失败";
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        });
    }

    private void updateTileState() {
        Tile tile = getQsTile();
        if (tile == null) return;
        tile.setLabel("清理后台");
        tile.setContentDescription(running ? "正在结束后台用户应用" : "结束正在运行的用户应用");
        tile.setState(running ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.updateTile();
    }

    private static String firstLine(String text) {
        return text == null ? "清理完成" : text.split("\\r?\\n", 2)[0].trim();
    }
}
