# Insta Stopper

An Android app that blocks Instagram Reels and leaves chats alone.

Open a Reel and a dark overlay covers it and pauses the sound. "Leave Reels" takes you back out. "Keep watching" asks you to type a random phrase, then gives you 5 minutes. The Reels tab, Explore and reels sent in DMs all count. Chats, the feed, stories and profiles don't.

Other features:
- **Stats.** Blocks, leaves, typed passes and minutes in Reels, by day, week and month.
- **Off switch.** A 10-second wait, a typed phrase, then pause for an hour or turn off.
- **Privacy.** Nothing leaves the phone. The app has no network access, accounts or analytics.

## Install

Build the release APK, or take one someone built for you, and open it on the phone. Then open the app and follow Setup:

1. Turn on the Accessibility Service.
2. On Android 13 and later, Android blocks step 1 for sideloaded apps. Open App info, tap the ⋮ menu, choose "Allow restricted settings", then try step 1 again.
3. On Xiaomi, turn on Autostart.
4. Set battery to "No restrictions", or the system kills the service.

## Build

```
./gradlew testDebugUnitTest assembleRelease
```

The release APK, about 1 MB, lands in `app/build/outputs/apk/release/`. It is signed with the local debug key, so it installs over debug builds.

## How it works

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the design, [GLOSSARY.md](GLOSSARY.md) for the terms, and [docs/adr](docs/adr/) for the decisions behind them.

## When blocking stops working

Instagram renames its internal views from time to time. Every view ID the app relies on lives in `detector/ReelDetector.kt`. To find the new one, dump the Reels screen from a debug build.

Dumps replace all text and content descriptions with x's, so they never contain messages or names.

1. Install the debug APK and enable the service.
2. Open the Reels screen in Instagram.
3. Trigger the dump, read the path from the log, and pull the files:

```
adb shell am broadcast -a dev.visalan.instastopper.DUMP
adb logcat -d -s InstaStopper
adb pull /sdcard/Android/data/dev.visalan.instastopper/files/ ./dumps
```

Files are named `snapshot-<millis>.json`.
