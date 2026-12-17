# Let’s Go Go Go

一款面向校园生活的轻量 Android 运动助手。把晚上的拉伸放进「今日计划」，到点就从计划开始计时。保存后，计划会自动打勾，本周记录也会多出这次运动。

**[下载 Android 1.0.0 正式版 APK](https://github.com/IniJyou/Let-s-Go-Go-Go/releases/download/v1.0.0/LetsGoGoGo-1.0.0-offline.apk)**　·　[发布说明](https://github.com/IniJyou/Let-s-Go-Go-Go/releases/tag/v1.0.0)　·　[迭代记录](docs/iteration-log.md)　·　[从源码构建](#构建与运行)

Android 8.0 及以上 · 8.30 MiB · 2026-12-17 发布。公开版无需注册或配置 Key，支持 GPS 记录和离线轨迹预览，不含高德 SDK 或联网底图。

| 今日 | 运动计时 | 本周记录 |
| :---: | :---: | :---: |
| <img src="docs/evidence/v1.0.0/offline-home.png" width="240" alt="今日页的运动时长、计划和睡眠卡片"> | <img src="docs/evidence/v1.0.0/offline-running.png" width="240" alt="羽毛球计时页的时长、暂停和长按结束按钮"> | <img src="docs/evidence/v1.0.0/offline-restart-week.png" width="240" alt="重启后在本周记录中找到刚保存的羽毛球运动"> |
| 安排运动、饮食和作息 | 计时、暂停，长按结束 | 按周查看，点日期筛选 |

以上截图来自 1.0.0 离线版的模拟器测试。[查看完整测试过程](docs/evidence/v1.0.0/checks.md) · [深色模式预览](docs/evidence/v0.9.0/today-dark.png)

## 安装与升级

首次安装请在 [v1.0.0 Release](https://github.com/IniJyou/Let-s-Go-Go-Go/releases/tag/v1.0.0) 的 Assets 中下载 `LetsGoGoGo-1.0.0-offline.apk`，在 Android 手机上打开并按系统提示安装。源码压缩包用于开发。日常记录保存在本机。

> **正在用 0.9.4 试用版？** 试用版和正式版的签名不同，公开 APK 无法直接覆盖试用版。若要保留旧记录，请勿卸载或清除数据。可以先在另一台设备上体验 1.0.0。

<details>
<summary>核对安装包与签名</summary>

| 项目 | 1.0.0 离线版 |
| --- | --- |
| 包名与版本号 | `app.letsgogogo` · 21 |
| 文件大小 | 8,707,126 字节 |
| APK SHA-256 | `FF10EC6BB53E5E8C5A9D942036C780E53DB6373DAD736AFE99904B7A0D9C3C77` |
| 发布证书 SHA-256 | `404FAF01DA24BB2587156DF8882F333D958A0E6D7457DE08B26214660B06F0A2` |

在 Windows 的下载目录运行 `Get-FileHash .\LetsGoGoGo-1.0.0-offline.apk -Algorithm SHA256`，将结果与 APK SHA-256 对照。

</details>

## 第一次运动

1. 在「今日」打开「今日计划」，添加一次拉伸，拨动钟面设定时间。
2. 从这项计划进入运动，点开始，等待 3 秒倒计时。尝试暂停、继续，长按结束并保存。
3. 查看运动详情，回到「今日」检查完成标记，再到「档案」打开本周运动，按日期找到刚保存的记录。

室内还可以选择羽毛球。户外跑步、健走和骑行支持 GPS 轨迹，定位未就绪时可以先计时。中途丢失定位时，计时继续，详情页会标出轨迹断点。需要联网底图时，请按[高德配置说明](#配置高德底图)自行构建。

没有 Android 设备也能浏览[高保真设计母版](prototype/code_artifact.html)和[早期交互原型](prototype/README.md)。下载仓库后用浏览器打开对应的 HTML，样式依赖 Tailwind CDN，需要联网。原型中的定位和历史示例用于演示。

## 项目资料

| 想了解什么 | 从这里开始 |
| --- | --- |
| 功能与界面 | [首版需求](docs/requirements.md) · [页面和交互设计](docs/ui-spec.md) |
| 实现方式 | [架构与本地存储](docs/architecture.md) · [Android 源码](app/src/) · [Room 数据库结构](app/schemas/) |
| 测试与改进 | [可用性测试任务](docs/test-plan.md) · [各版改动](docs/iteration-log.md) · [定位检查](tools/checks/) |
| 发布前走查 | [0.9.3 的四项修复](docs/evidence/v0.9.3/checks.md) · [0.9.4 的十项复测](docs/evidence/v0.9.4/checks.md) |

## 开发环境

| 项目 | 约定 |
| --- | --- |
| 开发机 | Windows，Android Studio 与工程所需的 Android SDK、Platform-Tools |
| 应用 | 单个 Android 应用模块，Kotlin、Jetpack Compose、Room |
| 构建 | JDK 17 或 21，Gradle Wrapper 8.11.1，Android Gradle Plugin 8.10.1，SDK API 36，Build Tools 36.0.0 |
| 依赖 | Kotlin 2.0.21，Compose BOM 2025.01.00，Room 2.7.2，KSP 2.0.21-1.0.28 |
| 当前包名与系统版本 | `app.letsgogogo`，最低 API 26，目标 API 36。已在 API 26 模拟器上试用 |
| 验证环境 | 离线版在 Android 8.0 模拟器验证安装和记录保存。高德版在 Redmi K70（Android 16）完成升级和实际运动验收 |
| 地图 | 离线轨迹预览，高德底图可通过本机 Key 启用 |

Android Studio 与 SDK 的选装依据实际构建配置。Android 16 真机用于优先验收。 [Android 16 SDK 配置](https://developer.android.com/about/versions/16/setup-sdk)

## 构建与运行

在仓库根目录构建 `app` 模块。命令行构建时设置 `JAVA_HOME` 与 `ANDROID_HOME`，或者由 Android Studio 在 `local.properties` 中写入 SDK 路径。

1. 用 Android Studio 打开仓库根目录并同步 Gradle，或直接运行仓库里的 Gradle Wrapper。
2. 连接已开启开发调试的 Android 手机，在 Android Studio 中选择设备并运行 `app`。下面的 PowerShell 命令显式构建离线包，`adb` 由 Android SDK Platform-Tools 提供。

```powershell
.\gradlew.bat '-Pamap.offline=true' :app:assembleDebug :app:lintDebug
adb install -r .\app\build\outputs\apk\debug\app-debug.apk
```

3. 先验收纯计时与计划联动，再在真机户外开启精确定位，检查先计时、锁屏记录、定位中断和静态轨迹。开启通知权限后可从运动通知回到当前会话。发布时按 [测试计划](docs/test-plan.md) 验收实际提交的签名 APK。 [命令行构建](https://developer.android.com/build/building-cmdline) · [APK 签名](https://developer.android.com/studio/publish/app-signing)

## 配置高德底图

1. 在高德开放平台申请「Android 平台 SDK」Key。包名填 `app.letsgogogo`，签名 SHA-1 用当前打包配置的 `.\gradlew.bat :app:signingReport` 查询。调试签名与发布签名分别登记。 [高德官方配置步骤](https://lbs.amap.com/api/android-sdk/guide/create-project/get-key)
2. 在仓库根目录的 `local.properties` 增加 `amap.key=你的Key`，然后重新构建。该文件已被 Git 忽略。带高德 SDK 的调试包输出到 `app/build/amap/outputs/apk/debug/app-debug.apk`。
3. 打开户外项目准备页或保存的户外轨迹，点「启用高德底图」并确认。无 Key 的安装包直接提供离线预览。配置了 Key 的安装包遇到断网或底图加载超时也会显示离线预览。

本机已配置 Key 时，以下命令适用于仅连接一台 USB 安卓真机的情况。高德底图需要 ARM 设备。

```powershell
.\gradlew.bat :app:assembleDebug :app:lintDebug
adb -d install -r .\app\build\amap\outputs\apk\debug\app-debug.apk
```

没有 Key 时可以用 `.\gradlew.bat '-Pamap.compile=true' :app:assembleDebug` 验证 SDK 编译。高德版 APK 的清单含 Android Key，勿将个人测试包上传到公共仓库。分享无 Key 版本时使用 `-Pamap.offline=true`，它会同时排除高德 SDK 和本机 Key。

## 构建 Release 包

GitHub Release 只分发离线版。课程交付的高德版包含 Android Key。两种版本使用相同包名和发布证书，不能在同一用户空间内作为两个应用并存。

独立构建可运行 `.\gradlew.bat '-Pamap.offline=true' :app:assembleRelease :app:lintRelease`。需要高德版时先配置本机 Key，再省去 `-Pamap.offline=true`。Gradle 产物默认未签名。开发者可使用自己的证书[签署 APK](https://developer.android.com/tools/apksigner)。项目维护者使用[本地签名脚本](tools/Sign-Release.ps1)，正式签名库不随项目分发。
