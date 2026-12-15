# Top Offline Games — Master Studio Upgrade Spec (Part 2: Visual Skins, Physics & All 40 Core Engines)

## 1. Universal "Unity-Level" 2D/2.5D/3D Rendering Rules (Apply Across All 40 Engines)

Every game canvas in `composeApp` must eliminate flat single-fill shapes and rigid linear teleports by enforcing these four rendering and motion standards:

1. **Multi-Layer Physical Rendering (No Flat Rectangles or Circles):**
   - **Drop Shadow Layer:** Soft offset dark shadow (`offsetY = +3.dp` to `+6.dp`, `blur = 6.dp`, `alpha = 0.35f`) beneath every movable piece, card, ball, or tile.
   - **Base Material Layer:** Rich multi-stop linear/radial gradient (turned walnut wood, polished ivory/acrylic, beveled candy glass, or linen card stock) rather than a flat solid `Color`.
   - **Specular Rim & Inner Bevel:** `1.dp` top-edge white highlight (`alpha = 0.24f`) + `1.dp` bottom-edge dark shadow (`alpha = 0.28f`) so objects read as physical 3D pieces on mobile screens.
2. **Tactile Gesture & Spring Motion Curves:**
   - **Pickup / Hover State:** When touched or dragged, pieces scale to `1.12f`, cast a deeper shadow (`+10.dp`), and show a subtle destination glow ring (`alpha = 0.45f`).
   - **Release / Snap Curve:** Use `spring(dampingRatio = 0.65f, stiffness = 420f)` so pieces settle with a tiny, realistic physical bounce rather than snapping abruptly.
   - **Impact Hit-Stop:** On heavy collisions (8-Ball Pool break, Carrom striker hit, Air Hockey goal, Brick Breaker boss break), freeze physics for `30ms` while triggering a `3.dp` decaying screen shake and particle burst.
3. **Viewport Proportions (`393×852` Mobile & `1280×800` Tablet/Desktop):**
   - The active board, felt table, or arena must fill **80%–88%** of the playable height with clean outer margins (`12.dp–16.dp`) and `>= 48.dp` touch targets.
4. **Zero-Clutter On-Board Feedback:**
   - Show combo multipliers (`2x`, `3x`, `4x`), check warnings, and par/move counters as crisp floating world-space badges that fade upward smoothly—never interrupt active play with modal popups mid-round.

---

## 2. Flagship Genre Visual & Physics Blueprints (Wave C Priority Upgrades)

### A. Solitaire, Cards & Casino Lounge (`E18_SOLITAIRE`, `E19_SHEDDING`, `E20_TRICK_CARD`, `E21_CASINO_DICE`)
- **Table Surface:** Deep emerald (`#0E4D36`) or burgundy (`#4A1222`) woven casino baize with a subtle radial overhead lamp pool (`alpha = 0.18f`), faint gold rounded-rectangle foundation outlines, and delicate corner flourishes.
- **Playing Card Visuals (CC0 Kenney Vector/SVG or High-DPI Procedural Card Face):**
  - Crisp ivory card stock (`#FCFBF7`) with `8.dp` rounded corners, subtle `1.dp` inner gold/slate border, high-contrast corner suit + rank indices (`>= 16.sp` bold so readable at a glance), and classic court-card emblems (`J, Q, K`).
  - **Tableau Stacking:** Overlapping fanned cards cast a soft `2.dp` top-edge drop shadow onto the card underneath so cascades separate visually.
- **Card Physics & Win Show:**
  - Dragged cards tilt slightly (`±6°`) proportional to horizontal drag velocity.
  - Double-tapping a valid card launches a **parabolic arc auto-fly** (`220ms`) straight to its foundation pile with a rising semitone card-snap chime.
  - **Victory Cascade:** Classic bouncing card waterfall fountain across the felt table with each bounce triggering a soft card-flutter sample.

### B. Chess, Checkers, Go, Mancala & Strategy Boards (`E01_CHESS` – `E07_HEX_DOTS`)
- **Chess (`E01_CHESS` & All 108 Variants):**
  - **Kill the Piece Boxes:** Remove all rectangular background boxes behind chess pieces. Render crisp **CC0 Staunton vector SVG/Path silhouettes** with turned wood/ivory shading, subtle dark outline, and soft board contact shadows.
  - **Pre-Game / Top-Bar Side Toggle:** Include a clean **`Play as White` | `Play as Black` | `2P Pass`** selector and clean difficulty labels (`Casual`, `Club`, `Master` — zero debug text).
  - **Move Affordances:** Show subtle translucent emerald/gold dots on legal target squares, a warm amber tint on the last-move origin/destination squares, and a pulsing crimson halo under a King in check.
- **Go / Gomoku (`E03`) & Reversi (`E04`):**
  - **Go/Gomoku:** Warm kaya-wood board (`#D8A657`) with crisp grid lines, star points (`hoshi`), and glossy biconvex slate-black and clam-shell white stones with specular top highlights.
  - **Reversi:** 3D `rotationY` (`0° → 180°`) disc-flip wave cascading sequentially across captured lines (`45ms` stagger per disc).

### C. Ludo, Snakes & Ladders, Carrom & 8-Ball Pool (`E08_LUDO` – `E12_DICE_BOX`, `G0052` Pool)
- **3D Tumbling Die (`Ludo` & `Snakes & Ladders`):**
  - Replace flat square dice with a **rounded-corner 3D perspective cube** centered cleanly in its tray/pod, featuring recessed glossy pips (red `1` and `6` pips), multi-axis tumble rotation (`360ms`), and bounce settle.
  - **Strict RNG Independence:** Ensure player and AI bot rolls draw from separate unseeded/independent RNG streams (`Random.Default`) so consecutive rolls never mirror each other.
- **Carrom (`E09_CARROM`):**
  - Satin-varnished birch plywood board (`#E6C288`) with dark rosewood corner pockets, red Queen & black/white wooden carrom men with turned concentric rings, an interactive baseline striker slider, and a dotted **physics reflection aim-ray** when pulling back to flick.
- **8-Ball Pocket Pool (`G0052`):**
  - Rich tournament blue/emerald cloth, mahogany rails with inlaid diamond sights, glossy phenolic billiard balls with number bands and specular glare, a wooden cue stick that pulls back smoothly with shot power, and ghost-ball target trajectory lines.

### D. Sudoku, Nonograms, Minesweeper & Grid Logic (`E13_SUDOKU` – `E17_LOOP_BRIDGE`)
- **Paper vs. OLED Slate Dual Themes:**
  - Warm editorial cream paper (`#F7F3EB`) with charcoal ink (`#1E2430`) by default, plus instant toggle to Midnight Slate (`#12161F`) for night flights.
- **Tactile Grid Ergonomics:**
  - Tapping any cell illuminates its **row, column, and 3×3 box** in a soft warm tint and highlights matching numbers across the entire board.
  - Dedicated bottom number dock (`1–9`) with remaining-count micro-badges, instant **`Pencil Notes` (`3×3` sub-grid)** toggle, and continuous finger-swipe painting for Nonograms (`E14`) and Minesweeper (`E15`).
  - **Completion Wave:** Completing any row, column, or 3×3 box triggers a `250ms` golden ink shimmer sweep across those 9 cells.

### E. Liquid Sort, Sugar Pop Match-3 & Block Clear (`E26_LIQUID_SORT` – `E30_STACK_PEG`)
- **Liquid Sort (`E26_LIQUID_SORT`):**
  - Beveled transparent glass test tubes with rim highlights, rounded bases, animated wave meniscus (`agslLiquidWave`) that tilts horizontally as the tube tips `45°` to pour, a curved liquid stream connecting source and target tubes, rising micro-bubbles, and a cork/sparkle burst when a tube completes.
- **Sugar Pop Match-3 (`G0002` / `E33_BUBBLE`) & Block Clear (`G0001` / `E29_POLYOMINO`):**
  - Glossy subsurface-shaded 3D gems/candies (ruby, emerald, sapphire, amber, amethyst) with internal facet highlights, squash-and-stretch impact frames (`scaleX = 1.2f, scaleY = 0.82f`), combo chain lightning arcs, and floating `+250` score popups.

### F. Air Hockey 2P, Tank Battle 2P & Neon Arcade (`E31_BRICK` – `E37_REACTION_2P`)
- **2-Player Same-Screen Arena (`E35` – `E37`):**
  - True simultaneous multi-touch (`awaitEachGesture` tracking separate pointer IDs for top and bottom halves) so two players never steal each other's striker or joystick.
  - Mirrored top/bottom scoreboards (`180°` rotated top HUD) so both players read their score right-side up across the table, with glowing neon puck trails and spark bursts on every rail bounce.

### G. Kids Travel Box (`E38_KIDS_ART`, `E39_JIGSAW`) & ASMR Studio (`E40_ASMR_SPRINT`)
- **Kids Box:** Thick storybook outlines (`4.dp`), oversized `>= 60.dp` hitboxes, forgiving `24.dp` magnetic jigsaw snap with rainbow star trails, and a **2-finger hold (3-second) Parent Gate** on the Exit button so toddlers cannot accidentally exit into menus.
- **ASMR & Tactile Toys (`E40`):** Soft matte silicone domes (`Silicone Pop-It 3D`) that invert shading on press, brushed steel spheres (`Newton's Cradle`) with realistic momentum transfer, and velocity-responsive bamboo chimes.

---

## 3. All 40 Core Engines — Implementation & Asset Matrix

| Batch | Core Engines (`10 per Batch`) | Primary Visual Skin & Asset Upgrade | Physics & Gesture Polish |
| :--- | :--- | :--- | :--- |
| **Batch 1 (Flagships)** | `E01_CHESS`, `E08_LUDO`, `E09_CARROM`, `E18_SOLITAIRE`, `E26_LIQUID_SORT`, `E27_TILE_MERGE`, `E29_POLYOMINO`, `E33_BUBBLE`, `E35_AIR_HOCKEY`, `E13_SUDOKU` | CC0 Staunton Chess SVGs (no boxes), Kenney Playing Cards, 3D rounded Ludo cube, glossy Liquid Sort tubes & Match-3 gems | Spring piece lift/snap, parabolic card auto-fly, `45°` liquid pour arc, multi-touch 2P striker, Sudoku row/box crosshair |
| **Batch 2 (Boards & Cards)** | `E02_DRAUGHTS`, `E03_GO_GOMOKU`, `E04_REVERSI`, `E05_MANCALA`, `E06_MORRIS`, `E10_BACKGAMMON`, `E11_DOMINO`, `E12_DICE_BOX`, `E19_SHEDDING`, `E20_TRICK_CARD` | Turned wood/ivory checkers, biconvex Go stones, 3D flipping Reversi discs, carved Mancala pits, ivory dominoes, fanned card hands | `rotationY` disc-flip wave, seed-sowing arc animation, 3D dice cup shake & tumble |
| **Batch 3 (Logic & Words)** | `E07_HEX_DOTS`, `E14_NONOGRAM`, `E15_MINESWEEPER`, `E16_CAGE_MATH`, `E17_LOOP_BRIDGE`, `E21_CASINO_DICE`, `E22_WORD_GUESS`, `E23_CROSSWORD`, `E24_WORD_WEB`, `E25_CIPHER` | Editorial cream & OLED slate paper shaders, 3D flipping Word Guess tiles, glowing Word Web capsule trail, casino felt chip stacks | Continuous swipe-paint cells, long-press flag/pencil toggle, ascending pentatonic chime on word swipe |
| **Batch 4 (Arcade, Kids & ASMR)** | `E28_SLIDING`, `E30_STACK_PEG`, `E31_BRICK`, `E32_SNAKE`, `E34_REFLEX`, `E36_TANK_PARTY`, `E37_REACTION_2P`, `E38_KIDS_ART`, `E39_JIGSAW`, `E40_ASMR_SPRINT` | Varnished sliding wood blocks, isometric 3D stack tower, neon arena trails, storybook crayon/jigsaw textures, matte silicone & steel ASMR shaders | Magnetic `24.dp` jigsaw snap, `120Hz` 1:1 paddle tracking, ricochet laser aim, multi-stage haptic ticks |
