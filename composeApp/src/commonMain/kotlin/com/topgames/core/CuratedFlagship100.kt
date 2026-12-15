package com.topgames.core

/**
 * 30 Zero-Filler, Genuinely Distinct Standalone Engine Hits (#71–#100) pairing with
 * the 70 Handcrafted Flagships (#1–#70) to form a laser-curated, 100%-distinct,
 * Play-Store & App-Store compliant collection of EXACTLY 100 Offline Games —
 * ZERO reskins, ZERO filler duplicates, UNLIMITED procedural levels in every game!
 */
object CuratedFlagship100 {

    fun buildDistinct30(startNum: Int): List<VaultGame> {
        var n = startNum
        return listOf(
            // #71–#74: Viral Chart-Toppers
            VaultGame(
                id = "color_match_4p_classic", number = n++, title = "Color Match 4P Cards",
                subtitle = "4-player shedding card table vs 3 smart bots with Skip, Reverse, +2 & Wild +4",
                category = GameCategory.CARDS_ARCADE, accentHex = 0xFFEF4444, badge = "VIRAL",
                musicProfile = GameMusicProfile.CASINO_VELVET, artworkKind = GameArtworkKind.SOLITAIRE_FAN,
                engineFamily = EngineFamily.COLOR_MATCH_CARDS, supportsThinkingBot = true, isQuick2Min = true, isKidsSafe = true,
                howToPlay = listOf(
                    "Tap any glowing card in your fan that matches the center card's color or rank.",
                    "Drop Skip, Reverse, +2, or Holographic Wild +4 cards to empty your hand before the 3 Bots!"
                )
            ),
            VaultGame(
                id = "gravity_fruit_mix", number = n++, title = "Gravity Fruit Merge",
                subtitle = "Real 2D rolling orchard physics — drop & fuse fruits up to Giant Watermelon",
                category = GameCategory.DAILY_VIRAL, accentHex = 0xFF22C55E, badge = "VIRAL",
                musicProfile = GameMusicProfile.CANDY_SPARKLE, artworkKind = GameArtworkKind.BUBBLE_CANNON,
                engineFamily = EngineFamily.GRAVITY_FRUIT_MERGE, isQuick2Min = true, isKidsSafe = true,
                howToPlay = listOf(
                    "Drag horizontally across the glass jar to position your poised fruit along the dotted aim line.",
                    "Release to drop — identical fruits fuse into the next tier all the way to Giant Watermelon!"
                )
            ),
            VaultGame(
                id = "neon_cube_jump", number = n++, title = "Neon Cube Jump",
                subtitle = "One-tap 60/120fps rotating synthwave cube vaulting laser spikes & neon ledges",
                category = GameCategory.ACTION_ARCADE, accentHex = 0xFF38BDF8, badge = "HIT",
                musicProfile = GameMusicProfile.ARCADE_PULSE, artworkKind = GameArtworkKind.LANE_RUNNER,
                engineFamily = EngineFamily.CUBE_JUMP_DASH, isQuick2Min = true, isKidsSafe = true,
                howToPlay = listOf(
                    "Tap anywhere on the synthwave skyline to leap cleanly over glowing crimson spikes.",
                    "Chain rhythmic jumps across endless faster neon sectors!"
                )
            ),
            VaultGame(
                id = "sky_tower_stack", number = n++, title = "Sky Tower Stack 3D",
                subtitle = "Isometric 3D oscillating slab slicer with golden perfect-drop halo combos",
                category = GameCategory.DAILY_VIRAL, accentHex = 0xFFA855F7, badge = "3D HIT",
                musicProfile = GameMusicProfile.CANDY_SPARKLE, artworkKind = GameArtworkKind.BRICK_PADDLE,
                engineFamily = EngineFamily.SKY_TOWER_STACK, isQuick2Min = true, isKidsSafe = true,
                howToPlay = listOf(
                    "Tap the exact instant the gliding 3D slab aligns over your skyscraper.",
                    "Overhang gets sliced off — nail Perfect Drops for golden halos and widening streaks!"
                )
            ),

            // #75–#77: Tactile ASMR 3D Toys
            VaultGame(
                id = "silicone_pop_it_3d", number = n++, title = "Silicone Pop-It 3D",
                subtitle = "Sculpted 3D rainbow silicone tray with ±6% pitch-varied ASMR pops & haptics",
                category = GameCategory.ANTISTRESS_ZEN, accentHex = 0xFFEC4899, badge = "ASMR",
                musicProfile = GameMusicProfile.ZEN_SPA, artworkKind = GameArtworkKind.FIREWORKS_ZEN,
                engineFamily = EngineFamily.ASMR_POP_IT_3D, isQuick2Min = true, isKidsSafe = true,
                howToPlay = listOf(
                    "Tap every raised 3D silicone dome for crisp pitch-varied pops and tactile ticks.",
                    "Flip the rainbow tray anytime — zero timers, zero ads, pure relaxation."
                )
            ),
            VaultGame(
                id = "newton_cradle_3d", number = n++, title = "Newton's Cradle 3D",
                subtitle = "Real elastic-momentum steel pendulum spheres with harmonic pentatonic chimes",
                category = GameCategory.ANTISTRESS_ZEN, accentHex = 0xFF14B8A6, badge = "3D ZEN",
                musicProfile = GameMusicProfile.ZEN_SPA, artworkKind = GameArtworkKind.PIANO_KEYS,
                engineFamily = EngineFamily.ASMR_NEWTON_CHIMES, isQuick2Min = true, isKidsSafe = true,
                howToPlay = listOf(
                    "Tap either side or use Swing buttons to launch polished chrome spheres.",
                    "Watch real momentum transfer across the pendulum with soothing chimes."
                )
            ),
            VaultGame(
                id = "kinetic_sand_studio", number = n++, title = "Kinetic Sand Studio",
                subtitle = "AGSL liquid-wave finger sculpting sandbox with luminous Zen rake grooves",
                category = GameCategory.ANTISTRESS_ZEN, accentHex = 0xFF06B6D4, badge = "SHADER",
                musicProfile = GameMusicProfile.ZEN_SPA, artworkKind = GameArtworkKind.PIXEL_CANVAS,
                engineFamily = EngineFamily.ASMR_KINETIC_SAND, isQuick2Min = true, isKidsSafe = true,
                howToPlay = listOf(
                    "Drag smoothly across the sand canvas to carve glowing tactile grooves.",
                    "Tap Smooth Sand Canvas anytime for a serene pouring reset."
                )
            ),

            // #78–#80: Kids Safe Flight Travel Box
            VaultGame(
                id = "kids_travel_coloring", number = n++, title = "Kids Travel Coloring",
                subtitle = "Storybook wooden easel & 3D wax crayons — 100% ad-free flight coloring book",
                category = GameCategory.ANTISTRESS_ZEN, accentHex = 0xFFFACC15, badge = "KIDS",
                musicProfile = GameMusicProfile.BRAIN_FOCUS, artworkKind = GameArtworkKind.PIXEL_CANVAS,
                engineFamily = EngineFamily.KIDS_TAP_COLORING, isQuick2Min = true, isKidsSafe = true,
                howToPlay = listOf(
                    "Pick any lifted 3D wax crayon below and tap the sky, sun, plane, or hills!",
                    "Zero pop-ups, zero external links, and zero internet needed."
                )
            ),
            VaultGame(
                id = "kids_magnetic_jigsaw", number = n++, title = "Kids Magnetic Jigsaw",
                subtitle = "Tactile 1.08× lift-drag jigsaw pieces with easeOutBack magnetic snap",
                category = GameCategory.BRAIN_MEMORY, accentHex = 0xFF38BDF8, badge = "KIDS",
                musicProfile = GameMusicProfile.BRAIN_FOCUS, artworkKind = GameArtworkKind.PIXEL_CANVAS,
                engineFamily = EngineFamily.KIDS_JIGSAW_SNAP, isQuick2Min = true, isKidsSafe = true,
                howToPlay = listOf(
                    "Drag or tap colorful picture tiles to snap them magnetically into place.",
                    "Complete all 9 tiles to hear an ascending celebration chime!"
                )
            ),
            VaultGame(
                id = "kids_abc_123_trace", number = n++, title = "Kids ABC & 123 Trace",
                subtitle = "Glowing guided letter, number & starlight tracing pad for young travelers",
                category = GameCategory.BRAIN_MEMORY, accentHex = 0xFFA855F7, badge = "KIDS",
                musicProfile = GameMusicProfile.BRAIN_FOCUS, artworkKind = GameArtworkKind.WORD_WHEEL,
                engineFamily = EngineFamily.KIDS_TRACING_PAD, isQuick2Min = true, isKidsSafe = true,
                howToPlay = listOf(
                    "Trace your finger along the big glowing guide to fill it with neon starlight!",
                    "Tap Next Letter for endless calm tracing practice."
                )
            ),

            // #81–#82: 120fps 2P Same-Screen Party Arenas
            VaultGame(
                id = "tank_ricochet_2p", number = n++, title = "Tank Ricochet 2P",
                subtitle = "Cyber-neon 2P armored tank arena with bouncing plasma shells & 40ms hit-stop",
                category = GameCategory.PARTY_PHYSICS, accentHex = 0xFF38BDF8, badge = "2P 120FPS",
                musicProfile = GameMusicProfile.ARCADE_PULSE, artworkKind = GameArtworkKind.SPLIT_ARENA_2P,
                engineFamily = EngineFamily.PARTY_TANK_RICOCHET, isTwoPlayer = true, isQuick2Min = true,
                howToPlay = listOf(
                    "Time your rotating armored cannon and tap Fire to bank shells off neon walls.",
                    "First tank to score 3 direct hits triggers victory confetti!"
                )
            ),
            VaultGame(
                id = "sumo_ring_clash_2p", number = n++, title = "Sumo Ring Clash 2P",
                subtitle = "Floodlit 2.5D Dohyo wooden ring — clash with 120fps knockback & hit-stop",
                category = GameCategory.PARTY_PHYSICS, accentHex = 0xFFF59E0B, badge = "2P 120FPS",
                musicProfile = GameMusicProfile.ARCADE_PULSE, artworkKind = GameArtworkKind.SPLIT_ARENA_2P,
                engineFamily = EngineFamily.PARTY_SUMO_RING, isTwoPlayer = true, isQuick2Min = true, isKidsSafe = true,
                howToPlay = listOf(
                    "Tap rapidly to drive your 3D wrestler forward across the Dohyo ring.",
                    "Push your rival outside the red ring border 3 times to win!"
                )
            ),

            // #83–#100: Distinct Core Engine Classics (18 unique mechanics — zero overlap!)
            VaultGame(
                id = "gomoku_five_stones", number = n++, title = "Gomoku Five Stones",
                subtitle = "Classic five-in-a-row mahogany board duel against offline Thinking AI",
                category = GameCategory.BOARD_BOT, accentHex = 0xFFD97706, badge = "AI BOT",
                musicProfile = GameMusicProfile.ROYAL_TABLETOP, artworkKind = GameArtworkKind.GOMOKU_STONES,
                engineFamily = EngineFamily.GOMOKU_BOARD, supportsThinkingBot = true, isTwoPlayer = true, isBrainteaser = true,
                howToPlay = listOf(
                    "Tap board intersections to place stones and form 5 in a row.",
                    "Block the offline AI while building forked double-threats!"
                )
            ),
            VaultGame(
                id = "hex_bridge_strategy", number = n++, title = "Hex Bridge Strategy",
                subtitle = "Connect opposite borders on a hexagonal territory grid vs Thinking AI",
                category = GameCategory.BOARD_BOT, accentHex = 0xFF0EA5E9, badge = "AI BOT",
                musicProfile = GameMusicProfile.ROYAL_TABLETOP, artworkKind = GameArtworkKind.HEX_TERRITORY,
                engineFamily = EngineFamily.HEX_TERRITORY, supportsThinkingBot = true, isTwoPlayer = true, isBrainteaser = true,
                howToPlay = listOf(
                    "Claim hexagonal cells to link your two colored borders into one unbroken bridge.",
                    "No draws are ever possible — pure strategic territory control!"
                )
            ),
            VaultGame(
                id = "bastion_tower_defense", number = n++, title = "Bastion Tower Defense",
                subtitle = "Build & upgrade tactical turrets to hold off endless offline waves",
                category = GameCategory.BOARD_BOT, accentHex = 0xFF10B981, badge = "STRATEGY",
                musicProfile = GameMusicProfile.ROYAL_TABLETOP, artworkKind = GameArtworkKind.TOWER_DEFENSE,
                engineFamily = EngineFamily.TOWER_DEFENSE, isBrainteaser = true,
                howToPlay = listOf(
                    "Tap strategic pads along the path to deploy laser & cannon defense towers.",
                    "Earn gold from each wave to upgrade firepower across unlimited stages."
                )
            ),
            VaultGame(
                id = "farkle_10k_dice", number = n++, title = "Farkle 10,000 Dice",
                subtitle = "Push-your-luck 3D tumbling ivory dice lounge with wooden rattle foley",
                category = GameCategory.BOARD_BOT, accentHex = 0xFFEAB308, badge = "3D DICE",
                musicProfile = GameMusicProfile.CASINO_VELVET, artworkKind = GameArtworkKind.DICE_PAIR,
                engineFamily = EngineFamily.DICE_STRATEGY, isQuick2Min = true, isKidsSafe = true,
                howToPlay = listOf(
                    "Tap Toss 3D Dice to roll five perspective ivory cubes for scoring 1s, 5s & triples.",
                    "Bank your pot early or risk another roll before hitting a Bust!"
                )
            ),
            VaultGame(
                id = "laser_mirror_prism", number = n++, title = "Laser Mirror Prism",
                subtitle = "Rotate angled optical mirrors to guide neon beams into target crystals",
                category = GameCategory.LOGIC_GRID, accentHex = 0xFF38BDF8, badge = "OPTICS",
                musicProfile = GameMusicProfile.ARCADE_PULSE, artworkKind = GameArtworkKind.LASER_MIRROR,
                engineFamily = EngineFamily.LASER_OPTICS, isBrainteaser = true,
                howToPlay = listOf(
                    "Tap any mirror tile to rotate it 45 degrees and redirect the live neon laser.",
                    "Illuminate every crystal receiver to advance through infinite optical puzzles."
                )
            ),
            VaultGame(
                id = "glacier_ice_slide", number = n++, title = "Glacier Ice Slide",
                subtitle = "Swipe to glide across frictionless arctic ice until hitting stone pillars",
                category = GameCategory.LOGIC_GRID, accentHex = 0xFF06B6D4, badge = "LOGIC",
                musicProfile = GameMusicProfile.ZEN_SPA, artworkKind = GameArtworkKind.ICE_SLIDE,
                engineFamily = EngineFamily.ICE_SLIDE_MAZE, isQuick2Min = true, isBrainteaser = true,
                howToPlay = listOf(
                    "Swipe up, down, left, or right — you keep sliding until hitting a stone bumper.",
                    "Plan bank paths to stop directly on the glowing golden exit!"
                )
            ),
            VaultGame(
                id = "calcudoku_math_grid", number = n++, title = "Calcudoku Math Grid",
                subtitle = "Arithmetic cage deduction puzzles combining Sudoku & mental math",
                category = GameCategory.LOGIC_GRID, accentHex = 0xFF6366F1, badge = "BRAIN",
                musicProfile = GameMusicProfile.LOGIC_LOFI, artworkKind = GameArtworkKind.LOGIC_NUMBERS,
                engineFamily = EngineFamily.GRID_DEDUCTION, isBrainteaser = true,
                howToPlay = listOf(
                    "Fill each row and column with unique digits satisfying every cage sum.",
                    "Tap cells to cycle numbers with instant offline validation."
                )
            ),
            VaultGame(
                id = "island_bridges_hashi", number = n++, title = "Island Bridges (Hashi)",
                subtitle = "Link numbered islands into one unified network without crossing bridges",
                category = GameCategory.LOGIC_GRID, accentHex = 0xFF14B8A6, badge = "ZEN LOGIC",
                musicProfile = GameMusicProfile.LOGIC_LOFI, artworkKind = GameArtworkKind.NODE_BRIDGES,
                engineFamily = EngineFamily.PATTERN_CONNECT, isBrainteaser = true,
                howToPlay = listOf(
                    "Tap or drag between islands to build single or double bridges matching each number.",
                    "Ensure every island connects into a single network to advance."
                )
            ),
            VaultGame(
                id = "word_swipe_grid", number = n++, title = "Word Swipe Grid",
                subtitle = "Glide across adjacent 4×4 letter tiles to harvest hidden dictionary words",
                category = GameCategory.WORD_CIPHER, accentHex = 0xFF10B981, badge = "WORDS",
                musicProfile = GameMusicProfile.WORD_CAFE, artworkKind = GameArtworkKind.WORD_WHEEL,
                engineFamily = EngineFamily.BOGGLE_SWIPE, isQuick2Min = true, isBrainteaser = true,
                howToPlay = listOf(
                    "Drag smoothly across neighboring letters to form valid English words.",
                    "Longer words award higher combo scores across endless offline grids."
                )
            ),
            VaultGame(
                id = "anagram_tile_sprint", number = n++, title = "Anagram Tile Sprint",
                subtitle = "Unscramble tactile ceramic letter tiles against rising daily streaks",
                category = GameCategory.WORD_CIPHER, accentHex = 0xFFF59E0B, badge = "LEXICON",
                musicProfile = GameMusicProfile.WORD_CAFE, artworkKind = GameArtworkKind.ANAGRAM_TILES,
                engineFamily = EngineFamily.ANAGRAM_SCRAMBLE, isQuick2Min = true, isBrainteaser = true,
                howToPlay = listOf(
                    "Tap scrambled ceramic tiles in sequence to spell the hidden target word.",
                    "Use built-in hints anytime — 100% offline lexicon."
                )
            ),
            VaultGame(
                id = "world_atlas_trivia", number = n++, title = "World Atlas Trivia",
                subtitle = "Curated offline geography, science, history & cinema trivia rounds",
                category = GameCategory.WORD_CIPHER, accentHex = 0xFF0EA5E9, badge = "QUIZ",
                musicProfile = GameMusicProfile.WORD_CAFE, artworkKind = GameArtworkKind.TRIVIA_GLOBE,
                engineFamily = EngineFamily.OFFLINE_TRIVIA, isQuick2Min = true, isKidsSafe = true, isBrainteaser = true,
                howToPlay = listOf(
                    "Read each curated question and tap the correct option to extend your streak.",
                    "Built for flights and road trips with zero Wi-Fi required."
                )
            ),
            VaultGame(
                id = "club_21_blackjack", number = n++, title = "Club 21 Blackjack",
                subtitle = "Velvet parlor 21 dealer table with crisp card snaps — zero real money or ads",
                category = GameCategory.CARDS_ARCADE, accentHex = 0xFF16A34A, badge = "CLUB",
                musicProfile = GameMusicProfile.CASINO_VELVET, artworkKind = GameArtworkKind.BLACKJACK_CARDS,
                engineFamily = EngineFamily.BLACKJACK_CASINO, supportsThinkingBot = true, isQuick2Min = true,
                howToPlay = listOf(
                    "Tap Hit for another card or Stand to challenge the offline dealer's hand.",
                    "Get closer to 21 than the dealer without busting to grow your chip stack!"
                )
            ),
            VaultGame(
                id = "mahjong_3d_triple", number = n++, title = "Mahjong 3D Triple",
                subtitle = "Layered 3D jade ceramic tile matching with wooden clack foley",
                category = GameCategory.CARDS_ARCADE, accentHex = 0xFF059669, badge = "3D TILES",
                musicProfile = GameMusicProfile.ZEN_SPA, artworkKind = GameArtworkKind.MAHJONG_STACK,
                engineFamily = EngineFamily.TILE_MATCH_3D, isQuick2Min = true, isBrainteaser = true,
                howToPlay = listOf(
                    "Tap illuminated jade tiles to collect matching triples and clear layered stacks.",
                    "Keep tray slots open to finish endless handcrafted tile boards."
                )
            ),
            VaultGame(
                id = "bubble_cannon_pop", number = n++, title = "Bubble Cannon Pop",
                subtitle = "Aim ricochet shots to burst glowing crystal bubble clusters",
                category = GameCategory.ACTION_ARCADE, accentHex = 0xFFEC4899, badge = "ARCADE",
                musicProfile = GameMusicProfile.ARCADE_PULSE, artworkKind = GameArtworkKind.BUBBLE_CANNON,
                engineFamily = EngineFamily.BUBBLE_CANNON, isQuick2Min = true, isKidsSafe = true,
                howToPlay = listOf(
                    "Drag to aim the dotted bank trajectory and release to fire colorful spheres.",
                    "Match 3+ bubbles of the same hue to drop hanging clusters!"
                )
            ),
            VaultGame(
                id = "ballz_volley_bounce", number = n++, title = "Ballz Volley Bounce",
                subtitle = "Fire cascading multi-ball streams to demolish numbered neon blocks",
                category = GameCategory.ACTION_ARCADE, accentHex = 0xFF6366F1, badge = "PHYSICS",
                musicProfile = GameMusicProfile.ARCADE_PULSE, artworkKind = GameArtworkKind.BALLZ_BOUNCE,
                engineFamily = EngineFamily.BALLZ_BOUNCE, isQuick2Min = true,
                howToPlay = listOf(
                    "Drag to aim your ricochet angle and unleash a stream of bouncing energy balls.",
                    "Grab plus-orbs to expand your volley and shatter tougher numbered rows!"
                )
            ),
            VaultGame(
                id = "star_blaster_wing", number = n++, title = "Star Blaster Wing",
                subtitle = "Single-thumb 60fps orbital space shooter with twin plasma bolts",
                category = GameCategory.ACTION_ARCADE, accentHex = 0xFFEF4444, badge = "SHOOTER",
                musicProfile = GameMusicProfile.ARCADE_PULSE, artworkKind = GameArtworkKind.SPACE_SHIP,
                engineFamily = EngineFamily.STAR_BLASTER, isQuick2Min = true,
                howToPlay = listOf(
                    "Drag anywhere across the starfield to steer your ship with zero-lag tracking.",
                    "Auto-fire plasma bolts clear descending formations across infinite sectors!"
                )
            ),
            VaultGame(
                id = "alley_strike_bowling", number = n++, title = "Alley Strike Bowling",
                subtitle = "Flick-physics 10-pin bowling lane with curve spin & wooden pin clacks",
                category = GameCategory.PARTY_PHYSICS, accentHex = 0xFFF97316, badge = "SPORTS",
                musicProfile = GameMusicProfile.CASINO_VELVET, artworkKind = GameArtworkKind.BOWLING_PINS,
                engineFamily = EngineFamily.PHYSICS_LAUNCH, variantTag = "BOWLING", isTwoPlayer = true, isQuick2Min = true, isKidsSafe = true,
                howToPlay = listOf(
                    "Drag to line up your lane angle and flick forward to roll down the polished wood.",
                    "Hit the pocket cleanly for booming strikes & soaring frame scores!"
                )
            ),
            VaultGame(
                id = "stroop_brain_flash", number = n++, title = "Stroop Brain & Math",
                subtitle = "60-second cognitive reflex, Stroop color clash & mental arithmetic sprint",
                category = GameCategory.BRAIN_MEMORY, accentHex = 0xFF8B5CF6, badge = "IQ GYM",
                musicProfile = GameMusicProfile.BRAIN_FOCUS, artworkKind = GameArtworkKind.BRAIN_SPARK,
                engineFamily = EngineFamily.COGNITIVE_GYM, isQuick2Min = true, isBrainteaser = true,
                howToPlay = listOf(
                    "Match ink colors and cognitive flashes accurately under rapid timing.",
                    "Chain consecutive hits for +1 semitone combo escalations & IQ rank!"
                )
            )
        )
    }
}
