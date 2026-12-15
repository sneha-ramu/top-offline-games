package com.topgames.core

/**
 * Deterministic Zero-Bloat Expansion (#1001–#5000) powering Top Offline Games to
 * EXACTLY 5,000 strictly unique, trademark-safe, playable offline games across
 * all 40 Core Native Engines and all 10 Studio Pillars (Board, Logic, Cards/Dice,
 * Word/Cipher, 3D Physics/Merge, Reflex Arcade, 2-4P Party Arena, Tactile ASMR,
 * Kids Travel Box, and Daily Brain Sprints).
 */
object GameCatalogExpansion5000 {

    private data class PillarEngineBlueprint(
        val category: GameCategory,
        val music: GameMusicProfile,
        val artwork: GameArtworkKind,
        val engine: EngineFamily,
        val nouns: List<String>,
        val modeTags: List<String>,
        val descTemplate: String,
        val howTo: List<String>,
        val count: Int,
        val bot: Boolean = false,
        val twoP: Boolean = false,
        val quick: Boolean = false,
        val kids: Boolean = false,
        val brain: Boolean = false
    )

    private val stylePrefixes = listOf(
        "Obsidian", "Royal", "Emerald", "Golden", "Midnight", "Alpine", "Coastal", "Velvet",
        "Sunlit", "Arctic", "Neon", "Sakura", "Cedar", "Ivory", "Prism", "Harbor",
        "Meadow", "Starlight", "Copper", "Coral", "Zenith", "Amber", "Sapphire", "Crimson",
        "Aurora", "Glacier", "Tropic", "Orchard", "Canyon", "Lagoon", "Solstice", "Horizon",
        "Summit", "Lantern", "Breeze", "Quartz", "Opal", "Marble", "Timber", "Velour",
        "Saffron", "Indigo", "Cobalt", "Topaz", "Garnet", "Jade", "Pearl", "Beryl",
        "Mist", "Dune", "Fjord", "Grove", "Haven", "Isle", "Knoll", "Lodge",
        "Manor", "Oasis", "Plaza", "Quay", "Ridge", "Spire", "Terrace", "Vale",
        "Metro", "Express", "Pocket", "Flight", "Commute", "Parlor", "Studio", "Club",
        "Classic", "Grand", "Master", "Turbo", "Calm", "Cozy", "Swift", "Zen",
        "Nordic", "Kyoto", "London", "Vienna", "Lisbon"
    )

    private val qualifiers = listOf(
        "", "Pro", "Blitz", "Zen", "Master", "Daily", "Deluxe", "Mini", "Ultra", "Club", "Plus", "Studio", "Elite", "Prime"
    )

    private val accents = listOf(
        0xFF38BDF8, 0xFF6366F1, 0xFFEC4899, 0xFF10B981, 0xFFF59E0B,
        0xFFA855F7, 0xFFEF4444, 0xFF14B8A6, 0xFFF97316, 0xFF22C55E,
        0xFF06B6D4, 0xFFEAB308, 0xFF8B5CF6, 0xFFF43F5E, 0xFF0EA5E9
    )

    private val badges = listOf("3D PBR", "2.5D", "PRO", "FAST", "ZEN", "KIDS", "2P", "CLUB", "DAILY", "MASTER")

    fun buildNext4000(
        startNum: Int,
        existingTitles: MutableSet<String>,
        existingIds: MutableSet<String>
    ): List<VaultGame> {
        val blueprints = listOf(
            // Pillar A: Board & Tabletop (480)
            PillarEngineBlueprint(
                GameCategory.BOARD_BOT, GameMusicProfile.ROYAL_TABLETOP, GameArtworkKind.GOMOKU_STONES,
                EngineFamily.GOMOKU_BOARD,
                listOf("Gomoku Board", "Five Stones", "Renju Duel", "Pente Stones", "Stone Line"),
                listOf("9X9", "11X11", "13X13", "SWAP2"),
                "2.5D tabletop stone strategy vs offline AI with crisp wooden thuds.",
                listOf("Place stones on intersections to complete an unbroken line of five.", "Outthink the offline Thinking Bot across rising tabletop levels."),
                count = 160, bot = true, twoP = true, brain = true
            ),
            PillarEngineBlueprint(
                GameCategory.BOARD_BOT, GameMusicProfile.ROYAL_TABLETOP, GameArtworkKind.HEX_TERRITORY,
                EngineFamily.HEX_TERRITORY,
                listOf("Hex Bridge", "Territory Grid", "Atari Board", "Board Siege", "Crown Conquest"),
                listOf("HEX7", "HEX9", "CAPTURE", "BLITZ"),
                "Connect opposite sides on a tilted 2.5D hex board vs Thinking Bot.",
                listOf("Claim hexagonal cells to link your two colored borders first.", "Block rival bridges with tactical diagonal cuts."),
                count = 160, bot = true, twoP = true, brain = true
            ),
            PillarEngineBlueprint(
                GameCategory.BOARD_BOT, GameMusicProfile.CASINO_VELVET, GameArtworkKind.DICE_PAIR,
                EngineFamily.DICE_STRATEGY,
                listOf("3D Dice Lounge", "Farkle Vault", "Ivory Roll", "Bluff Cup", "Shut Box"),
                listOf("5DICE", "6DICE", "10K", "TURBO"),
                "Toss true 3D perspective ivory cubes with wooden rattle foley.",
                listOf("Tap to toss 3D tumbling dice and bank scoring combinations.", "Push your luck for combos or bank early to advance levels."),
                count = 160, quick = true, kids = true
            ),

            // Pillar B: Grid & Math Logic Vault (820)
            PillarEngineBlueprint(
                GameCategory.LOGIC_GRID, GameMusicProfile.LOGIC_LOFI, GameArtworkKind.LOGIC_NUMBERS,
                EngineFamily.GRID_DEDUCTION,
                listOf("Sudoku Matrix", "Killer Cages", "Calcudoku", "Futoshiki", "Skyscraper Grid"),
                listOf("CLASSIC", "KILLER", "DIAG", "MINI6"),
                "Pure offline mathematical deduction with calm studio lo-fi & zero ads.",
                listOf("Fill every row and column with unique digits matching all cage clues.", "Tap any cell to cycle digits and solve endless procedural seeds."),
                count = 260, brain = true
            ),
            PillarEngineBlueprint(
                GameCategory.LOGIC_GRID, GameMusicProfile.LOGIC_LOFI, GameArtworkKind.FLIP_LIGHTS,
                EngineFamily.FLIP_SYMMETRY,
                listOf("Binary Flip", "Hitori Shade", "Star Regions", "Mirror Toggle", "Light Grid"),
                listOf("5X5", "6X6", "TORUS", "DIAG"),
                "Crisp binary symmetry & light-toggle logic puzzles with tactile snaps.",
                listOf("Tap tiles to flip orthogonal neighbors until every tile aligns.", "Chain optimal patterns to clear endless levels."),
                count = 200, quick = true, brain = true
            ),
            PillarEngineBlueprint(
                GameCategory.LOGIC_GRID, GameMusicProfile.LOGIC_LOFI, GameArtworkKind.NODE_BRIDGES,
                EngineFamily.PATTERN_CONNECT,
                listOf("Island Bridges", "Loop Circuit", "Pearl Trail", "Flow Conduit", "Hidato Link"),
                listOf("HASHI", "LOOP", "FLOW", "ZIP"),
                "Connect islands and glowing conduits without crossing lines.",
                listOf("Drag between numbered nodes to build valid bridges or unbroken loops.", "Complete every constraint to advance through infinite boards."),
                count = 200, brain = true
            ),
            PillarEngineBlueprint(
                GameCategory.LOGIC_GRID, GameMusicProfile.ARCADE_PULSE, GameArtworkKind.LASER_MIRROR,
                EngineFamily.LASER_OPTICS,
                listOf("Laser Prism", "Mirror Beam", "Photon Bounce", "Optic Vault", "Ray Splitter"),
                listOf("45DEG", "PRISM", "CRYSTAL", "PRO"),
                "Rotate angled mirrors to guide neon laser beams into crystal receivers.",
                listOf("Tap mirrors to rotate 45 degrees and reflect the glowing beam.", "Light every target crystal to unlock the next optical chamber."),
                count = 80, brain = true
            ),
            PillarEngineBlueprint(
                GameCategory.LOGIC_GRID, GameMusicProfile.ZEN_SPA, GameArtworkKind.ICE_SLIDE,
                EngineFamily.ICE_SLIDE_MAZE,
                listOf("Ice Slide", "Glacier Path", "Frost Labyrinth", "Crate Glide", "Tundra Maze"),
                listOf("ICE", "CRATE", "PORTAL", "ZEN"),
                "Swipe to glide across frictionless ice until hitting stone pillars.",
                listOf("Swipe in any cardinal direction to slide all the way to a bumper.", "Reach the glowing goal pad in minimum moves."),
                count = 80, quick = true, brain = true
            ),

            // Pillar C: Solitaire, Card & Dice Lounge (560)
            PillarEngineBlueprint(
                GameCategory.CARDS_ARCADE, GameMusicProfile.CASINO_VELVET, GameArtworkKind.SOLITAIRE_FAN,
                EngineFamily.SOLITAIRE_VARIANTS,
                listOf("Royal Patience", "FreeCell Club", "Spider Deck", "TriPeaks Run", "Yukon Table"),
                listOf("DRAW1", "DRAW3", "FREECELL", "PEAKS"),
                "2.5D velvet card table with crisp paper-snap foley & holographic aces.",
                listOf("Tap or drag ascending runs to clear cards into the foundation piles.", "Chain smooth combos with unlimited offline deals."),
                count = 200, quick = true
            ),
            PillarEngineBlueprint(
                GameCategory.CARDS_ARCADE, GameMusicProfile.CASINO_VELVET, GameArtworkKind.SOLITAIRE_FAN,
                EngineFamily.COLOR_MATCH_CARDS,
                listOf("Color Deck 4P", "Crazy Eights", "Wild Hand 4P", "Action Shed", "Four-Seat Deck"),
                listOf("CLASSIC", "WILD4", "TURBO", "FAMILY"),
                "4-player color-matching shedding card table vs 3 smart offline bots.",
                listOf("Play a card matching color or rank, or drop a holographic Wild card.", "Empty your hand before North, West, and East bots!"),
                count = 180, bot = true, quick = true, kids = true
            ),
            PillarEngineBlueprint(
                GameCategory.CARDS_ARCADE, GameMusicProfile.CASINO_VELVET, GameArtworkKind.BLACKJACK_CARDS,
                EngineFamily.BLACKJACK_CASINO,
                listOf("Club 21", "Parlor Hand", "Velvet Dealer", "Trick Table", "Gold Chips"),
                listOf("21PRO", "DOUBLE", "VEGAS", "LOUNGE"),
                "Classic 21 & parlor card table with zero real-money gambling & zero ads.",
                listOf("Hit or Stand to beat the offline dealer without crossing 21.", "Build chip streaks across infinite offline hands."),
                count = 180, bot = true, quick = true
            ),

            // Pillar D: Word, Lexicon & Cipher Club (480)
            PillarEngineBlueprint(
                GameCategory.WORD_CIPHER, GameMusicProfile.WORD_CAFE, GameArtworkKind.WORD_WHEEL,
                EngineFamily.BOGGLE_SWIPE,
                listOf("Letter Wheel", "Word Swipe", "Honeycomb Hive", "Lexicon Grid", "Cafe Words"),
                listOf("WHEEL6", "HIVE7", "GRID4X4", "DAILY"),
                "Swipe across letter tiles to discover hidden offline dictionary words.",
                listOf("Drag smoothly across adjacent letters to spell valid English words.", "Chain longer words for bonus points and combo chimes."),
                count = 160, quick = true, brain = true
            ),
            PillarEngineBlueprint(
                GameCategory.WORD_CIPHER, GameMusicProfile.WORD_CAFE, GameArtworkKind.ANAGRAM_TILES,
                EngineFamily.ANAGRAM_SCRAMBLE,
                listOf("Anagram Vault", "Quote Cipher", "Letter Flip", "Word Ladder", "Cryptogram"),
                listOf("5LET", "6LET", "CIPHER", "SPRINT"),
                "Unscramble tactile ceramic letter tiles and crack offline word ciphers.",
                listOf("Tap scrambled tiles in order to assemble the hidden target word.", "Use smart hints anytime — 100% offline dictionary."),
                count = 160, quick = true, brain = true
            ),
            PillarEngineBlueprint(
                GameCategory.WORD_CIPHER, GameMusicProfile.WORD_CAFE, GameArtworkKind.TRIVIA_GLOBE,
                EngineFamily.OFFLINE_TRIVIA,
                listOf("World Atlas Quiz", "Science Vault", "Cinema Trivia", "History Deck", "Travel Quiz"),
                listOf("GEO", "SCI", "ARTS", "MIX"),
                "Rich offline trivia packs engineered for flights, road trips & cafes.",
                listOf("Pick the right answer before the round finishes to build streaks.", "Covers geography, science, history, nature, and culture offline."),
                count = 160, quick = true, kids = true, brain = true
            ),

            // Pillar E: 3D Physics, Merge & Sorting Satisfiers (460)
            PillarEngineBlueprint(
                GameCategory.DAILY_VIRAL, GameMusicProfile.CANDY_SPARKLE, GameArtworkKind.BUBBLE_CANNON,
                EngineFamily.GRAVITY_FRUIT_MERGE,
                listOf("Fruit Gravity", "Melon Jar", "Citrus Drop", "Orb Fusion", "Berry Bounce"),
                listOf("ORCHARD", "TROPIC", "NEON", "ZEN"),
                "Real 2D rolling physics — fuse matching fruits up to Giant Watermelon.",
                listOf("Drag horizontally to aim your fruit along the dotted drop line.", "Release to drop and merge identical spheres into larger tiers!"),
                count = 160, quick = true, kids = true
            ),
            PillarEngineBlueprint(
                GameCategory.DAILY_VIRAL, GameMusicProfile.CANDY_SPARKLE, GameArtworkKind.BRICK_PADDLE,
                EngineFamily.SKY_TOWER_STACK,
                listOf("Sky Tower 3D", "Slab Slicer", "Spire Stack", "Monolith Drop", "Prism Tower"),
                listOf("SKY", "NEON", "GOLD", "ZEN"),
                "Precision oscillating 3D slab slicer with golden perfect-drop bursts.",
                listOf("Tap the instant the gliding slab lines up over your tower.", "Perfect drops trigger ascending chimes and preserve full width!"),
                count = 150, quick = true, kids = true
            ),
            PillarEngineBlueprint(
                GameCategory.CARDS_ARCADE, GameMusicProfile.ZEN_SPA, GameArtworkKind.MAHJONG_STACK,
                EngineFamily.TILE_MATCH_3D,
                listOf("Mahjong Triple", "Tile Stack 3D", "Jade Pairs", "Bamboo Match", "Zen Tiles"),
                listOf("TRIPLE", "PAIRS", "TEMPLE", "CALM"),
                "Layered 3D ceramic tiles with satisfying wood-clack matching foley.",
                listOf("Tap matching illuminated tiles to clear layered stacks cleanly.", "Keep your tray open to clear endless handcrafted boards."),
                count = 150, quick = true, brain = true
            ),

            // Pillar F: Fast Reflex & Arcade Action (440)
            PillarEngineBlueprint(
                GameCategory.ACTION_ARCADE, GameMusicProfile.ARCADE_PULSE, GameArtworkKind.BRICK_PADDLE,
                EngineFamily.BRICK_ARKANOID,
                listOf("Brick Shatter", "Neon Paddle", "Prism Arkanoid", "Crystal Wall", "Turbo Breaker"),
                listOf("CLASSIC", "MULTI", "LASER", "PRO"),
                "60fps neon brick breaker with 3D bevels, shatter bursts & hit-stop.",
                listOf("Drag the glowing paddle to bounce energy balls through bevel bricks.", "Clear all bricks to climb through endless faster stages!"),
                count = 90, quick = true, kids = true
            ),
            PillarEngineBlueprint(
                GameCategory.ACTION_ARCADE, GameMusicProfile.ARCADE_PULSE, GameArtworkKind.LANE_RUNNER,
                EngineFamily.CUBE_JUMP_DASH,
                listOf("Cube Jump", "Pulse Dash", "Spike Runner", "Voxel Hop", "Neon Leap"),
                listOf("NEON", "TURBO", "SYNTH", "PRO"),
                "One-tap rotating neon cube leaping spikes at silky 60/120fps.",
                listOf("Tap anywhere to jump cleanly over spikes and neon blocks.", "Reach the stage distance milestone to advance endlessly."),
                count = 90, quick = true, kids = true
            ),
            PillarEngineBlueprint(
                GameCategory.ACTION_ARCADE, GameMusicProfile.ARCADE_PULSE, GameArtworkKind.BUBBLE_CANNON,
                EngineFamily.BUBBLE_CANNON,
                listOf("Bubble Cannon", "Orb Shooter", "Gem Pop", "Prism Cluster", "Sky Bubbles"),
                listOf("CLASSIC", "RICOCHET", "COMBO", "ZEN"),
                "Aim ricochet bubble shots to pop matching clusters with liquid pops.",
                listOf("Drag to aim the dotted trajectory and release to fire bubbles.", "Match 3+ matching spheres to drop entire hanging clusters!"),
                count = 70, quick = true, kids = true
            ),
            PillarEngineBlueprint(
                GameCategory.ACTION_ARCADE, GameMusicProfile.ARCADE_PULSE, GameArtworkKind.BALLZ_BOUNCE,
                EngineFamily.BALLZ_BOUNCE,
                listOf("Ballz Volley", "Bounce Cascade", "Number Bricks", "Orb Stream", "Angle Breaker"),
                listOf("VOLLEY", "STREAM", "PRO", "ENDLESS"),
                "Fire a cascading stream of 30+ balls to demolish numbered bricks.",
                listOf("Drag downward to aim your bank shot and release a ball volley.", "Collect bonus balls to grow unstoppable combo streams."),
                count = 70, quick = true
            ),
            PillarEngineBlueprint(
                GameCategory.ACTION_ARCADE, GameMusicProfile.ARCADE_PULSE, GameArtworkKind.SPACE_SHIP,
                EngineFamily.STAR_BLASTER,
                listOf("Star Blaster", "Orbital Wing", "Galactic Pulse", "Nebula Ace", "Void Striker"),
                listOf("TWIN", "WAVE", "BOSS", "HYPER"),
                "Single-thumb space shooter with glowing twin bolts & shatter sparks.",
                listOf("Drag anywhere to steer your starfighter and dodge incoming waves.", "Destroy formations to escalate through infinite sectors."),
                count = 60, quick = true
            ),
            PillarEngineBlueprint(
                GameCategory.ACTION_ARCADE, GameMusicProfile.ARCADE_PULSE, GameArtworkKind.MAZE_CHASE,
                EngineFamily.MAZE_CHASE,
                listOf("Maze Chase", "Pellet Dash", "Neon Labyrinth", "Ghost Run", "Arcade Maze"),
                listOf("CLASSIC", "TURBO", "NEON", "ENDLESS"),
                "Swipe-guided classic pellet maze with glowing power orbs.",
                listOf("Swipe to steer smoothly through corridors and collect every dot.", "Grab corner power orbs to turn the tables on chasers!"),
                count = 60, quick = true, kids = true
            ),

            // Pillar G: 2-4 Player Same-Screen Party Arena (260)
            PillarEngineBlueprint(
                GameCategory.PARTY_PHYSICS, GameMusicProfile.ARCADE_PULSE, GameArtworkKind.SPLIT_ARENA_2P,
                EngineFamily.PARTY_TANK_RICOCHET,
                listOf("Tank Ricochet 2P", "Turret Clash", "Shell Bounce", "Arena Cannon", "Laser Duel"),
                listOf("2P", "3BOUNCE", "MAZE", "BLITZ"),
                "2-player same-screen bouncing-shell Tank Ricochet with 40ms hit-stop!",
                listOf("Time your rotating turret and tap Fire to bank shells off walls.", "First tank to score 3 direct hits wins the arena!"),
                count = 90, twoP = true, quick = true
            ),
            PillarEngineBlueprint(
                GameCategory.PARTY_PHYSICS, GameMusicProfile.ARCADE_PULSE, GameArtworkKind.SPLIT_ARENA_2P,
                EngineFamily.PARTY_SUMO_RING,
                listOf("Sumo Ring 2P", "Dohyo Push", "Ring Knockout", "Arena Bump", "Titan Clash"),
                listOf("2P", "4P", "PRO", "BLITZ"),
                "Tilted 2.5D Sumo Dohyo ring — clash with hit-stop & knockback!",
                listOf("Tap rapidly to drive your 3D wrestler forward with momentum.", "Push your opponent outside the red Dohyo border to score!"),
                count = 90, twoP = true, quick = true, kids = true
            ),
            PillarEngineBlueprint(
                GameCategory.PARTY_PHYSICS, GameMusicProfile.CASINO_VELVET, GameArtworkKind.BOWLING_PINS,
                EngineFamily.PHYSICS_LAUNCH,
                listOf("Alley Bowling", "Archery Range", "Mini Golf Pro", "Darts Club", "Hoops Arc"),
                listOf("STRIKE", "WIND", "9HOLE", "PRO"),
                "Flick-physics sports studio with aim guides, trails & wood pin foley.",
                listOf("Drag to pull back your aim line and release for precision shots.", "Nail strikes, bullseyes & hole-in-ones for rising stages."),
                count = 80, twoP = true, quick = true
            ),

            // Pillar H: Tactile ASMR & Stress-Relief Toys (140)
            PillarEngineBlueprint(
                GameCategory.ANTISTRESS_ZEN, GameMusicProfile.ZEN_SPA, GameArtworkKind.FIREWORKS_ZEN,
                EngineFamily.ASMR_POP_IT_3D,
                listOf("Silicone Pop-It", "Bubble Sheet", "Keycap Clicker", "Tactile Dimples", "Switch Board"),
                listOf("5X5", "6X6", "SILICONE", "CLICKY"),
                "Zero-timer 3D silicone Pop-It tray with ±6% pitch-varied ASMR pops.",
                listOf("Tap every raised 3D silicone dome to pop with satisfying haptics.", "Flip the tray anytime for endless stress relief."),
                count = 50, quick = true, kids = true
            ),
            PillarEngineBlueprint(
                GameCategory.ANTISTRESS_ZEN, GameMusicProfile.ZEN_SPA, GameArtworkKind.PIANO_KEYS,
                EngineFamily.ASMR_NEWTON_CHIMES,
                listOf("Newton Cradle", "Bamboo Chimes", "Steel Pendulum", "Zen Resonance", "Harmony Spheres"),
                listOf("5BALL", "CHIME", "PENTATONIC", "ZEN"),
                "Real elastic momentum 3D Newton's Cradle with harmonic chimes.",
                listOf("Tap either side to swing metallic spheres and watch momentum transfer.", "Listen to calming pentatonic resonance with zero timers."),
                count = 45, quick = true, kids = true
            ),
            PillarEngineBlueprint(
                GameCategory.ANTISTRESS_ZEN, GameMusicProfile.ZEN_SPA, GameArtworkKind.PIXEL_CANVAS,
                EngineFamily.ASMR_KINETIC_SAND,
                listOf("Kinetic Sand", "Slime Ripple", "Zen Rake", "Velvet Swirl", "Calm Pond"),
                listOf("SAND", "SLIME", "AGSL", "CALM"),
                "Fluid AGSL liquid-wave finger sculpting canvas for instant calm.",
                listOf("Drag smoothly across the canvas to carve luminous tactile grooves.", "Reset anytime with a soft pouring sweep."),
                count = 45, quick = true, kids = true
            ),

            // Pillar I: Kids & Toddler Travel Box (200)
            PillarEngineBlueprint(
                GameCategory.ANTISTRESS_ZEN, GameMusicProfile.BRAIN_FOCUS, GameArtworkKind.PIXEL_CANVAS,
                EngineFamily.KIDS_TAP_COLORING,
                listOf("Kids Color Book", "Travel Crayon", "Flight Diorama", "Animal Coloring", "Pastel Scene"),
                listOf("PLANE", "OCEAN", "SAFARI", "SPACE"),
                "100% ad-free tap-to-fill kids travel coloring book for flights.",
                listOf("Pick any bright crayon below and tap sky, sun, plane, or meadow!", "Zero pop-ups, zero external links, zero internet needed."),
                count = 70, quick = true, kids = true
            ),
            PillarEngineBlueprint(
                GameCategory.BRAIN_MEMORY, GameMusicProfile.BRAIN_FOCUS, GameArtworkKind.PIXEL_CANVAS,
                EngineFamily.KIDS_JIGSAW_SNAP,
                listOf("Kids Jigsaw", "Magnetic Pieces", "Travel Puzzle", "Toddler Snap", "Story Tiles"),
                listOf("9PC", "SNAP", "MAGNETIC", "KIDS"),
                "Magnetic jigsaw tiles with 1.08x lift-drag & easeOutBack snap.",
                listOf("Drag or tap pieces to magnetically snap the colorful picture together!", "Every snap plays an ascending xylophone chime."),
                count = 70, quick = true, kids = true
            ),
            PillarEngineBlueprint(
                GameCategory.BRAIN_MEMORY, GameMusicProfile.BRAIN_FOCUS, GameArtworkKind.WORD_WHEEL,
                EngineFamily.KIDS_TRACING_PAD,
                listOf("ABC Trace Pad", "123 Glow Guide", "Shape Tracer", "Letter Path", "First Writing"),
                listOf("ABC", "123", "SHAPES", "GLOW"),
                "Calm glowing finger-tracing pad for letters, numbers & shapes.",
                listOf("Trace your finger along the big glowing guide to fill it with starlight!", "Tap Next Letter for endless calm practice."),
                count = 60, quick = true, kids = true
            ),

            // Pillar J: Daily Seeded Brain & Speed Challenges (160)
            PillarEngineBlueprint(
                GameCategory.BRAIN_MEMORY, GameMusicProfile.BRAIN_FOCUS, GameArtworkKind.MATH_EQUATION,
                EngineFamily.MATH_BLITZ,
                listOf("60s Math Sprint", "Arithmetic Rush", "Mental Calc", "Speed Sums", "Equation Dash"),
                listOf("60SEC", "ADD", "MULT", "DAILY"),
                "Daily seeded 60-second mental arithmetic sprint with rising streaks.",
                listOf("Tap the correct result rapidly to chain combo pitch escalations!", "Beat your personal best across daily offline seeds."),
                count = 80, quick = true, brain = true
            ),
            PillarEngineBlueprint(
                GameCategory.BRAIN_MEMORY, GameMusicProfile.BRAIN_FOCUS, GameArtworkKind.BRAIN_SPARK,
                EngineFamily.COGNITIVE_GYM,
                listOf("Stroop Flash", "Memory Matrix", "N-Back IQ", "Blindfold Recall", "Focus Sprint"),
                listOf("STROOP", "MEMORY", "IQ", "DAILY"),
                "Daily cognitive reflex, Stroop & visual memory gym — zero ads.",
                listOf("Match colors, sequences, and spatial flashes accurately under pressure.", "Track daily streaks and climb endless brain tiers."),
                count = 80, quick = true, brain = true
            )
        )

        val out = mutableListOf<VaultGame>()
        var num = startNum
        var globalIdx = 1

        for (bp in blueprints) {
            for (i in 0 until bp.count) {
                val noun = bp.nouns[i % bp.nouns.size]
                val modeTag = bp.modeTags[i % bp.modeTags.size]
                val prefix = stylePrefixes[(globalIdx * 7 + i * 3) % stylePrefixes.size]
                val qual = qualifiers[(i / bp.nouns.size) % qualifiers.size]

                var title = if (qual.isEmpty()) "$prefix $noun" else "$prefix $noun $qual"
                var attempt = 1
                while (title in existingTitles) {
                    val altP = stylePrefixes[(globalIdx + attempt * 17) % stylePrefixes.size]
                    val altQ = qualifiers[(attempt + 3) % qualifiers.size].ifEmpty { "Edition" }
                    title = "$altP $noun $altQ"
                    if (title in existingTitles) title = "$altP $noun $altQ ${attempt + 1}"
                    attempt++
                }
                existingTitles += title

                val slugBase = title.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(30)
                var id = "v5k_${num}_$slugBase"
                while (id in existingIds) id = "${id}_$attempt"
                existingIds += id

                out += VaultGame(
                    id = id,
                    number = num++,
                    title = title,
                    subtitle = bp.descTemplate,
                    category = bp.category,
                    accentHex = accents[(globalIdx + i) % accents.size],
                    badge = badges[(globalIdx + i) % badges.size],
                    musicProfile = bp.music,
                    artworkKind = bp.artwork,
                    engineFamily = bp.engine,
                    variantIndex = 1000 + globalIdx,
                    variantTag = modeTag,
                    supportsThinkingBot = bp.bot,
                    isTwoPlayer = bp.twoP,
                    isQuick2Min = bp.quick,
                    isKidsSafe = bp.kids,
                    isBrainteaser = bp.brain,
                    howToPlay = bp.howTo
                )
                globalIdx++
            }
        }
        return out
    }
}
