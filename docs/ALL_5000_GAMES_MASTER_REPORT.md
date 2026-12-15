# Top Offline Games — All 5,000 Games Master Verification Report

## Executive Summary
- **Total Games Verified:** `5,000 / 5,000` (`G0001` – `G5000`) — **100% PASS**
- **Handcrafted Flagships:** `100` (`G0001` – `G0100`)
- **Modular Core Engines:** `140` distinct engine pools inheriting 3-layer surface depth, spring gestures, `-6dB` ducked studio audio, and themed `StudioVictoryPopup` (`Next Level →`)
- **Instant 1-Tap Launch:** Verified `0` blocking pre-game drawers (`13671ms` total across all 5,000 launches, avg `2.734ms/game`)
- **Audio Defaults:** `musicEnabled = true`, `soundEnabled = true`, all **8 bundled `.wav` music stems** + **40 real foley WAVs** verified present and playable
- **Zero Developer Copy Leaks:** `0` matches for `#2826`, `2.5D_Tilt`, `3D_PBR`, `felt bet hud`, `2.5D_Felt`, `2.5D_Arena`, `2D_Paper` across all 5,000 titles, subtitles, and badges
- **Complete 5,000-Row CSV Export:** [`docs/all_5000_games_full_audit.csv`](all_5000_games_full_audit.csv) (`5,001` lines)

## 1. All 100 Handcrafted Flagships (`G0001` – `G0100`)
| Game ID | Title | Engine | Visual Surface | Key Features | Music Stem | Foley Kit | Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :---: |
| `G0001` | **Block Clear 8×8** | `LEGACY_BLOCK_CLEAR` | Frosted Candy Studio | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_candy_sparkle` | Glazed Crystal | PASS |
| `G0002` | **Sugar Pop Match-3** | `LEGACY_GEM_CRUSH` | Frosted Candy Studio | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_candy_sparkle` | Glazed Crystal | PASS |
| `G0003` | **Liquid Sort** | `LEGACY_LIQUID_SORT` | Kyoto Matte Clay | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_logic_lofi` | Glass & Liquid | PASS |
| `G0004` | **2048 Ceramic Slide** | `LEGACY_TILE_2048` | Frosted Candy Studio | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_logic_lofi` | Glazed Crystal | PASS |
| `G0005` | **Crown Queens** | `LEGACY_CROWN_QUEENS` | Charcoal Slate | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_logic_lofi` | Graphite Pencil | PASS |
| `G0006` | **Sun & Moon** | `LEGACY_SUN_MOON_BINARY` | Charcoal Slate | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_logic_lofi` | Graphite Pencil | PASS |
| `G0007` | **Path Zip** | `LEGACY_PATH_ZIP` | Charcoal Slate | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_logic_lofi` | Graphite Pencil | PASS |
| `G0008` | **Mini 6×6 Sudoku** | `LEGACY_MINI_SUDOKU_6X6` | Warm Cream Paper | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_logic_lofi` | Graphite Pencil | PASS |
| `G0009` | **Five-Letter Guess** | `LEGACY_FIVE_LETTER_GUESS` | Warm Cream Paper | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_word_cafe` | Graphite Pencil | PASS |
| `G0010` | **Word Links 4×4** | `LEGACY_WORD_LINKS_4X4` | Warm Cream Paper | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_word_cafe` | Graphite Pencil | PASS |
| `G0011` | **Grandmaster Chess** | `LEGACY_CHESS_BOT` | Mahogany Wood | Instant 1-Tap Launch, Single-Player AI, 2P Pass & Play, Smart Hint | `stem_royal_tabletop` | Carved Wood | PASS |
| `G0012` | **Checkers / Draughts** | `LEGACY_CHECKERS_BOT` | Walnut Parlor | Instant 1-Tap Launch, Single-Player AI, 2P Pass & Play, Smart Hint | `stem_royal_tabletop` | Carved Wood | PASS |
| `G0013` | **Reversi / Othello** | `LEGACY_REVERSI_BOT` | Walnut Parlor | Instant 1-Tap Launch, Single-Player AI, 2P Pass & Play, Smart Hint | `stem_royal_tabletop` | Polished Marble | PASS |
| `G0014` | **Four-in-a-Row** | `LEGACY_FOUR_IN_ROW_BOT` | Walnut Parlor | Instant 1-Tap Launch, Single-Player AI, 2P Pass & Play, Unlimited Levels | `stem_royal_tabletop` | Carved Wood | PASS |
| `G0015` | **Dots & Boxes** | `LEGACY_DOTS_AND_BOXES` | Walnut Parlor | Instant 1-Tap Launch, Single-Player AI, 2P Pass & Play, Unlimited Levels | `stem_royal_tabletop` | Carved Wood | PASS |
| `G0016` | **Mancala (Kalah)** | `LEGACY_MANCALA_KALAH` | Mahogany Wood | Instant 1-Tap Launch, Single-Player AI, Unlimited Levels, Score/Timer HUD | `stem_royal_tabletop` | Carved Wood | PASS |
| `G0017` | **Tic-Tac-Toe & 9×9** | `LEGACY_ULTIMATE_TTT` | Walnut Parlor | Instant 1-Tap Launch, Single-Player AI, 2P Pass & Play, Unlimited Levels | `stem_royal_tabletop` | Carved Wood | PASS |
| `G0018` | **Ludo Classic** | `LEGACY_LUDO_RACE` | Walnut Parlor | Instant 1-Tap Launch, Single-Player AI, 2P Pass & Play, Unlimited Levels | `stem_royal_tabletop` | Carved Wood | PASS |
| `G0019` | **Snakes & Ladders** | `LEGACY_SNAKES_LADDERS` | Walnut Parlor | Instant 1-Tap Launch, Single-Player AI, 2P Pass & Play, Unlimited Levels | `stem_royal_tabletop` | Carved Wood | PASS |
| `G0020` | **Naval Fleet Grid** | `LEGACY_NAVAL_GRID` | Walnut Parlor | Instant 1-Tap Launch, Single-Player AI, Unlimited Levels, Score/Timer HUD | `stem_royal_tabletop` | Carved Wood | PASS |
| `G0021` | **Backgammon** | `LEGACY_BACKGAMMON_CLASSIC` | Walnut Parlor | Instant 1-Tap Launch, Single-Player AI, Unlimited Levels, Score/Timer HUD | `stem_royal_tabletop` | Carved Wood | PASS |
| `G0022` | **Dominoes Draw** | `LEGACY_DOMINOES_DRAW` | Walnut Parlor | Instant 1-Tap Launch, Single-Player AI, Unlimited Levels, Score/Timer HUD | `stem_royal_tabletop` | Polished Marble | PASS |
| `G0023` | **Classic 9×9 Sudoku** | `LEGACY_SUDOKU_CLASSIC` | Warm Cream Paper | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_logic_lofi` | Graphite Pencil | PASS |
| `G0024` | **Nonogram (Picross)** | `LEGACY_NONOGRAM_PICROSS` | Charcoal Slate | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_logic_lofi` | Graphite Pencil | PASS |
| `G0025` | **Minesweeper** | `LEGACY_MINESWEEPER` | Charcoal Slate | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_logic_lofi` | Graphite Pencil | PASS |
| `G0026` | **Color Flow** | `LEGACY_COLOR_FLOW` | Charcoal Slate | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_logic_lofi` | Graphite Pencil | PASS |
| `G0027` | **Unblock Escape** | `LEGACY_UNBLOCK_ESCAPE` | Charcoal Slate | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_logic_lofi` | Graphite Pencil | PASS |
| `G0028` | **Kakuro Cross Sums** | `LEGACY_KAKURO_SUMS` | Warm Cream Paper | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_logic_lofi` | Graphite Pencil | PASS |
| `G0029` | **Slitherlink Loop** | `LEGACY_SLITHERLINK_LOOP` | Charcoal Slate | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_logic_lofi` | Graphite Pencil | PASS |
| `G0030` | **Sokoban Crates** | `LEGACY_SOKOBAN_CRATES` | Charcoal Slate | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_logic_lofi` | Graphite Pencil | PASS |
| `G0031` | **Polyomino Fit** | `LEGACY_TANGRAM_FIT` | Charcoal Slate | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_logic_lofi` | Graphite Pencil | PASS |
| `G0032` | **Lights Out** | `LEGACY_LIGHTS_OUT` | Charcoal Slate | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_logic_lofi` | Graphite Pencil | PASS |
| `G0033` | **Pipe Circuit** | `LEGACY_PIPE_ROTATE` | Charcoal Slate | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_logic_lofi` | Graphite Pencil | PASS |
| `G0034` | **15-Slide Puzzle** | `LEGACY_SLIDE_15` | Charcoal Slate | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_logic_lofi` | Graphite Pencil | PASS |
| `G0035` | **Mini 5×5 Crossword** | `LEGACY_MINI_CROSSWORD` | Warm Cream Paper | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_word_cafe` | Graphite Pencil | PASS |
| `G0036` | **Word Search** | `LEGACY_WORD_SEARCH` | Warm Cream Paper | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_word_cafe` | Graphite Pencil | PASS |
| `G0037` | **Letter Wheel** | `LEGACY_LETTER_WHEEL` | Warm Cream Paper | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_word_cafe` | Graphite Pencil | PASS |
| `G0038` | **Spelling Honeycomb** | `LEGACY_SPELLING_HIVE` | Warm Cream Paper | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_word_cafe` | Graphite Pencil | PASS |
| `G0039` | **Cryptogram Quotes** | `LEGACY_CRYPTOGRAM_QUOTES` | Warm Cream Paper | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_word_cafe` | Graphite Pencil | PASS |
| `G0040` | **Word Rescue** | `LEGACY_WORD_RESCUE` | Warm Cream Paper | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_word_cafe` | Graphite Pencil | PASS |
| `G0041` | **Impostor Word Party** | `LEGACY_IMPOSTOR_PARTY` | Warm Cream Paper | Instant 1-Tap Launch, 2P Pass & Play, Undo Move, Smart Hint | `stem_word_cafe` | Graphite Pencil | PASS |
| `G0042` | **Klondike Solitaire** | `LEGACY_KLONDIKE_SOLITAIRE` | Emerald Baize | Instant 1-Tap Launch, Undo Move, Unlimited Levels, Score/Timer HUD | `stem_casino_velvet` | Crisp Linen Card | PASS |
| `G0043` | **Spider Solitaire** | `LEGACY_SPIDER_SOLITAIRE` | Royal Navy Felt | Instant 1-Tap Launch, Undo Move, Unlimited Levels, Score/Timer HUD | `stem_casino_velvet` | Crisp Linen Card | PASS |
| `G0044` | **FreeCell** | `LEGACY_FREECELL_SOLITAIRE` | Emerald Baize | Instant 1-Tap Launch, Undo Move, Unlimited Levels, Score/Timer HUD | `stem_casino_velvet` | Crisp Linen Card | PASS |
| `G0045` | **TriPeaks Solitaire** | `LEGACY_TRIPEAKS_SOLITAIRE` | Emerald Baize | Instant 1-Tap Launch, Undo Move, Unlimited Levels, Score/Timer HUD | `stem_casino_velvet` | Crisp Linen Card | PASS |
| `G0046` | **Mahjong Tile Match** | `LEGACY_MAHJONG_PAIRS` | Emerald Baize | Instant 1-Tap Launch, Undo Move, Unlimited Levels, Score/Timer HUD | `stem_casino_velvet` | Polished Marble | PASS |
| `G0047` | **Yatzy 5-Dice** | `LEGACY_YATZY_DICE` | Burgundy Velvet | Instant 1-Tap Launch, Single-Player AI, Undo Move, Unlimited Levels | `stem_casino_velvet` | Carved Wood | PASS |
| `G0048` | **Brick Breaker Chain** | `LEGACY_BRICK_BREAKER` | Neon Cyber Glass | Instant 1-Tap Launch, Undo Move, Unlimited Levels, Score/Timer HUD | `stem_arcade_pulse` | Neon Synth | PASS |
| `G0049` | **Classic Snake** | `LEGACY_CLASSIC_SNAKE` | Neon Cyber Glass | Instant 1-Tap Launch, Undo Move, Unlimited Levels, Score/Timer HUD | `stem_arcade_pulse` | Neon Synth | PASS |
| `G0050` | **Stack Tower** | `LEGACY_STACK_TOWER` | Frosted Candy Studio | Instant 1-Tap Launch, Undo Move, Unlimited Levels, Score/Timer HUD | `stem_candy_sparkle` | Glazed Crystal | PASS |
| `G0051` | **Air Hockey 2P** | `LEGACY_AIR_HOCKEY_2P` | Neon Cyber Glass | Instant 1-Tap Launch, Single-Player AI, 2P Pass & Play, Unlimited Levels | `stem_arcade_pulse` | Neon Synth | PASS |
| `G0052` | **8-Ball Pocket Pool** | `LEGACY_POOL_8_BALL` | Emerald Baize | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_casino_velvet` | Polished Marble | PASS |
| `G0053` | **Pro Darts 301** | `LEGACY_PRO_DARTS` | Emerald Baize | Instant 1-Tap Launch, Single-Player AI, 2P Pass & Play, Unlimited Levels | `stem_casino_velvet` | Polished Marble | PASS |
| `G0054` | **Basketball Hoop Swipe** | `LEGACY_BASKETBALL_SWIPE` | Emerald Baize | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_arcade_pulse` | Polished Marble | PASS |
| `G0055` | **Fruit Blade Slice** | `LEGACY_FRUIT_SLICE` | Frosted Candy Studio | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_candy_sparkle` | Glazed Crystal | PASS |
| `G0056` | **Tank Battle 2P** | `LEGACY_TANK_BATTLE_2P` | Neon Cyber Glass | Instant 1-Tap Launch, Single-Player AI, 2P Pass & Play, Unlimited Levels | `stem_arcade_pulse` | Neon Synth | PASS |
| `G0057` | **Sumo Ring Duel** | `LEGACY_SUMO_RING_2P` | Walnut Parlor | Instant 1-Tap Launch, Single-Player AI, 2P Pass & Play, Unlimited Levels | `stem_arcade_pulse` | Neon Synth | PASS |
| `G0058` | **Penalty Kick Striker** | `LEGACY_PENALTY_KICK` | Emerald Baize | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_arcade_pulse` | Polished Marble | PASS |
| `G0059` | **Carrom Board Flick** | `LEGACY_CARROM_FLICK` | Walnut Parlor | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_casino_velvet` | Polished Marble | PASS |
| `G0060` | **Flappy Glide** | `LEGACY_FLAPPY_GLIDE` | Neon Cyber Glass | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_arcade_pulse` | Neon Synth | PASS |
| `G0061` | **2248 Number Link** | `LEGACY_LINK_2248` | Frosted Candy Studio | Instant 1-Tap Launch, Smart Hint, Unlimited Levels, Score/Timer HUD | `stem_candy_sparkle` | Glazed Crystal | PASS |
| `G0062` | **Mini Golf 9-Hole** | `LEGACY_MINI_GOLF_9` | Emerald Baize | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_arcade_pulse` | Polished Marble | PASS |
| `G0063` | **Infinite Bubble Wrap** | `LEGACY_BUBBLE_WRAP_ZEN` | Kyoto Matte Clay | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_zen_spa` | Glazed Crystal | PASS |
| `G0064` | **Bamboo Wind Chimes** | `LEGACY_BAMBOO_CHIMES_ZEN` | Kyoto Matte Clay | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_zen_spa` | Glazed Crystal | PASS |
| `G0065` | **Newton's Cradle** | `LEGACY_NEWTON_CRADLE_ZEN` | Kyoto Matte Clay | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_zen_spa` | Glazed Crystal | PASS |
| `G0066` | **Zen Sand Garden** | `LEGACY_ZEN_SAND_GARDEN` | Kyoto Matte Clay | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_zen_spa` | Glazed Crystal | PASS |
| `G0067` | **Fidget Switch Board** | `LEGACY_FIDGET_SWITCHES_ZEN` | Kyoto Matte Clay | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_zen_spa` | Glazed Crystal | PASS |
| `G0068` | **Domino Cascade** | `LEGACY_WOODEN_DOMINOES_ZEN` | Kyoto Matte Clay | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_zen_spa` | Glazed Crystal | PASS |
| `G0069` | **Glow Mandala Studio** | `LEGACY_GLOW_MANDALA_ZEN` | Kyoto Matte Clay | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_zen_spa` | Glazed Crystal | PASS |
| `G0070` | **Pond Ripple & Breath** | `LEGACY_PEBBLE_RIPPLE_ZEN` | Kyoto Matte Clay | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_zen_spa` | Glass & Liquid | PASS |
| `G0071` | **Color Match 4P Cards** | `COLOR_MATCH_CARDS` | Emerald Baize | Instant 1-Tap Launch, Single-Player AI, Undo Move, Unlimited Levels | `stem_casino_velvet` | Crisp Linen Card | PASS |
| `G0072` | **Gravity Fruit Merge** | `GRAVITY_FRUIT_MERGE` | Frosted Candy Studio | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_candy_sparkle` | Glazed Crystal | PASS |
| `G0073` | **Neon Cube Jump** | `CUBE_JUMP_DASH` | Neon Cyber Glass | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_arcade_pulse` | Neon Synth | PASS |
| `G0074` | **Sky Tower Stack 3D** | `SKY_TOWER_STACK` | Frosted Candy Studio | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_candy_sparkle` | Glazed Crystal | PASS |
| `G0075` | **Silicone Pop-It 3D** | `ASMR_POP_IT_3D` | Kyoto Matte Clay | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_zen_spa` | Glazed Crystal | PASS |
| `G0076` | **Newton's Cradle 3D** | `ASMR_NEWTON_CHIMES` | Kyoto Matte Clay | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_zen_spa` | Glazed Crystal | PASS |
| `G0077` | **Kinetic Sand Studio** | `ASMR_KINETIC_SAND` | Kyoto Matte Clay | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_zen_spa` | Glass & Liquid | PASS |
| `G0078` | **Kids Travel Coloring** | `KIDS_TAP_COLORING` | Storybook Canvas | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_brain_focus` | Carved Wood | PASS |
| `G0079` | **Kids Magnetic Jigsaw** | `KIDS_JIGSAW_SNAP` | Storybook Canvas | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_brain_focus` | Carved Wood | PASS |
| `G0080` | **Kids ABC & 123 Trace** | `KIDS_TRACING_PAD` | Storybook Canvas | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_brain_focus` | Carved Wood | PASS |
| `G0081` | **Tank Ricochet 2P** | `PARTY_TANK_RICOCHET` | Neon Cyber Glass | Instant 1-Tap Launch, 2P Pass & Play, Unlimited Levels, Score/Timer HUD | `stem_arcade_pulse` | Neon Synth | PASS |
| `G0082` | **Sumo Ring Clash 2P** | `PARTY_SUMO_RING` | Walnut Parlor | Instant 1-Tap Launch, 2P Pass & Play, Unlimited Levels, Score/Timer HUD | `stem_arcade_pulse` | Carved Wood | PASS |
| `G0083` | **Gomoku Five Stones** | `GOMOKU_BOARD` | Mahogany Wood | Instant 1-Tap Launch, Single-Player AI, 2P Pass & Play, Smart Hint | `stem_royal_tabletop` | Polished Marble | PASS |
| `G0084` | **Hex Bridge Strategy** | `HEX_TERRITORY` | Mahogany Wood | Instant 1-Tap Launch, Single-Player AI, 2P Pass & Play, Smart Hint | `stem_royal_tabletop` | Carved Wood | PASS |
| `G0085` | **Bastion Tower Defense** | `TOWER_DEFENSE` | Mahogany Wood | Instant 1-Tap Launch, Single-Player AI, Smart Hint, Unlimited Levels | `stem_royal_tabletop` | Carved Wood | PASS |
| `G0086` | **Farkle 10,000 Dice** | `DICE_STRATEGY` | Mahogany Wood | Instant 1-Tap Launch, Single-Player AI, Unlimited Levels, Score/Timer HUD | `stem_casino_velvet` | Carved Wood | PASS |
| `G0087` | **Laser Mirror Prism** | `LASER_OPTICS` | Neon Cyber Glass | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_arcade_pulse` | Neon Synth | PASS |
| `G0088` | **Glacier Ice Slide** | `ICE_SLIDE_MAZE` | Charcoal Slate | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_zen_spa` | Graphite Pencil | PASS |
| `G0089` | **Calcudoku Math Grid** | `GRID_DEDUCTION` | Charcoal Slate | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_logic_lofi` | Graphite Pencil | PASS |
| `G0090` | **Island Bridges (Hashi)** | `PATTERN_CONNECT` | Charcoal Slate | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_logic_lofi` | Graphite Pencil | PASS |
| `G0091` | **Word Swipe Grid** | `BOGGLE_SWIPE` | Warm Cream Paper | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_word_cafe` | Graphite Pencil | PASS |
| `G0092` | **Anagram Tile Sprint** | `ANAGRAM_SCRAMBLE` | Warm Cream Paper | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_word_cafe` | Graphite Pencil | PASS |
| `G0093` | **World Atlas Trivia** | `OFFLINE_TRIVIA` | Warm Cream Paper | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_word_cafe` | Graphite Pencil | PASS |
| `G0094` | **Club 21 Blackjack** | `BLACKJACK_CASINO` | Burgundy Velvet | Instant 1-Tap Launch, Single-Player AI, Undo Move, Unlimited Levels | `stem_casino_velvet` | Crisp Linen Card | PASS |
| `G0095` | **Mahjong 3D Triple** | `TILE_MATCH_3D` | Mahogany Wood | Instant 1-Tap Launch, Undo Move, Smart Hint, Unlimited Levels | `stem_zen_spa` | Polished Marble | PASS |
| `G0096` | **Bubble Cannon Pop** | `BUBBLE_CANNON` | Frosted Candy Studio | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_arcade_pulse` | Glazed Crystal | PASS |
| `G0097` | **Ballz Volley Bounce** | `BALLZ_BOUNCE` | Frosted Candy Studio | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_arcade_pulse` | Glazed Crystal | PASS |
| `G0098` | **Star Blaster Wing** | `STAR_BLASTER` | Neon Cyber Glass | Instant 1-Tap Launch, Unlimited Levels, Score/Timer HUD, 30-Day Trial / £9.99 Lifetime Gate | `stem_arcade_pulse` | Neon Synth | PASS |
| `G0099` | **Alley Strike Bowling** | `PHYSICS_LAUNCH` | Neon Cyber Glass | Instant 1-Tap Launch, 2P Pass & Play, Unlimited Levels, Score/Timer HUD | `stem_casino_velvet` | Carved Wood | PASS |
| `G0100` | **Stroop Brain & Math** | `COGNITIVE_GYM` | Charcoal Slate | Instant 1-Tap Launch, Smart Hint, Unlimited Levels, Score/Timer HUD | `stem_brain_focus` | Graphite Pencil | PASS |

## 2. Core Engine Inheritance Breakdown (`E01` – `E40` + Flagship Engines)
| Engine ID | Pillar | Variant Count | Visual Surface | Music Stem | Foley Kit | Win Popup & Next Level |
| :--- | :--- | ---: | :--- | :--- | :--- | :---: |
| `LEGACY_BLOCK_CLEAR` | Daily & Viral | 1 | Frosted Candy Studio | `stem_candy_sparkle` | Glazed Crystal | PASS |
| `LEGACY_GEM_CRUSH` | Daily & Viral | 1 | Frosted Candy Studio | `stem_candy_sparkle` | Glazed Crystal | PASS |
| `LEGACY_LIQUID_SORT` | Daily & Viral | 1 | Kyoto Matte Clay | `stem_logic_lofi` | Glass & Liquid | PASS |
| `LEGACY_TILE_2048` | Daily & Viral | 1 | Frosted Candy Studio | `stem_logic_lofi` | Glazed Crystal | PASS |
| `LEGACY_CROWN_QUEENS` | Daily & Viral | 1 | Charcoal Slate | `stem_logic_lofi` | Graphite Pencil | PASS |
| `LEGACY_SUN_MOON_BINARY` | Daily & Viral | 1 | Charcoal Slate | `stem_logic_lofi` | Graphite Pencil | PASS |
| `LEGACY_PATH_ZIP` | Daily & Viral | 1 | Charcoal Slate | `stem_logic_lofi` | Graphite Pencil | PASS |
| `LEGACY_MINI_SUDOKU_6X6` | Daily & Viral | 1 | Warm Cream Paper | `stem_logic_lofi` | Graphite Pencil | PASS |
| `LEGACY_FIVE_LETTER_GUESS` | Daily & Viral | 1 | Warm Cream Paper | `stem_word_cafe` | Graphite Pencil | PASS |
| `LEGACY_WORD_LINKS_4X4` | Daily & Viral | 1 | Warm Cream Paper | `stem_word_cafe` | Graphite Pencil | PASS |
| `LEGACY_CHESS_BOT` | Board & AI | 1 | Mahogany Wood | `stem_royal_tabletop` | Carved Wood | PASS |
| `LEGACY_CHECKERS_BOT` | Board & AI | 1 | Walnut Parlor | `stem_royal_tabletop` | Carved Wood | PASS |
| `LEGACY_REVERSI_BOT` | Board & AI | 1 | Walnut Parlor | `stem_royal_tabletop` | Polished Marble | PASS |
| `LEGACY_FOUR_IN_ROW_BOT` | Board & AI | 1 | Walnut Parlor | `stem_royal_tabletop` | Carved Wood | PASS |
| `LEGACY_DOTS_AND_BOXES` | Board & AI | 1 | Walnut Parlor | `stem_royal_tabletop` | Carved Wood | PASS |
| `LEGACY_MANCALA_KALAH` | Board & AI | 1 | Mahogany Wood | `stem_royal_tabletop` | Carved Wood | PASS |
| `LEGACY_ULTIMATE_TTT` | Board & AI | 1 | Walnut Parlor | `stem_royal_tabletop` | Carved Wood | PASS |
| `LEGACY_LUDO_RACE` | Board & AI | 1 | Walnut Parlor | `stem_royal_tabletop` | Carved Wood | PASS |
| `LEGACY_SNAKES_LADDERS` | Board & AI | 1 | Walnut Parlor | `stem_royal_tabletop` | Carved Wood | PASS |
| `LEGACY_NAVAL_GRID` | Board & AI | 1 | Walnut Parlor | `stem_royal_tabletop` | Carved Wood | PASS |
| `LEGACY_BACKGAMMON_CLASSIC` | Board & AI | 1 | Walnut Parlor | `stem_royal_tabletop` | Carved Wood | PASS |
| `LEGACY_DOMINOES_DRAW` | Board & AI | 1 | Walnut Parlor | `stem_royal_tabletop` | Polished Marble | PASS |
| `LEGACY_SUDOKU_CLASSIC` | Logic Grids | 1 | Warm Cream Paper | `stem_logic_lofi` | Graphite Pencil | PASS |
| `LEGACY_NONOGRAM_PICROSS` | Logic Grids | 1 | Charcoal Slate | `stem_logic_lofi` | Graphite Pencil | PASS |
| `LEGACY_MINESWEEPER` | Logic Grids | 1 | Charcoal Slate | `stem_logic_lofi` | Graphite Pencil | PASS |
| `LEGACY_COLOR_FLOW` | Logic Grids | 1 | Charcoal Slate | `stem_logic_lofi` | Graphite Pencil | PASS |
| `LEGACY_UNBLOCK_ESCAPE` | Logic Grids | 1 | Charcoal Slate | `stem_logic_lofi` | Graphite Pencil | PASS |
| `LEGACY_KAKURO_SUMS` | Logic Grids | 1 | Warm Cream Paper | `stem_logic_lofi` | Graphite Pencil | PASS |
| `LEGACY_SLITHERLINK_LOOP` | Logic Grids | 1 | Charcoal Slate | `stem_logic_lofi` | Graphite Pencil | PASS |
| `LEGACY_SOKOBAN_CRATES` | Logic Grids | 1 | Charcoal Slate | `stem_logic_lofi` | Graphite Pencil | PASS |
| `LEGACY_TANGRAM_FIT` | Logic Grids | 1 | Charcoal Slate | `stem_logic_lofi` | Graphite Pencil | PASS |
| `LEGACY_LIGHTS_OUT` | Logic Grids | 1 | Charcoal Slate | `stem_logic_lofi` | Graphite Pencil | PASS |
| `LEGACY_PIPE_ROTATE` | Logic Grids | 1 | Charcoal Slate | `stem_logic_lofi` | Graphite Pencil | PASS |
| `LEGACY_SLIDE_15` | Logic Grids | 1 | Charcoal Slate | `stem_logic_lofi` | Graphite Pencil | PASS |
| `LEGACY_MINI_CROSSWORD` | Word & Trivia | 1 | Warm Cream Paper | `stem_word_cafe` | Graphite Pencil | PASS |
| `LEGACY_WORD_SEARCH` | Word & Trivia | 1 | Warm Cream Paper | `stem_word_cafe` | Graphite Pencil | PASS |
| `LEGACY_LETTER_WHEEL` | Word & Trivia | 1 | Warm Cream Paper | `stem_word_cafe` | Graphite Pencil | PASS |
| `LEGACY_SPELLING_HIVE` | Word & Trivia | 1 | Warm Cream Paper | `stem_word_cafe` | Graphite Pencil | PASS |
| `LEGACY_CRYPTOGRAM_QUOTES` | Word & Trivia | 1 | Warm Cream Paper | `stem_word_cafe` | Graphite Pencil | PASS |
| `LEGACY_WORD_RESCUE` | Word & Trivia | 1 | Warm Cream Paper | `stem_word_cafe` | Graphite Pencil | PASS |
| `LEGACY_IMPOSTOR_PARTY` | Word & Trivia | 1 | Warm Cream Paper | `stem_word_cafe` | Graphite Pencil | PASS |
| `LEGACY_KLONDIKE_SOLITAIRE` | Cards & Mahjong | 1 | Emerald Baize | `stem_casino_velvet` | Crisp Linen Card | PASS |
| `LEGACY_SPIDER_SOLITAIRE` | Cards & Mahjong | 1 | Royal Navy Felt | `stem_casino_velvet` | Crisp Linen Card | PASS |
| `LEGACY_FREECELL_SOLITAIRE` | Cards & Mahjong | 1 | Emerald Baize | `stem_casino_velvet` | Crisp Linen Card | PASS |
| `LEGACY_TRIPEAKS_SOLITAIRE` | Cards & Mahjong | 1 | Emerald Baize | `stem_casino_velvet` | Crisp Linen Card | PASS |
| `LEGACY_MAHJONG_PAIRS` | Cards & Mahjong | 1 | Emerald Baize | `stem_casino_velvet` | Polished Marble | PASS |
| `LEGACY_YATZY_DICE` | Cards & Mahjong | 1 | Burgundy Velvet | `stem_casino_velvet` | Carved Wood | PASS |
| `LEGACY_BRICK_BREAKER` | Cards & Mahjong | 1 | Neon Cyber Glass | `stem_arcade_pulse` | Neon Synth | PASS |
| `LEGACY_CLASSIC_SNAKE` | Cards & Mahjong | 1 | Neon Cyber Glass | `stem_arcade_pulse` | Neon Synth | PASS |
| `LEGACY_STACK_TOWER` | Cards & Mahjong | 1 | Frosted Candy Studio | `stem_candy_sparkle` | Glazed Crystal | PASS |
| `LEGACY_AIR_HOCKEY_2P` | 2P & Sports | 1 | Neon Cyber Glass | `stem_arcade_pulse` | Neon Synth | PASS |
| `LEGACY_POOL_8_BALL` | 2P & Sports | 1 | Emerald Baize | `stem_casino_velvet` | Polished Marble | PASS |
| `LEGACY_PRO_DARTS` | 2P & Sports | 1 | Emerald Baize | `stem_casino_velvet` | Polished Marble | PASS |
| `LEGACY_BASKETBALL_SWIPE` | 2P & Sports | 1 | Emerald Baize | `stem_arcade_pulse` | Polished Marble | PASS |
| `LEGACY_FRUIT_SLICE` | 2P & Sports | 1 | Frosted Candy Studio | `stem_candy_sparkle` | Glazed Crystal | PASS |
| `LEGACY_TANK_BATTLE_2P` | 2P & Sports | 1 | Neon Cyber Glass | `stem_arcade_pulse` | Neon Synth | PASS |
| `LEGACY_SUMO_RING_2P` | 2P & Sports | 1 | Walnut Parlor | `stem_arcade_pulse` | Neon Synth | PASS |
| `LEGACY_PENALTY_KICK` | 2P & Sports | 1 | Emerald Baize | `stem_arcade_pulse` | Polished Marble | PASS |
| `LEGACY_CARROM_FLICK` | 2P & Sports | 1 | Walnut Parlor | `stem_casino_velvet` | Polished Marble | PASS |
| `LEGACY_FLAPPY_GLIDE` | 2P & Sports | 1 | Neon Cyber Glass | `stem_arcade_pulse` | Neon Synth | PASS |
| `LEGACY_LINK_2248` | 2P & Sports | 1 | Frosted Candy Studio | `stem_candy_sparkle` | Glazed Crystal | PASS |
| `LEGACY_MINI_GOLF_9` | 2P & Sports | 1 | Emerald Baize | `stem_arcade_pulse` | Polished Marble | PASS |
| `LEGACY_BUBBLE_WRAP_ZEN` | Zen & Music | 1 | Kyoto Matte Clay | `stem_zen_spa` | Glazed Crystal | PASS |
| `LEGACY_BAMBOO_CHIMES_ZEN` | Zen & Music | 1 | Kyoto Matte Clay | `stem_zen_spa` | Glazed Crystal | PASS |
| `LEGACY_NEWTON_CRADLE_ZEN` | Zen & Music | 1 | Kyoto Matte Clay | `stem_zen_spa` | Glazed Crystal | PASS |
| `LEGACY_ZEN_SAND_GARDEN` | Zen & Music | 1 | Kyoto Matte Clay | `stem_zen_spa` | Glazed Crystal | PASS |
| `LEGACY_FIDGET_SWITCHES_ZEN` | Zen & Music | 1 | Kyoto Matte Clay | `stem_zen_spa` | Glazed Crystal | PASS |
| `LEGACY_WOODEN_DOMINOES_ZEN` | Zen & Music | 1 | Kyoto Matte Clay | `stem_zen_spa` | Glazed Crystal | PASS |
| `LEGACY_GLOW_MANDALA_ZEN` | Zen & Music | 1 | Kyoto Matte Clay | `stem_zen_spa` | Glazed Crystal | PASS |
| `LEGACY_PEBBLE_RIPPLE_ZEN` | Zen & Music | 1 | Kyoto Matte Clay | `stem_zen_spa` | Glass & Liquid | PASS |
| `COLOR_MATCH_CARDS` | Cards & Mahjong | 1 | Emerald Baize | `stem_casino_velvet` | Crisp Linen Card | PASS |
| `GRAVITY_FRUIT_MERGE` | Daily & Viral | 1 | Frosted Candy Studio | `stem_candy_sparkle` | Glazed Crystal | PASS |
| `CUBE_JUMP_DASH` | Action Arcade | 1 | Neon Cyber Glass | `stem_arcade_pulse` | Neon Synth | PASS |
| `SKY_TOWER_STACK` | Daily & Viral | 1 | Frosted Candy Studio | `stem_candy_sparkle` | Glazed Crystal | PASS |
| `ASMR_POP_IT_3D` | Zen & Music | 1 | Kyoto Matte Clay | `stem_zen_spa` | Glazed Crystal | PASS |
| `ASMR_NEWTON_CHIMES` | Zen & Music | 1 | Kyoto Matte Clay | `stem_zen_spa` | Glazed Crystal | PASS |
| `ASMR_KINETIC_SAND` | Zen & Music | 1 | Kyoto Matte Clay | `stem_zen_spa` | Glass & Liquid | PASS |
| `KIDS_TAP_COLORING` | Zen & Music | 1 | Storybook Canvas | `stem_brain_focus` | Carved Wood | PASS |
| `KIDS_JIGSAW_SNAP` | Brain & Math | 1 | Storybook Canvas | `stem_brain_focus` | Carved Wood | PASS |
| `KIDS_TRACING_PAD` | Brain & Math | 1 | Storybook Canvas | `stem_brain_focus` | Carved Wood | PASS |
| `PARTY_TANK_RICOCHET` | 2P & Sports | 1 | Neon Cyber Glass | `stem_arcade_pulse` | Neon Synth | PASS |
| `PARTY_SUMO_RING` | 2P & Sports | 1 | Walnut Parlor | `stem_arcade_pulse` | Carved Wood | PASS |
| `GOMOKU_BOARD` | Board & AI | 1 | Mahogany Wood | `stem_royal_tabletop` | Polished Marble | PASS |
| `HEX_TERRITORY` | Board & AI | 1 | Mahogany Wood | `stem_royal_tabletop` | Carved Wood | PASS |
| `TOWER_DEFENSE` | Board & AI | 1 | Mahogany Wood | `stem_royal_tabletop` | Carved Wood | PASS |
| `DICE_STRATEGY` | Board & AI | 1 | Mahogany Wood | `stem_casino_velvet` | Carved Wood | PASS |
| `LASER_OPTICS` | Logic Grids | 1 | Neon Cyber Glass | `stem_arcade_pulse` | Neon Synth | PASS |
| `ICE_SLIDE_MAZE` | Logic Grids | 1 | Charcoal Slate | `stem_zen_spa` | Graphite Pencil | PASS |
| `GRID_DEDUCTION` | Logic Grids | 1 | Charcoal Slate | `stem_logic_lofi` | Graphite Pencil | PASS |
| `PATTERN_CONNECT` | Logic Grids | 1 | Charcoal Slate | `stem_logic_lofi` | Graphite Pencil | PASS |
| `BOGGLE_SWIPE` | Word & Trivia | 1 | Warm Cream Paper | `stem_word_cafe` | Graphite Pencil | PASS |
| `ANAGRAM_SCRAMBLE` | Word & Trivia | 1 | Warm Cream Paper | `stem_word_cafe` | Graphite Pencil | PASS |
| `OFFLINE_TRIVIA` | Word & Trivia | 1 | Warm Cream Paper | `stem_word_cafe` | Graphite Pencil | PASS |
| `BLACKJACK_CASINO` | Cards & Mahjong | 1 | Burgundy Velvet | `stem_casino_velvet` | Crisp Linen Card | PASS |
| `TILE_MATCH_3D` | Cards & Mahjong | 1 | Mahogany Wood | `stem_zen_spa` | Polished Marble | PASS |
| `BUBBLE_CANNON` | Action Arcade | 1 | Frosted Candy Studio | `stem_arcade_pulse` | Glazed Crystal | PASS |
| `BALLZ_BOUNCE` | Action Arcade | 1 | Frosted Candy Studio | `stem_arcade_pulse` | Glazed Crystal | PASS |
| `STAR_BLASTER` | Action Arcade | 1 | Neon Cyber Glass | `stem_arcade_pulse` | Neon Synth | PASS |
| `PHYSICS_LAUNCH` | 2P & Sports | 1 | Neon Cyber Glass | `stem_casino_velvet` | Carved Wood | PASS |
| `COGNITIVE_GYM` | Brain & Math | 1 | Charcoal Slate | `stem_brain_focus` | Graphite Pencil | PASS |
| `E01_CHESS` | World Strategy Boards | 108 | Mahogany Wood | `stem_royal_tabletop` | Carved Wood | PASS |
| `E02_DRAUGHTS` | World Strategy Boards | 88 | Walnut Parlor | `stem_royal_tabletop` | Carved Wood | PASS |
| `E03_GO_GOMOKU` | World Strategy Boards | 94 | Mahogany Wood | `stem_royal_tabletop` | Polished Marble | PASS |
| `E04_REVERSI` | World Strategy Boards | 84 | Walnut Parlor | `stem_royal_tabletop` | Polished Marble | PASS |
| `E05_MANCALA` | World Strategy Boards | 88 | Mahogany Wood | `stem_royal_tabletop` | Carved Wood | PASS |
| `E06_MORRIS` | World Strategy Boards | 88 | Mahogany Wood | `stem_royal_tabletop` | Carved Wood | PASS |
| `E07_HEX_DOTS` | World Strategy Boards | 90 | Mahogany Wood | `stem_logic_lofi` | Carved Wood | PASS |
| `E08_LUDO` | Global Dice & Race | 92 | Walnut Parlor | `stem_royal_tabletop` | Carved Wood | PASS |
| `E09_CARROM` | Global Dice & Race | 92 | Walnut Parlor | `stem_casino_velvet` | Polished Marble | PASS |
| `E10_BACKGAMMON` | Global Dice & Race | 88 | Mahogany Wood | `stem_casino_velvet` | Carved Wood | PASS |
| `E11_DOMINO` | Global Dice & Race | 88 | Mahogany Wood | `stem_casino_velvet` | Polished Marble | PASS |
| `E12_DICE_BOX` | Global Dice & Race | 80 | Mahogany Wood | `stem_casino_velvet` | Carved Wood | PASS |
| `E13_SUDOKU` | Grid Logic Vault | 235 | Charcoal Slate | `stem_logic_lofi` | Graphite Pencil | PASS |
| `E14_NONOGRAM` | Grid Logic Vault | 215 | Charcoal Slate | `stem_logic_lofi` | Graphite Pencil | PASS |
| `E15_MINESWEEPER` | Grid Logic Vault | 205 | Charcoal Slate | `stem_logic_lofi` | Graphite Pencil | PASS |
| `E16_CAGE_MATH` | Grid Logic Vault | 215 | Charcoal Slate | `stem_logic_lofi` | Graphite Pencil | PASS |
| `E17_LOOP_BRIDGE` | Grid Logic Vault | 210 | Charcoal Slate | `stem_logic_lofi` | Graphite Pencil | PASS |
| `E18_SOLITAIRE` | Card & Casino Lounge | 205 | Emerald Baize | `stem_casino_velvet` | Crisp Linen Card | PASS |
| `E19_SHEDDING` | Card & Casino Lounge | 180 | Emerald Baize | `stem_casino_velvet` | Crisp Linen Card | PASS |
| `E20_TRICK_CARD` | Card & Casino Lounge | 175 | Burgundy Velvet | `stem_casino_velvet` | Crisp Linen Card | PASS |
| `E21_CASINO_DICE` | Card & Casino Lounge | 180 | Mahogany Wood | `stem_casino_velvet` | Carved Wood | PASS |
| `E22_WORD_GUESS` | Word & Cipher Club | 150 | Warm Cream Paper | `stem_word_cafe` | Graphite Pencil | PASS |
| `E23_CROSSWORD` | Word & Cipher Club | 145 | Warm Cream Paper | `stem_word_cafe` | Graphite Pencil | PASS |
| `E24_WORD_WEB` | Word & Cipher Club | 150 | Warm Cream Paper | `stem_word_cafe` | Graphite Pencil | PASS |
| `E25_CIPHER` | Word & Cipher Club | 140 | Warm Cream Paper | `stem_word_cafe` | Graphite Pencil | PASS |
| `E26_LIQUID_SORT` | Fluid, Merge & Spatial | 115 | Kyoto Matte Clay | `stem_logic_lofi` | Glass & Liquid | PASS |
| `E27_TILE_MERGE` | Fluid, Merge & Spatial | 115 | Frosted Candy Studio | `stem_candy_sparkle` | Glazed Crystal | PASS |
| `E28_SLIDING` | Fluid, Merge & Spatial | 105 | Charcoal Slate | `stem_zen_spa` | Graphite Pencil | PASS |
| `E29_POLYOMINO` | Fluid, Merge & Spatial | 105 | Mahogany Wood | `stem_logic_lofi` | Polished Marble | PASS |
| `E30_STACK_PEG` | Fluid, Merge & Spatial | 95 | Frosted Candy Studio | `stem_candy_sparkle` | Glazed Crystal | PASS |
| `E31_BRICK` | Reflex & Arcade | 98 | Neon Cyber Glass | `stem_arcade_pulse` | Neon Synth | PASS |
| `E32_SNAKE` | Reflex & Arcade | 98 | Neon Cyber Glass | `stem_arcade_pulse` | Neon Synth | PASS |
| `E33_BUBBLE` | Reflex & Arcade | 98 | Frosted Candy Studio | `stem_candy_sparkle` | Glazed Crystal | PASS |
| `E34_REFLEX` | Reflex & Arcade | 96 | Neon Cyber Glass | `stem_arcade_pulse` | Neon Synth | PASS |
| `E35_AIR_HOCKEY` | 2-4P Party Arena | 82 | Neon Cyber Glass | `stem_arcade_pulse` | Neon Synth | PASS |
| `E36_TANK_PARTY` | 2-4P Party Arena | 83 | Neon Cyber Glass | `stem_arcade_pulse` | Neon Synth | PASS |
| `E37_REACTION_2P` | 2-4P Party Arena | 80 | Walnut Parlor | `stem_arcade_pulse` | Carved Wood | PASS |
| `E38_KIDS_ART` | Kids & Family Box | 73 | Storybook Canvas | `stem_brain_focus` | Carved Wood | PASS |
| `E39_JIGSAW` | Kids & Family Box | 72 | Storybook Canvas | `stem_brain_focus` | Carved Wood | PASS |
| `E40_ASMR_SPRINT` | ASMR & Daily Sprints | 100 | Kyoto Matte Clay | `stem_zen_spa` | Glazed Crystal | PASS |
