# Top Offline Games — Competitor UI & Game-Feel Benchmark Spec

Benchmarked against top-grossing standalone mobile titles across all 10 Global Pillars (**Chess.com**, **Ludo King**, **Plato**, **NYT Games**, **Two Dots**, **Offline Games - No Wifi**, and **Monument Valley**). Every screen and all 40 core engines in `top-offline-games` must conform to this standard.

---

## 1. Unified "Console-in-Your-Pocket" Design Tokens

| Token | Value | Usage |
| :--- | :--- | :--- |
| **Studio Obsidian Background** | `#0B0E14` | Primary OLED dark studio backdrop (zero eye fatigue on flights & night commutes) |
| **Elevated Studio Card** | `#151B26` | Home Hub cards, Hero Continue Banner, Game Launch Drawer, Victory Modal |
| **Card Hairline Border** | `#263248` (`alpha 0.65`) | Subtle crisp depth separation without heavy gray utility dividers |
| **Warm Studio Gold Accent** | `#F5B041` | Primary PLAY CTA, 3-Star Victory Burst, Active Selection Rings, Recent Badges |
| **Minimum Touch Target** | `≥ 48dp` (`≥ 56dp` Kids) | All interactive HUD pills, keyboard keys, difficulty chips, and replay buttons |
| **Contrast Ratio** | `≥ 7:1` primary, `≥ 4.5:1` secondary | WCAG AAA legibility at both `1.0×` and `1.5×` accessibility font scaling |

---

## 2. Viewport Fill & Spatial Hierarchy Rules (`393×852` Mobile & `1280×800` Desktop)

1. **Edge-to-Edge Playfield (`78%–88%` Viewport Height):**
   - Active board, felt table, or arcade arena must dominate the screen with zero banner ads, zero cramped double toolbars, and zero walls of prose.
   - Floating translucent top HUD pill capped at `≤ 56dp` height (`Back`, `Game Title + World Badge`, `Rules ?`, `Music`).
2. **4-Layer Multi-Shaded Piece & Board Standard:**
   - **Layer A — Ambient Drop Shadow:** Soft offset shadow beneath every piece, card, puck, and tile (`alpha 0.28–0.38`).
   - **Layer B — Beveled Body Gradient:** Directional linear or radial gradient (never flat solid `#RRGGBB` squares).
   - **Layer C — Specular Top-Left Highlight:** Crisp inner rim reflection (`Color.White.copy(alpha = 0.30–0.55)`) creating tactile 3D glass/wood/acrylic feel.
   - **Layer D — Luminous Active Selection / Affordance Ring:** High-contrast `#F5B041` gold ring + `12dp` spring lift (`dampingRatio = 0.65f`) + legal-move indicator dots.

---

## 3. Four Signature Shell Screens

1. **Home Hub (Studio Arcade Shelf):**
   - Hero **"Continue Playing"** card at top with 3D illustrated box art, current level, streak pill, and 1-tap `PLAY NOW` gold button.
   - Instant fuzzy search pill + scrollable mood/category filters (`All 5000`, `Quick 2-Min`, `2P Pass & Play`, `Zen & Music`, `Kids Safe`, `Brainteasers`, `Favorites`).
   - 3D-shaded custom poster artwork on every game card (`GameCardArtwork`).
2. **3-Second Game Launch Drawer (Bottom Sheet):**
   - `~65%` height modal showing a live 2.5D/3D game preview banner, 3 visual icon-bullet rules, tactile **Difficulty Selector** (`Chill / Standard / Master`), and an animated warm-gold **`▶ PLAY`** CTA.
3. **Active Gameplay Stage (120fps `GameFeelSurfaceStage`):**
   - Automatic `GameFeelDNA` surface shader (`WOOD_MAHOGANY`, `CASINO_FELT_EMERALD`, `NEON_GLASS`, `PAPER_CREAM`, `CLAY_MATTE`, `CANDY_FROST`, `STORYBOOK_PAPER`), 120fps pooled particle bursts, micro-drama tension glow, and 3-track procedural audio.
4. **Victory & Instant-Replay Celebration Modal:**
   - Dimmed backdrop over finished board + genre-tailored 120fps win animation (`52-Card Waterfall Cascade`, `Champion Crown Drop`, `Neon Shockwave Burst`, `Sequential Tile Wave`, `Golden Confetti`).
   - Animated **3-Star Gold Rating (`★ ★ ★`)**, Level-Up / Score / Personal Best summary, and two thumb-friendly `≥48dp` buttons: **`Play Again`** and **`Next Game →`**.

---

## 4. Ten-Pillar Flagship Engine Benchmark Matrix

| Pillar | Benchmark Reference | Flagship Engine | Target Surface & Signature Visuals |
| :--- | :--- | :--- | :--- |
| 1. World Strategy Boards | Chess.com | `E01_CHESS` | Mahogany frame + algebraic `a–h / 1–8` coords + weighted `12dp` spring-lifted pieces |
| 2. Global Dice & Race | Ludo King / Plato | `E08_LUDO`, `E09_CARROM` | True 3-face 3D tumbling cube die; maple Carrom striker board + corner pockets |
| 3. Grid Logic Vault | NYT Games | `E13_SUDOKU` | Warm editorial paper + bold 3×3 cages + active row/col/box cross-highlight + sculpted numpad |
| 4. Card & Casino Lounge | Solitaire MobilityWare | `E18_SOLITAIRE` | Woven emerald baize + gilded rail + elevated card shadows + 52-card waterfall win |
| 5. Word & Cipher Club | NYT Wordle / Spelling Bee | `E22_WORD_GUESS` | Beveled 3D flip tiles + elevated tactile QWERTY keys + ascending pentatonic swipe chimes |
| 6. Fluid & Spatial | Water Sort / Two Dots | `E26_LIQUID_SORT` | Curved glass U-bottom flasks + clipped `agslLiquidWave` caustic shimmer + alchemist rack shelf |
| 7. Reflex & Arcade | Brick Breaker / Geometry Dash | `E31_BRICK`, `E34_REFLEX` | Synthwave cyber skyline + laser trails + 45ms hit-stop + radial shockwave bursts |
| 8. 2–4P Party Arena | Plato / 2 3 4 Player | `E35_AIR_HOCKEY` | Glowing dual cyan/magenta neon rails + puck light trail + sculpted 3D mallets + Champion Crown Drop |
| 9. Kids Travel Box | Sago Mini / Pok Pok | `E38_KIDS_ART` | Bright warm storybook easel + lifted 3D wax crayons + ruled primary tracing tablet (`≥56dp` targets) |
| 10. ASMR & Sprints | Antistress | `E40_ASMR_SPRINT` | Sculpted 3D rainbow silicone Pop-It tray + golden kinetic sand waves + Kyoto clay ripples |
