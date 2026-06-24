# 车呢 (Chē Ne) - Where's My Car?

An Android app that automatically records your parking location by detecting when your car's Bluetooth disconnects. No manual action needed — just get out and walk away.

[中文文档](README.zh.md)

## Features

- **Automatic Parking Detection** — Runs a foreground service that monitors Bluetooth connection. When your car's Bluetooth disconnects, it records the current GPS location automatically.
- **Manual Recording** — Tap "记录当前位置" to save a parking spot anytime.
- **Notes** — Add custom notes to parking records (e.g., "B2 Floor, Section A"). Notes auto-match within 10 meters.
- **History** — Browse your last 20 parking records with full details.
- **Navigation** — Open parking location in your preferred map app (AMap, Baidu Maps, Google Maps).

## How It Works

1. Set your car's Bluetooth name in the settings.
2. The app runs a foreground service monitoring Bluetooth ACL connections.
3. When your car Bluetooth disconnects, the service gets a GPS fix and saves a parking record.
4. Open the app to see your last parking spot, or browse history.
5. Tap "导航" to navigate back to your car.

## Permissions

| Permission | Purpose |
|---|---|
| `ACCESS_FINE_LOCATION` | GPS location for parking records |
| `ACCESS_COARSE_LOCATION` | Approximate location (fallback) |
| `ACCESS_BACKGROUND_LOCATION` | Background location when Bluetooth disconnects |
| `BLUETOOTH_CONNECT` | Detect car Bluetooth connection state |
| `BLUETOOTH_SCAN` | Scan for Bluetooth devices |
| `FOREGROUND_SERVICE` | Keep monitoring running in background |
| `POST_NOTIFICATIONS` | Show monitoring notification |

## Build

```bash
# Clone the repo
git clone <repo-url>
cd chene

# Build debug APK
./gradlew assembleDebug

# Output at: app/build/outputs/apk/debug/app-debug.apk
```

Requires:
- JDK 17+
- Android SDK 35+
- Android 10+ (minSdk 29) device

## Tech Stack

- **Kotlin** + **Jetpack Compose** — UI
- **Android ViewModel** — State management
- **DataStore Preferences** — Persistent storage
- **Foreground Service** — Background Bluetooth monitoring
- **GPS (Fused / Network)** — Location provider

## License

MIT
