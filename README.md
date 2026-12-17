# Let’s Go Go Go

一款面向校园生活的轻量 Android 运动助手。把晚上的拉伸放进「今日计划」，到点就从计划开始计时。保存后，计划会自动打勾，本周记录也会多出这次运动。

**[下载 Android 0.9.4 离线试用包](https://github.com/IniJyou/Let-s-Go-Go-Go/raw/refs/heads/main/Executable/LetsGoGoGo-0.9.4-trial.apk)**　·　[查看安装包](Executable/LetsGoGoGo-0.9.4-trial.apk)　·　[查看迭代记录](docs/iteration-log.md)　·　[从源码构建](#构建与运行)

| 今日 | 运动 | 档案 |
| :---: | :---: | :---: |
| <img src="docs/evidence/v0.7.1/today.png" width="240" alt="今日的步数、计划和睡眠卡片"> | <img src="docs/evidence/v0.7.1/workout.png" width="240" alt="运动选择、定位状态和 GO 按钮"> | <img src="docs/evidence/v0.7.1/archive.png" width="240" alt="档案页的本周运动和趋势摘要"> |
| 安排一天，记录饮水和睡眠 | 选择运动，开始计时或记录路线 | 按周查找运动，查看健康趋势 |

三页预览来自 0.7.1 模拟器。查看 [0.9.4 的界面与复测截图](docs/evidence/v0.9.4/checks.md) 或 [深色模式](docs/evidence/v0.9.0/today-dark.png)。

## 第一次试用

Android 8.0 及以上可安装。下载 APK 后在手机文件管理器中打开。这个版本使用调试签名，运动和计划数据保存在本机，无需注册。

1. 在「今日」打开「今日计划」，添加一次拉伸，拨动钟面设定时间。
2. 从这项计划进入运动，开始后等 3 秒倒计时，尝试暂停、继续，再结束并保存。
3. 查看运动详情，回到「今日」检查完成标记，再到「档案」打开本周运动，按日期找到刚保存的记录。

室内还可以选择羽毛球。户外跑步、健走和骑行支持 GPS 轨迹，定位未就绪时可以先计时。**公开 APK 不含高德 SDK 和个人 Key**，可以查看离线轨迹。需要联网底图时，请按[高德配置说明](#配置高德底图)自行构建。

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
| 真机 | Redmi K70，Android 16。第二台待确认 |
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
