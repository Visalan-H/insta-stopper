# Insta Stopper

Android app that watches Instagram through an Accessibility Service. The service is scoped to `com.instagram.android` only.

## Build

```
./gradlew assembleDebug testDebugUnitTest
```

## Dump the current Instagram screen (debug builds)

1. Install the debug APK and enable the service under Settings > Accessibility.
2. Open the Instagram screen you want to capture.
3. Trigger the dump, read the path from the log, and pull the files:

```
adb shell am broadcast -a dev.visalan.instastopper.DUMP
adb logcat -d -s InstaStopper
adb pull /sdcard/Android/data/dev.visalan.instastopper/files/ ./dumps
```

Files are named `snapshot-<millis>.json`.
