# Island for Android

[Русский](README.md) · **English**

I put playback controls, timers and directions around the front camera. Pull the pill down to change tracks or open a note without leaving the app you’re using. Island runs on Android 8 and later.

**[Download Island 1.3.0 APK](https://raw.githubusercontent.com/sotkai/Island/downloads/v1.3.0/Island-1.3.0.apk)** · [APK in ZIP](https://raw.githubusercontent.com/sotkai/Island/downloads/v1.3.0/Island-1.3.0.zip) · [Source ZIP](https://raw.githubusercontent.com/sotkai/Island/downloads/v1.3.0/Island-1.3.0-source.zip) · [APK SHA-256](https://raw.githubusercontent.com/sotkai/Island/downloads/v1.3.0/Island-1.3.0.apk.sha256)

<p>
  <img src="docs/home.png" alt="Home screen and media controls" width="23%">
  <img src="docs/camera.png" alt="Adjusting the gap around the front camera" width="23%">
  <img src="docs/compact.png" alt="Compact pill on the home screen" width="23%">
  <img src="docs/overlay.png" alt="Expanded controls over the Android gallery" width="23%">
</p>

[Setup](#setup) · [Gestures](#gestures) · [Galaxy S26 Ultra](#samsung-galaxy-s26-ultra) · [Permissions](#permissions-and-data) · [Build](#build)

## Setup

1. Open the APK on your phone. If you downloaded the ZIP, extract it first. Choose **Update** over a previous version with the same signature to keep your settings and notes.
2. Try the examples on the home screen before granting permissions. Tap the pill in the preview to expand it.
3. Tap **Включить остров**, allow Island to display over other apps, then return to Island. Leave the app to see the floating controls.
4. Tap the bottom of the pill and swipe across the tabs. Tap outside to collapse the panel. To stop Island, use settings, its notification or the Quick Settings tile.

## Features

I use the player to scrub through tracks, change volume and see album art. Available actions depend on the media app. Island can show messages, calls, downloads and charging events. Compatible notifications support quick replies on Android 12 or later when message text is enabled.

Other tabs include a timer, stopwatch, focus mode, reminders, notes, calculator and app shortcuts. You can change the layout, colours, fonts and themes or hide Island in selected apps. The screenshot editor supports cropping, arrows, drawing, text, mosaic and PNG export.

<details>
<summary>Camera settings, live preview and screenshot editor</summary>

<p>
  <img src="docs/settings.png" alt="Camera and status bar settings" width="30%">
  <img src="docs/style.png" alt="Live style preview" width="30%">
  <img src="docs/capture.png" alt="Screenshot editor" width="30%">
</p>

</details>

## Gestures

Start near the bottom of the pill. Android handles gestures from the very edge of the screen.

| Gesture | Result |
| --- | --- |
| Pull down | Expand the panel. Return to the starting point before releasing to cancel. |
| Swipe up on the handle or tab row | Collapse the panel. |
| Swipe left or right | Switch between active events. |
| Swipe up near a centred camera | Leave a dot for 10 seconds. Tap just below the camera to restore the pill. |
| Hold and drag | Move the pill. A small handle at the edge brings it back. |
| Hold without moving | Open the player, navigation app or Island. |

The automatic camera mode waits four seconds after activity ends. It requires portrait orientation and a centred camera. The dot is disabled while TalkBack touch exploration is active.

For turn prompts, enable **Настройки → Музыка и сообщения → Навигация** and grant notification access. I read the manoeuvre and distance from Russian or English navigation notifications. Support depends on the app’s wording. Check the navigator if a prompt looks stale. Island clears prompts on lock, when the notification is dismissed or after three minutes without an update.

## Samsung Galaxy S26 Ultra

Open **Настройки → Камера и строка состояния → Примерить остров**. The default for Samsung SM-S948 devices is a centred gap of 32 dp. Adjust the offset and gap in the preview and tap **Применить**. If the panel overlaps the camera, try **Ниже**. Other devices start with automatic cutout detection.

## Hide status icons across apps

This optional feature uses [Shizuku 13 or later](https://shizuku.rikka.app/download/). To try it, start Island in the main phone profile, follow the [Shizuku setup guide](https://shizuku.rikka.app/guide/setup/) and start the service. In Island, open **Настройки → Камера и строка состояния → Скрывать значки везде**, tap **Включить** and review the access request.

Switch the setting off or stop Island to bring the icons back. Restart Shizuku after a reboot. The effect depends on the firmware and the current app. The notification shade remains accessible. Island’s own full-screen setting only affects Island.

## Permissions and data

Only the floating window requires display over other apps. You can enable other features individually.

| Permission | Used for |
| --- | --- |
| Notification access | Media, calls, messages, downloads and directions. Message text and avatars start off. |
| Post notifications and exact alarms | Timers, reminders and service controls. |
| Do Not Disturb | Focus mode. On Android 15 and later Island manages its own rule. |
| Usage access | Daily totals, the foreground app and exclusions. |
| Screen capture | One screenshot after Android confirmation. Protected content may appear blank. |
| Shizuku | Optional status icon controls outside Island. |

I keep notes and settings on the device. Island hides on the lock screen and keeps no notification or route history. Shared PNG links last up to an hour. Recipients may save a copy. Weather requests send the selected city and its coordinates to [Open-Meteo](https://open-meteo.com/). Island does not require root, camera, microphone, location, accessibility services or personal API keys.

## Changes in 1.3.0

The panel follows your finger as you open it. I also refined scrubbing, artwork updates and notification timing. [Release notes](https://github.com/sotkai/Island/releases/tag/v1.3.0) · [Gesture and media screenshots](docs/gestures-and-media.md)

## Build

I use JDK 17, Android SDK Platform 36 and Build Tools 35.0.0. Set `ANDROID_HOME` or `sdk.dir` in `local.properties`.

```sh
./gradlew test lint assembleDebug assembleDebugAndroidTest
./gradlew assembleRelease
```

Debug builds appear under `app/build/outputs/apk/debug/`. Sign `app/build/outputs/apk/release/app-release-unsigned.apk` with your own key. Android requires the original signing key for an in-place update.

The release certificate SHA-256 fingerprint is `f43bb943f3892d5b389eb8fd26d0457855eb094277a51fe51c35e006c5bec1a5`. The APK checksum is linked separately above.

## Tests

I ran 72 instrumented tests and 135 unit tests per build type (debug and release) on the 1.3.0 build. Android Lint passed. The Android 16 emulator retained permissions and position settings after an upgrade from 1.2.1. I haven’t verified this build on a physical Galaxy S26 Ultra.

Use `./gradlew connectedDebugAndroidTest` with a test emulator. Media tests need notification access. Window tests need overlay permission and portrait mode. [Earlier overlay checks](docs/overlay-checks.md)

## Credits

I built Island in Java using the Android SDK, inspired by [Top Island for Windows](https://apps.microsoft.com/detail/9nk4m2b1xw90). The APK includes licences for [Manrope](app/src/main/assets/licenses/Manrope.txt), [Lucide](app/src/main/assets/licenses/Lucide.txt) and [Shizuku API](app/src/main/assets/licenses/Shizuku.txt). Weather data comes from [Open-Meteo](https://open-meteo.com/) under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/).

I studied the [Dynamic Island topic](https://github.com/topics/dynamic-island), [window layout in ajitpal/dynamic-island-android](https://github.com/ajitpal/dynamic-island-android/blob/f9173d680cf9fda1f604b81a3f12d72ff9cf0075/app/src/main/java/com/ajit/dynamicisland/ui/IslandOverlay.kt#L126-L191) and [touch handling in Arusaky/Dynamic-Island-](https://github.com/Arusaky/Dynamic-Island-/blob/ed882f03d15cb00fa6375febb97a0269c8af7a76/app/src/main/java/com/akira/island/service/IslandService.kt#L600-L655). I wrote the overlay independently and used no code or artwork from those apps.

## Licence

I allow personal, non-commercial use and private builds of Island. Redistribution and commercial use require my written permission. [Terms of use](LICENSE)
