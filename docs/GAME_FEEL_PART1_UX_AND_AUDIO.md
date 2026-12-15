# Top Offline Games — Master Studio Upgrade Spec (Part 1: Screen UX, Real Audio & Core Feel)

## 1. Why Current Games Feel "Synthetic" & How We Fix It (The 5 Pillars of Unity-Level Feel)

Even in 2D/2.5D Jetpack Compose, commercial mobile hits (*Chess.com*, *Solitaire Grand Harvest*, *8 Ball Pool*, *NYT Games*, *Two Dots*) feel physical because every interaction obeys five rules:

1. **Zero-Latency Instant Launch:** Tapping a game card opens the live playable board in `< 150ms` — never block the player with a modal "How to Play" drawer before their first move. Put `?` (Rules) cleanly in the top bar.
2. **Anticipation → Action → Follow-Through (Spring Physics):** Pieces, cards, and tiles never teleport linearly. Every drag lifts (`scale = 1.12f`, `elevation = 16dp`), tilts with finger velocity, and lands with a damped spring (`dampingRatio = 0.65f, stiffness = 420f`) plus a `35ms` micro hit-stop on heavy impacts.
3. **3-Layer Surface Depth (No Flat Boxes):** Every board, card, and token renders in three distinct layers:
   - **Layer 1 (Base Lighting):** Warm radial spotlight + subtle ambient vignette (`agslBoardLighting`).
   - **Layer 2 (Cast Drop Shadow):** Soft offset ambient shadow (`offsetY = +4dp`, `alpha = 0.35f`) so pieces sit *on* the board rather than pasted onto it.
   - **Layer 3 (Bevel & Specular Rim):** `1dp` top-edge highlight (`Color.White.copy(alpha = 0.22f)`) giving wood, ivory, glass, and card stock real thickness.
4. **Real Recorded Studio Foley (Kill the Synthetic "Tick-Tick-Tick"):** Replace Kotlin procedural PCM sine/square clicks in `SharedGameSoundSynth.kt` with **32 real recorded CC0/royalty-free OGG/WAV studio samples** (`~1.8 MB` total) played via `SoundPool` (Android) / `AVAudioEngine` (iOS) with `±6%` pitch randomization and velocity-scaled volume.
5. **Warm Acoustic & Lo-Fi Music Stems:** Replace synthetic synth loops with **8 warm, non-fatiguing 45-second seamless OGG music loops** (`~6.5 MB` total) that duck `-6dB` automatically whenever foley sound effects fire.

---

## 2. Screen-by-Screen UI & UX Architecture

### Screen 1: Home Hub (`Studio Arcade Shelf`)
- **Visual Theme:** Deep OLED Obsidian (`#0B0E14`) canvas, elevated slate cards (`#151B26`) with `1dp` subtle gold/glass borders, warm gold (`#F5B041`) primary accents.
- **Default Catalog Curation (Zero Clutter):**
  - Default view displays the **100 Distinct Handcrafted Flagships (`G0001–G0100`)** so players never see repetitive variant names on the main shelf.
  - Provide a clean toggle pill (`"100 Flagships"` | `"All 5,000 World Variants"`) plus instant fuzzy search and mood filters (*Quick 2-Min*, *2-Player Same Screen*, *Board Classics*, *Logic & Paper*, *Card Lounge*, *Kids Safe Box*).
- **Card Visuals:** Each game tile features a bespoke vector illustration emblem (Staunton Knight, 3D Glossy Die, Emerald Ace of Spades, Neon Puck), title, player count badge (`1P` / `2P` / `4P`), and an instant **"Resume"** hero card at the top for the last played game.

### Screen 2: Edge-to-Edge Gameplay Stage (`90% Playable Viewport`)
- **Viewport Allocation:** The playable board, felt table, or grid occupies **82%–90% of screen height** (`393×852` mobile and `1280×800` tablet/desktop) with comfortable thumb reach zones in the bottom `35%`.
- **Floating Translucent Top HUD Pill (`44dp` height):**
  - Left: `←` Back button + Game Title + subtle Mode badge (`vs Master Bot` / `2-Player`).
  - Right: `Undo` (`↺`), `Hint` (`💡`), `Rules` (`?`), and `Audio/Pause` (`⏸`).
- **Surface-Matched Atmosphere:**
  - *Chess / Checkers / Mancala / Carrom:* Warm Walnut or Mahogany wood grain + overhead warm brass lamp pool.
  - *Solitaire / Blackjack / Pool:* Deep Emerald or Burgundy woven casino felt + subtle gold table line trim.
  - *Sudoku / Nonogram / Crossword / Word Guess:* Warm Editorial Cream (`#F7F3EB`) or High-Contrast OLED Paper (`#12161F`) with crisp ink rules.
  - *Air Hockey / Brick Breaker / Tank 2P:* Deep Midnight Arena (`#070A12`) with glowing cyan/magenta neon rails.
  - *Liquid Sort / ASMR / Sugar Pop:* Soft frosted studio backdrop with glossy translucent glass & subsurface candy highlights.

### Screen 3: Victory & Level Progression Overlay
- **Instant Momentum:** Never kick players back to the Home Hub after a win unless they tap `Home`.
- **Visual Sequence (`0.0s → 1.2s`):**
  1. `0.0s`: Board freezes for `60ms` hit-stop + celebratory harmonic chord swells.
  2. `0.15s`: 120fps gold/themed particle burst + `agslNeonRipple` shockwave from the winning piece/card.
  3. `0.45s`: Translucent glass victory card slides up showing **3 animated stars**, score/time/streak badge, and two thumb-friendly buttons:
     - Primary Gold CTA: **`Next Level →`** (immediately loads next seed/stage in `< 100ms`).
     - Secondary Outline CTA: **`Replay`** + **`Challenge Friend`** (generates deterministic seed share card).

### Screen 4: 30-Day Free Trial & Lifetime Unlock Paywall
- **Framing:** *"Unlock All 5,000+ Offline Games Forever — Save £1,000s"* (contrasting one-time `£9.99` after a 30-day free trial against `£4.99/week` competitor subscriptions).
- **Non-Intrusive Trigger:** Full 30-day access unlocked from Day 1; subtle countdown pill in Settings (`"28 Days Left in Free Trial"`), transitioning cleanly on Day 31 with `Restore Purchase` and offline receipt caching.

---

## 3. Real Studio Audio Replacement Plan (`Wave B — ~8.3 MB Total OGG/WAV`)

Replace synthetic PCM generation in `StudioSoundBank.kt` with real recorded CC0/royalty-free audio files placed in `composeApp/src/commonMain/composeResources/files/audio/`:

### A. 32 Real Recorded Foley SFX (`~1.8 MB` total, 44.1kHz mono OGG/WAV)
| Foley Kit | Exact Audio Files to Bundle (`CC0` from Kenney Casino/RPG Audio & Freesound) | Used By Games |
| :--- | :--- | :--- |
| **`WOOD_CLACK`** | `wood_piece_lift.ogg`, `wood_piece_place_heavy.ogg`, `wood_capture_thock.ogg`, `dice_cup_shake.ogg`, `dice_roll_wood_01..03.ogg` | Chess, Checkers, Ludo, Snakes & Ladders, Mancala, Backgammon, Sliding Blocks |
| **`MARBLE_STONE`** | `carrom_striker_flick.ogg`, `carrom_coin_clack_01..03.ogg`, `pool_cue_hit.ogg`, `pool_ball_clack_hard.ogg`, `pool_pocket_drop.ogg`, `go_stone_slate.ogg` | Carrom, 8-Ball Pool, Go/Gomoku, Reversi, Dominoes, Mahjong 3D |
| **`CARD_SNAP`** | `card_deal_slide_01..03.ogg`, `card_flip_snap.ogg`, `card_shuffle_riffle.ogg`, `chip_stack_clink.ogg` | Klondike, Spider, FreeCell, TriPeaks, Blackjack, Color Match 4P, Yatzy |
| **`WATER_GLUG`** | `liquid_pour_start.ogg`, `liquid_pour_loop.ogg`, `glass_clink_chime.ogg`, `sand_brush_soft.ogg` | Liquid Sort, Coffee/Potion Sort, Kinetic Sand, Pond Ripple |
| **`CRYSTAL_POP`** | `candy_pop_01..04.ogg` (pitched `+1` semitone per combo), `bubble_pop_soft.ogg`, `marimba_win_note.ogg` | Sugar Pop Match-3, Block Clear, 2048, Bubble Cannon, Silicone Pop-It, Kids Games |
| **`PENCIL_SCRATCH`** | `paper_pencil_tap.ogg`, `paper_swipe_brush.ogg`, `typewriter_key_soft.ogg`, `eraser_swish.ogg` | Sudoku, Nonograms, Minesweeper, Kakuro, Crosswords, Word Guess, Word Search |
| **`SYNTH_HIT`** | `air_hockey_puck_wall.ogg`, `air_hockey_goal_horn.ogg`, `brick_laser_ping.ogg`, `tank_cannon_thump.ogg` | Air Hockey 2P, Brick Breaker, Snake, Tank Battle 2P, Star Blaster |

### B. 8 Warm Seamless Music Stems (`~6.5 MB` total, 45s loopable OGG)
1. `stem_royal_tabletop.ogg` — Warm acoustic felt-piano & soft cello pizzicato (*Chess, Ludo, Go, Backgammon*).
2. `stem_casino_velvet.ogg` — Upright bass, brushed snare & warm Rhodes jazz chords (*Solitaire, Blackjack, Pool, Carrom*).
3. `stem_logic_lofi.ogg` — Vinyl crackle, mellow electric piano & soft rain ambiance (*Sudoku, Nonogram, Liquid Sort, Minesweeper*).
4. `stem_word_cafe.ogg` — Acoustic guitar fingerpicking & warm marimba (*Crosswords, Word Guess, Word Search*).
5. `stem_candy_sparkle.ogg` — Upbeat plucked kalimba & bright percussion (*Block Clear, Sugar Pop, 2048, Gravity Fruit*).
6. `stem_arcade_pulse.ogg` — Clean 110 BPM retro-modern synthwave (*Air Hockey, Brick Breaker, Tank 2P, Star Blaster*).
7. `stem_brain_focus.ogg` — Minimalist ambient pulse for timed cognitive drills (*Stroop Brain, Trivia, Kids Puzzles*).
8. `stem_zen_spa.ogg` — Bamboo wind chimes, singing bowl & soft water stream (*Newton's Cradle, Zen Sand, ASMR*).
