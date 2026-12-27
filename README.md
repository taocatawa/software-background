# 软件后台

最近更新：1.1.2（授权后可以读取并结束用户应用）。源码在 `main`，安装包在 [Release apk-v1.1.2](https://github.com/taocatawa/software-background/releases/tag/apk-v1.1.2)。

依赖 Shizuku 的 Android 后台应用管理器。列出正在运行的用户应用，可逐个结束，也可一键清理；同时提供通知栏操作按钮和快速设置磁贴。

1.1.0 起，界面使用 [LiquidDroid](https://github.com/NiladriHazra/LiquidDroid) 0.3.0 的液态玻璃控件（Dock、分段、按钮、开关、滑杆和玻璃面板）。清理仍然只调用 `am force-stop`，不清除数据、不卸载应用。

## 下载

- APK：[软件后台 1.1.2（versionCode 6）](https://github.com/taocatawa/software-background/releases/tag/apk-v1.1.2)
- 仅 **arm64**、**Android 12（API 31）及以上**。LiquidDroid 的玻璃渲染库只提供 arm64。
- 此 APK 为可调试的本地签名测试构建。若已安装 1.0.2 且签名不同，需要先卸载再安装。

## 运行方式

1. 从上方 Release 下载并安装 APK。
2. 打开 Shizuku 并启动服务。无线调试启动的 Shizuku 在设备重启后通常需要重新启动。
3. 打开「软件后台」，点「请求授权」或「请求 Shizuku 授权」，在提示中允许。
4. 点「刷新后台列表」。对单个应用点「清理」，或点「一键清理全部后台应用」。
5. 底部 Dock 可在「后台」「快捷」「关于」之间切换。通知栏快捷操作和快速设置磁贴在「快捷」页。
6. 「关于」页的玻璃扩散滑杆只改变界面，不影响清理范围。

## 清理范围

清理使用 Shizuku UserService 以 Shell/Root 权限调用 `am force-stop <package>`。只处理正在运行的用户安装应用（以及由用户更新过的系统应用），并排除「软件后台」本身。被结束的应用可能暂停推送、音乐、导航、同步或其他后台任务；重新打开后通常会恢复。

## 构建

需要 JDK 21、Android SDK 37.1 和 Build-Tools 36。Shizuku API 13.1.5 JAR 在 `libs/`。LiquidDroid 以本地 Maven 仓库放在 `vendor/liquiddroid/`，来自 [LiquidDroid 0.3.0 Compose starter](https://github.com/NiladriHazra/LiquidDroid/releases/tag/v0.3.0)。

```bash
./gradlew assembleDebug
```

产物：`build/outputs/apk/debug/SoftwareBackground-debug.apk`。
