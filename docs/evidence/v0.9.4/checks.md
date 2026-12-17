# Android 0.9.4 · 体验审查 05–14 复测

2026-12-16　·　[软件迭代记录](../../iteration-log.md)　·　[真机用例 T31–T40](../../test-plan.md#真机功能验收)

0.9.4 已由项目作者在 Redmi K70 整体验收通过。开发自测与作者验收分开记录，均未计入两轮正式用户评估。截图均为模拟器中的测试数据。

## 离线版操作复测

使用 Android 8.0（API 26）临时模拟器，从 0.9.3 离线版覆盖升级，首次安装时间保持不变，既有运动与体重记录可见。旧版对照片来自 0.9.2 的体验审查。

| 编号 | 操作与结果 | 截图 |
| --- | --- | --- |
| 05 · 饮水 | 选中 12/10 的空记录。取消后仍选中 12/10，保存 250 mL 后留在周图并选中 12/16。日图再添加 150 mL，选中第二笔 | [旧版提示冲突](092-waterSaved.png) · [取消](waterCancel.png) · [周图保存后](waterSaved.png) · [日图第二笔](waterDay.png) |
| 05 · 体重、睡眠 | 同样先选中 12/10，保存后周图分别展示 12/16 的 63.2 kg 与 8 小时。体重对应 BMI 21.4 | [体重原选点](weightPrior.png) → [保存后](weightSaved.png) · [睡眠原选点](sleepPrior.png) → [保存后](sleepSaved.png) |
| 06 · 不足一分钟 | 当天首次保存 3 秒羽毛球。今日显示「&lt;1 min」，详情保留 00:03。未运动仍显示 0 | [旧版显示 0](092-conflictToday.png) · [详情](shortWorkout.png) · [今日](shortToday.png) |
| 07 · 计划名称 | 饮食填写 Dinner，切到用药后名称为空且添加按钮禁用，切到睡眠也未带入。切回饮食仍有 Dinner | [旧版沿用名称](092-switchedNoBoard.png) · [饮食](mealEntry.png) → [用药](switchedType.png) → [睡眠](switchedSleep.png) → [切回](mealRestored.png) |
| 08 · 英文排版 | 320 × 640、深色、English、130% 字号。Custom 和 Badminton 均完整显示 | [运动修改前](092-largeSport.png) → [修改后](largeSport.png) · [计划修改前](092-largerEditor.png) → [修改后](largerEditor.png) |
| 12 · 手动翻周 | 选中 16 日的 1 条运动，切到上周显示整周 3 条，回到本周显示整周 9 条 | [16 日](actualDate.png) → [上周](actualPrev.png) → [本周](actualNext.png) |
| 14 · 打开历史轨迹 | 从上周进入已有健走记录，详情可见 0.02 km、41 秒与路线 | [健走详情](realRoute.png) |

## 独立测试包中的边界场景

使用单独的应用包名和数据库，固定输入日期、睡眠和运动数据，控制底图回调、定位点和查询延迟。仅测试包包含这些设置。交付的两个 APK 使用原有包名 `app.letsgogogo`，不带模拟数据。

### 09　今晚计划

模拟当天 21:00，已有勾选的 13:00–13:30 午睡和 23:00–次日 07:00 夜间睡眠。今日卡片显示 8 小时，点击进入夜间睡眠的编辑页。[两项计划](bothPlans.png) · [今晚卡片](tonight.png) · [编辑目标](tonightEdit.png)

优先使用跨午夜事项，其次选 18:00 起就寝的事项，同类取最晚就寝。已经完成的夜间计划仍能查看。只有午睡时保留新增今晚计划的入口。

### 10　底图失败与重试

用离线测试组件模拟底图加载 3 秒后返回失败。失败时仍能查看离线轨迹，点「重试底图」后重新出现加载提示，模拟再次失败后仍能重试。计时从 00:04 经过 00:07 到 00:10，GPS 一直显示记录中。上拉数据面板后重试入口仍可见。[失败](mapFail.png) → [重试](mapRetry.png) → [再次失败](mapLater.png) · [面板展开](mapTall.png)

此项仅检查状态反馈、控件和计时连续性。高德 SDK 的真实网络超时、成功恢复、拖动及缩放仍需 K70 复测。

### 11　暂停后的定位状态

健走有轨迹后暂停并继续，测试包在恢复后的前 14 秒暂缓接收新点。历史轨迹仍可见，但提示先为「正在定位 · 计时继续」，超过 10 秒后显示中断，收到本段有效点后恢复「正在记录轨迹」。计时从 00:05 继续到 00:22，保留 1 处断点。[暂停](gpsPause.png) → [等待](gpsWait.png) → [断点](gpsGap.png) → [恢复](gpsRestored.png)

[定位状态检查](../../../tools/checks/CheckLiveGpsStatus.kt) 的 11 个断言全部通过，包含恢复前最后一毫秒、恢复时刻、旧断点、当前断点和空窗口。另重新运行了[静止漂移与走停检查](../../../tools/checks/CheckMotionFilter.kt)，原有断言通过。

### 12　自动跨周

先选中 12/20 周日的健走，进入详情再返回，日期选择保留。页面保持打开，将测试日期推进到 12/21 周一，日期栏与列表一起切到 12/21–12/27，显示整周 1 条羽毛球记录。重复按周切换也回到整周。[周日](sunday.png) · [详情返回](dayPreserved.png) · [自动跨周](monday.png) · [手动选择上周日](manualSunday.png) → [切回本周](manualMonday.png)

### 13　午夜两侧的起床时刻

同月两次睡眠分别为 15:50–23:50、16:10–次日 00:10，各 8 小时。按表盘分钟直接平均会得到中午 12:00。本版将相近起床时刻放在连续时间轴上，月均结果为 16:00–次日 00:00。图表坐标和柱形同步，原始记录日期及睡眠时长保持不变。[周图](sleepWeek.png) · [半年图](sleepHalf.png)

### 14　慢查询与空结果

周里程查询延迟 4 秒，详情轨迹查询延迟 5 秒。查询时预留数字和地图位置，不显示「仅记录时长」或「暂无可用轨迹」。读取后显示 0.60 km、6 分钟、10:00 分/公里和 7 个轨迹点。详情在查询中不把删除按钮放在后续的地图区域。[周列表读取中](weekPending.png) → [周列表完成](weekLoaded.png) · [详情读取中](routePending.png) → [详情完成](routeLoaded.png)

## 安装包核对

- 两个 APK 均为 0.9.4（20），签名与 0.9.3 一致。Room 保持版本 5。两种构建及 Lint 通过，均为 0 个错误，保留已有的 `LocationRecorderService.kt:215` 警告。
- [离线版](../../../Executable/LetsGoGoGo-0.9.4-trial.apk) 未检出本机 Key 或高德原生库。SHA-256 为 `9CDF05B5CE3E95E75DF3908197ED3DB93ADFB20CCA3610366F4A2EC70944C681`。
- 高德版仅在应用清单中检出本机 Key，供本地真机试用。SHA-256 为 `10C444370C14C4076D50124BFD5B7C27EBA656050DF0B2F0731EA7BD2473AA3B`。
- 2026-12-17 15:58，Redmi K70（Android 16）从 0.9.3 高德版覆盖升级成功。安装前无进行中或待保存的运动。首次安装时间保持不变，设备上的 APK 与上述高德版哈希一致。此次冷启动耗时 956 毫秒，3 秒后进程仍在运行。
- 2026-12-17，项目作者反馈「0.9.4验收没问题」，整体试用通过。未提供 T31–T40 的逐项真机数据。

## 2026-12-17 · 1.0 发布前构建检查

从 Git 提交 [51e5d26](https://github.com/IniJyou/Let-s-Go-Go-Go/commit/51e5d2611cf8e5f93832d93a006e33630a607c0b) 单独导出 Android 工程、Gradle Wrapper 和定位检查源码。目录中没有 `local.properties`，没有复制旧构建产物。使用 JDK 21 和本机已有的 Gradle 依赖缓存离线构建，未验证首次联网下载依赖。版本仍为 0.9.4（20）。

```powershell
.\gradlew.bat --offline '-Pamap.offline=true' :app:assembleRelease :app:lintRelease
.\gradlew.bat --offline '-Pamap.compile=true' :app:assembleRelease :app:lintRelease
```

| 检查项 | 离线版 | 高德 SDK 编译版 |
| --- | --- | --- |
| Release 构建 | 通过，8,682,363 字节 | 通过，77,977,707 字节 |
| 调试开关与签名 | 调试关闭，未签名 | 调试关闭，未签名 |
| 高德配置 | 无地图原生库，Key 为空 | 包含地图原生库，Key 为空 |
| Lint | 0 错误、1 警告 | 0 错误、1 警告 |

两个构建均保留 `LocationRecorderService.kt:215` 的 `ImplicitSamInstance` 警告，指向 `stopService` 调用。签名后的真机复验应检查保存和放弃后定位服务能否正常结束。高德 SDK 仅验证编译打包，未验证正式签名下的鉴权和联网显示。

同一份源码的两组 JVM 检查通过。模拟静止 300 秒，在低速和无速度输入下均增加 0 米。模拟慢走 120 秒、目标 84 米，有速度和无速度时分别记录 83.77 米和 81.90 米。定位状态的 11 个断言全部通过。以上结果为开发自测。

两个已分发或试用的 0.9.4 APK 使用同一 Android 调试证书，包名为 `app.letsgogogo`。更换独立发布证书后，无法直接同包名覆盖现有调试版。保留 K70 上的记录，签名成品另行安排安装验证。参考 [Android 签名与升级规则](https://developer.android.com/studio/publish/app-signing)和[高德包名及签名配置](https://lbs.amap.com/api/android-sdk/guide/create-project/get-key)。
