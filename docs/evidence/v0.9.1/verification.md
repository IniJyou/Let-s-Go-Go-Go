# 0.9.1 构建与安装核对

2026-12-16 · 包名 `app.letsgogogo`，版本号 17。以下为开发走查记录。

| 安装包 | 字节数 | SHA-256 | Lint |
| --- | ---: | --- | --- |
| LetsGoGoGo-0.9.1-amap-trial.apk | 80774366 | `e13663c67ff39bf12b5632ea1a3eeb560abefbcb42d297fcf19201e6ea3f795f` | 0 errors, 1 warning |
| LetsGoGoGo-0.9.1-trial.apk | 11298758 | `b17ee4c72cda9e3dbb28071379cf45222321e0ca372ab0104ac1a7215d4ed68f` | 0 errors, 1 warning |

- 用 apksigner 校验两包签名，签名证书与 0.9.0 相同。用 aapt 核对包名、版本、应用清单和原生库。高德版含 arm64-v8a 地图库。扫描 APK 内各文件，高德版仅在应用清单匹配本机 Key，离线版无匹配且未打包高德地图库。
- 真机为 Redmi K70，Android 16，arm64-v8a。安装前为 0.9.0（16），未检测到本应用运行中的服务。使用 adb install -r 安装 0.9.1（17）高德版，系统报告成功。首次安装时间仍为 2026-12-07 16:29:41。未卸载或清除数据。
- 通过 am start -W 启动 MainActivity，系统返回 Status ok、LaunchState COLD、TotalTime 1042 ms。该读数来自一次冷启动，未测量地图加载时间。
- 两包均保留一条 LocationRecorderService.kt 的 ImplicitSamInstance 警告。APK 安装及签名校验无法验证服务端是否接受该 Key。
- 作者在手机上自行启用高德。两次只读检查均检测到高德地图视图，两次检查间隔超过 9 秒的加载超时阈值。检查窗口内未匹配到高德鉴权错误或应用崩溃。随后检测到运动实况控件和 GPS 记录服务。未代替用户操作运动，未收集轨迹或截图。
- 视图创建和日志检查仅证明应用层运行状态。路网实际显示、GPS 路径和道路对齐、断网回退及开关撤回仍需在应用内验证，见[测试计划](../../test-plan.md#真机功能验收)。
