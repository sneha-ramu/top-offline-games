package com.topgames.core

/**
 * Engine specification powering all 500 offline games (#1–#500):
 * - #1–#70: Handcrafted flagship screens (LegacyFlagship)
 * - #71–#500: 27 rich, distinct, animated, gesture-driven interactive engines
 *   across Arcade, Strategy, Logic, Words/Trivia, Cards/Mahjong, Sports/2P,
 *   Brain/Math, Music Instruments & Creative Zen Studios.
 */
enum class EngineFamily {
    LEGACY_FLAGSHIP,
    BRICK_ARKANOID,
    STAR_BLASTER,
    LANE_RUNNER,
    BUBBLE_CANNON,
    BALLZ_BOUNCE,
    MAZE_CHASE,
    GOMOKU_BOARD,
    HEX_TERRITORY,
    TOWER_DEFENSE,
    DICE_STRATEGY,
    LASER_OPTICS,
    ICE_SLIDE_MAZE,
    GRID_DEDUCTION,
    FLIP_SYMMETRY,
    PATTERN_CONNECT,
    BOGGLE_SWIPE,
    ANAGRAM_SCRAMBLE,
    OFFLINE_TRIVIA,
    BLACKJACK_CASINO,
    SOLITAIRE_VARIANTS,
    TILE_MATCH_3D,
    PHYSICS_LAUNCH,
    SPLIT_PARTY_2P,
    COGNITIVE_GYM,
    MATH_BLITZ,
    MUSIC_INSTRUMENT,
    CREATIVE_ZEN_CANVAS,
    COLOR_MATCH_CARDS,
    GRAVITY_FRUIT_MERGE,
    CUBE_JUMP_DASH,
    SKY_TOWER_STACK,
    ASMR_POP_IT_3D,
    ASMR_NEWTON_CHIMES,
    ASMR_KINETIC_SAND,
    KIDS_TAP_COLORING,
    KIDS_JIGSAW_SNAP,
    KIDS_TRACING_PAD,
    PARTY_TANK_RICOCHET,
    PARTY_SUMO_RING
}

data class VaultGame(
    val id: String,
    val number: Int,
    val title: String,
    val subtitle: String,
    val category: GameCategory,
    val accentHex: Long,
    val badge: String,
    val musicProfile: GameMusicProfile,
    val artworkKind: GameArtworkKind,
    val engineFamily: EngineFamily,
    val legacyGameId: GameId? = null,
    val variantIndex: Int = 0,
    val variantTag: String = "",
    val supportsThinkingBot: Boolean = false,
    val isTwoPlayer: Boolean = false,
    val isQuick2Min: Boolean = false,
    val isKidsSafe: Boolean = false,
    val isBrainteaser: Boolean = false,
    val howToPlay: List<String> = emptyList()
)

object GameCatalog500 {

    private fun musicForLegacy(g: GameId): GameMusicProfile = when (g) {
        GameId.BLOCK_CLEAR, GameId.GEM_CRUSH, GameId.FRUIT_SLICE, GameId.STACK_TOWER, GameId.LINK_2248 -> GameMusicProfile.CANDY_SPARKLE
        GameId.CHESS_BOT, GameId.CHECKERS_BOT, GameId.REVERSI_BOT, GameId.FOUR_IN_ROW_BOT,
        GameId.DOTS_AND_BOXES, GameId.MANCALA_KALAH, GameId.ULTIMATE_TTT, GameId.LUDO_RACE,
        GameId.SNAKES_LADDERS, GameId.NAVAL_GRID, GameId.BACKGAMMON_CLASSIC, GameId.DOMINOES_DRAW -> GameMusicProfile.ROYAL_TABLETOP
        GameId.FIVE_LETTER_GUESS, GameId.WORD_LINKS_4X4, GameId.MINI_CROSSWORD, GameId.WORD_SEARCH,
        GameId.LETTER_WHEEL, GameId.SPELLING_HIVE, GameId.CRYPTOGRAM_QUOTES, GameId.WORD_RESCUE,
        GameId.IMPOSTOR_PARTY -> GameMusicProfile.WORD_CAFE
        GameId.KLONDIKE_SOLITAIRE, GameId.SPIDER_SOLITAIRE, GameId.FREECELL_SOLITAIRE,
        GameId.TRIPEAKS_SOLITAIRE, GameId.MAHJONG_PAIRS, GameId.YATZY_DICE, GameId.POOL_8_BALL,
        GameId.PRO_DARTS, GameId.CARROM_FLICK -> GameMusicProfile.CASINO_VELVET
        GameId.BRICK_BREAKER, GameId.CLASSIC_SNAKE, GameId.AIR_HOCKEY_2P, GameId.BASKETBALL_SWIPE,
        GameId.TANK_BATTLE_2P, GameId.SUMO_RING_2P, GameId.PENALTY_KICK, GameId.FLAPPY_GLIDE,
        GameId.MINI_GOLF_9 -> GameMusicProfile.ARCADE_PULSE
        GameId.BUBBLE_WRAP_ZEN, GameId.BAMBOO_CHIMES_ZEN, GameId.NEWTON_CRADLE_ZEN,
        GameId.ZEN_SAND_GARDEN, GameId.FIDGET_SWITCHES_ZEN, GameId.WOODEN_DOMINOES_ZEN,
        GameId.GLOW_MANDALA_ZEN, GameId.PEBBLE_RIPPLE_ZEN -> GameMusicProfile.ZEN_SPA
        else -> GameMusicProfile.LOGIC_LOFI
    }

    private data class SpecSeed(
        val slug: String,
        val title: String,
        val subtitle: String,
        val accent: Long,
        val badge: String,
        val variantTag: String = ""
    )

    private fun buildGroup(
        startNum: Int,
        category: GameCategory,
        music: GameMusicProfile,
        artwork: GameArtworkKind,
        engine: EngineFamily,
        howTo: List<String>,
        bot: Boolean = false,
        twoP: Boolean = false,
        quick: Boolean = false,
        kids: Boolean = false,
        brain: Boolean = false,
        seeds: List<SpecSeed>
    ): List<VaultGame> = seeds.mapIndexed { idx, s ->
        VaultGame(
            id = s.slug,
            number = startNum + idx,
            title = s.title,
            subtitle = s.subtitle,
            category = category,
            accentHex = s.accent,
            badge = s.badge,
            musicProfile = music,
            artworkKind = artwork,
            engineFamily = engine,
            legacyGameId = null,
            variantIndex = idx,
            variantTag = s.variantTag.ifEmpty { s.title },
            supportsThinkingBot = bot,
            isTwoPlayer = twoP,
            isQuick2Min = quick,
            isKidsSafe = kids,
            isBrainteaser = brain,
            howToPlay = howTo
        )
    }

    val allGames: List<VaultGame> by lazy {
        val list = mutableListOf<VaultGame>()

        // ==================== #1–#70: HANDCRAFTED FLAGSHIP GAMES ====================
        GameId.entries.forEach { g ->
            list += VaultGame(
                id = g.id,
                number = g.number,
                title = g.title,
                subtitle = g.subtitle,
                category = g.category,
                accentHex = g.accentHex,
                badge = g.badge,
                musicProfile = musicForLegacy(g),
                artworkKind = GameArtworkKind.LEGACY_FLAGSHIP,
                engineFamily = EngineFamily.LEGACY_FLAGSHIP,
                legacyGameId = g,
                supportsThinkingBot = g.supportsThinkingBot,
                isTwoPlayer = g.isTwoPlayer,
                isQuick2Min = g.isQuick2Min,
                isKidsSafe = g.isKidsSafe,
                isBrainteaser = g.isBrainteaser,
                howToPlay = g.howToPlaySteps()
            )
        }

        // ==================== WAVE 3: ACTION & REAL-TIME ARCADE (#71–#150, 80 games) ====================
        // #71–#84 (14): BRICK_ARKANOID
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.ACTION_ARCADE,
            music = GameMusicProfile.ARCADE_PULSE,
            artwork = GameArtworkKind.BRICK_PADDLE,
            engine = EngineFamily.BRICK_ARKANOID,
            quick = true, kids = true,
            howTo = listOf(
                "Drag your finger smoothly left and right across the arena to glide the energy paddle.",
                "Angle bounces off paddle edges to break fortified bricks, trigger combos, and clear endless waves!"
            ),
            seeds = listOf(
                SpecSeed("neon_breakout", "Neon Breakout", "Glowing laser bricks with high-speed paddle deflection & endless stages", 0xFF38BDF8, "ARCADE", "NEON"),
                SpecSeed("crystal_arkanoid", "Crystal Arkanoid", "Shatter multi-hit crystal prisms with dynamic angle physics", 0xFFA855F7, "CLASSIC", "CRYSTAL"),
                SpecSeed("castle_siege_bricks", "Castle Siege Breaker", "Smash medieval stone battlements & armored towers", 0xFFD97706, "ACTION", "CASTLE"),
                SpecSeed("candy_brick_pop", "Candy Brick Pop", "Sweet sugar-coated brick walls bursting with pastel sparkles", 0xFFEC4899, "KIDS", "CANDY"),
                SpecSeed("cyber_wall_smash", "Cyber Wall Smash", "Matrix-grid firewall layers with twin-speed overdrive", 0xFF10B981, "FAST", "CYBER"),
                SpecSeed("retro_paddle_80s", "Retro Paddle 80s", "Classic arcade cabinet brick breaker with crisp bounce chimes", 0xFFF97316, "RETRO", "RETRO"),
                SpecSeed("emerald_prism_break", "Emerald Prism Break", "Diamond-cut emerald formations with tough center cores", 0xFF14B8A6, "ARCADE", "EMERALD"),
                SpecSeed("lava_core_breaker", "Lava Core Breaker", "Break volcanic obsidian shells guarding glowing magma orbs", 0xFFEF4444, "HOT", "LAVA"),
                SpecSeed("frost_glass_shatter", "Frost Glass Shatter", "Crack crystalline ice walls with cool arctic sound effects", 0xFF0EA5E9, "CHILL", "FROST"),
                SpecSeed("solar_shield_break", "Solar Shield Break", "Ricochet solar orbs through curved orbital barriers", 0xFFEAB308, "SPACE", "SOLAR"),
                SpecSeed("rainbow_tile_smash", "Rainbow Tile Smash", "Vibrant 7-color cascade walls with rapid combo scoring", 0xFF6366F1, "COLOR", "RAINBOW"),
                SpecSeed("temple_gold_bricks", "Temple Gold Bricks", "Unlock ancient pyramid slabs for rising level streaks", 0xFFB45309, "QUEST", "TEMPLE"),
                SpecSeed("hyper_bounce_bar", "Hyper Bounce Bar", "Narrow pro paddle challenge for reflex arcade masters", 0xFF8B5CF6, "PRO", "HYPER"),
                SpecSeed("zen_jade_breaker", "Jade Tile Breaker", "Calm wide-paddle jade smashing with melodic chimes", 0xFF22C55E, "CALM", "JADE")
            )
        )

        // #85–#98 (14): STAR_BLASTER
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.ACTION_ARCADE,
            music = GameMusicProfile.ARCADE_PULSE,
            artwork = GameArtworkKind.SPACE_SHIP,
            engine = EngineFamily.STAR_BLASTER,
            quick = true,
            howTo = listOf(
                "Drag anywhere across the starfield to steer your ship with zero-latency finger tracking.",
                "Auto-fire plasma cannons blast descending enemy waves — dodge incoming fire to climb endless levels!"
            ),
            seeds = listOf(
                SpecSeed("astro_invaders", "Astro Invaders", "Classic marching alien armada with auto-fire twin lasers", 0xFF38BDF8, "RETRO", "ASTRO"),
                SpecSeed("meteor_storm_dodge", "Meteor Storm Blaster", "Pulverize tumbling asteroid fields in deep space", 0xFFF97316, "ACTION", "METEOR"),
                SpecSeed("drone_swarm_defense", "Drone Swarm Defense", "Intercept sweeping tactical cyber-drone formations", 0xFF10B981, "SCI-FI", "DRONE"),
                SpecSeed("star_trench_run", "Star Trench Run", "High-speed canyon flight blasting glowing turret gates", 0xFF6366F1, "FAST", "TRENCH"),
                SpecSeed("galaxy_vanguard", "Galaxy Vanguard", "Defend the outer rim against escalating cruiser squadrons", 0xFFEC4899, "ARCADE", "GALAXY"),
                SpecSeed("nebula_wing_zero", "Nebula Wing Zero", "Weave through violet nebula waves firing rapid plasma", 0xFFA855F7, "SHOOTER", "NEBULA"),
                SpecSeed("sky_ace_1945", "Sky Ace Biplane", "Classic top-down biplane squadron dogfight over the ocean", 0xFF0EA5E9, "CLASSIC", "SKYACE"),
                SpecSeed("laser_sentinel", "Laser Sentinel", "Hold the planetary line with twin hyper-beam pulses", 0xFFEF4444, "DEFENSE", "LASER"),
                SpecSeed("comet_crusher", "Comet Crusher", "Shatter icy blue comets before they reach your base", 0xFF06B6D4, "ARCADE", "COMET"),
                SpecSeed("orbit_guardian", "Orbit Guardian", "Protect the orbital station through endless assault tiers", 0xFFEAB308, "ENDLESS", "ORBIT"),
                SpecSeed("nova_striker", "Nova Striker", "High-tempo arcade shooter with fiery plasma spread", 0xFFDC2626, "PRO", "NOVA"),
                SpecSeed("cyber_bug_zap", "Cyber Bug Zap", "Clear glowing neon centipede & beetle waves cleanly", 0xFF22C55E, "RETRO", "BUGZAP"),
                SpecSeed("phantom_jet_ops", "Phantom Jet Ops", "Stealth jet canyon strikes against armored gunships", 0xFF64748B, "ACTION", "PHANTOM"),
                SpecSeed("void_starfighter", "Void Starfighter", "Minimal OLED dark space blaster engineered for low battery", 0xFF8B5CF6, "OLED", "VOID")
            )
        )

        // #99–#112 (14): LANE_RUNNER
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.ACTION_ARCADE,
            music = GameMusicProfile.ARCADE_PULSE,
            artwork = GameArtworkKind.LANE_RUNNER,
            engine = EngineFamily.LANE_RUNNER,
            quick = true, kids = true,
            howTo = listOf(
                "Swipe left or right (or tap lanes) to weave smoothly across highway tracks.",
                "Collect golden coins for combo streaks while dodging traffic & barriers across endless speed tiers!"
            ),
            seeds = listOf(
                SpecSeed("subway_metro_dash", "Metro Track Sprint", "Swipe lanes dodging express trains & grabbing gold tokens", 0xFFF59E0B, "HIT", "METRO"),
                SpecSeed("alpine_ski_slalom", "Alpine Ski Slalom", "Carve through snowy pine gates & icy moguls downhill", 0xFF38BDF8, "WINTER", "SKI"),
                SpecSeed("neon_highway_turbo", "Neon Highway Turbo", "Midnight synthwave supercar weaving through traffic lanes", 0xFFEC4899, "TURBO", "HIGHWAY"),
                SpecSeed("river_kayak_rapids", "River Kayak Rapids", "Paddle past jagged boulders & whirlpools for river stars", 0xFF06B6D4, "NATURE", "KAYAK"),
                SpecSeed("star_warp_tunnel", "Star Warp Tunnel", "Barrel through hyperspace lanes collecting energy cells", 0xFF8B5CF6, "SPACE", "WARP"),
                SpecSeed("jungle_temple_run", "Jungle Temple Sprint", "Dash past ancient stone totems & vine traps endlessly", 0xFF22C55E, "QUEST", "JUNGLE"),
                SpecSeed("desert_rally_drift", "Desert Rally Drift", "Off-road buggy racing across sand dunes & canyon rocks", 0xFFF97316, "RACING", "DESERT"),
                SpecSeed("skate_park_rush", "Skate Park Rush", "Carve ramps & rails dodging cones in urban flow", 0xFF6366F1, "STREET", "SKATE"),
                SpecSeed("ocean_jet_ski", "Ocean Jet Ski", "Skim turquoise waves dodging buoys & grabbing pearl rings", 0xFF0EA5E9, "SUMMER", "JETSKI"),
                SpecSeed("candy_cart_dash", "Candy Cart Dash", "Whimsical kid-safe cupcake rail sprint collecting sprinkles", 0xFFF472B6, "KIDS", "CANDY"),
                SpecSeed("cyber_hoverbike", "Cyber Hoverbike", "Zero-gravity neon bike weaving through holographic pylons", 0xFF14B8A6, "CYBER", "HOVER"),
                SpecSeed("mountain_bike_trail", "Mountain Bike Trail", "Steep forest ridge downhill dodging logs & roots", 0xFF16A34A, "SPORTS", "BIKE"),
                SpecSeed("night_taxi_rush", "Night Taxi Rush", "Zip down rain-slick city avenues beating the meter", 0xFFEAB308, "CITY", "TAXI"),
                SpecSeed("penguin_ice_slide", "Penguin Belly Slide", "Waddle & glide across Arctic icebergs grabbing fish", 0xFF60A5FA, "KIDS", "PENGUIN")
            )
        )

        // #113–#126 (14): BUBBLE_CANNON
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.DAILY_VIRAL,
            music = GameMusicProfile.CANDY_SPARKLE,
            artwork = GameArtworkKind.BUBBLE_CANNON,
            engine = EngineFamily.BUBBLE_CANNON,
            quick = true, kids = true,
            howTo = listOf(
                "Drag anywhere to aim the dotted trajectory laser — bank shots off left & right walls!",
                "Release to launch your orb and pop clusters of 3+ matching colors to clear the sky!"
            ),
            seeds = listOf(
                SpecSeed("ocean_bubble_pop", "Ocean Bubble Pop", "Classic pearl bubble shooter with dotted bank-shot laser", 0xFF0EA5E9, "VIRAL", "OCEAN"),
                SpecSeed("candy_orb_cannon", "Candy Orb Cannon", "Sweet gumball clusters bursting with chain reactions", 0xFFEC4899, "HIT", "CANDY"),
                SpecSeed("starlight_bubble_sky", "Starlight Bubble Sky", "Pop glowing celestial orbs beneath a midnight dome", 0xFF8B5CF6, "CALM", "STAR"),
                SpecSeed("emerald_gem_cannon", "Gem Pop Cannon", "Precision emerald & ruby cluster blasting with wall bounces", 0xFF10B981, "CLASSIC", "GEM"),
                SpecSeed("jungle_berry_pop", "Jungle Berry Pop", "Vibrant tropical fruit orbs hanging from canopy vines", 0xFF22C55E, "KIDS", "BERRY"),
                SpecSeed("pastel_cloud_bubbles", "Pastel Cloud Bubbles", "Soft low-contrast bubbles designed for soothing play", 0xFF38BDF8, "ZEN", "PASTEL"),
                SpecSeed("dragon_pearl_shooter", "Dragon Pearl Pop", "Rich ruby & gold orbs with high-multiplier drops", 0xFFEF4444, "ARCADE", "DRAGON"),
                SpecSeed("arctic_crystal_pop", "Arctic Crystal Pop", "Frosted ice spheres that chime when clusters shatter", 0xFF06B6D4, "WINTER", "ARCTIC"),
                SpecSeed("honeycomb_bubble_drop", "Honeycomb Orb Drop", "Warm amber & honey spheres clearing sticky hive rows", 0xFFF59E0B, "DAILY", "HONEY"),
                SpecSeed("neon_plasma_bubbles", "Neon Plasma Orbs", "Electric cyan & magenta orbs in an OLED dark arena", 0xFFA855F7, "OLED", "PLASMA"),
                SpecSeed("sakura_blossom_pop", "Sakura Blossom Pop", "Cherry-blossom petals floating down on every pop", 0xFFF472B6, "COZY", "SAKURA"),
                SpecSeed("solar_marble_blast", "Solar Marble Blast", "Aim planetary marbles to clear orbital rings fast", 0xFFF97316, "SPACE", "SOLAR"),
                SpecSeed("royal_crown_bubbles", "Royal Crown Orbs", "Velvet emerald & gold orb launcher with combo bonuses", 0xFFD97706, "VIP", "ROYAL"),
                SpecSeed("midnight_glow_pop", "Midnight Glow Pop", "Ultra-calm luminous bubble bursts for night flights", 0xFF6366F1, "FLIGHT", "GLOW")
            )
        )

        // #127–#138 (12): BALLZ_BOUNCE
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.ACTION_ARCADE,
            music = GameMusicProfile.CANDY_SPARKLE,
            artwork = GameArtworkKind.BALLZ_BOUNCE,
            engine = EngineFamily.BALLZ_BOUNCE,
            quick = true,
            howTo = listOf(
                "Pull back and aim the dotted trajectory line, then release to fire a stream of bouncing balls.",
                "Smash numbered blocks down to 0 before any row reaches the floor — grab +1 orbs to grow your volley!"
            ),
            seeds = listOf(
                SpecSeed("ballz_brick_volley", "Ballz Brick Volley", "Fire growing streams of ricochet balls into numbered blocks", 0xFF6366F1, "VIRAL", "BALLZ"),
                SpecSeed("prism_ricochet", "Prism Ricochet", "Neon geometric blocks shattered by rapid multi-ball streams", 0xFF06B6D4, "ARCADE", "PRISM"),
                SpecSeed("pinball_block_crush", "Pinball Block Crush", "Steel pinball volleys clacking through numbered bumper rows", 0xFFF59E0B, "CLASSIC", "PINBALL"),
                SpecSeed("laser_orb_cascade", "Laser Orb Cascade", "High-velocity plasma spheres clearing endless descending rows", 0xFFEC4899, "FAST", "LASER"),
                SpecSeed("emerald_number_smash", "Emerald Number Smash", "Calm jade numbered tiles broken with crisp angle shots", 0xFF10B981, "CALM", "EMERALD"),
                SpecSeed("gravity_marble_drop", "Gravity Marble Smash", "Chain ricochets sweeping entire rows in one turn", 0xFF8B5CF6, "PHYSICS", "GRAVITY"),
                SpecSeed("volcano_cube_blast", "Volcano Cube Blast", "Crack superheated magma cubes before they reach base", 0xFFEF4444, "HOT", "VOLCANO"),
                SpecSeed("crystal_volley_pro", "Crystal Volley Pro", "Double-density numbered bricks for tactical bank-shot fans", 0xFF0EA5E9, "PRO", "CRYSTAL"),
                SpecSeed("gold_vault_ricochet", "Gold Vault Ricochet", "Bounce gold coins through numbered safe blocks endlessly", 0xFFD97706, "HIT", "GOLD"),
                SpecSeed("arcade_spark_volley", "Arcade Spark Volley", "Retro neon cubes with escalating ball counts & combos", 0xFFF97316, "RETRO", "SPARK"),
                SpecSeed("frost_cube_breaker", "Frost Cube Breaker", "Shatter numbered glacier blocks with chilled chime SFX", 0xFF38BDF8, "CHILL", "FROST"),
                SpecSeed("cosmic_sphere_crush", "Cosmic Sphere Crush", "Deep-space numbered monoliths smashed by star streams", 0xFFA855F7, "SPACE", "COSMIC")
            )
        )

        // #139–#150 (12): MAZE_CHASE
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.ACTION_ARCADE,
            music = GameMusicProfile.ARCADE_PULSE,
            artwork = GameArtworkKind.MAZE_CHASE,
            engine = EngineFamily.MAZE_CHASE,
            quick = true, kids = true,
            howTo = listOf(
                "Swipe anywhere in 4 directions to steer smoothly through the glowing maze corridors.",
                "Eat every golden pellet to advance levels; grab large Power Orbs to stun patrolling bots!"
            ),
            seeds = listOf(
                SpecSeed("neon_maze_munch", "Neon Maze Munch", "Classic arcade dot-chomping maze with smart patrolling bots", 0xFFEAB308, "CLASSIC", "NEON"),
                SpecSeed("cheese_chase_mouse", "Cheese Chase Mouse", "Scurry through kitchen corridors collecting cheddar wedges", 0xFFF59E0B, "KIDS", "CHEESE"),
                SpecSeed("treasure_vault_run", "Treasure Vault Run", "Snatch glittering rubies across labyrinth vaults & dodge guards", 0xFFEF4444, "QUEST", "VAULT"),
                SpecSeed("cyber_grid_runner", "Cyber Grid Eater", "Swipe data-nodes across a glowing circuit maze", 0xFF06B6D4, "CYBER", "CYBER"),
                SpecSeed("ghost_castle_dash", "Spooky Castle Dash", "Collect lantern orbs in candlelit corridors avoiding specters", 0xFF8B5CF6, "ARCADE", "CASTLE"),
                SpecSeed("emerald_garden_maze", "Hedge Garden Maze", "Gather dewdrops across sunlit labyrinth hedges", 0xFF22C55E, "CALM", "GARDEN"),
                SpecSeed("space_station_escape", "Station Core Collect", "Harvest fusion cells in zero-G corridors dodging drones", 0xFF3B82F6, "SPACE", "STATION"),
                SpecSeed("candy_labyrinth", "Candy Labyrinth", "Kid-friendly pastel maze scooping jellybeans & stars", 0xFFEC4899, "KIDS", "CANDY"),
                SpecSeed("pirate_island_maze", "Pirate Gold Maze", "Plunder doubloons across sandy coves outrunning rival crew", 0xFFD97706, "PIRATE", "PIRATE"),
                SpecSeed("arctic_igloo_chase", "Arctic Fish Chase", "Dash across ice tunnels gathering fish before seals catch you", 0xFF38BDF8, "WINTER", "ARCTIC"),
                SpecSeed("ruby_mine_cart", "Ruby Mine Labyrinth", "Zip through mine shafts collecting gems & power crystals", 0xFFF97316, "RETRO", "MINE"),
                SpecSeed("zen_lantern_walk", "Lantern Night Walk", "Peaceful twilight maze lighting paper lanterns at your pace", 0xFF14B8A6, "COZY", "LANTERN")
            )
        )

        // ==================== WAVE 4: STRATEGY, TABLETOP & DICE (#151–#210, 60 games) ====================
        // #151–#168 (18): GOMOKU_BOARD
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.BOARD_BOT,
            music = GameMusicProfile.ROYAL_TABLETOP,
            artwork = GameArtworkKind.GOMOKU_STONES,
            engine = EngineFamily.GOMOKU_BOARD,
            bot = true, twoP = true, brain = true,
            howTo = listOf(
                "Tap any open intersection on the wooden board to place your stone.",
                "Connect the target number of stones in a horizontal, vertical, or diagonal line before the Bot or Player 2!"
            ),
            seeds = listOf(
                SpecSeed("gomoku_five_row", "Gomoku 5-in-a-Row", "Classic 11×11 Japanese wooden Goban duel vs tactical AI or 2P", 0xFFD97706, "AI BOT", "5|11"),
                SpecSeed("renju_master", "Renju Pro 13×13", "Tournament 13×13 five-in-a-row strategy with threat detection", 0xFFB45309, "PRO", "5|13"),
                SpecSeed("connect_six_duel", "Connect-6 Strategy", "Deep 11×11 line-building clash racing to 6 connected stones", 0xFF6366F1, "AI BOT", "6|11"),
                SpecSeed("pente_capture", "Pente Stone Clash", "Classic 9×9 five-in-a-row battle with flanking tension", 0xFF10B981, "2P / BOT", "5|9"),
                SpecSeed("mini_gomoku_9x9", "Quick Gomoku 9×9", "Fast 2-minute 9×9 Goban sprints for train commutes", 0xFF0EA5E9, "QUICK", "5|9"),
                SpecSeed("four_grid_tactics", "Four-Line Grid 7×7", "Compact 7×7 4-in-a-row board with zero gravity", 0xFFEC4899, "2P / BOT", "4|7"),
                SpecSeed("jade_stones_5", "Jade & Pearl Five", "Club-felt emerald board with polished jade & pearl stones", 0xFF14B8A6, "CLASSIC", "5|11"),
                SpecSeed("obsidian_go_line", "Obsidian Line Duel", "OLED midnight Goban with luminous gold & cyan stones", 0xFF8B5CF6, "OLED", "5|11"),
                SpecSeed("marble_connect_5", "Marble Connect Five", "Warm ivory board racing to align 5 crimson or navy marbles", 0xFFEF4444, "TABLETOP", "5|11"),
                SpecSeed("bamboo_goban_pro", "Bamboo Goban Pro", "Traditional bamboo grid vs aggressive heuristic Thinking Bot", 0xFF22C55E, "AI BOT", "5|13"),
                SpecSeed("royal_crown_5", "Royal Crown Five", "Gold-trimmed parlor board for 2-player pass-and-play", 0xFFEAB308, "2P / BOT", "5|11"),
                SpecSeed("corner_block_4", "Corner Lock 4×4", "Fast tactical 6×6 four-in-a-row sprint for all ages", 0xFFF97316, "KIDS", "4|6"),
                SpecSeed("star_alignment_5", "Star Alignment 5", "Connect 5 glowing constellations across a starfield grid", 0xFF38BDF8, "SPACE", "5|11"),
                SpecSeed("crimson_dojo_5", "Crimson Dojo Five", "High-focus stone placement duel with move counter", 0xFFDC2626, "DOJO", "5|11"),
                SpecSeed("sage_forest_5", "Sage Forest Stones", "Calming woodland stone duel with crisp wood-clack SFX", 0xFF16A34A, "CALM", "5|9"),
                SpecSeed("diamond_six_grid", "Diamond Six Grid", "13×13 marathon connecting 6 gemstones in any direction", 0xFFA855F7, "DEEP", "6|13"),
                SpecSeed("amber_cross_4", "Amber Cross Four", "Rapid 8×8 four-in-a-row clashes with instant rematch", 0xFFF59E0B, "QUICK", "4|8"),
                SpecSeed("zen_pebble_five", "Zen Pebble Five", "Minimalist slate & river pebbles in timeless 5-in-a-row", 0xFF64748B, "ZEN", "5|9")
            )
        )

        // #169–#182 (14): HEX_TERRITORY
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.BOARD_BOT,
            music = GameMusicProfile.ROYAL_TABLETOP,
            artwork = GameArtworkKind.HEX_TERRITORY,
            engine = EngineFamily.HEX_TERRITORY,
            bot = true, twoP = true, brain = true,
            howTo = listOf(
                "Tap any unclaimed tile to claim territory and flip orthogonally adjacent weaker opponent clusters.",
                "Control more territory than the Thinking Bot or Player 2 when the board fills up!"
            ),
            seeds = listOf(
                SpecSeed("hex_bridge_conquest", "Hex Bridge War", "Claim connected territory tiles to dominate the 7×7 map", 0xFF0EA5E9, "AI BOT", "7"),
                SpecSeed("island_empire", "Island Empire 2P", "Expand your coastal kingdom against a rival strategist", 0xFF10B981, "2P / BOT", "7"),
                SpecSeed("crystal_territory", "Crystal Territory", "Capture glowing violet & gold crystal hex zones", 0xFF8B5CF6, "STRATEGY", "6"),
                SpecSeed("border_clash_pro", "Border Clash 8×8", "Large 8×8 tactical frontier control vs Thinking Bot", 0xFFEF4444, "DEEP", "8"),
                SpecSeed("honeycomb_claim", "Honeycomb Claim", "Golden hive expansion duel with chain territory flips", 0xFFF59E0B, "CLASSIC", "7"),
                SpecSeed("viking_fjord_claim", "Fjord Territory", "Nordic clan border expansion on a frosted 7×7 map", 0xFF38BDF8, "QUEST", "7"),
                SpecSeed("neon_sector_war", "Neon Sector War", "Cyberpunk grid takeover with electric territory pulses", 0xFFEC4899, "CYBER", "6"),
                SpecSeed("emerald_kingdom", "Emerald Kingdom", "Build the largest continuous emerald realm vs Bot", 0xFF22C55E, "AI BOT", "7"),
                SpecSeed("dune_oasis_control", "Oasis Control", "Capture desert oases & flank rival caravans in 6×6", 0xFFD97706, "QUICK", "6"),
                SpecSeed("coral_reef_claim", "Coral Reef Claim", "Expand colorful reef colonies in a tranquil sea grid", 0xFF06B6D4, "CALM", "6"),
                SpecSeed("shogun_provinces", "Shogun Provinces", "Claim feudal provinces across an 8×8 tactical map", 0xFFDC2626, "PRO", "8"),
                SpecSeed("star_sector_dom", "Star Sector Control", "Claim galactic quadrants & outflank rival starfleets", 0xFF6366F1, "SPACE", "7"),
                SpecSeed("autumn_orchard_war", "Orchard Harvest 2P", "Cozy pass-and-play meadow claim with maple accents", 0xFFF97316, "2P / BOT", "6"),
                SpecSeed("royal_tiles_duel", "Royal Tiles Duel", "Elegant gold & navy territory capture for quick breaks", 0xFFEAB308, "QUICK", "6")
            )
        )

        // #183–#196 (14): TOWER_DEFENSE
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.BOARD_BOT,
            music = GameMusicProfile.ARCADE_PULSE,
            artwork = GameArtworkKind.TOWER_DEFENSE,
            engine = EngineFamily.TOWER_DEFENSE,
            brain = true,
            howTo = listOf(
                "Tap glowing build pads along the winding road to deploy Archer, Frost, or Cannon towers.",
                "Earn gold from defeated invaders to upgrade defenses and survive endless escalating waves!"
            ),
            seeds = listOf(
                SpecSeed("kingdom_path_td", "Kingdom Path TD", "Build arrow, frost & cannon towers along the royal road", 0xFFD97706, "STRATEGY", "KINGDOM"),
                SpecSeed("cyber_laser_td", "Cyber Laser TD", "Defend the mainframe with neon pulse & cryo turrets", 0xFF06B6D4, "SCI-FI", "CYBER"),
                SpecSeed("frost_spire_td", "Frost Spire Defense", "Slow glacier raiders with ice obelisks & mortar blasts", 0xFF38BDF8, "WINTER", "FROST"),
                SpecSeed("pirate_bay_td", "Pirate Cove Cannons", "Guard the harbor treasure with broadside coastal batteries", 0xFFEF4444, "PIRATE", "PIRATE"),
                SpecSeed("astro_core_td", "Astro Core Defense", "Protect the starbase from alien swarms with plasma coils", 0xFF8B5CF6, "SPACE", "ASTRO"),
                SpecSeed("jungle_totem_td", "Jungle Totem TD", "Place ancient dart & ember totems along river bends", 0xFF22C55E, "JUNGLE", "JUNGLE"),
                SpecSeed("desert_fort_td", "Desert Oasis Fort", "Defend canyon trade routes with sunbeam & boulder towers", 0xFFF59E0B, "DESERT", "DESERT"),
                SpecSeed("candy_castle_td", "Candy Castle TD", "Whimsical kid-friendly frost & gumdrop defense waves", 0xFFEC4899, "KIDS", "CANDY"),
                SpecSeed("volcano_gate_td", "Volcano Gate TD", "Hold the magma bridge with obsidian & lightning spires", 0xFFF97316, "HOT", "VOLCANO"),
                SpecSeed("emerald_glade_td", "Emerald Glade TD", "Elven woodland archers & crystal slowing runes", 0xFF10B981, "FANTASY", "GLADE"),
                SpecSeed("steam_clockwork_td", "Clockwork Bastion", "Brass gear turrets & shock cannons defending the citadel", 0xFFB45309, "RETRO", "STEAM"),
                SpecSeed("midnight_citadel_td", "Midnight Citadel", "Low-glare OLED dark tower defense for night flights", 0xFF6366F1, "OLED", "MIDNIGHT"),
                SpecSeed("coral_atoll_td", "Coral Reef Defense", "Protect the pearl lagoon with tide & sonic towers", 0xFF14B8A6, "OCEAN", "CORAL"),
                SpecSeed("royal_siege_td", "Royal Siege Endless", "High-gold marathon waves for master TD tacticians", 0xFFEAB308, "ENDLESS", "ROYAL")
            )
        )

        // #197–#210 (14): DICE_STRATEGY
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.BOARD_BOT,
            music = GameMusicProfile.ROYAL_TABLETOP,
            artwork = GameArtworkKind.DICE_PAIR,
            engine = EngineFamily.DICE_STRATEGY,
            twoP = true, quick = true, kids = true,
            howTo = listOf(
                "Tap Roll Dice to tumble the animated 3D pip dice with crisp wooden rattle SFX.",
                "Push your luck for huge multiplier combos or Bank your points safely before busting!"
            ),
            seeds = listOf(
                SpecSeed("farkle_10000", "Farkle 10,000 Dice", "Classic push-your-luck 6-dice scoring with hot-dice rerolls", 0xFFD97706, "CLASSIC", "FARKLE"),
                SpecSeed("pig_dice_push", "Pig Dice Push", "Fast 2-dice push-your-luck race to 100 points vs Bot or 2P", 0xFFEC4899, "QUICK", "PIG"),
                SpecSeed("shut_the_box", "Shut the Box 1–9", "Roll twin dice & flip matching numbered wooden tiles shut", 0xFF10B981, "PUB", "SHUTBOX"),
                SpecSeed("ship_captain_crew", "Ship Captain Crew", "Roll 6-5-4 in sequence then maximize cargo dice in 3 rolls", 0xFF0EA5E9, "PIRATE", "SHIP"),
                SpecSeed("midnight_1_4_24", "Midnight 1-4-24", "Lock a 1 and a 4 then race for the highest 4-dice sum", 0xFF6366F1, "CLUB", "MIDNIGHT"),
                SpecSeed("generala_five_dice", "Generala 5-Dice", "South American 5-dice poker combos racing for 5-of-a-kind", 0xFFF97316, "CLASSIC", "GENERALA"),
                SpecSeed("balut_voyage_dice", "Balut Dice Score", "Strategic 5-dice categories from Straight to Full House", 0xFF8B5CF6, "DEEP", "BALUT"),
                SpecSeed("greed_dice_5000", "Greed 5,000 Dice", "High-stakes 5-dice banking duel with rising risk", 0xFFEF4444, "FAST", "GREED"),
                SpecSeed("chicago_dice_11", "Chicago 11 Rounds", "Hit target sums 2 through 12 across 11 brisk rounds", 0xFFEAB308, "QUICK", "CHICAGO"),
                SpecSeed("bunco_party_dice", "Bunco Triple Party", "Match round target numbers on 3 dice for instant Buncos", 0xFF14B8A6, "PARTY", "BUNCO"),
                SpecSeed("liars_roll_solo", "Royal Dice Ladder", "Climb dice target milestones with streak bonus multipliers", 0xFFB45309, "VIP", "LADDER"),
                SpecSeed("cosmic_dice_rush", "Cosmic Dice Rush", "Neon dice combos with shield tokens & endless levels", 0xFF38BDF8, "ARCADE", "COSMIC"),
                SpecSeed("lucky_seven_dice", "Lucky Seven Bank", "Score big on 7s & doubles while avoiding snake-eyes busts", 0xFF22C55E, "2P / BOT", "SEVEN"),
                SpecSeed("tavern_high_roll", "Tavern High Roll", "Classic tabletop wooden dice duel with best-of-5 rounds", 0xFFA855F7, "2P / BOT", "TAVERN")
            )
        )

        // ==================== WAVE 5: SPATIAL LOGIC, OPTICS & GRIDS (#211–#280, 70 games) ====================
        // #211–#225 (15): LASER_OPTICS
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.LOGIC_GRID,
            music = GameMusicProfile.LOGIC_LOFI,
            artwork = GameArtworkKind.LASER_MIRROR,
            engine = EngineFamily.LASER_OPTICS,
            brain = true, kids = true,
            howTo = listOf(
                "Tap any mirror tile on the optics bench to rotate it 90° (/ ↔ \\).",
                "Guide the live glowing laser beam from the Emitter into the Target Crystal to clear endless levels!"
            ),
            seeds = listOf(
                SpecSeed("prism_laser_lab", "Prism Laser Lab", "Rotate 45° mirrors to guide live beams into crystal targets", 0xFF06B6D4, "LOGIC", "5"),
                SpecSeed("mirror_vault_optics", "Mirror Vault Optics", "Crack laser-guarded bank vaults by redirecting beams cleanly", 0xFF6366F1, "BRAIN", "5"),
                SpecSeed("neon_beam_maze", "Neon Beam Maze", "Bounce electric magenta beams across dark obsidian grids", 0xFFEC4899, "OLED", "6"),
                SpecSeed("solar_relay_grid", "Solar Relay Grid", "Route golden sunlight mirrors to power desert collectors", 0xFFEAB308, "CALM", "5"),
                SpecSeed("crystal_refraction", "Crystal Refraction", "Align sapphire mirrors through multi-turn chamber mazes", 0xFF0EA5E9, "PUZZLE", "6"),
                SpecSeed("emerald_laser_grid", "Emerald Laser Grid", "Precision emerald beams threading obstacle blocks", 0xFF10B981, "LOGIC", "6"),
                SpecSeed("starlight_mirrors", "Starlight Mirrors", "Guide silver starlight beams across nocturnal 5×5 boards", 0xFF8B5CF6, "ZEN", "5"),
                SpecSeed("arctic_ice_beam", "Arctic Ice Beam", "Reflect frosted cyan rays around glacial wall blocks", 0xFF38BDF8, "CHILL", "5"),
                SpecSeed("ruby_photon_lab", "Ruby Photon Lab", "High-intensity ruby laser routing across 6×6 optics tables", 0xFFEF4444, "PRO", "6"),
                SpecSeed("temple_sun_mirrors", "Temple Sun Mirrors", "Ancient sandstone mirrors lighting hidden pyramid altars", 0xFFD97706, "QUEST", "5"),
                SpecSeed("cyber_fiber_optics", "Cyber Fiber Optics", "Route high-speed data pulses from server to terminal", 0xFF14B8A6, "CYBER", "6"),
                SpecSeed("rainbow_ray_studio", "Rainbow Ray Studio", "Vibrant kid-friendly mirror puzzles with glowing chimes", 0xFFA855F7, "KIDS", "5"),
                SpecSeed("submarine_sonar_ray", "Sonar Mirror Grid", "Bounce deep-sea sonar pulses around canyon ridges", 0xFF3B82F6, "OCEAN", "5"),
                SpecSeed("amber_lighthouse", "Lighthouse Optics", "Aim coastal Fresnel mirrors to light harbor beacons", 0xFFF97316, "COZY", "5"),
                SpecSeed("quantum_beam_7x7", "Quantum Optics 7×7", "Deep 7×7 mirror circuits for grandmaster logic solvers", 0xFF22C55E, "MASTER", "7")
            )
        )

        // #226–#240 (15): ICE_SLIDE_MAZE
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.LOGIC_GRID,
            music = GameMusicProfile.LOGIC_LOFI,
            artwork = GameArtworkKind.ICE_SLIDE,
            engine = EngineFamily.ICE_SLIDE_MAZE,
            brain = true, quick = true, kids = true,
            howTo = listOf(
                "Swipe Up, Down, Left, or Right anywhere on the board to launch your slider.",
                "You glide smoothly until hitting a wall or stone — plan bounces to stop exactly on the Golden Star!"
            ),
            seeds = listOf(
                SpecSeed("glacier_glide_maze", "Glacier Glide", "Swipe to skate frictionless ice corridors to the star portal", 0xFF38BDF8, "LOGIC", "GLACIER"),
                SpecSeed("robot_ricochet", "Robot Ricochet", "Launch a workshop bot bouncing off bumper walls to the dock", 0xFF6366F1, "CLASSIC", "ROBOT"),
                SpecSeed("magma_crystal_dash", "Magma Stone Dash", "Glide an obsidian orb across volcanic pathways to the rune", 0xFFEF4444, "HOT", "MAGMA"),
                SpecSeed("penguin_slide_puzzle", "Penguin Ice Puzzle", "Slide baby penguin around snow boulders to reach home", 0xFF0EA5E9, "KIDS", "PENGUIN"),
                SpecSeed("dune_drift_puzzle", "Desert Dune Drift", "Surf golden sand paths banking off sandstone pillars", 0xFFF59E0B, "QUEST", "DUNE"),
                SpecSeed("cyber_pulse_slide", "Cyber Pulse Slide", "Zip data packets across frictionless circuit rails", 0xFF14B8A6, "CYBER", "CYBER"),
                SpecSeed("emerald_temple_slide", "Temple Stone Slide", "Navigate jade floor traps using minimal par swipes", 0xFF10B981, "BRAIN", "TEMPLE"),
                SpecSeed("star_comet_drift", "Comet Drift Maze", "Bounce a luminous comet between asteroid bumpers to the warp", 0xFF8B5CF6, "SPACE", "COMET"),
                SpecSeed("candy_mint_glide", "Mint Frost Glide", "Sweet peppermint rink sliding to the cupcake star", 0xFFEC4899, "KIDS", "CANDY"),
                SpecSeed("marble_labyrinth_pro", "Marble Wall Slide", "Crisp wooden labyrinth with steel marble slide physics", 0xFFD97706, "CLASSIC", "MARBLE"),
                SpecSeed("neon_puck_puzzle", "Neon Puck Slide", "Hockey-puck puzzle boards banking into the glowing goal", 0xFF06B6D4, "ARCADE", "PUCK"),
                SpecSeed("forest_dew_slide", "Forest Dew Glide", "Roll a raindrop across lotus pads to the golden bloom", 0xFF22C55E, "CALM", "DEW"),
                SpecSeed("royal_chess_glide", "Rook Slide Maze", "Chess-rook style orthogonal gliding to capture the star", 0xFFEAB308, "CHESS", "ROOK"),
                SpecSeed("midnight_orbit_slide", "Orbit Rail Slide", "Low-glare OLED dark glide puzzles for flight focus", 0xFFA855F7, "OLED", "ORBIT"),
                SpecSeed("zen_pebble_glide", "Zen Stone Glide", "Tranquil stone gliding on raked sand with soft chimes", 0xFF64748B, "ZEN", "ZEN")
            )
        )

        // #241–#255 (15): GRID_DEDUCTION
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.LOGIC_GRID,
            music = GameMusicProfile.LOGIC_LOFI,
            artwork = GameArtworkKind.LOGIC_NUMBERS,
            engine = EngineFamily.GRID_DEDUCTION,
            brain = true,
            howTo = listOf(
                "Tap a cell then tap a number (1..N) to fill each row and column with unique digits.",
                "Satisfy every Latin-square uniqueness rule and inequality/sum clue to unlock the next level!"
            ),
            seeds = listOf(
                SpecSeed("futoshiki_5x5", "Futoshiki 5×5", "Latin square deduction with crisp < and > inequality clues", 0xFF0EA5E9, "LOGIC", "FUTO|5"),
                SpecSeed("calcudoku_4x4", "Calcudoku 4×4", "Fast math-cage Latin grids for crisp 2-minute commutes", 0xFF6366F1, "MATH", "CALCU|4"),
                SpecSeed("calcudoku_5x5", "Calcudoku 5×5 Pro", "5×5 arithmetic sum & product cages with instant checks", 0xFF8B5CF6, "PRO", "CALCU|5"),
                SpecSeed("latin_square_4x4", "Latin Square 4×4", "Pure color-coded 4×4 uniqueness grids great for beginners", 0xFF10B981, "KIDS", "LATIN|4"),
                SpecSeed("latin_square_5x5", "Latin Square 5×5", "Clean 5×5 number grids with zero duplicate rows/columns", 0xFF14B8A6, "DAILY", "LATIN|5"),
                SpecSeed("latin_square_6x6", "Latin Square 6×6", "Deep 6×6 deduction grids with unlimited seeded levels", 0xFF3B82F6, "DEEP", "LATIN|6"),
                SpecSeed("skyscrapers_4x4", "Skyscrapers 4×4", "Deduce building heights from outer visibility tower counts", 0xFFD97706, "BRAIN", "SKY|4"),
                SpecSeed("skyscrapers_5x5", "Skyscrapers 5×5", "Architectural 5×5 visibility puzzles for logic purists", 0xFFF59E0B, "PRO", "SKY|5"),
                SpecSeed("magic_sum_grid", "Magic Sum 4×4", "Balance row, column & diagonal sums across numbered tiles", 0xFFEC4899, "MATH", "MAGIC|4"),
                SpecSeed("futoshiki_4x4_quick", "Quick Futoshiki 4×4", "Breezy 60-second inequality puzzles with gentle hints", 0xFF38BDF8, "QUICK", "FUTO|4"),
                SpecSeed("killer_mini_4x4", "Killer Mini 4×4", "Sum-tagged sub-blocks combining Sudoku & arithmetic", 0xFFEF4444, "DAILY", "CALCU|4"),
                SpecSeed("diagonal_latin_5x5", "X-Latin 5×5", "Unique digits in every row, column, AND both diagonals", 0xFFA855F7, "HARD", "LATIN|5"),
                SpecSeed("binary_balance_6x6", "Takuzu Binary 6×6", "Balance 1s and 2s with no three identical in a row", 0xFF22C55E, "LOGIC", "BIN|6"),
                SpecSeed("star_zone_5x5", "Star Grid 5×5", "Place balanced logic digits with clean visual conflict checks", 0xFFEAB308, "BRAIN", "LATIN|5"),
                SpecSeed("kenken_blitz", "KenKen Blitz", "Rapid arithmetic cage puzzles with endless level scaling", 0xFFF97316, "HIT", "CALCU|4")
            )
        )

        // #256–#268 (13): FLIP_SYMMETRY
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.LOGIC_GRID,
            music = GameMusicProfile.LOGIC_LOFI,
            artwork = GameArtworkKind.FLIP_LIGHTS,
            engine = EngineFamily.FLIP_SYMMETRY,
            brain = true, quick = true, kids = true,
            howTo = listOf(
                "Tap any tile to toggle its pattern group (Cross, X-Diagonal, Row+Col, or Knight jump).",
                "Turn every single tile luminous gold within minimal moves to advance endlessly!"
            ),
            seeds = listOf(
                SpecSeed("diagonal_pulse_flip", "Diagonal X-Flip", "Each tap flips the tile and its 4 diagonal neighbors", 0xFF6366F1, "LOGIC", "DIAG|5"),
                SpecSeed("knight_flip_grid", "Chess Knight Flip", "Each tap toggles the tile plus all L-shaped knight targets", 0xFFD97706, "CHESS", "KNIGHT|5"),
                SpecSeed("row_col_circuit", "Row+Col Power Flip", "Flip entire rows & columns at once to light the circuit", 0xFF06B6D4, "BRAIN", "ROWCOL|4"),
                SpecSeed("mini_lights_4x4", "Quick Lights 4×4", "Fast 4×4 cross-toggle glow boards for rapid commutes", 0xFFEAB308, "QUICK", "CROSS|4"),
                SpecSeed("prism_color_cycle", "3-Color Prism Cycle", "Cycle tiles across Emerald → Cyan → Gold to unify the grid", 0xFF10B981, "PRO", "CROSS|4"),
                SpecSeed("neon_matrix_toggle", "Neon Matrix 5×5", "Luminous OLED circuit toggles with exact move par", 0xFFEC4899, "OLED", "CROSS|5"),
                SpecSeed("mirror_flip_studio", "Mirror Flip 5×5", "Tapping left also mirrors right — balance both halves!", 0xFF8B5CF6, "SYMMETRY", "MIRROR|5"),
                SpecSeed("diamond_burst_flip", "Diamond Burst Flip", "Toggles a 3×3 block around your tap to illuminate all gems", 0xFF38BDF8, "PUZZLE", "BOX3|5"),
                SpecSeed("lantern_garden_flip", "Lantern Glow Flip", "Light every garden lantern with soft marimba chimes", 0xFFF59E0B, "CALM", "CROSS|4"),
                SpecSeed("solar_panel_align", "Solar Panel Align", "Flip angled panels until the whole array glows golden", 0xFFF97316, "DAILY", "DIAG|4"),
                SpecSeed("emerald_circuit_6", "Circuit Board 6×6", "Deep 6×6 electrical toggle puzzle for logic masters", 0xFF22C55E, "MASTER", "CROSS|6"),
                SpecSeed("star_constellation_flip", "Starlight Switch", "Ignite dark constellations in minimal taps", 0xFFA855F7, "SPACE", "DIAG|5"),
                SpecSeed("ruby_vault_locks", "Vault Dial Locks", "Unlock synchronized cross-tumblers to crack endless vaults", 0xFFEF4444, "QUEST", "ROWCOL|5")
            )
        )

        // #269–#280 (12): PATTERN_CONNECT
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.LOGIC_GRID,
            music = GameMusicProfile.LOGIC_LOFI,
            artwork = GameArtworkKind.NODE_BRIDGES,
            engine = EngineFamily.PATTERN_CONNECT,
            brain = true,
            howTo = listOf(
                "Tap two aligned island nodes (same row or column) to add a bridge (tap again for a double bridge, or clear).",
                "Match every island's exact bridge count so all nodes glow Emerald to win!"
            ),
            seeds = listOf(
                SpecSeed("hashi_bridges", "Hashi Islands", "Classic Japanese bridge-connecting logic with single & double spans", 0xFF0EA5E9, "CLASSIC", "HASHI"),
                SpecSeed("circuit_node_link", "Circuit Node Link", "Wire numbered microchips with exact copper trace counts", 0xFF10B981, "CYBER", "CIRCUIT"),
                SpecSeed("constellation_links", "Constellation Links", "Connect numbered stars across midnight skies into exact networks", 0xFF8B5CF6, "SPACE", "STARS"),
                SpecSeed("subway_line_builder", "Metro Line Builder", "Link numbered transit hubs without crossing tracks", 0xFFF59E0B, "CITY", "METRO"),
                SpecSeed("power_grid_connect", "Power Grid Relay", "Balance numbered substations with high-voltage cables", 0xFFEAB308, "LOGIC", "POWER"),
                SpecSeed("island_ferry_routes", "Island Ferry Routes", "Chart sea lanes linking tropical islands to exact berth totals", 0xFF06B6D4, "OCEAN", "FERRY"),
                SpecSeed("neural_synapse_link", "Neural Link Logic", "Connect brain nodes to exact synapse targets cleanly", 0xFFEC4899, "BRAIN", "NEURAL"),
                SpecSeed("railway_junctions", "Railway Junctions", "Build single & twin iron tracks between mountain depots", 0xFFD97706, "TABLETOP", "RAIL"),
                SpecSeed("crystal_web_nodes", "Crystal Web Nodes", "Weave luminous amethyst beams between numbered prisms", 0xFFA855F7, "CALM", "CRYSTAL"),
                SpecSeed("harbor_bridges", "Harbor Timber Spans", "Warm wooden bridge puzzles built for calm flight sessions", 0xFFB45309, "COZY", "HARBOR"),
                SpecSeed("laser_relay_nodes", "Photon Relay Web", "Route exact beam counts between orbital relay satellites", 0xFF38BDF8, "SCI-FI", "PHOTON"),
                SpecSeed("emerald_vine_link", "Garden Vine Bridges", "Grow single & double ivy bridges between garden stones", 0xFF22C55E, "ZEN", "GARDEN")
            )
        )

        // ==================== WAVE 6: WORDS, CIPHER & OFFLINE TRIVIA (#281–#345, 65 games) ====================
        // #281–#298 (18): BOGGLE_SWIPE
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.WORD_CIPHER,
            music = GameMusicProfile.WORD_CAFE,
            artwork = GameArtworkKind.WORD_WHEEL,
            engine = EngineFamily.BOGGLE_SWIPE,
            quick = true, brain = true,
            howTo = listOf(
                "Touch and drag continuously across adjacent letter tiles (horizontal, vertical, or diagonal) to spell words.",
                "Find the target hidden words on the 4×4 board to clear the stage and advance endlessly!"
            ),
            seeds = listOf(
                SpecSeed("boggle_word_swipe", "Word Swipe 4×4", "Continuous finger-drag letter grid hunting hidden English words", 0xFF10B981, "HIT", "CLASSIC"),
                SpecSeed("travel_word_hunt", "Travel Word Swipe", "Aviation, flights & world-journey words in a 4×4 swipe grid", 0xFF0EA5E9, "TRAVEL", "TRAVEL"),
                SpecSeed("animal_safari_swipe", "Animal Safari Swipe", "Trace wild creatures & pets across lush green letter tiles", 0xFF22C55E, "KIDS", "ANIMALS"),
                SpecSeed("chef_kitchen_swipe", "Chef Kitchen Swipe", "Swipe tasty dishes, fruits & spices from a cozy 4×4 board", 0xFFF97316, "FOOD", "FOOD"),
                SpecSeed("nature_trail_words", "Nature Trail Swipe", "Discover forests, rivers & seasons with glowing trails", 0xFF14B8A6, "CALM", "NATURE"),
                SpecSeed("space_lexicon_swipe", "Space Lexicon Swipe", "Trace planets, stars & orbits across a cosmic letter matrix", 0xFF8B5CF6, "SPACE", "SPACE"),
                SpecSeed("ocean_voyage_words", "Ocean Voyage Words", "Swipe coastal & marine vocabulary across turquoise tiles", 0xFF06B6D4, "OCEAN", "OCEAN"),
                SpecSeed("music_notes_swipe", "Music Studio Swipe", "Find instruments, rhythms & genres in an acoustic café grid", 0xFFEC4899, "MUSIC", "MUSIC"),
                SpecSeed("sports_arena_swipe", "Sports Arena Swipe", "Trace championship sports & gear in rapid 4×4 rounds", 0xFFEF4444, "SPORTS", "SPORTS"),
                SpecSeed("science_lab_swipe", "Science Lab Swipe", "Hunt atoms, forces & elements across crisp cobalt tiles", 0xFF3B82F6, "STEM", "SCIENCE"),
                SpecSeed("color_palette_swipe", "Color & Art Swipe", "Trace vivid shades, brushes & studio terms cleanly", 0xFFA855F7, "ART", "ART"),
                SpecSeed("weather_sky_swipe", "Sky & Weather Swipe", "Swipe clouds, storms & breezes in a calming blue grid", 0xFF38BDF8, "DAILY", "WEATHER"),
                SpecSeed("royal_castle_swipe", "Kingdom Quest Swipe", "Discover crowns, knights & legends across gold-trimmed tiles", 0xFFD97706, "QUEST", "KINGDOM"),
                SpecSeed("city_commute_swipe", "Commute Word Rush", "Brisk 2-minute word swipe rounds tuned for trains", 0xFF6366F1, "QUICK", "CITY"),
                SpecSeed("garden_bloom_swipe", "Garden Bloom Swipe", "Trace flowers, herbs & trees across warm botanical tiles", 0xFF16A34A, "COZY", "GARDEN"),
                SpecSeed("tech_coder_swipe", "Tech & Code Swipe", "Swipe computing, robotics & gadget words offline", 0xFF64748B, "TECH", "TECH"),
                SpecSeed("cozy_home_swipe", "Cozy Home Swipe", "Warm everyday words for relaxing evening wordplay", 0xFFEAB308, "CALM", "HOME"),
                SpecSeed("word_master_blitz", "Word Master Blitz", "Endless curated vocabulary grids with rising word goals", 0xFFDC2626, "PRO", "MASTER")
            )
        )

        // #299–#315 (17): ANAGRAM_SCRAMBLE
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.WORD_CIPHER,
            music = GameMusicProfile.WORD_CAFE,
            artwork = GameArtworkKind.ANAGRAM_TILES,
            engine = EngineFamily.ANAGRAM_SCRAMBLE,
            quick = true, kids = true, brain = true,
            howTo = listOf(
                "Tap scrambled letter tiles in order to build the hidden word using the helpful clue.",
                "Use Shuffle or Hint anytime — every solved word boosts your streak and endless level!"
            ),
            seeds = listOf(
                SpecSeed("anagram_sprint", "Anagram Sprint", "Unscramble crisp 5–7 letter words with instant category clues", 0xFF10B981, "CLASSIC", "GENERAL"),
                SpecSeed("missing_vowels_lab", "Missing Vowels", "Rebuild everyday words from consonant skeletons & clues", 0xFF6366F1, "BRAIN", "VOWELS"),
                SpecSeed("word_ladder_climb", "Word Ladder Climb", "Solve linked word steps climbing higher with every clue", 0xFFF59E0B, "DAILY", "LADDER"),
                SpecSeed("synonym_scramble", "Synonym Scramble", "Unscramble the exact matching synonym from crisp tiles", 0xFF0EA5E9, "VOCAB", "SYNONYM"),
                SpecSeed("antonym_flip", "Opposite Word Flip", "Decode the exact opposite word from scrambled tiles", 0xFFEC4899, "QUICK", "ANTONYM"),
                SpecSeed("compound_words_mix", "Compound Words", "Assemble 2-part compound words from crisp wooden tiles", 0xFFD97706, "KIDS", "COMPOUND"),
                SpecSeed("world_cities_jumble", "World Cities Jumble", "Unscramble famous capitals & landmarks worldwide", 0xFF38BDF8, "TRAVEL", "CITIES"),
                SpecSeed("animal_jumble_kids", "Animal Word Jumble", "Kid-friendly animal spelling scrambles with fun hints", 0xFF22C55E, "KIDS", "ANIMALS"),
                SpecSeed("foodie_scramble", "Foodie Word Mix", "Unscramble global cuisines, fruits & desserts fast", 0xFFF97316, "FOOD", "FOOD"),
                SpecSeed("space_jumble_lab", "Cosmic Word Jumble", "Unscramble galaxies, planets & astronomy terms", 0xFF8B5CF6, "SPACE", "SPACE"),
                SpecSeed("movie_genre_jumble", "Cinema Word Mix", "Decode classic film & theatre terms with zero Wi-Fi", 0xFFEF4444, "ARTS", "CINEMA"),
                SpecSeed("ocean_life_jumble", "Ocean Life Jumble", "Unscramble whales, coral & deep-sea explorers", 0xFF06B6D4, "OCEAN", "OCEAN"),
                SpecSeed("sports_star_jumble", "Sports Word Mix", "Unscramble athletics, courts & tournament terms", 0xFF16A34A, "SPORTS", "SPORTS"),
                SpecSeed("music_melody_jumble", "Music Term Jumble", "Decode instruments, chords & tempo terms from tiles", 0xFFA855F7, "MUSIC", "MUSIC"),
                SpecSeed("science_spark_mix", "Science Term Mix", "Unscramble physics, chemistry & biology vocabulary", 0xFF3B82F6, "STEM", "SCIENCE"),
                SpecSeed("proverb_word_fill", "Proverb Word Fill", "Unscramble the missing keystone word in timeless sayings", 0xFFB45309, "WISDOM", "PROVERB"),
                SpecSeed("daily_six_letters", "Six-Letter Master", "Tactile 6-letter wooden tile scrambles for word pros", 0xFF14B8A6, "PRO", "SIX")
            )
        )

        // #316–#345 (30): OFFLINE_TRIVIA
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.WORD_CIPHER,
            music = GameMusicProfile.WORD_CAFE,
            artwork = GameArtworkKind.TRIVIA_GLOBE,
            engine = EngineFamily.OFFLINE_TRIVIA,
            quick = true, brain = true,
            howTo = listOf(
                "Read each offline question and tap the right answer — build hot streaks for bonus points!",
                "Use your 50/50 lifeline on tricky rounds and climb unlimited mastery levels without Wi-Fi."
            ),
            seeds = listOf(
                SpecSeed("trivia_world_capitals", "World Capitals Quiz", "Test capital cities across every continent 100% offline", 0xFF0EA5E9, "GEO", "CAPITALS"),
                SpecSeed("trivia_country_flags", "Country Flags Quiz", "Identify iconic national flags & regional emblems", 0xFF3B82F6, "FLAGS", "FLAGS"),
                SpecSeed("trivia_science_lab", "Science & Physics", "Atoms, gravity, chemistry & breakthroughs in crisp rounds", 0xFF6366F1, "STEM", "SCIENCE"),
                SpecSeed("trivia_space_cosmos", "Space & Astronomy", "Planets, moons, black holes & historic space missions", 0xFF8B5CF6, "SPACE", "SPACE"),
                SpecSeed("trivia_world_history", "World History", "Ancient empires, explorers & pivotal historical eras", 0xFFD97706, "HISTORY", "HISTORY"),
                SpecSeed("trivia_animal_kingdom", "Animal Kingdom Quiz", "Wildlife records, habitats & amazing creature facts", 0xFF22C55E, "NATURE", "ANIMALS"),
                SpecSeed("trivia_riddles_vault", "Classic Riddles", "Clever lateral-thinking riddles with 4 witty choices", 0xFFA855F7, "RIDDLE", "RIDDLES"),
                SpecSeed("trivia_emoji_movies", "Emoji Movie Decode", "Crack iconic movie titles hidden inside emoji clues", 0xFFEC4899, "FUN", "EMOJI"),
                SpecSeed("trivia_sports_legends", "Sports & Olympics", "World Cup, Olympics, tennis, cricket & athletics trivia", 0xFFEF4444, "SPORTS", "SPORTS"),
                SpecSeed("trivia_food_world", "World Cuisine Quiz", "Signature dishes, spices & culinary origins worldwide", 0xFFF97316, "FOOD", "FOOD"),
                SpecSeed("trivia_tech_inventions", "Tech & Inventions", "Who invented what — from printing press to microchips", 0xFF14B8A6, "TECH", "TECH"),
                SpecSeed("trivia_human_body", "Human Body & Health", "Bones, organs, senses & fascinating biology trivia", 0xFF10B981, "BIO", "BODY"),
                SpecSeed("trivia_music_classics", "Music & Instruments", "Composers, instruments, scales & legendary anthems", 0xFFF59E0B, "MUSIC", "MUSIC"),
                SpecSeed("trivia_literature", "Books & Literature", "Classic authors, mythical epics & famous first lines", 0xFFB45309, "BOOKS", "BOOKS"),
                SpecSeed("trivia_ocean_deep", "Oceans & Marine Life", "Trenches, coral reefs, tides & deep-sea wonders", 0xFF06B6D4, "OCEAN", "OCEAN"),
                SpecSeed("trivia_landmarks", "World Landmarks", "Match iconic monuments & UNESCO wonders to countries", 0xFFEAB308, "TRAVEL", "LANDMARKS"),
                SpecSeed("trivia_mythology", "World Mythology", "Greek, Norse, Egyptian & Asian myths & legendary heroes", 0xFFDC2626, "MYTH", "MYTH"),
                SpecSeed("trivia_earth_weather", "Earth & Weather", "Volcanoes, clouds, rivers, peaks & climate wonders", 0xFF38BDF8, "EARTH", "EARTH"),
                SpecSeed("trivia_art_masters", "Art & Architecture", "Painters, movements, sculptures & museum treasures", 0xFFF472B6, "ART", "ART"),
                SpecSeed("trivia_inventions_year", "Timeline Challenge", "Pinpoint which breakthrough came first in history", 0xFF64748B, "TIME", "HISTORY"),
                SpecSeed("trivia_uk_europe", "UK & Europe Quiz", "British & European capitals, rivers, heritage & culture", 0xFF3B82F6, "EUROPE", "CAPITALS"),
                SpecSeed("trivia_currencies", "World Currencies", "Match Yen, Pound, Franc, Rupee & global currencies", 0xFF16A34A, "MONEY", "LANDMARKS"),
                SpecSeed("trivia_dino_prehistoric", "Dinosaurs & Fossils", "Triassic to Cretaceous giants & paleontology facts", 0xFF22C55E, "KIDS", "ANIMALS"),
                SpecSeed("trivia_english_idioms", "English Idioms", "Decode clever idioms & origins of everyday phrases", 0xFF10B981, "WORDS", "RIDDLES"),
                SpecSeed("trivia_chemistry_elem", "Periodic Table Quiz", "Match element symbols (Au, Fe, Na, He) to elements", 0xFF6366F1, "CHEM", "SCIENCE"),
                SpecSeed("trivia_aviation_flight", "Aviation & Flight", "Airport codes, aircraft history & flight science", 0xFF0EA5E9, "FLIGHT", "TECH"),
                SpecSeed("trivia_logic_paradox", "Quick Logic Quizzes", "Short verbal & mathematical brainteasers on the go", 0xFF8B5CF6, "IQ", "RIDDLES"),
                SpecSeed("trivia_cinema_oscars", "Cinema & Directors", "Award-winning films, characters & silver-screen history", 0xFFEC4899, "FILM", "EMOJI"),
                SpecSeed("trivia_general_mix", "Pub Quiz All-Rounder", "Balanced 10-question general knowledge pub quiz offline", 0xFFD97706, "PUB", "GENERAL"),
                SpecSeed("trivia_kids_wonder", "Kids Wonder Quiz", "Bright, encouraging curiosity quiz for ages 6–12", 0xFFF59E0B, "KIDS", "ANIMALS")
            )
        )

        // ==================== WAVE 7: CARDS, CASINO & MAHJONG (#346–#395, 50 games) ====================
        // #346–#361 (16): BLACKJACK_CASINO
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.CARDS_ARCADE,
            music = GameMusicProfile.CASINO_VELVET,
            artwork = GameArtworkKind.BLACKJACK_CARDS,
            engine = EngineFamily.BLACKJACK_CASINO,
            quick = true,
            howTo = listOf(
                "Tap Deal, then Hit, Stand, or Double Down to beat the Dealer without going over 21 (or predict Higher/Lower).",
                "Build your virtual chip bankroll across endless felt tables — 100% offline with zero real money!"
            ),
            seeds = listOf(
                SpecSeed("blackjack_21_club", "Blackjack 21 Club", "Classic emerald-felt 21 with Hit, Stand & Double Down", 0xFF10B981, "CLASSIC", "BJ21"),
                SpecSeed("pontoon_british_21", "British Pontoon", "Classic 5-card trick 21 with velvet parlor styling", 0xFFD97706, "VIP", "BJ21"),
                SpecSeed("spanish_21_gold", "Spanish 21 Gold", "Fast action 21 with instant blackjack bonus payouts", 0xFFEAB308, "CASINO", "BJ21"),
                SpecSeed("high_low_streak", "Hi-Lo Card Streak", "Predict whether the next card is Higher or Lower to stack multipliers", 0xFF3B82F6, "QUICK", "HILO"),
                SpecSeed("red_or_black_rush", "Red or Black Rush", "Rapid suit-color intuition streak with escalating chips", 0xFFEF4444, "FAST", "REDBLACK"),
                SpecSeed("casino_war_duel", "Card War Duel", "Classic high-card battle with thrilling War tie-breakers", 0xFFF97316, "CLASSIC", "WAR"),
                SpecSeed("baccarat_punto", "Baccarat Velvet", "Compare Player vs Banker hands racing closest to 9", 0xFF8B5CF6, "CLUB", "BACCARAT"),
                SpecSeed("acey_deucey_spread", "In-Between Spread", "Predict if the center card lands strictly between two dealt cards", 0xFF06B6D4, "CARD", "BETWEEN"),
                SpecSeed("blackjack_vegas_strip", "Vegas Strip 21", "High-roller obsidian table with crisp card slide SFX", 0xFFEC4899, "OLED", "BJ21"),
                SpecSeed("blackjack_turbo_hand", "Turbo 21 Express", "Zero-delay 1-hand blackjack built for 60-second breaks", 0xFF14B8A6, "QUICK", "BJ21"),
                SpecSeed("monte_carlo_21", "Monte Carlo 21", "Riviera midnight navy felt with brushed gold chips", 0xFF6366F1, "VIP", "BJ21"),
                SpecSeed("royal_hi_lo_pro", "Royal Hi-Lo Pro", "Chain 10 correct card predictions to sweep the trophy", 0xFFA855F7, "STREAK", "HILO"),
                SpecSeed("lucky_nine_baccarat", "Lucky Nine Draw", "Fast 2-card natural 9 draws with velvet jazz music", 0xFF22C55E, "CALM", "BACCARAT"),
                SpecSeed("suit_hunter_duel", "Suit Hunter Cards", "Call the next suit or color to multiply your chip stack", 0xFF38BDF8, "QUICK", "REDBLACK"),
                SpecSeed("captain_war_cards", "Admiral Card War", "Deck-to-deck naval high-card battles with double stakes", 0xFFB45309, "2P / BOT", "WAR"),
                SpecSeed("gold_spread_cards", "Golden Spread", "Master odds between wide and narrow card gaps", 0xFFF59E0B, "MATH", "BETWEEN")
            )
        )

        // #362–#379 (18): SOLITAIRE_VARIANTS
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.CARDS_ARCADE,
            music = GameMusicProfile.CASINO_VELVET,
            artwork = GameArtworkKind.SOLITAIRE_FAN,
            engine = EngineFamily.SOLITAIRE_VARIANTS,
            brain = true, quick = true,
            howTo = listOf(
                "Tap exposed cards that match the rule (Adjacent ±1 rank in Golf, Sum-to-13 in Pyramid, or Matching Pairs).",
                "Draw from the Stock pile whenever stuck and clear the entire tableau to level up!"
            ),
            seeds = listOf(
                SpecSeed("golf_solitaire_pro", "Golf Solitaire", "Clear 7 columns by chaining cards ±1 rank from the waste", 0xFF10B981, "CLASSIC", "GOLF"),
                SpecSeed("pyramid_13_cards", "Pyramid 13 Solitaire", "Pair two cards totaling 13 (Kings clear solo!) to flatten the pyramid", 0xFFD97706, "HIT", "PYRAMID13"),
                SpecSeed("elevens_pair_clear", "Elevens Solitaire", "Clear 3×3 card grids by pairing ranks that sum to 11", 0xFF3B82F6, "QUICK", "ELEVENS"),
                SpecSeed("monte_carlo_pairs", "Monte Carlo Pairs", "Match adjacent same-rank cards across a 5×5 velvet grid", 0xFFEC4899, "CLASSIC", "PAIRS"),
                SpecSeed("bowling_solitaire", "Bowling Solitaire", "Knock down 10 card pins in crisp rank runs per frame", 0xFFF97316, "UNIQUE", "GOLF"),
                SpecSeed("aces_up_patience", "Aces Up Patience", "Clear lower cards of matching suits leaving only 4 Aces", 0xFF8B5CF6, "DEEP", "GOLF"),
                SpecSeed("royal_pyramid_gold", "Golden Pyramid 13", "Sunlit sandstone pyramid card clearing with undo support", 0xFFEAB308, "CALM", "PYRAMID13"),
                SpecSeed("emerald_golf_club", "Emerald Club Golf", "Wrap-around King↔Ace Golf Solitaire on club felt", 0xFF14B8A6, "CLUB", "GOLF"),
                SpecSeed("tens_match_cards", "Tens Clear Cards", "Fast pair-to-10 card clearing for relaxed flights", 0xFF06B6D4, "QUICK", "ELEVENS"),
                SpecSeed("accordion_pairs", "Velvet Pairs 5×5", "Clean pair-matching card solitaire with combo streaks", 0xFFA855F7, "COZY", "PAIRS"),
                SpecSeed("sunset_peaks_golf", "Sunset Peaks Cards", "Warm twilight ±1 card chain clearing with streak score", 0xFFEF4444, "DAILY", "GOLF"),
                SpecSeed("clock_patience_12", "Twelve O'Clock Cards", "Match & clear face-up ranks around the dial cleanly", 0xFF6366F1, "CLASSIC", "PAIRS"),
                SpecSeed("obsidian_pyramid", "Obsidian Pyramid", "Low-glare OLED dark Pyramid 13 built for night play", 0xFF38BDF8, "OLED", "PYRAMID13"),
                SpecSeed("clover_elevens", "Clover Elevens", "Smooth 11-sum card puzzles with instant deal & undo", 0xFF22C55E, "CALM", "ELEVENS"),
                SpecSeed("crown_pair_clear", "Crown Pair Clear", "Spot identical ranks quickly across a 4×5 court grid", 0xFFB45309, "QUICK", "PAIRS"),
                SpecSeed("island_golf_cards", "Island Golf Cards", "Breezy coastal ±1 card runs with soothing chime SFX", 0xFF0EA5E9, "VACAY", "GOLF"),
                SpecSeed("ruby_sum_13", "Ruby Sum-13", "Fast arithmetic card pairing with unlimited levels", 0xFFDC2626, "MATH", "PYRAMID13"),
                SpecSeed("zen_card_pairs", "Zen Card Patience", "Unrushed pair-clearing patience with velvet lounge music", 0xFF64748B, "ZEN", "PAIRS")
            )
        )

        // #380–#395 (16): TILE_MATCH_3D
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.CARDS_ARCADE,
            music = GameMusicProfile.CASINO_VELVET,
            artwork = GameArtworkKind.MAHJONG_STACK,
            engine = EngineFamily.TILE_MATCH_3D,
            quick = true, kids = true, brain = true,
            howTo = listOf(
                "Tap any unblocked top tile to move it to your 7-slot collector tray (or tap 2 matching free Mahjong tiles).",
                "Match 3 identical tiles in the tray to pop them cleanly — clear the entire stacked board to advance!"
            ),
            seeds = listOf(
                SpecSeed("mahjong_zen_garden", "Mahjong Zen Stack", "Layered ivory Mahjong tiles with triple-match tray clearing", 0xFF14B8A6, "HIT", "MAHJONG"),
                SpecSeed("triple_tile_match", "Triple Tile Match", "Viral 3-tile collector tray puzzle with endless layouts", 0xFF6366F1, "VIRAL", "TRIPLE"),
                SpecSeed("fruit_tile_stack", "Fruit Tile Stack", "Juicy stacked orchard tiles with crisp combo pops", 0xFFEF4444, "KIDS", "FRUIT"),
                SpecSeed("gem_domino_stack", "Gem Tile Stack", "Match triples of sparkling sapphires, rubies & emeralds", 0xFFEC4899, "COLOR", "GEMS"),
                SpecSeed("zodiac_mahjong", "Zodiac Mahjong", "Celestial gold symbols layered in balanced pyramids", 0xFFEAB308, "CLASSIC", "ZODIAC"),
                SpecSeed("tea_house_tiles", "Tea House Tiles", "Warm bamboo & blossom ceramic tiles with soothing chimes", 0xFF22C55E, "COZY", "TEA"),
                SpecSeed("ocean_shell_match", "Ocean Shell Match", "Collect matching starfish, shells & pearls from layered trays", 0xFF0EA5E9, "CALM", "OCEAN"),
                SpecSeed("bakery_cake_tiles", "Bakery Treat Tiles", "Match triples of croissants, tarts & donuts offline", 0xFFF97316, "KIDS", "BAKERY"),
                SpecSeed("space_badge_tiles", "Space Emblem Tiles", "Stack rockets, moons & rings across cosmic layers", 0xFF8B5CF6, "SPACE", "SPACE"),
                SpecSeed("flower_bloom_tiles", "Flower Bloom Stack", "Botanical lotus, rose & sunflower tile triples", 0xFFF472B6, "ZEN", "FLOWER"),
                SpecSeed("animal_tile_party", "Animal Tile Stack", "Cute geometric fox, owl & panda tiles for all ages", 0xFF10B981, "KIDS", "ANIMAL"),
                SpecSeed("ancient_rune_tiles", "Ancient Rune Stack", "Carved stone temple glyphs in multi-layer ruins", 0xFFD97706, "QUEST", "RUNES"),
                SpecSeed("winter_flake_tiles", "Winter Frost Tiles", "Crystalline snowflakes & pine icons in cool icy layers", 0xFF38BDF8, "WINTER", "WINTER"),
                SpecSeed("music_icon_tiles", "Melody Tile Match", "Pair & triple-clear treble clefs, harps & drums", 0xFFA855F7, "MUSIC", "MUSIC"),
                SpecSeed("royal_crest_mahjong", "Royal Crest Mahjong", "Gold-rimmed ivory tiles on classic emerald felt", 0xFFB45309, "VIP", "ROYAL"),
                SpecSeed("midnight_tile_zen", "Midnight Tile Zen", "Ultra-calm dark tile matching with zero timer pressure", 0xFF06B6D4, "OLED", "MIDNIGHT")
            )
        )

        // ==================== WAVE 8: SPORTS, PHYSICS & 2P PARTY (#396–#435, 40 games) ====================
        // #396–#417 (22): PHYSICS_LAUNCH
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.PARTY_PHYSICS,
            music = GameMusicProfile.ARCADE_PULSE,
            artwork = GameArtworkKind.BOWLING_PINS,
            engine = EngineFamily.PHYSICS_LAUNCH,
            quick = true, kids = true,
            howTo = listOf(
                "Pull back on the launcher orb/ball to aim your trajectory arc and power meter.",
                "Release to launch with real 2D physics — knock down pins, hit bullseyes, and clear endless stages!"
            ),
            seeds = listOf(
                SpecSeed("bowling_alley_swipe", "Bowling Alley Swipe", "Flick curved spin shots down glossy maple lanes for Strikes", 0xFF3B82F6, "SPORTS", "BOWLING"),
                SpecSeed("archery_wind_aim", "Archery Wind Aim", "Draw bowstrings compensating for crosswind to nail gold 10s", 0xFF22C55E, "SPORTS", "ARCHERY"),
                SpecSeed("slingshot_castle", "Slingshot Castle", "Pull & launch boulders toppling wooden forts & targets", 0xFFF97316, "PHYSICS", "SLING"),
                SpecSeed("curling_ice_slide", "Curling Ice Slide", "Slide granite stones smoothly into the center bullseye house", 0xFF38BDF8, "WINTER", "CURLING"),
                SpecSeed("paper_plane_glider", "Paper Plane Glide", "Launch folded gliders through floating gold sky rings", 0xFF0EA5E9, "KIDS", "PLANE"),
                SpecSeed("disc_golf_park", "Disc Golf Park", "Curve flying discs around trees into chain baskets", 0xFF10B981, "OUTDOOR", "DISC"),
                SpecSeed("skeeball_arcade", "Skee-Ball Classic", "Roll wooden balls up the ramp into 50 & 100-pt rings", 0xFFD97706, "ARCADE", "SKEE"),
                SpecSeed("cornhole_bag_toss", "Cornhole Bag Toss", "Arc weighted beanbags cleanly into the board hole", 0xFFEF4444, "PARTY", "TOSS"),
                SpecSeed("snowball_target_fun", "Snowball Target", "Lob snowballs at moving winter targets for streaks", 0xFF06B6D4, "KIDS", "SNOW"),
                SpecSeed("rocket_orbit_launch", "Rocket Orbit Launch", "Slingshot tiny probes through star gates cleanly", 0xFF8B5CF6, "SPACE", "ROCKET"),
                SpecSeed("shuffleboard_club", "Shuffleboard Club", "Slide weighted brass pucks into the 10-point end zone", 0xFFB45309, "PUB", "CURLING"),
                SpecSeed("cannon_pirate_aim", "Pirate Cannon Aim", "Arc iron cannonballs splashing floating target buoys", 0xFFDC2626, "PIRATE", "SLING"),
                SpecSeed("golf_chip_shot", "Golf Chip Challenge", "Loft delicate wedge chips onto the island green pin", 0xFF16A34A, "GOLF", "TOSS"),
                SpecSeed("basketball_trick_arc", "Trick Shot Arc", "Bank high-arcing shots off floating backboard walls", 0xFFF59E0B, "TRICK", "SLING"),
                SpecSeed("bottle_knock_fair", "Fairground Knockdown", "Topple stacked carnival cans in 3 crisp throws", 0xFFEC4899, "CLASSIC", "BOWLING"),
                SpecSeed("boomerang_ring_hit", "Boomerang Rings", "Sweep glowing arcs tagging floating target crystals", 0xFFA855F7, "ACTION", "DISC"),
                SpecSeed("bocce_lawn_roll", "Bocce Lawn Roll", "Roll polished balls closest to the white pallino jack", 0xFF22C55E, "CALM", "CURLING"),
                SpecSeed("neon_golf_putt", "Neon Trick Putt", "Glow-in-the-dark ricochet launches through portal gates", 0xFF6366F1, "OLED", "SKEE"),
                SpecSeed("cup_pong_offline", "Table Cup Toss", "Bounce ping-pong arcs cleanly into pyramid cups", 0xFFEF4444, "PARTY", "TOSS"),
                SpecSeed("dart_balloon_pop", "Balloon Dart Pop", "Pop drifting pastel carnival balloons with pin-point aims", 0xFFF472B6, "KIDS", "ARCHERY"),
                SpecSeed("catapult_siege_aim", "Catapult Range", "Calculate launch power to smash distant shield targets", 0xFFD97706, "QUEST", "SLING"),
                SpecSeed("stone_skip_lake", "Lake Stone Skip", "Launch flat pebbles at low angles for record skips", 0xFF14B8A6, "ZEN", "PLANE")
            )
        )

        // #418–#435 (18): SPLIT_PARTY_2P
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.PARTY_PHYSICS,
            music = GameMusicProfile.ARCADE_PULSE,
            artwork = GameArtworkKind.SPLIT_ARENA_2P,
            engine = EngineFamily.SPLIT_PARTY_2P,
            twoP = true, quick = true, kids = true,
            howTo = listOf(
                "Choose 2P Same-Screen or vs Bot: Player 1 controls the bottom half, Player 2 controls the top half!",
                "React first, mash fast, or match the live prompt first to score points and win the cup!"
            ),
            seeds = listOf(
                SpecSeed("reaction_duel_2p", "Reaction Duel 2P", "Wait for GO! then tap faster than your rival on one screen", 0xFF38BDF8, "2P / BOT", "REACT"),
                SpecSeed("tug_of_war_2p", "Tug of War 2P", "Frantic split-screen rope-pulling battle vs friend or Bot", 0xFFEF4444, "2P / BOT", "TUG"),
                SpecSeed("math_race_2p", "Math Sprint 2P", "First player to tap the right quick-math answer wins the round", 0xFF6366F1, "2P / BOT", "MATH2P"),
                SpecSeed("color_clash_2p", "Color Match 2P", "Spot the matching target color faster in split-screen mode", 0xFFEC4899, "2P / BOT", "COLOR2P"),
                SpecSeed("tap_sprint_2p", "100m Tap Sprint 2P", "Rapid rhythm tapping race down a neon stadium track", 0xFF22C55E, "2P / BOT", "TUG"),
                SpecSeed("wild_west_draw_2p", "Quick Draw 2P", "Hold steady until the golden signal flashes — draw first!", 0xFFD97706, "2P / BOT", "REACT"),
                SpecSeed("boxing_timing_2p", "Boxing Timing 2P", "Land crisp counter-punches the instant the guard drops", 0xFFDC2626, "2P / BOT", "REACT"),
                SpecSeed("arm_wrestle_2p", "Arm Wrestle 2P", "Power-surge split-screen push battle with live meter", 0xFFF97316, "2P / BOT", "TUG"),
                SpecSeed("emoji_spot_2p", "Symbol Spot 2P", "First player to tap the matching glowing symbol scores", 0xFFA855F7, "KIDS 2P", "COLOR2P"),
                SpecSeed("laser_shield_2p", "Laser Reflex 2P", "Raise your shield on the exact flash frame to reflect", 0xFF06B6D4, "2P / BOT", "REACT"),
                SpecSeed("sushi_grab_2p", "Sushi Grab 2P", "Grab the target plate first when it flashes on the belt", 0xFFF59E0B, "FUN 2P", "COLOR2P"),
                SpecSeed("rocket_boost_2p", "Rocket Boost 2P", "Pump fuel faster to push your rival rocket off-screen", 0xFF8B5CF6, "SPACE 2P", "TUG"),
                SpecSeed("number_duel_2p", "Quick Sum 2P", "Head-to-head mental addition showdown on one device", 0xFF0EA5E9, "BRAIN 2P", "MATH2P"),
                SpecSeed("fencing_lunge_2p", "Fencing Lunge 2P", "Precision split-screen timing duel — false starts cost a point!", 0xFF14B8A6, "SPORTS 2P", "REACT"),
                SpecSeed("snow_push_2p", "Snowball Push 2P", "Roll a giant snowball across center line before your rival", 0xFF60A5FA, "KIDS 2P", "TUG"),
                SpecSeed("shape_flash_2p", "Shape Flash 2P", "Tap instantly when both center shapes match identically", 0xFF10B981, "QUICK 2P", "COLOR2P"),
                SpecSeed("multiply_clash_2p", "Times Duel 2P", "Split-screen multiplication face-off for students & friends", 0xFFEAB308, "EDU 2P", "MATH2P"),
                SpecSeed("party_cup_2p", "Mini Party Cup 2P", "Best-of-5 mixed reflex & speed championship on one phone", 0xFFEC4899, "CUP 2P", "REACT")
            )
        )

        // ==================== WAVE 9: BRAIN TRAINING, MEMORY & MATH (#436–#470, 35 games) ====================
        // #436–#455 (20): COGNITIVE_GYM
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.BRAIN_MEMORY,
            music = GameMusicProfile.BRAIN_FOCUS,
            artwork = GameArtworkKind.BRAIN_SPARK,
            engine = EngineFamily.COGNITIVE_GYM,
            quick = true, brain = true,
            howTo = listOf(
                "Follow the live cognitive prompt (tap the INK color in Stroop, repeat numbered tiles in Chimp Memory, or spot the odd tile).",
                "Each clean round raises your Focus IQ level endlessly — great for daily 2-minute brain workouts!"
            ),
            seeds = listOf(
                SpecSeed("stroop_color_clash", "Stroop Color Clash", "Tap the INK color, not the written word — classic brain test", 0xFFEC4899, "IQ", "STROOP"),
                SpecSeed("chimp_number_test", "Chimp Number Memory", "Memorize flashing numbered squares then tap 1→N from memory", 0xFF6366F1, "MEMORY", "CHIMP"),
                SpecSeed("schulte_speed_grid", "Schulte Speed Grid", "Tap 1 through 16 in strict order as fast as your eyes scan", 0xFF0EA5E9, "FOCUS", "SCHULTE"),
                SpecSeed("odd_one_out_vision", "Odd-One-Out Shade", "Spot the single subtly different hue tile in rising grids", 0xFF10B981, "VISION", "ODD"),
                SpecSeed("simon_color_matrix", "Simon Color Pulse", "Watch glowing color pads light up and echo the sequence", 0xFFEAB308, "CLASSIC", "SIMON"),
                SpecSeed("n_back_working_mem", "1-Back Memory Check", "Tap Match if the current glowing shape matches the previous one", 0xFF8B5CF6, "BRAIN", "NBACK"),
                SpecSeed("pattern_tile_recall", "Matrix Pattern Recall", "Memorize the lit constellation for 2s then tap every tile", 0xFF06B6D4, "MEMORY", "MATRIX"),
                SpecSeed("speed_color_sort", "Chroma Focus Test", "Rapid Stroop color-word separation with rising streak speed", 0xFFF97316, "FAST", "STROOP"),
                SpecSeed("visual_scan_25", "Schulte Pro 5×5", "Peripheral-vision speed reading across a 5×5 numbered grid", 0xFF3B82F6, "PRO", "SCHULTE"),
                SpecSeed("hue_master_eye", "Hue Master Vision", "Fine-grained color sensitivity training with endless rounds", 0xFF14B8A6, "ART", "ODD"),
                SpecSeed("sequence_echo_pro", "Audio Sequence Echo", "Repeat growing musical color sequences with pure tones", 0xFFA855F7, "AUDIO", "SIMON"),
                SpecSeed("grid_flash_memory", "Flash Tile Memory", "Brief visual flash recall expanding from 4 to 12 tiles", 0xFF22C55E, "DAILY", "MATRIX"),
                SpecSeed("number_order_sprint", "Ascending Sprint", "Tap scattered numbers from smallest to largest rapidly", 0xFFD97706, "QUICK", "CHIMP"),
                SpecSeed("symbol_n_back", "Symbol Stream Back", "Track consecutive matching symbols for sharp attention", 0xFFEF4444, "FOCUS", "NBACK"),
                SpecSeed("pastel_shade_spot", "Pastel Shade Spot", "Low-contrast gentle hue discrimination for relaxed play", 0xFFF472B6, "CALM", "ODD"),
                SpecSeed("pilot_cockpit_scan", "Pilot Scan 4×4", "Rapid instrument-number scanning tuned for reaction speed", 0xFF38BDF8, "SPEED", "SCHULTE"),
                SpecSeed("word_ink_reflex", "Word vs Ink Reflex", "Beat your personal best streak on color-word interference", 0xFFDC2626, "BRAIN", "STROOP"),
                SpecSeed("star_memory_grid", "Star Memory Grid", "Recall glowing night-sky star positions cleanly", 0xFF6366F1, "SPACE", "MATRIX"),
                SpecSeed("kids_memory_pad", "Rainbow Echo Pads", "Kid-friendly glowing musical memory pads with gentle pace", 0xFFF59E0B, "KIDS", "SIMON"),
                SpecSeed("zen_focus_recall", "Zen Tile Recall", "Unrushed working-memory recall with soothing chime feedback", 0xFF10B981, "ZEN", "CHIMP")
            )
        )

        // #456–#470 (15): MATH_BLITZ
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.BRAIN_MEMORY,
            music = GameMusicProfile.BRAIN_FOCUS,
            artwork = GameArtworkKind.MATH_EQUATION,
            engine = EngineFamily.MATH_BLITZ,
            quick = true, brain = true, kids = true,
            howTo = listOf(
                "Solve the live math prompt using the 4 crisp answer choices (or True/False).",
                "Chain 5 correct answers in a row to level up and scale smoothly to harder challenges!"
            ),
            seeds = listOf(
                SpecSeed("mental_math_sprint", "Mental Math Sprint", "Rapid mixed addition, subtraction & multiplication rounds", 0xFF6366F1, "BRAIN", "MIXED"),
                SpecSeed("times_table_turbo", "Times Table Turbo", "Master 2× through 15× multiplication with instant feedback", 0xFF0EA5E9, "EDU", "MUL"),
                SpecSeed("addition_rush", "Addition Rush", "Crisp mental addition chains scaling smoothly with your level", 0xFF10B981, "KIDS", "ADD"),
                SpecSeed("subtraction_dash", "Subtraction Dash", "Fast clean subtraction drills with streak multipliers", 0xFFF97316, "QUICK", "SUB"),
                SpecSeed("division_precision", "Division Precision", "Exact whole-number division puzzles with zero remainders", 0xFF8B5CF6, "MATH", "DIV"),
                SpecSeed("number_sequence_iq", "Number Sequence IQ", "Spot the next number in arithmetic, square & Fibonacci series", 0xFFD97706, "IQ", "SEQ"),
                SpecSeed("equation_missing_x", "Find Missing X", "Solve crisp algebraic equations like 3x + 4 = 19 mentally", 0xFFEC4899, "ALGEBRA", "ALG"),
                SpecSeed("prime_hunter_lab", "Prime Number Lab", "Identify which candidate is a true prime number fast", 0xFF14B8A6, "PRO", "PRIME"),
                SpecSeed("percentage_pro", "Percentage Pro", "Quick real-world % calculations (15% of 80, 25% of 120)", 0xFF3B82F6, "USEFUL", "PCT"),
                SpecSeed("binary_decoder_math", "Binary to Decimal", "Convert 4-bit & 5-bit binary codes into decimal numbers", 0xFF06B6D4, "TECH", "BIN"),
                SpecSeed("roman_numeral_lab", "Roman Numeral Lab", "Decode XIV, XLII, and XCIV into modern numbers offline", 0xFFB45309, "CLASSIC", "ROMAN"),
                SpecSeed("square_root_blitz", "Squares & Roots", "Master perfect squares & square roots from 1² to 25²", 0xFFEAB308, "STEM", "SQ"),
                SpecSeed("fraction_compare", "Fraction Greater", "Pick the larger fraction at a glance (3/5 vs 5/8)", 0xFF22C55E, "EDU", "FRAC"),
                SpecSeed("true_false_math", "True or False Math", "Lightning-fast equation verification for 1-minute sprints", 0xFFEF4444, "FAST", "TF"),
                SpecSeed("kids_counting_stars", "Kids Math Stars", "Encouraging single-digit sums crafted for ages 5–9", 0xFFF472B6, "KIDS", "KIDS")
            )
        )

        // ==================== WAVE 10: MUSIC INSTRUMENTS & CREATIVE ZEN (#471–#500, 30 games) ====================
        // #471–#484 (14): MUSIC_INSTRUMENT
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.ANTISTRESS_ZEN,
            music = GameMusicProfile.ZEN_SPA,
            artwork = GameArtworkKind.PIANO_KEYS,
            engine = EngineFamily.MUSIC_INSTRUMENT,
            kids = true,
            howTo = listOf(
                "Tap keys, pads, or sequencer grid cells to play real synthesized harmonies offline!",
                "Switch scales or hit Play Loop on the 8-step beat studio — zero ads, zero latency."
            ),
            seeds = listOf(
                SpecSeed("grand_piano_studio", "Grand Piano Studio", "Full octave playable piano keys with crisp harmonic synthesis", 0xFF6366F1, "MUSIC", "PIANO"),
                SpecSeed("kalimba_thumb_harp", "Kalimba Thumb Harp", "Warm wooden African thumb-piano tines tuned in C major", 0xFFD97706, "COZY", "KALIMBA"),
                SpecSeed("rainbow_xylophone", "Rainbow Xylophone", "Bright color-coded bars perfect for kids & melody play", 0xFFEC4899, "KIDS", "XYLO"),
                SpecSeed("lofi_beat_sequencer", "Lo-Fi Beat Maker", "Tap an 8-step × 4-track pattern grid to loop calm beats", 0xFF8B5CF6, "STUDIO", "SEQ"),
                SpecSeed("steel_hang_drum", "Steel Hang Drum", "Resonant circular handpan pads tuned to soothing D minor", 0xFF14B8A6, "ZEN", "HANDPAN"),
                SpecSeed("tibetan_singing_bowls", "Singing Bowls Spa", "Deep meditative harmonic bronze bowls for instant calm", 0xFFEAB308, "SPA", "BOWLS"),
                SpecSeed("acoustic_harp_strings", "Celtic Harp Strings", "Pluck luminous golden pentatonic harp strings freely", 0xFF10B981, "CALM", "KALIMBA"),
                SpecSeed("synth_pad_studio", "Ambient Synth Pads", "Lush polyphonic chord triggers in an OLED dark cockpit", 0xFF06B6D4, "OLED", "PIANO"),
                SpecSeed("rhythm_drum_pads", "Pocket Drum Pads", "8 tactile percussive & tonal beat pads with zero latency", 0xFFEF4444, "BEATS", "SEQ"),
                SpecSeed("glass_marimba_zen", "Crystal Marimba", "Sparkling glass-chime keys tuned for effortless melodies", 0xFF38BDF8, "ASMR", "XYLO"),
                SpecSeed("lullaby_music_box", "Lullaby Music Box", "Delicate wind-up music box chimes for bedtime flights", 0xFFF472B6, "SLEEP", "KALIMBA"),
                SpecSeed("pentatonic_chime_pad", "Pentatonic Zen Pad", "Every note harmonizes beautifully — impossible to hit a wrong note", 0xFF22C55E, "ZEN", "HANDPAN"),
                SpecSeed("chiptune_sequencer", "8-Bit Beat Studio", "Build catchy retro arcade chiptune loops on an 8-step grid", 0xFFF97316, "RETRO", "SEQ"),
                SpecSeed("chord_organ_lounge", "Chord Organ Lounge", "Warm café Rhodes keys & harmonic intervals on tap", 0xFFB45309, "JAZZ", "PIANO")
            )
        )

        // #485–#500 (16): CREATIVE_ZEN_CANVAS
        list += buildGroup(
            startNum = list.size + 1,
            category = GameCategory.ANTISTRESS_ZEN,
            music = GameMusicProfile.ZEN_SPA,
            artwork = GameArtworkKind.PIXEL_CANVAS,
            engine = EngineFamily.CREATIVE_ZEN_CANVAS,
            kids = true,
            howTo = listOf(
                "Tap or drag freely on the interactive studio canvas — zero timers, zero game-overs, zero ads.",
                "Pick vibrant palettes, launch fireworks, paint pixel art, or spin hypnotic spirographs!"
            ),
            seeds = listOf(
                SpecSeed("pixel_art_studio", "Pixel Art Canvas", "Paint crisp 12×12 retro pixel art sprites with color swatches", 0xFFEC4899, "ART", "PIXEL"),
                SpecSeed("fireworks_night_sky", "Fireworks Night Sky", "Tap anywhere over the skyline to burst colorful sparkler shows", 0xFFF59E0B, "ZEN", "FIREWORKS"),
                SpecSeed("spirograph_curve_lab", "Spirograph Lab", "Adjust gear ratios & watch hypnotic geometric curves blossom", 0xFF8B5CF6, "ART", "SPIRO"),
                SpecSeed("slime_squish_pad", "Slime Squish Pad", "Drag & stretch glossy neon jelly blobs that wobble softly back", 0xFF10B981, "ASMR", "SLIME"),
                SpecSeed("star_constellation_art", "Star Painter", "Tap & connect glowing stars to draw your own midnight myths", 0xFF38BDF8, "CALM", "STARS"),
                SpecSeed("raindrop_window_zen", "Raindrop Window", "Watch & tap gentle raindrops gliding down a cozy twilight pane", 0xFF0EA5E9, "SLEEP", "RAIN"),
                SpecSeed("campfire_embers_zen", "Campfire Embers", "Tap logs to send warm glowing golden sparks drifting skyward", 0xFFF97316, "COZY", "FIREWORKS"),
                SpecSeed("kaleidoscope_ribbon", "Kaleidoscope Ribbon", "Continuous 6-way glowing neon ribbons dancing as you drag", 0xFFA855F7, "ART", "SPIRO"),
                SpecSeed("magnetic_filings_toy", "Magnetic Field Toy", "Drag your finger to pull hundreds of luminous particles smoothly", 0xFF06B6D4, "PHYSICS", "SLIME"),
                SpecSeed("mosaic_tile_designer", "Mosaic Tile Studio", "Craft colorful Mediterranean 12×12 ceramic tile patterns", 0xFFD97706, "CRAFT", "PIXEL"),
                SpecSeed("lava_lamp_float", "Lava Lamp Float", "Tap floating warm wax orbs to split, merge & drift calmly", 0xFFEF4444, "RELAX", "SLIME"),
                SpecSeed("aurora_sky_painter", "Aurora Sky Painter", "Sweep Northern Lights ribbons across a polar night sky", 0xFF14B8A6, "ZEN", "STARS"),
                SpecSeed("chalkboard_doodle", "Chalkboard Pixel Pad", "Kid-safe bright chalk squares with instant one-tap erase", 0xFF22C55E, "KIDS", "PIXEL"),
                SpecSeed("lantern_sky_release", "Sky Lantern Release", "Tap to launch glowing paper lanterns floating peacefully upward", 0xFFEAB308, "PEACE", "FIREWORKS"),
                SpecSeed("origami_pattern_art", "Geometric Fold Art", "Explore symmetric triangular kaleidoscopes with soothing hues", 0xFF6366F1, "DESIGN", "SPIRO"),
                SpecSeed("snowglobe_shake_zen", "Winter Snowglobe", "Tap & drag to swirl glistening snowflakes inside a calm globe", 0xFF60A5FA, "WINTER", "RAIN")
            )
        )

        // #501–#1000: Wave 11–18 Viral Hit & Curated Studio Expansion (deduplicated strictly against #1–#500)
        val seenTitles = list.map { it.title }.toMutableSet()
        val seenIds = list.map { it.id }.toMutableSet()
        val next500 = GameCatalogExpansion1000.buildNext500(startNum = list.size + 1).map { g ->
            var safeTitle = g.title
            var n = 2
            while (safeTitle in seenTitles) {
                safeTitle = "${g.title} Studio"
                if (safeTitle in seenTitles) safeTitle = "${g.title} Pro $n"
                n++
            }
            seenTitles += safeTitle
            seenIds += g.id
            if (safeTitle == g.title) g else g.copy(title = safeTitle)
        }
        list += next500

        // #1001–#5000: Wave 19–40 Complete 5,000-Game 10-Pillar Expansion across all 40 Core Engines
        list += GameCatalogExpansion5000.buildNext4000(
            startNum = list.size + 1,
            existingTitles = seenTitles,
            existingIds = seenIds
        )

        list.toList()
    }

    private val byIdMap: Map<String, VaultGame> by lazy { allGames.associateBy { it.id } }

    fun byId(id: String): VaultGame? = byIdMap[id]
    fun fromId(id: String): VaultGame = byIdMap[id] ?: allGames.first()
    fun fromLegacy(gameId: GameId): VaultGame = byIdMap[gameId.id] ?: allGames.first()
    fun byCategory(category: GameCategory): List<VaultGame> = allGames.filter { it.category == category }
    fun byTab(tab: VaultTab): List<VaultGame> = when (tab) {
        VaultTab.HOME -> allGames
        else -> allGames.filter { it.category.tab == tab }
    }
}
