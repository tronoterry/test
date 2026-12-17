# Glass Shell: a Denial-Mobile-style home screen for the Galaxy A56

A touch-first, glass-style Android launcher modelled on the Denial Mobile shell UX:
paged home grid with dock, glass panels tinted by the wallpaper, a single-sheet live
notification shade with quick settings, and a searchable app drawer. It runs on stock
One UI, with no root or bootloader unlock.

> **Why not Denial itself?** Denial Mobile is a full Linux OS (a Wayland compositor and a
> mainline kernel). It replaces Android, and the Galaxy A56 (Exynos 1580) is not a
> supported device. Glass Shell brings the same shell experience to your A56 as a
> normal app.

## Features
| Denial Mobile | Glass Shell on A56 |
|---|---|
| Home: paged app grid + dock | ✅ Pager, 5-slot dock (auto-seeded with Phone/Messages/Browser/Camera), long-press menu: pin, hide, app info, uninstall |
| Wallpaper-aware glass | ✅ Glass tinted from `WallpaperColors`; the **live wallpaper is blurred** behind the shade and drawer (One UI cross-window blur, with automatic fallback in Power saving) |
| Live glass notification shade, grouped | ✅ Swipe down anywhere: notifications grouped per app, swipe to dismiss, Clear all, action buttons, **inline quick reply** |
| Quick settings | ✅ Wi-Fi, Mobile data, Bluetooth (panels), Torch, Auto-rotate, DND (direct toggles), Screenshot, Lock, brightness slider + auto |
| Recents | ✅ System recents via the shade; a "Recent" row in the drawer |
| Lock screen / AOD | ⚠️ Android does not let apps replace the lock screen. Double-tap home or the Lock tile locks the phone, and One UI's AOD stays in place |
| On-screen keyboard | ⚠️ Uses your installed keyboard (Samsung/Gboard) |
| Work profile / Secure Folder | ✅ Apps from every profile, badged |
| Notification dots | ✅ |

Optimisations: R8 + resource shrinking (2.1 MB APK), icons decoded off the main thread
with bounded parallelism and cached, a minute-aligned clock (no per-second recomposition),
panels animated in the draw phase (graphicsLayer) and so not recomposed per frame,
blur radius quantised to avoid window relayouts, system-state polling only while the
shade is open, and no forced 120 Hz (One UI's adaptive refresh handles it).

## Gestures
- **Swipe up**: app drawer (type to search, ↵ launches the top hit, web search fallback)
- **Swipe down**: notification shade + quick settings
- **Double-tap empty space**: lock screen · **Long-press empty space**: launcher settings
- **Home button**: closes any panel, or returns to page 1

## Install (A56)
1. Install `GlassShell-1.0.0.apk` (sideload; allow "Install unknown apps" for your file manager).
2. **Settings → Apps → Glass Shell → ⋮ → Allow restricted settings.** One UI blocks
   notification access and accessibility for sideloaded apps until you do this.
3. Open Glass Shell → long-press home → **Setup** and grant each item. Set it as the default home app.

Over ADB from the Kali box:
```bash
adb install -r GlassShell-1.0.0.apk
adb shell cmd role add-role-holder android.app.role.HOME dev.glassshell.launcher
adb shell cmd notification allow_listener dev.glassshell.launcher/dev.glassshell.launcher.service.ShellNotificationService
adb shell appops set dev.glassshell.launcher WRITE_SETTINGS allow
adb shell cmd notification allow_dnd dev.glassshell.launcher
# Accessibility (appends to any existing services rather than overwriting them):
cur=$(adb shell settings get secure enabled_accessibility_services | tr -d '\r'); [ "$cur" = "null" ] && cur=""
adb shell settings put secure enabled_accessibility_services "${cur:+$cur:}dev.glassshell.launcher/dev.glassshell.launcher.service.ShellAccessibilityService"
adb shell settings put secure accessibility_enabled 1
```
To go back to One UI Home: `adb shell cmd role add-role-holder android.app.role.HOME com.sec.android.app.launcher`

## Build
Pinned stack: AGP 8.7.3 · Kotlin 2.0.21 · Gradle 8.14.3 · Compose BOM 2024.12.01 · JDK 17+.
```bash
cd glass-shell
./gradlew assembleRelease      # app/build/outputs/apk/release/app-release.apk (minified, debug-key signed)
```
**On the A56 (Termux → proot-Ubuntu):** keep your ARM64 aapt2 override in
`~/.gradle/gradle.properties` (`android.aapt2FromMavenOverride=...`). It is intentionally
not in the project's `gradle.properties`, and user-level properties take precedence.
`org.gradle.vfs.watch=false` is already set.

UI smoke and screenshot tests (Robolectric, JVM only):
```bash
./gradlew testDebugUnitTest -PrecordShots     # renders to app/build/shots/*.png
# If Maven Central is rate-limiting:  -ProbolectricRepo=https://maven-central.storage-download.googleapis.com/maven2/
```
