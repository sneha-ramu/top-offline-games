# Top Offline Games — Premium Polish, Board Depth & Win Popup Specification

## 1. Remove All Developer/Internal Strings From Player UI
- **Home Hub & Game Cards:** Remove `#2826`, `G0001`, `2.5D Felt`, `3D PBR`, `2D Paper`, `2.5D Tilt`, and `felt bet hud` from all player-visible labels, subtitles, and badges.
- **Replace With Player-Friendly Metadata:** Show clean tags such as `1 Player`, `2-Player Same Screen`, `Quick 2-Min`, `Classic Rules`, and `Lv. 1`.
- **Home Hub Default Tab:** Default the Home Hub to **100 Distinct Flagships** (zero duplicate titles on screen), moving the 4,900 regional/rule variants behind an optional `"All 5,000 Variants"` filter chip.
- **Direct 1-Tap Launch:** Tapping any game card opens `VaultGameHostScreen` immediately; keep `Rules & Difficulty` accessible from the top-bar `?` button rather than blocking every launch with a bottom sheet.

## 2. Upgrade Game Board & Card Visuals (Blackjack, Solitaire, Chess, Ludo, Pool)
- **Blackjack 21 & Card Tables (`E18`–`E21`):**
  - Render a **curved gold semicircular betting arc** across the center of the emerald/burgundy baize felt (`"BLACKJACK PAYS 3 TO 2 • DEALER STANDS ON 17"`).
  - Add a **3D-stacked angled card deck / shoe** in the top-right corner from which dealt cards physically slide and flip (`rotationY` `180° → 0°`) into the Dealer and Player hands.
  - Render **authentic playing cards**: crisp ivory linen card stock, `8.dp` rounded corners, `2.dp` soft drop shadow, **top-left and inverted bottom-right rank + suit indices** (`A♣`, `6♠`, `5♠`, `6♥`), and a central large suit pip or court illustration.
  - Render **3D stacked casino chips** (`£5`, `£25`, `£100` striped denominations) beside the player's betting circle that animate into the pot on win.
- **All 40 Core Engines Surface Rule:**
  - Every movable object (chess piece, Ludo token, Carrom striker, Sudoku cell, Liquid Sort tube) must render with **3 layers**: (1) soft offset drop shadow (`+4.dp`), (2) multi-stop material gradient (walnut, ivory, glass, or glossy candy), and (3) `1.dp` top-edge specular rim highlight.

## 3. Premium Music & Real Foley Audio Architecture
- **Kill Synthetic PCM Ticks:** Replace `SharedGameSoundSynth` sine/square clicks with real studio-mastered bundled audio samples (`SoundPool` on Android / `AVAudioPlayer` on iOS / `AudioSystem` on Desktop) with `±6%` pitch variation.
- **Music Ducking:** Play warm, non-fatiguing loopable stems (`Velvet Jazz` for Cards/Pool, `Royal Acoustic Piano` for Chess/Ludo, `Rain Lo-Fi` for Sudoku/Liquid Sort) and smoothly duck music volume by `-6dB` for `250ms` whenever foley SFX trigger.

## 4. Win & Level-Up Celebration Sequence (How Victory Popups Must Work)
- **Step 1 — In-World Table Celebration (`0.0s – 0.6s`):**
  - Never pop up an instant static dialog box over the board. First, highlight the winning hand/move on the table (e.g., golden glow around `21` / winning chess checkmate square), trigger a `60ms` hit-stop, burst **120fps gold coins/confetti** across the felt, and animate chips sliding to the player's stack.
- **Step 2 — Frosted Glass Victory Sheet (`0.6s`):**
  - Slide up a sleek translucent dark-gold victory card (`backdrop blur` + `1.dp` gold border) featuring:
    1. **Animated 3-Star Ribbon** (stars pop in sequentially at `120ms` intervals with ascending marimba/harp chimes).
    2. **Clean Outcome Headline** (`BLACKJACK!`, `CHECKMATE!`, `LEVEL CLEARED!`) + crisp reward pill (`+250 pts • Streak ×3`).
    3. **Two Thumb-Friendly Action Buttons:**
       - Primary Gold Button: **`Next Level →`** (starts next round immediately with zero menu trip).
       - Secondary Subtle Button: **`Replay`** + **`Challenge`** icon.
