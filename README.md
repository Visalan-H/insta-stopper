# Read Instead

Swap your Reels habit for a book habit.

Open an Instagram Reel and Read Instead steps in. A calm screen covers the Reel and the sound stops. You get three choices.

- **Leave Reels** takes you back out.
- **Read book** opens your library, so you can pick up a PDF where you left off.
- **Keep watching** makes you type a random sentence, one letter at a time. Get it right and you earn 5 minutes of Reels.

Chats, the feed, stories and profiles are never touched. Only full-screen Reels are blocked, whether they come from the Reels tab, Explore or a message from a friend.

## The reader

Add your PDFs once. Read Instead keeps a page and a scroll position for every book, so each one opens exactly where you stopped. It saves a second after you stop scrolling and again when you leave, so you lose almost nothing.

- Pages show light text on a dark background, so a white PDF doesn't burn your eyes. One switch turns that off.
- Pinch to zoom, then drag with one finger to look around.
- The screen stays awake while you read, and sleeps after 3 idle minutes.
- Your books stay where they are. Read Instead never copies them, so it takes no extra space.

## Your numbers

The stats screen shows, by day, week and month:

- how many Reels you were blocked from
- how often you left, and how often you typed past
- how many times you chose a book instead
- minutes in Reels and minutes reading

## Off switch

You can pause the blocking for an hour or turn it off, but not on a whim. First a 10 second wait, then a typed sentence, then your choice.

## Private and light

Nothing leaves your phone. The app has no internet access, no account and no tracking. The whole app is about 1 MB, and it only works while Instagram is open.

## Install

1. Build the APK, or take one someone built for you, and open it on your phone. See [Build](#build).
2. Open the app and follow Setup.
   - Turn on the Accessibility Service. On Android 13 and later, first open App info, tap the ⋮ menu and choose "Allow restricted settings".
   - On Xiaomi, turn on Autostart.
   - On Xiaomi, allow pop-up windows from the background. Without it, Read book can't open from Instagram, and the app just leaves the Reel instead.
   - Set battery to "No restrictions", or the system will stop the app.
3. Tap Add book and pick your PDFs.

It only works on Android 8 or newer, and only for the Instagram app.

## Build

```
./gradlew testDebugUnitTest assembleRelease
```

The APK lands in `app/build/outputs/apk/release/`. It is signed with the local debug key, so it installs over debug builds.

## For developers and agents

How it works, and why it was built this way, is in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). The terms are in [GLOSSARY.md](GLOSSARY.md). Each big decision has a short note in [docs/adr](docs/adr/).

When blocking stops working, Instagram has probably renamed an internal view. The fix is in the architecture doc, under "When Instagram changes".
