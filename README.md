# 虚拟U盘（独立 App）

虚拟U盘独立 App，部分代码来自「玩机助手」(com.time.tools)。

## 功能

- **虚拟U盘**：把 `/sdcard` 上的 `.img` 镜像通过 USB `mass_storage` 功能模拟成 U 盘/移动硬盘，插到电脑上可见，可读写/只读切换。
- **本地挂载**：把 `.img` 镜像挂载到 `/mnt/TimeVUD`，手机上直接读写镜像内容。
- **生成镜像**：一键创建 1–64 GB 的稀疏镜像文件（默认 1 GB），可选 exFAT / FAT32 / 不格式化。
- **记住镜像**：自动记录上次选择的镜像路径，下次打开直接带出，不用重新选择；文件被删除时自动清除记录。
- **界面**：Material Design 3 风格，支持深色模式（跟随系统 / 浅色 / 深色），手机与平板双栏布局；屏幕旋转跟随系统自动旋转开关。
- **透明状态栏 / 沉浸导航条**：状态栏和手势导航栏（小白条）透明，内容延伸到系统栏下方，图标深浅随主题切换。
- **应用内更新**：顶部下载按钮检查 GitHub 最新 Release，有新版本时显示更新说明并直接下载、调起系统安装。
- **状态与日志**：显示运行状态、当前镜像、读写模式，并实时输出脚本日志（旋转/重建界面不丢失）。

## 使用

1. 安装 `out/虚拟U盘.apk`（Android 8.0+，需要 Root）。
2. 首次启动在 Magisk / KernelSU 中授权 Root。
3. 「选择镜像」挑一个已有的 `.img`，或直接在「生成新镜像」里创建。
4. 勾选「启用虚拟U盘」，USB 连电脑即可看到 U 盘；关闭时自动恢复原 MTP 连接。
5. 勾选「挂载镜像到 /mnt/TimeVUD」可在本机读写同一镜像（与虚拟U盘可同时开启）。

## 实现原理

与原版一致，操作 configfs USB gadget（`/config/usb_gadget/g1`）：

- 在 `configs/b.1` 下删除现有功能软链，`ln -s functions/mass_storage.0`；
- 写 `functions/mass_storage.0/lun.0/{file,ro,cdrom,removable,nofua,inquiry_string}`；
- `resetprop sys.usb.config mtp` / `sys.usb.state mtp` 后重绑 UDC（`echo '' > UDC; echo $sys.usb.controller > UDC`）；
- 关闭时清空 `lun.0/file` 并恢复原来的功能链接（MTP 等）后重新绑定 UDC；
- 本地挂载：`nsenter --mount=/proc/1/ns/mnt -- mount -o rw IMG /mnt/TimeVUD`，状态记在 `sys.TimeVUD.MountFlag`；
- 生成镜像：`truncate -s NG` + `mkfs.exfat` / `mkfs.vfat -F 32`。

脚本和二进制（busybox / mkfs.exfat / resetprop）随 APK 打包，启动时解压到应用私有目录，再复制到 `/data/local/tmp/TimeVUD/bin` 由 root 执行。

## 目录结构

```
app/src/main/
  AndroidManifest.xml
  java/com/vud/standalone/
    MainActivity.java        主界面
    FilePickerActivity.java  镜像文件选择器
    VudManager.java          解压资源、拼装并执行脚本
    RootShell.java           su 执行与输出收集
    MdSwitch.java            自绘 MD3 开关
    ThemePrefs.java          深色模式偏好与配置包装
    EdgeToEdge.java          透明状态栏/沉浸导航栏与系统栏内边距
    EdgeToEdge30.java        Android 11+ 系统栏外观
    UpdateChecker.java       GitHub Release 检查与 APK 下载
    ApkProvider.java         只读暴露 update.apk 给系统安装器
    VudApp.java              崩溃日志记录
  assets/scripts/            lib.sh status.sh create_img.sh mount_img.sh vud.sh
  assets/bin/                busybox mkfs.exfat resetprop（arm64）
  res/layout/                activity_main.xml（手机） / layout-sw600dp（平板） / activity_file_picker.xml / item_file.xml
  res/values/ values-night/  MD3 浅色/深色调色板与样式
build.gradle / settings.gradle / gradlew   Gradle 标准工程
app/build.gradle              模块配置（版本号、签名、SDK 版本）
.github/workflows/build.yml   GitHub Actions：打 tag 自动构建并发布 Release
out/VirtualUsb.apk           本地构建产物（可选）
```

## 构建

标准 Gradle 工程，Android Studio 直接打开，或命令行：

```bash
# 本地：把签名信息放在仓库根目录 keystore.properties（不入库，已在 .gitignore）
#   storeFile=/绝对路径/vud-release.jks
#   storePassword=***
#   keyAlias=vud
#   keyPassword=***
./gradlew assembleRelease
# 产物：app/build/outputs/apk/release/app-release.apk
```

环境要求：JDK 17+、Android SDK（`platforms;android-35`、`build-tools;35.0.0`，`ANDROID_HOME` 指向 SDK 根目录）。

### GitHub Actions 自动构建

`.github/workflows/build.yml`：推 `v*` tag 或手动 `workflow_dispatch` 触发，runner 为 `ubuntu-latest`。

仓库 Secrets 需配置：

| Secret | 内容 |
|---|---|
| `KEYSTORE_BASE64` | `base64 -w0 vud-release.jks` 的输出 |
| `KEYSTORE_PASSWORD` | keystore 口令 |
| `KEY_ALIAS` | `vud` |
| `KEY_PASSWORD` | key 口令 |

打 tag 会同时创建 GitHub Release 并上传 `VirtualUsb-<tag>.apk`。

### 签名

正式发布使用 `vud-release.jks`（RSA 4096，有效期 30 年），证书 SHA-256：`42:42:FE:1D:1A:F5:39:41:35:A4:07:92:64:5A:23:DD:C3:62:84:90:98:C4:5E:24:88:CC:70:F3:D7:A7:9A:63`。该 keystore 与口令不在仓库内（本机存放在 `../vud-signing/`，CI 用 Secrets）。换签名后旧版本（debug 签名的 v1.7 及更早）无法覆盖安装，需先卸载。

## 版本

- v1.9：横屏时内容延伸进刘海/挖孔区域，不再出现黑边。

- v1.8：改用标准 Gradle 工程与正式发布签名（vud-release.jks），GitHub Actions 自动构建发布。

- v1.7：屏幕旋转跟随系统；透明状态栏与沉浸导航条；应用内检查 GitHub 更新并下载安装；修复启动闪退（透明状态栏初始化改到 setContentView 之后）。
- v1.6：默认镜像大小改为 1 GB；记录上次选择的镜像文件。
- v1.5：新增夜间模式；恢复竖屏与自动旋转。
- v1.4：MD3 开关、镜像大小新增 1 GB 选项、日志旋转不丢失。
- v1.3：Material Design 3 重做界面，新增平板双栏布局。
- v1.0：初始独立版本（部分代码来自玩机助手）。

## 备注

- 需要设备内核支持 USB gadget 的 `mass_storage` 功能；部分机型可能需要在开发者选项里把 USB 模式设为「USB 网络共享/MTP」等以触发 gadget 重新枚举。
- 生成的镜像为稀疏文件，实际占用空间随写入增长。
- 本 App 仅封装了原玩机助手的脚本逻辑，行为与原版一致（额外补了关闭时恢复 MTP 功能链接的处理）。
- 应用内更新读取本仓库的 GitHub Release（`releases/latest`），取其中第一个 `.apk` 附件下载安装；需要联网，首次安装更新需允许「安装未知应用」。
