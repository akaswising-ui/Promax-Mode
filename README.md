# Game Space for Android

A clean Android Game Space foundation for Android 8.0+ with a dark cyan-accented game library, floating HUD, per-game profiles, telemetry, session restore and a local voice-effects preview.

## Included modules
- Game library: launcher-app discovery, Android game-category detection, heuristic suggestions and manual add/remove.
- Floating HUD: user-authorized SYSTEM_ALERT_WINDOW handle and compact panel attached by a foreground service.
- HUD shortcuts: DND, touch-lock overlay, screenshot, screen recording and end session.
- Telemetry: used/total RAM, battery level, battery temperature, charging state, network transport and optional TCP connection-latency test.
- Profiles: per-game Performance / Balanced / Saver HUD sampling mode, preferred brightness and DND preference.
- Session flow: save current settings, load the selected profile, start the HUD, launch the selected app, monitor its foreground state when Usage Access is granted, then restore settings.
- Voice Studio: local microphone effects preview (Natural, Deep, Chipmunk, Robot and Echo).

## Android limits
Overlay, notification-policy, usage-access and write-settings permissions require user approval in Android settings. This app does not auto-accept or bypass dialogs. Android requires screen-capture consent for each MediaProjection session. Already-granted permissions normally remain until the user or OS revokes them.

A normal third-party app cannot read another app's live FPS or CPU/GPU temperature on stock Android. External-game FPS is shown as unavailable; battery temperature is reported separately.

Voice Studio previews processed audio inside Game Space. Stock Android on Vivo/Funtouch OS does not expose a public API for routing modified microphone audio into another game's voice chat. This app does not claim system-wide voice changing.

Performance / Balanced / Saver adjust Game Space's own HUD sampling interval and supported user-authorized settings. They do not overclock CPU/GPU or force-stop other apps.

## Build
Use JDK 17 and Android SDK 36, or run GitHub Actions. It builds app/build/outputs/apk/debug/app-debug.apk and uploads the game-space-debug artifact.

Application ID remains com.promax.mode; visible app name is Game Space.


## Architecture added in 1.1.0
- Jetpack Compose screen state is collected from a Hilt-backed GameSpaceViewModel using StateFlow.
- Room stores per-game profiles and game-session history; DataStore stores global overlay/default-mode/telemetry settings.
- Hilt provides the Room database and DAO dependencies.
- WorkManager runs a once-daily maintenance worker that prunes session records older than 60 days.
- Play applies the saved profile, starts the session foreground service, records a Room session, then launches the selected game.
- The notification includes an End session action. When Usage Access is allowed, the service watches foreground-app transitions and restores saved DND/brightness settings after the game leaves the foreground.
- If the overlay permission is missing, session monitoring can still run without drawing a floating view. If Usage Access is missing, the ongoing notification remains the manual End session fallback.
- The game hub uses a dark, three-mode dashboard arrangement inspired by common OEM Game Space layouts; it does not use realme branding or proprietary artwork.


## Game Assistant sidebar in 1.2.0
- The in-game assistant opens from a left-edge swipe grip and provides a scrollable quick-tools panel.
- Real API-backed controls include DND, screen brightness, auto-rotation, touch-lock overlay, screenshot and screen recording (Android consent required), colour-filter overlay, haptic test and active media-session controls when Notification Access is granted.
- Optional bullet notifications use a user-enabled Notification Listener and only read a fixed allow-list of messaging packages. They are disabled until the user grants Notification Access.
- Permission Center covers Usage Access, Display over other apps, Notification Policy/DND, POST_NOTIFICATIONS, Modify system settings, Notification Access and Microphone.
- CPU/GPU clocks, another app's FPS, bypass charging, OEM HyperRendering, privileged touch/gesture suppression and system-wide in-game microphone injection are shown as unavailable on standard Android APIs rather than fake working switches.


## Cross-OEM Android compatibility (1.4.0)

Game Space now detects public Android capabilities at runtime instead of assuming a specific OEM skin. The compatibility layer reports:

- Manufacturer, model, Android release, SDK level, low-RAM classification and primary ABI.
- Display-over-other-apps, Usage Access, Modify System Settings and Notification Listener access.
- Whether Android currently exempts the app from battery optimizations.
- The capabilities available on the current device and the permissions that still need user action.

The HUD service uses the runtime overlay capability check and identifies the current device in its foreground notification. This is a compatibility foundation, not a promise that every OEM exposes identical controls.

### OEM limitations

Vivo Funtouch OS, realme UI, Samsung One UI, Xiaomi HyperOS, ColorOS and stock Android may apply different background-process, overlay, notification and battery policies. The app uses public Android APIs and directs users to Android settings; it does not silently bypass OEM restrictions or change CPU/GPU clocks. Features requiring privileged firmware, root, a vendor gaming service or dialer privileges remain unavailable to an ordinary third-party app.

### Supported baseline

- Minimum Android API: 26 (Android 8.0).
- Runtime capability checks are used for optional system features.
- Missing permissions disable only the dependent feature; the main app and game catalog remain usable.
- Device-specific behavior still requires physical testing on each OEM/Android release.
