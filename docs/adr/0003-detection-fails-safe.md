# Detection fails safe on one view ID

The detector calls a screen a Reel only when Instagram's reel pager, `clips_viewer_view_pager`, is present and visible. Five open-source Reels blockers use the same ID. When the detector is unsure, it answers "not a Reel". An Instagram update can let Reels through, but it can never lock the user out of chats.

## Consequences

A DM reel opens in the same pager, so it gets blocked like any other Reel. Reels shown inline in the home feed don't use the pager and aren't blocked.
