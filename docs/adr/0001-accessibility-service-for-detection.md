# Accessibility Service for detection

Android tells other apps nothing about which Instagram screen is open. An Accessibility Service can read Instagram's view tree, so it can tell a Reel from a chat. That made it the only option that blocks Reels and keeps chats.

## Considered options

- **Usage stats app blocking.** Simple, but it blocks all of Instagram, chats included.
- **Screen capture and OCR.** Slow, heavy on battery, and it needs screen recording permission.

## Consequences

Detection depends on Instagram's internal view IDs. Instagram renames them from time to time, and blocking breaks until the rules get updated.
