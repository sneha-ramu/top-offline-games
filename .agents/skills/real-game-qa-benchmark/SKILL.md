---
name: real-game-qa-benchmark
description: >-
  Use this skill when building, upgrading, or auditing games in Top Offline Games to ensure real Store-app quality across 3D/60fps animations, acoustic foley audio, gesture physics, multi-viewport screenshot QA, and zero-internet security.
---

# Real-App Game Quality Benchmark & QA Workflow

## Steps

1. **Benchmark Against Real Top-Grossing Experience**
   - Identify the signature tactile moments players expect in the target genre (e.g., Pool: visible cue stick + ghost ball + break clack; Ludo: 3D tumbling die + parabolic pawn hops; 2048: smooth cell-to-cell slide + merge pop; Candy Match-3: 3D glossy candies + swap/gravity + Striped/Wrapped/Color-Bomb combos).
2. **Verify Shared Juice & Foley Wiring**
   - Confirm visual depth uses `StudioJuiceEngine` (3D shading, shadows, particle bursts, floating popups).
   - Confirm audio uses physical-modeling foley in `SharedGameSoundSynth` (zero raw sine "took-took" impacts) and silent menus.
3. **Verify Density-Aware Gestures**
   - Audit all `pointerInput` / `detectDragGestures` handlers to ensure thresholds use `dp.toPx()` and support both touch (Android/iOS) and mouse/keyboard (Desktop).
4. **Run Full Build, Render-Smoke & Security Audit**
   - Execute:
     `rm -rf composeApp/build/qa_screenshots && ./gradlew :composeApp:assembleDebug :composeApp:desktopJar :composeApp:desktopTest --offline --console=plain`
   - Confirm 0 crashes across the full catalog render-smoke test and 0 internet/ad permissions.
5. **Visual Screenshot Inspection Gate**
   - Inspect newly rendered PNGs in `composeApp/build/qa_screenshots/` via `view_file` across Desktop (`1280x800`), Mobile (`393x852`), and Accessibility (`150%` font scale). Fix any text wrapping, low-contrast glyphs, or layout blemishes before committing to `feat/top-50-offline-games`.
