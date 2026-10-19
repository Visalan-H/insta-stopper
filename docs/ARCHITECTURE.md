# Architecture

Read Instead is one Android module. Pure Kotlin packages hold the logic. A thin Android shell around them talks to the system. This file is the starting point for anyone changing the code. The terms follow [GLOSSARY.md](../GLOSSARY.md), and the reasons behind the shape are in [docs/adr](adr/).

The package and application ID are still `dev.visalan.instastopper`, from the app's first name, Insta Stopper. Changing them would break the update path and drop the Accessibility grant, so don't.

## What the app does

1. An Accessibility Service watches Instagram only. When a full-screen Reel is on screen, it covers it with an Overlay and pauses the sound.
2. The Overlay offers Leave, Read book and Keep watching. Keep watching needs a typed Phrase and buys a 5 minute Pass.
3. Read book opens the app's library. The library lists PDFs the user added, and a reader opens each one at its saved page.
4. Stats record blocks, leaves, typed passes, book choices, Reel minutes and reading minutes.
5. An Off switch pauses or disables all of it, behind a countdown and a Phrase.

## Flow of one Block

```mermaid
sequenceDiagram
    participant IG as Instagram
    participant S as Accessibility Service
    participant D as ReelDetector
    participant E as GuardEngine
    participant O as Overlay
    IG->>S: window content changed
    S->>S: throttle to one check per 300 ms
    S->>D: is the reel pager visible?
    D-->>S: yes
    S->>E: ReelScreenShown
    E-->>S: ShowOverlay(phrase), RequestAudioFocus, RecordStat(BLOCKED)
    S->>O: show
    alt Leave
        O->>S: Leave tapped
        S->>E: LeaveTapped
        E-->>S: HideOverlay, PressBack
        S->>IG: global Back
    else Read book
        O->>S: Read tapped
        S->>E: ReadTapped
        E-->>S: HideOverlay, OpenBook, RecordStat(READ_INSTEAD)
        S->>S: start MainActivity (the library)
    end
```

The service also runs a tick every 5 seconds while Instagram is open. Each tick re-checks the screen, which catches a switch to another app. It lets a Pass that runs out mid-Reel bring the Overlay back, and it keeps the open Reel session's heartbeat fresh.

## Packages

```text
dev.visalan.instastopper/
├── engine/        pure  GuardEngine (Block, Leave, Read, Pass), ProtectionSwitch (Off switch), Phrases
├── detector/      pure  ReelDetector and InstagramReelRules, the only place Instagram view IDs live
├── snapshot/      pure  ScreenSnapshot tree, JSON, scrubbing. Used by the debug dump and the tests
├── stats/         pure  StatsReport buckets. Android: Room tables, StatsRecorder, StatsScreen
├── library/       mixed BookText helpers (pure). Android: LibraryDatabase, BookImporter, LibrarySection
├── reader/        mixed ReaderMath and ScreenOnPolicy (pure). Android: PdfBook, ReaderScreen, ReaderActivity, ReaderPrefs
├── service/       android  InstagramAccessibilityService, events in, effects out
├── overlay/       android  BlockOverlay, a TYPE_ACCESSIBILITY_OVERLAY window built from plain views
├── audio/         android  transient audio focus so the Reel's sound pauses
├── persistence/   android  GuardStore, DataStore for the Pass expiry and the Protection mode
├── setup/         android  setup checklist, status checks and settings deep links
└── ui/            android  ProtectionPanel (Off switch flow) and the monochrome theme
```

"Pure" means no `android.*` imports, and JVM unit tests cover those files. The Android files stay thin, and a phone checks them.

## Engine

`GuardEngine.handle(state, event)` returns a `Transition` holding the new state and the effects.

```mermaid
stateDiagram-v2
    Idle --> Blocked: Reel shown
    Blocked --> Leaving: Leave tapped
    Blocked --> OpeningBook: Read tapped
    Blocked --> Passed: right Phrase
    Blocked --> Idle: Reel gone
    Leaving --> Leaving: Reel still shown, Back again, up to 3
    Leaving --> Idle: Reel gone, or Home after 3 Backs
    OpeningBook --> Idle: Instagram left the screen
    OpeningBook --> Leaving: Reel still shown after 2 s
    Passed --> Blocked: Pass over and a Reel on screen
    Passed --> Idle: Pass over, no Reel
```

`OpeningBook` exists because starting an activity from the background can fail silently, mostly on Xiaomi when the pop-up permission is off. If a Reel is still up 2 seconds after the tap, the engine treats it as a failed launch and falls back to Leave.

Protection sits outside the engine. While Protection is Paused or Off, the service drops every event, hides the Overlay and closes any open Reel session.

## The library and reader

**Library.** `LibrarySection` on the main screen lists Books, shows a Continue reading card and adds files through the system file picker (`OpenMultipleDocuments`). `BookImporter` takes a persistable read grant on each file's URI and reads the page count with `PdfRenderer`. Nothing is copied, and the app needs no storage permission. Removing a Book releases the grant and leaves the file alone.

**Reader.** `ReaderActivity` opens one Book. `PdfBook` wraps `android.graphics.pdf.PdfRenderer`, which allows one open page at a time and is not thread safe, so every call runs on a single render thread. `ReaderScreen` is a `LazyColumn` of pages.

- Page sizes are read once at open. List item heights are therefore right before any bitmap arrives, and the saved position restores exactly.
- Pages render only when visible, at screen width. Zoom past 1.5x re-renders at double width so text stays sharp. An LRU cache takes about an eighth of the heap.
- Night pages are a colour matrix that maps white to about `#121212`, never pure black. The choice lives in DataStore (`reader`).
- Progress is a page index plus a 0 to 1 offset into that page. It saves one second after scrolling stops, again on pause, and once on open. Saving sets `lastOpenedAt`.
- `FLAG_KEEP_SCREEN_ON` stays set for 3 minutes after the last touch (`ScreenOnPolicy`).

Read book opens `MainActivity`, not the reader, so the user picks the Book. `ReaderActivity.intent(context)` with no URI still opens the last Book read, and nothing uses it today.

## State that outlives the service

| What | Where | Why |
|---|---|---|
| Pass expiry | DataStore `guard` | A restart neither ends a Pass early nor grants a free one |
| Protection mode and Pause end | DataStore `guard` | The Off switch survives restarts |
| Stat events and Reel sessions | Room `stats.db` | Full history for the Day, Week and Month tabs |
| Books and reading position | Room `library.db` | Progress must survive anything, including a stats reset |
| Reading sessions | Room `library.db` | Reading minutes in the stats |
| Night pages choice | DataStore `reader` | A small per-user setting |

`stats.db` uses a destructive migration, so a schema bump wipes it. `library.db` has no such fallback. Never add one, because a reset there deletes the user's reading progress. Change its schema with a real migration.

Reel sessions and reading sessions both get a heartbeat. When the system kills the process, the next start closes the open session at its last heartbeat instead of losing it or counting it up to now. The stats screen also treats an open session as ending at its last heartbeat.

## Design choices at a glance

- **Accessibility Service, not Usage Access or a VPN.** It sees which Instagram screen is up. See [ADR 1](adr/0001-accessibility-service-for-detection.md).
- **Detection fails safe.** If the check is unsure, it never blocks. See [ADR 3](adr/0003-detection-fails-safe.md).
- **Friction, not a hard lock.** The user can always get past it, but it costs effort. See [ADR 5](adr/0005-friction-not-a-hard-lock.md).
- **Built-in `PdfRenderer`, no PDF library.** It keeps the APK near 1 MB. The cost is no text search, no selection and no links. See [ADR 6](adr/0006-built-in-pdf-renderer.md).
- **Books stay in place.** A persistable URI grant means no copies and no storage permission. If the user moves or deletes a file, the reader says so and offers to remove it. See [ADR 7](adr/0007-books-stay-where-they-are.md).
- **Separate databases.** See [ADR 8](adr/0008-separate-library-database.md).

## Weight and battery

The release build uses R8 with resource shrinking, English resources only and stripped metadata. It is signed with the debug key for sideloading. The service listens to Instagram only, throttles checks to one per 300 ms and ticks every 5 seconds only while Instagram is open. The reader renders only visible pages and does nothing in the background.

## When Instagram changes

Blocking stops when Instagram renames its reel pager. To fix it:

1. Install a debug build, open the Reels screen and run the dump.

   ```
   adb shell am broadcast -a dev.visalan.instastopper.DUMP
   adb logcat -d -s InstaStopper
   adb pull /sdcard/Android/data/dev.visalan.instastopper/files/ ./dumps
   ```

   Dumps replace all text and content descriptions with x's, so they hold no messages or names.
2. Find the new pager ID in the dump.
3. Update `InstagramReelRules`, add the dump as a test fixture, and run the tests.

## Testing

`./gradlew testDebugUnitTest` runs the JVM tests for the pure code: the engine, the Off switch, detection against fixtures, stats buckets, setup status, snapshots and the reader and library helpers. The Overlay, the service, the reader screen and the library screen have no automated tests. Check them on a phone.
