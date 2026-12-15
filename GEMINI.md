---
description: AAA offline game craft, real animations, acoustic foley audio, gesture ergonomics, zero-internet security, and branch discipline for Top Offline Games.
---

# Top Offline Games — Studio Craft & Engineering Guardrails

## 1. Real Animations & Visual Depth (Zero "Dummy Game" Look)
- Never teleport pieces, tiles, cards, candies, or pawns instantaneously between grid cells. Use persistent entity IDs and smooth motion interpolation (`Animatable`, spring physics, or 60fps Canvas loops).
- Dice MUST render as true 3D perspective-projected tumbling cubes with gravity bounce arcs and dynamic shadows — never flat 2D rotating squares flickering random faces.
- Cue/aiming sports (8-Ball Pool, Bowling, Golf, Bubble Shooter) MUST display the cue stick or launcher immediately when idle, provide live raycast trajectory / ghost-ball preview, and animate strike follow-through.
- Match-3 & Tile games MUST render custom 3D-shaded Canvas shapes/bevels (never plain flat unicode symbols) with smooth swap, bounce-back, gravity drop, and particle bursts.

## 2. Authentic Acoustic Foley & Multi-Track Per-Game Music
- NEVER use raw single-frequency sine taps ("took-took") for physical impacts. Synthesize velocity-scaled modal resonators + filtered-noise transients for ivory billiard clacks, wooden dice tumbles, paper card snaps, mahogany chess thuds, bubbly liquid pours, and harmonic candy cascades.
- Keep Home, Settings, and Category menus completely silent. Start the game's genre-matched multi-track soundtrack (bass + pad + lead + subtle pulse + reverb tail) only inside active games when `musicEnabled == true`.

## 3. Density-Aware Gestures & Ergonomics
- Always express touch/swipe thresholds in `dp` converted via `LocalDensity.current` (e.g., `36.dp` minimum for 2048/grid swipes), never raw pixel floats (`28f`).
- Always provide clear in-game gesture cues and never break Android system back navigation (`BackHandler` returns to Home Hub, never exits unexpectedly).

## 4. Quality-First Scaling & Store Readiness
- Perfect the shared physics, animation, and audio engines BEFORE scaling catalog size. Every game must feel genuinely playable with unlimited levels (`Lv.1 .. Lv.∞`).
- Preserve strictly ZERO `INTERNET`, ZERO `AD_ID`, and ZERO `ACCESS_NETWORK_STATE` permissions (`allowBackup="false"`, `usesCleartextTraffic="false"`).
- Always commit and push strictly to `feat/top-50-offline-games` — NEVER commit or push directly to `main`.
- Always run `./gradlew :composeApp:assembleDebug :composeApp:desktopJar :composeApp:desktopTest --offline --console=plain` and visually inspect rendered PNGs via `view_file` before reporting completion.
