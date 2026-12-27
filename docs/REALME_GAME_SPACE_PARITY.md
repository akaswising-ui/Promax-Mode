# Realme Game Space-style feature parity plan

This repository is an independent Android Game Space implementation. It must not contain copied Realme/OPPO APKs, decompiled proprietary code, private framework resources, or OEM-only binaries. Reimplement user-facing behavior with public Android APIs and optional, clearly separated adapters.

## Capability policy

| Feature family | Independent implementation | Platform boundary / fallback |
|---|---|---|
| Game library and launch | PackageManager launcher discovery, Room catalog, app launch | Package visibility rules vary by Android release |
| Game mode profiles | Per-game settings and session lifecycle | Profiles cannot force OEM CPU/GPU clocks |
| Floating game assistant | WindowManager overlay + foreground service | Requires user-granted overlay permission; OEM background managers may stop it |
| DND / notification filtering | NotificationManager and optional NotificationListenerService | DND requires notification-policy access; listener requires explicit user enablement |
| Brightness / auto-rotate | Settings.System | Requires user-granted modify-system-settings access |
| RAM / battery / temperature | ActivityManager and ACTION_BATTERY_CHANGED | Device-level readings, not game-process CPU/GPU telemetry |
| Network status / latency | ConnectivityManager and bounded app-level probes | Cannot prioritize packets or alter modem/Wi-Fi scheduling |
| Screen recording | MediaProjection with per-session user consent | No silent capture; Android controls the consent flow |
| Audio effects | App-owned AudioRecord/AudioTrack processing | Cannot universally replace the microphone pipeline inside arbitrary third-party games |
| Performance hints | Android PerformanceHintManager on API 31+ | Scheduler hint only; no overclocking or guaranteed FPS uplift |
| Thermal status | PowerManager thermal status on API 29+ | Observe and adapt; never bypass thermal protection |
| CPU/GPU clocks, OEM touch boost, OEM network boost | Not available to ordinary third-party apps | Mark unavailable unless an explicitly supported privileged/OEM adapter is installed |
| Hardware FPS counter | Not universally available to ordinary apps | Show measured app frame metrics only where the app owns the rendering pipeline; otherwise show Not available |

## Public-API performance controller

GamePerformanceController.kt adds Android 12+ PerformanceHintManager session lifecycle, frame/work-duration reporting, target-duration updates, Android 10+ thermal status observation, and graceful unsupported behavior on older Android versions.

The host game/app must call startHintSession() from the thread whose work is being measured, report actual work durations, and close the controller with the game session. Do not report a fabricated FPS value from these APIs.

## Validation checklist

- Build against the project's configured compile SDK.
- Test API 26, API 29, API 31+, and API 35+.
- Test overlay permission denied/granted and battery-restricted/unrestricted states.
- Test DND, write-settings, notification-listener, and MediaProjection consent independently.
- Verify saved settings restore after normal stop, failed launch, and service interruption.
- Test on Vivo, Motorola, Realme, Samsung, Xiaomi, and Pixel hardware before claiming OEM compatibility.
