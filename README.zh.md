# 车呢 — 你的停车助手

自动通过蓝牙断开检测记录停车位置的 Android 应用。无需任何操作，下车就走，找车时打开 App 一键导航。

[English Documentation](README.md)

## 功能

- **自动记录停车位置** — 前台服务持续监控车载蓝牙状态。蓝牙断开时自动获取 GPS 定位并保存。
- **手动记录** — 随时点击"记录当前位置"手动保存停车位置。
- **备注** — 为每条停车记录添加备注（如"B2 层 A 区"），10 米内自动匹配历史备注。
- **历史记录** — 浏览最近 20 条停车记录，含时间、坐标、备注。
- **一键导航** — 记录页面直接跳转高德地图、百度地图或 Google 地图导航到停车位置。

## 工作原理

1. 在设置中设置你的车载蓝牙名称。
2. App 启动前台服务，持续监听蓝牙 ACL 连接状态。
3. 当你下车走远、车载蓝牙断开时，服务自动获取 GPS 定位并保存记录。
4. 打开 App 查看上次停车位置，或浏览全部历史记录。
5. 点击"导航"按钮，选择地图 App 导航到停车位置。

## 所需权限

| 权限 | 用途 |
|---|---|
| `ACCESS_FINE_LOCATION` | GPS 精确定位 |
| `ACCESS_COARSE_LOCATION` | 粗略定位（备用） |
| `ACCESS_BACKGROUND_LOCATION` | 后台定位（蓝牙断开时使用）|
| `BLUETOOTH_CONNECT` | 检测车载蓝牙连接状态 |
| `BLUETOOTH_SCAN` | 扫描蓝牙设备 |
| `FOREGROUND_SERVICE` | 前台服务，保持后台运行 |
| `POST_NOTIFICATIONS` | 显示监控通知 |

## 构建

```bash
# 克隆仓库
git clone <仓库地址>
cd chene

# 构建 Debug APK
./gradlew assembleDebug

# 输出位置: app/build/outputs/apk/debug/app-debug.apk
```

环境要求：
- JDK 17+
- Android SDK 35+
- Android 10+ (minSdk 29) 设备

## 技术栈

- **Kotlin** + **Jetpack Compose** — 界面
- **Android ViewModel** — 状态管理
- **DataStore Preferences** — 持久化存储
- **Foreground Service** — 后台蓝牙监控
- **GPS (Fused / Network)** — 定位服务

## 许可

MIT
