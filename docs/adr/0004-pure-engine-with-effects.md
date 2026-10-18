# Pure engine, thin Android shell

All blocking rules live in a pure Kotlin engine with no Android imports. It takes events, such as a Reel shown, Leave tapped or a clock tick, and returns a new state plus a list of effects, such as show the Overlay or press Back. The Accessibility Service only turns platform callbacks into events and carries out the effects. That keeps every rule testable on the JVM in milliseconds, without a phone.

## Consequences

Logic must not creep into the service, the Overlay or the screens. A new rule goes into the engine with a test. The Android layer has no unit tests, so it stays as thin as possible.
