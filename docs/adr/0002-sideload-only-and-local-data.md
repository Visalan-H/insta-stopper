# Sideload only, all data on the phone

The app is for one person. Google Play policy rejects Accessibility Services used for this kind of blocking, so the app ships as a sideloaded APK signed with the local debug key. It makes no network calls. Stats, the Pass and the Protection mode all stay on the device.

## Consequences

On Android 13 and later, a sideloaded app must be granted "Allow restricted settings" before its Accessibility Service can be turned on. Setup walks through this.
