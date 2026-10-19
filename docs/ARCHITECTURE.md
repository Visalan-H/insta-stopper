# Architecture

Insta Stopper is one Android module. Pure Kotlin packages hold the logic. A thin Android shell around them talks to the system. The terms below follow [GLOSSARY.md](../GLOSSARY.md), and the decisions behind the shape are in [docs/adr](adr/).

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
    O->>S: Leave tapped
    S->>E: LeaveTapped
    E-->>S: HideOverlay, PressBack
    S->>IG: global Back
```

The service also runs a tick every 5 seconds while Instagram is open. Each tick re-checks the screen, which catches a switch to another app. It also lets a Pass that runs out mid-Reel bring the Overlay back, and keeps the open Reel session's heartbeat fresh.

## Packages

```text
dev.visalan.instastopper/
├── engine/        pure  GuardEngine (Block, Leave, Pass), ProtectionSwitch (Off switch), Phrases
├── detector/      pure  ReelDetector and InstagramReelRules, the only place Instagram view IDs live
├── snapshot/      pure  ScreenSnapshot tree, JSON, scrubbing. Used by the debug dump and the tests
├── stats/         pure  StatsReport buckets. Android: Room tables, StatsRecorder, StatsScreen
├── service/       android  InstagramAccessibilityService, events in, effects out
├── overlay/       android  BlockOverlay, a TYPE_ACCESSIBILITY_OVERLAY window built from plain views
├── audio/         android  transient audio focus so the Reel's sound pauses
├── persistence/   android  GuardStore, DataStore for the Pass expiry and the Protection mode
├── setup/         android  setup checklist, status checks and settings deep links
└── ui/            android  ProtectionPanel (Off switch flow) and the monochrome theme
```

"Pure" means no `android.*` imports, and JVM unit tests cover those packages. The Android packages stay thin, and a phone checks them.

## Engine

`GuardEngine.handle(state, event)` returns a `Transition` holding the new state and the effects.

```mermaid
stateDiagram-v2
    Idle --> Blocked: Reel shown
    Blocked --> Leaving: Leave tapped
    Blocked --> Passed: right Phrase
    Blocked --> Idle: Reel gone
    Leaving --> Leaving: Reel still shown, Back again, up to 3
    Leaving --> Idle: Reel gone, or Home after 3 Backs
    Passed --> Blocked: Pass over and a Reel on screen
    Passed --> Idle: Pass over, no Reel
```

Protection sits outside the engine. While Protection is Paused or Off, the service drops every event, hides the Overlay and closes any open Reel session.

## State that outlives the service

| What | Where | Why |
|---|---|---|
| Pass expiry | DataStore `guard` | A restart neither ends a Pass early nor grants a free one |
| Protection mode and Pause end | DataStore `guard` | The Off switch survives restarts |
| Stat events and Reel sessions | Room `stats.db` | Full history for the Day, Week and Month tabs |

Every open Reel session gets a heartbeat with each tick. When Xiaomi kills the service without warning, the next start closes the session at its last heartbeat instead of losing it or counting it up to now.

## When Instagram changes

Blocking stops when Instagram renames its reel pager. To fix it:

1. Install a debug build, open the Reels screen and run the dump from the README. Dumps scrub all text and content descriptions.
2. Find the new pager ID in the dump.
3. Update `InstagramReelRules`, add the dump as a test fixture, and run the tests.
