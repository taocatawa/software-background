# 官方实现参考

- Shizuku API 开发文档与 13.1.5 版本记录：https://github.com/RikkaApps/Shizuku-API/blob/master/README.md 。本项目使用 `UserService` 在 Shizuku 授权身份下执行限定命令；授权前检查 Binder 与权限。
- Android 快速设置磁贴文档：https://developer.android.com/develop/ui/views/quicksettings-tiles 。本项目声明 `BIND_QUICK_SETTINGS_TILE` 和 `QS_TILE` action，并在 Android 14 及以上使用系统添加磁贴提示 API。
- Shizuku API MIT License：https://github.com/RikkaApps/Shizuku-API/blob/master/LICENSE ，随 `libs/LICENSE-Shizuku-API.txt` 附入。
- LiquidDroid Compose 接入说明：https://github.com/NiladriHazra/LiquidDroid/blob/main/docs/integration.md 。界面使用 `LiquidDroidApp`、`LiquidScaffold`、`LiquidDock`、`LiquidSegments`、`LiquidButton`、`LiquidSwitch`、`LiquidSlider` 与 `LiquidPane`。
