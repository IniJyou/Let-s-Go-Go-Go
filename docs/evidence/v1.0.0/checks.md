# Android 1.0.0 · 正式签名、试装与真机验收

2026-12-17　·　[迭代记录](../../iteration-log.md)　·　[真机验收用例](../../test-plan.md#真机功能验收)

以已验收的 0.9.4 为基线。版本为 1.0.0（21），包名为 `app.letsgogogo`，最低 API 26，目标 API 36，Room 版本 5。未更改应用功能和数据库结构。

## 成品核对

| 项目 | 高德课程版 | [GitHub 离线正式版](https://github.com/IniJyou/Let-s-Go-Go-Go/releases/tag/v1.0.0) |
| --- | --- | --- |
| 文件 | `LetsGoGoGo-1.0.0-amap.apk` | `LetsGoGoGo-1.0.0-offline.apk` |
| 字节数 | 78,022,622 | 8,707,126 |
| 逐项解压扫描 | 374 项，仅 AndroidManifest.xml 匹配本机 Key | 154 项，均未匹配本机 Key |
| 高德 SDK | 4 个原生库，classes2.dex 含 SDK 类 | 未检测到高德原生库或 SDK 类 |
| SHA-256 | `CD3AAAD13236CBA0789824C0463E31F8BB4558F7C912EFA8A0508F410B100B3E` | `FF10EC6BB53E5E8C5A9D942036C780E53DB6373DAD736AFE99904B7A0D9C3C77` |

两种构建均关闭调试。Lint 各为 0 错误、1 个已有的 `ImplicitSamInstance` 警告，位置为 `LocationRecorderService.kt:215`。两份成品均通过 `zipalign -c -P 16 4` 和 `apksigner verify --verbose --print-certs`，v2、v3 均通过。签名前后原有文件内容逐项相同。两份正式包的证书相同，与 0.9.4 调试证书不同。

- 发布证书 SHA-1 为 `AE:28:11:99:82:B4:35:F5:65:FC:CA:45:A1:2D:46:85:B5:F4:0C:B7`。
- 发布证书 SHA-256 为 `404FAF01DA24BB2587156DF8882F333D958A0E6D7457DE08B26214660B06F0A2`。

## 全新安装与重启

使用独立 Android 8.0（API 26，x86_64，320 × 640）模拟器，安装前没有本应用。离线版安装成功，首次启动返回 `Status: ok`。系统报告 1.0.0（21）。下面的记录来自开发自测。

1. [打开今日](offline-home.png)，切换至[运动](offline-sport.png)，在室内计时中选择羽毛球。
2. [开始计时](offline-running.png)，[暂停](offline-paused.png)后继续，长按结束。[确认页](offline-finish.png)显示时长 12 秒、暂停 1 秒。[保存后](offline-saved.png)显示已保存。
3. 在模拟器上停止并重新启动应用。[本周记录](offline-restart-week.png)有 1 次羽毛球记录，合计 12 秒，[重开详情](offline-reopened.png)可见同一时间和暂停时长。

以上是离线包的全新安装检查。高德版跨签名升级另行验证如下。

## 0.9.4 高德版原位升级

2026-12-17，项目作者确认已在高德控制台更新发布安全码。K70 上的 0.9.4（20）使用原调试证书。直接安装只带独立发布证书的 1.0.0 无法继承原安装，故用 [Android 签名轮换](https://source.android.com/docs/security/features/apksigning/v3-1) 制作仅用于迁移的过渡包，再用原有的 1.0.0 高德正式包覆盖。

**首次演练。** 过渡包只允许继承已安装的数据。Android 16 模拟器拒绝了安装，返回 `INSTALL_FAILED_DUPLICATE_PERMISSION`，涉及应用自身的 `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`。本轮未在手机上尝试安装。

**修正与复验。** 根据 [Android 16 安装时的签名权限检查](https://github.com/aosp-mirror/platform_frameworks_base/blob/android16-release/services/core/java/com/android/server/pm/InstallPackageHelper.java#L2205-L2243)，在专用过渡包中为旧证书保留数据和签名权限继承，保持共享 UID、账户认证、回滚能力关闭。过渡包的代码、资源和清单与正式包一致，未调整应用请求的系统权限。两次覆盖均使用保留数据的安装方式，未卸载或清除应用数据。

| 环境 | 验证过程 | 结果 |
| --- | --- | --- |
| Android 16 模拟器（API 36） | 在 0.9.4 高德版保存一条 5 秒羽毛球记录。依次安装过渡包和高德正式包，每次打开周记录和同一条详情 | 两次均成功。项目、开始时间、时长和已保存状态一致，应用 UID 与首次安装时间保持不变 |
| Redmi K70（Android 16） | 先核对 0.9.4 安装包，复验本地加密备份、数据库完整性、外键、9 张业务表和偏好设置，确认无草稿或进行中的运动。模拟器通过后再依次覆盖升级 | 两次均保留 UID 和首次安装时间。最终包的 SHA-256 与上表高德正式包完全一致。1.0.0（21）冷启动正常 |
| K70 升级后的可见数据 | 在内存中比对新首页与升级前备份，不保存屏幕或个人数值 | 本周运动次数、最近体重、今日计划完成进度均一致 |

**验证范围。** 正式包关闭调试，升级后仅对以上三项可见摘要作了比对，未逐条读取正式库。过渡包与个人备份不随项目分发。

## 真机验收与公开发布

2026-12-17，项目作者确认在 Redmi K70 上实际测试了运动，1.0 高德版整体验收通过。未提供逐项测量数据，无法据此量化定位精度。作者验收与模拟器自测均不计入两轮正式用户评估。

公开下载为 [1.0.0 离线 APK](https://github.com/IniJyou/Let-s-Go-Go-Go/releases/download/v1.0.0/LetsGoGoGo-1.0.0-offline.apk)。该文件通过正式证书、包名、版本号、签名与内容校验，可按上表的离线版 SHA-256 验证下载结果。
