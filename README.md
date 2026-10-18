# Insta Stopper

Android app that blocks Instagram Reels and leaves chats alone. An Accessibility Service watches Instagram only (`com.instagram.android`). When the full-screen reel player shows up, an overlay covers it and pauses the audio. "Leave Reels" takes you back out. "Keep watching" asks you to type a random phrase and gives you 5 minutes.

The app also keeps local stats (blocks, leaves, typed passes, minutes in Reels) and has an off switch behind a 10-second wait and a typed phrase. Nothing leaves the phone.

## Build

```
./gradlew assembleDebug testDebugUnitTest
```

The APK lands in `app/build/outputs/apk/debug/`.

## Set up on the phone

Open the app and follow Setup. On Android 13 and later, a sideloaded app needs "Allow restricted settings" (App info, then the ⋮ menu) before Android lets you enable its Accessibility Service. On Xiaomi, also turn on Autostart and set battery to "No restrictions", or the system kills the service.

## Reel detection

`detector/ReelDetector.kt` holds every Instagram view ID the app relies on. When Instagram renames its views and blocking stops, capture a dump of the Reels screen and update the rules there.

## Dump the current Instagram screen (debug builds)

Dumps replace all text and content descriptions with x's, so they never contain messages or names.

1. Install the debug APK and enable the service.
2. Open the Instagram screen you want to capture.
3. Trigger the dump, read the path from the log, and pull the files:

```
adb shell am broadcast -a dev.visalan.instastopper.DUMP
adb logcat -d -s InstaStopper
adb pull /sdcard/Android/data/dev.visalan.instastopper/files/ ./dumps
```

Files are named `snapshot-<millis>.json`.
