# 软件后台

一个依赖 Shizuku 的 Android 后台应用管理器：列出正在运行的用户应用，可逐个结束，也可一键清理；同时提供通知栏操作按钮和快速设置磁贴。

## 下载

- APK：[软件后台 1.0.2（versionCode 3）](https://github.com/taocatawa/software-background/releases/tag/apk-v1.0.2)
- 此 APK 为可调试的本地签名测试构建，不是正式发布签名。

## 运行方式

1. 从上方 GitHub Releases 页面下载并安装 `软件后台.apk`。
2. 打开 Shizuku 并启动服务；无线调试启动的 Shizuku 在设备重启后通常需要重新启动。
3. 打开“软件后台”，点“请求 Shizuku 授权”，在 Shizuku 提示中允许。
4. 点“刷新后台列表”，对单个应用点“清理”，或点“一键清理全部后台应用”。
5. 要在通知栏操作，点“开启通知栏快捷操作”并允许通知权限；要用快速设置，点“添加快速设置磁贴”，或在系统通知栏编辑磁贴列表。

## 清理范围

清理使用 Shizuku UserService 以 Shell/Root 权限调用 `am force-stop <package>`。只处理正在运行的用户安装应用（以及由用户更新过的系统应用），并排除“软件后台”本身；不会清除应用数据、卸载应用或修改应用设置。被结束的应用可能暂停推送通知、音乐播放、导航、同步或其他后台任务；重新打开应用后通常会恢复。

本工具依据系统进程列表识别运行应用。个别厂商系统可能调整进程列表格式或限制命令；遇到无法读取时会显示错误，不会改为清除数据。

## 构建

工程使用 Java 17、Android Gradle Plugin 8.6.1、compileSdk 34 / targetSdk 34，Shizuku API 13.1.5 JAR 已放在 `app/libs/runtime/`。

```bash
./gradlew assembleDebug
```

项目还包含 `scripts/build-apk.sh`，用于已安装 Android SDK/build-tools 的环境。默认签名仅用于本地安装测试，若要正式发布需配置自己的发布签名。
