# HyperOS FCM Guard

免 Root、免 Shizuku 的国行小米 HyperOS Google Play 服务（FCM）白名单守护与实时连通性监控工具，采用 Jetpack Compose + Material Design 3（Material You 动态取色）。

## 核心功能

1. **自动守护 `MILLET_NO_RESTRICT_APP`（免 Root / 免 Shizuku）**
   - 通过 `targetSdk = 22` + 普通「修改系统设置（`WRITE_SETTINGS`）」权限，自动将 Google Play 服务（`com.google.android.gms`）维持在 HyperOS 底层无限制白名单 `Settings.System.MILLET_NO_RESTRICT_APP` 中，不申请读取应用列表权限。
   - 后台前台服务内置 `ContentObserver`，当系统 `PowerKeeper` 重写白名单时自动补回，并保留原有白名单应用不误删。
   - 支持开机自启恢复守护，记录完整修复次数与事件日志。

2. **FCM 推送通道实时监控**
   - 并行对 `mtalk.google.com`（5228 / 5229 / 5230 / 443）与 `alt1-mtalk.google.com:5228` 进行真实 TCP + TLS（SNI）握手测试与 Google 证书校验。
   - 自动识别 Fake-IP（`198.18.0.0/15`）与代理节点劫持 `*.google.com`（如 80 端口返回 `nginx` 502 等异常代理响应头），并在通道异常时发送通知告警。
   - 快捷直达系统内置 FCM 诊断（`*#*#426#*#*`）与 HyperOS 自启动/省电策略入口。

3. **GitHub 检查更新与应用内下载**
   - 直接查询 GitHub Releases API 检查最新版本、展示更新日志与 APK 大小。
   - 支持应用内带进度条流式下载 APK，并同步导出到 `/sdcard/Download/HyperOS-FCM-Guard/`，提供一键调起安装器与 Android 14+ 低 targetSdk 一键复制 ADB 覆盖安装命令。

## 安装方式（Android 14 / 15 / 16 / 17）

由于本应用刻意使用 `targetSdk = 22` 以实现**免 Shizuku 读写 `MILLET_NO_RESTRICT_APP`**，在 Android 14+ 设备上需通过 ADB 加参数绕过低 targetSdk 拦截：

```bash
adb install -r --bypass-low-target-sdk-block hyperos-fcm-guard-v1.0.0-release.apk
```

首次打开应用后：
1. 点击「去授予权限」开启 **修改系统设置**；
2. 点击「立即保护 GMS」并开启 **后台自动守护**；
3. 建议在设置页将本应用自身以及需要收 FCM 通知的应用（如 Muse、Telegram）开启 **自启动 + 省电无限制**。

## 本地构建

```bash
./gradlew testDebugUnitTest assembleRelease
```

如需正式签名打包，可在仓库根目录放置 `key.properties`（已加入 `.gitignore`）：

```properties
storeFile=release.keystore
storePassword=...
keyAlias=fcmguard
keyPassword=...
```
