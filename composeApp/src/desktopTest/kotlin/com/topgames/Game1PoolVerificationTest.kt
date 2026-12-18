package com.topgames

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.ui.TopOfflineGamesApp
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * End-to-End Verification & Visual QA Suite for Game #1 (8-Ball Pocket Pool — G0052)
 * and the 3 Studio-Wide Rules locked across all 5,000 games:
 *  - Rule 1: Clean 5-star sculpted golden Victory Popup (ZERO cartoon crown / sunburst rays / HUD clipping)
 *  - Rule 2: 100% Silent Home Hub & Menus • Per-Game Music Only Inside Active Games • 1 Global ON/OFF Toggle
 *  - Rule 3: Infinite Progressive Level Ladder (Easy Lv.1-3 → Medium Lv.4-7 → Hard Lv.8-12 → Master Lv.13+ ∞)
 */
class Game1PoolVerificationTest {

    private fun freshStore(): TopGamesStore {
        DesktopVaultTestControl.inMemoryOnlyForTests = true
        DesktopVaultTestControl.muteAudioForTests = true
        DesktopVaultTestControl.clearMemory()
        return TopGamesStore()
    }

    @Test
    fun test01_SilentHomeHub_GameOnlyMusic_AndSingleGlobalToggle() {
        val store = freshStore()

        // 1. Splash, Onboarding, Home Hub & all menus MUST be 100% silent
        assertNull(store.activeGameMusicProfile, "Splash must have zero background music")
        store.finishSplash()
        assertNull(store.activeGameMusicProfile, "Onboarding must have zero background music")
        store.completeOnboarding()
        assertEquals(VaultScreen.HOME, store.state.value.currentScreen)
        assertNull(store.activeGameMusicProfile, "Home Hub must have zero background music")

        // Menu taps on Home Hub must NOT fire foley
        val beforeMenuTap = store.foleyTriggerCount
        store.playTap()
        store.playClack()
        assertEquals(beforeMenuTap, store.foleyTriggerCount, "Home Hub menu taps must be 100% silent")

        store.openSettings()
        assertNull(store.activeGameMusicProfile, "Settings must stay silent")
        store.openPaywall()
        assertNull(store.activeGameMusicProfile, "Paywall must stay silent")
        store.openTrophyVault()
        assertNull(store.activeGameMusicProfile, "Trophy Vault must stay silent")
        store.openHome()
        assertNull(store.activeGameMusicProfile, "Returning Home must stay silent")

        // 2. Opening Game #1 (8-Ball Pocket Pool) enables studio SFX (ball clacks, pocket drops) with ZERO distracting background music by default
        val pool = GameCatalog500.fromLegacy(GameId.POOL_8_BALL)
        store.openVaultGame(pool)
        assertEquals(VaultScreen.GAME, store.state.value.currentScreen)
        assertTrue(store.state.value.config.soundEnabled, "Game SFX must be ON by default")
        assertFalse(store.state.value.config.musicEnabled, "Background lounge music must be OFF by default")
        assertNull(store.activeGameMusicProfile, "No background music plays until user explicitly turns Background Music ON")

        val beforeShotFoley = store.foleyTriggerCount
        store.playBilliardClack(0.9)
        store.playPocketDrop()
        assertTrue(store.foleyTriggerCount > beforeShotFoley, "Active gameplay must play crisp billiard SFX by default")

        // 3. Tapping the top-bar Sound Effects button toggles SFX cleanly without starting unwanted music
        store.toggleSound()
        assertFalse(store.state.value.config.soundEnabled, "toggleSound OFF must mute game SFX")
        val mutedFoleyCount = store.foleyTriggerCount
        store.playBilliardClack(0.95)
        assertEquals(mutedFoleyCount, store.foleyTriggerCount, "Muted SFX must silence billiard hits")
        store.toggleSound()
        assertTrue(store.state.value.config.soundEnabled, "toggleSound ON restores billiard SFX")
        assertNull(store.activeGameMusicProfile, "Restoring SFX must NOT auto-enable background music")

        // 4. Optional Background Music toggle plays ONLY inside active games & stops IMMEDIATELY when app is minimized or Back is pressed!
        store.toggleMusic()
        assertTrue(store.state.value.config.musicEnabled)
        assertEquals(GameMusicProfile.CASINO_VELVET, store.activeGameMusicProfile, "Optional music starts CASINO_VELVET inside Pool")

        store.onAppBackgrounded()
        assertNull(store.activeGameMusicProfile, "Minimizing the app must immediately stop background music")

        store.onAppForegrounded()
        assertEquals(GameMusicProfile.CASINO_VELVET, store.activeGameMusicProfile, "Returning to active game resumes optional music")

        store.openHome()
        assertEquals(VaultScreen.HOME, store.state.value.currentScreen)
        assertNull(store.activeGameMusicProfile, "Back to Home Hub must immediately stop game music")
    }

    @Test
    fun test02_InfiniteProgressiveLevelLadder_EasyToMasterEndless() {
        val lv1 = InfiniteLevelDifficulty.forLevel(1, gameNumber = 52)
        val lv3 = InfiniteLevelDifficulty.forLevel(3, gameNumber = 52)
        val lv4 = InfiniteLevelDifficulty.forLevel(4, gameNumber = 52)
        val lv8 = InfiniteLevelDifficulty.forLevel(8, gameNumber = 52)
        val lv13 = InfiniteLevelDifficulty.forLevel(13, gameNumber = 52)
        val lv100 = InfiniteLevelDifficulty.forLevel(100, gameNumber = 52)

        assertEquals(DifficultyTier.EASY, lv1.tier)
        assertEquals(DifficultyTier.EASY, lv3.tier)
        assertEquals(DifficultyTier.MEDIUM, lv4.tier)
        assertEquals(DifficultyTier.HARD, lv8.tier)
        assertEquals(DifficultyTier.MASTER, lv13.tier)
        assertEquals(DifficultyTier.MASTER, lv100.tier)

        assertTrue(lv1.aimGuideScale > lv4.aimGuideScale, "Medium aim guide must be shorter than Easy")
        assertTrue(lv4.aimGuideScale > lv8.aimGuideScale, "Hard aim guide must be shorter than Medium")
        assertTrue(lv8.aimGuideScale > lv13.aimGuideScale, "Master aim guide must be shorter than Hard")
        assertTrue(lv1.pocketForgiveness > lv8.pocketForgiveness, "Hard pockets must be tighter than Easy")
        assertTrue(lv13.rewardMultiplier > lv1.rewardMultiplier, "Master rewards must exceed Easy")
        assertTrue(lv100.seed != lv13.seed && lv100.aiStrength >= lv13.aiStrength, "Endless scaling must continue deterministically to Lv.100+")

        // Full Pool loop: Lv.1 -> Win -> Victory Popup -> Next Level -> Lv.2 -> ... -> Lv.8 HARD
        val store = freshStore()
        store.completeOnboarding()
        val pool = GameCatalog500.fromLegacy(GameId.POOL_8_BALL)
        store.openVaultGame(pool)
        assertEquals(1, store.statsFor(GameId.POOL_8_BALL).currentLevel)

        for (expectedCleared in 1..7) {
            val prevKey = store.state.value.gameSessionKey
            store.recordWin(GameId.POOL_8_BALL, score = 420 + expectedCleared * 60, message = "Table Cleared!")
            val outcome = store.state.value.activeOutcome
            assertNotNull(outcome, "Victory popup must trigger on Lv.$expectedCleared win")
            assertEquals(expectedCleared, outcome.levelCleared)
            assertEquals(expectedCleared + 1, store.statsFor(GameId.POOL_8_BALL).currentLevel)

            store.advanceToNextLevel(pool)
            assertNull(store.state.value.activeOutcome, "Next Level must dismiss popup")
            assertTrue(store.state.value.gameSessionKey > prevKey, "Next Level must bump session key for fresh rack")
            assertNull(store.activeGameMusicProfile, "Background music stays OFF by default while SFX remain ON")
        }

        assertEquals(8, store.statsFor(GameId.POOL_8_BALL).currentLevel)
        assertEquals(DifficultyTier.HARD, InfiniteLevelDifficulty.forLevel(8, gameNumber = 52).tier)
    }

    @Test
    fun test03_CaptureGame1PoolAndSilentHubScreenshots393x852() {
        val outDir = File("build/qa_screenshots")
        outDir.mkdirs()

        fun capture(name: String, frameMs: Long = 220L, setup: (TopGamesStore) -> Unit) {
            val store = freshStore()
            setup(store)
            val scene = ImageComposeScene(width = 393, height = 852, density = Density(1.0f, 1.0f)) {
                TopOfflineGamesApp(store = store, autoAdvanceSplash = false)
            }
            try {
                scene.render(0L)
                val img = scene.render(frameMs * 1_000_000L)
                val png = img.encodeToData(EncodedImageFormat.PNG)!!.bytes
                val outFile = File(outDir, "$name.png")
                outFile.writeBytes(png)
                assertTrue(outFile.length() > 10_000L, "Screenshot $name must be non-empty")
            } finally {
                scene.close()
            }
        }

        // 1. Active Lv.1 EASY rack & crisp HUD (no BEST... truncation)
        capture("g1_01_pool_lv1_easy") { store ->
            store.completeOnboarding()
            store.openGame(GameId.POOL_8_BALL)
        }

        // 2. Centered crown-free 5-star Victory Popup (ZERO cartoon crown, ZERO yellow rays, ZERO HUD clip)
        capture("g1_02_pool_victory_clean_stars", frameMs = 950L) { store ->
            store.completeOnboarding()
            store.openGame(GameId.POOL_8_BALL)
            store.recordWin(GameId.POOL_8_BALL, score = 1450, message = "Table Cleared!")
        }

        // 3. Fresh Lv.2 EASY tactical diamond formation right after clicking Next Level ->
        capture("g1_03_pool_lv2_diamond") { store ->
            store.completeOnboarding()
            val pool = GameCatalog500.fromLegacy(GameId.POOL_8_BALL)
            store.openVaultGame(pool)
            store.recordWin(GameId.POOL_8_BALL, score = 1450, message = "Table Cleared!")
            store.advanceToNextLevel(pool)
        }

        // 4. Lv.8 HARD showing HARD difficulty tier pill + shortened aim guide
        capture("g1_04_pool_lv8_hard_short_aim") { store ->
            store.completeOnboarding()
            val pool = GameCatalog500.fromLegacy(GameId.POOL_8_BALL)
            store.openVaultGame(pool)
            repeat(7) {
                store.recordWin(GameId.POOL_8_BALL, score = 600)
                store.advanceToNextLevel(pool)
            }
        }

        // 5. Silent Home Hub with unified global Speaker audio switch
        capture("g1_05_home_hub_silent") { store ->
            store.completeOnboarding()
            store.openHome()
        }

        // 6. Art-Deco 3-Star Victory Card over Star Blaster Wing (verifies zero premature Lv jump & sleek card!)
        capture("g2_star_blaster_victory_artdeco", frameMs = 950L) { store ->
            store.completeOnboarding()
            val sb = GameCatalog500.allGames.first { it.engineFamily == EngineFamily.STAR_BLASTER }
            store.openVaultGame(sb)
            store.recordVaultWin(sb, score = 1280, message = "${sb.title} Wave 1 Cleared!")
            val code = store.challengeFriendSeed(sb)
            assertTrue(code.startsWith(sb.worldCode), "Challenge code must include worldCode")
            val shared = DesktopVaultTestControl.lastSharedChallenge
            assertNotNull(shared, "Challenge button must invoke native OS share hook")
            assertTrue(shared.contains("play.google.com/store/apps/details?id=com.sneha.topofflinegames"), "Share message must include download link")
            assertTrue(shared.contains("1280"), "Share message must include achieved score")
        }

        // 7. Polished Carrom Flick with flush corner pockets & Lv.2 championship coin ring
        capture("g3_carrom_lv2_polished") { store ->
            store.completeOnboarding()
            val carrom = GameCatalog500.fromLegacy(GameId.CARROM_FLICK)
            store.openVaultGame(carrom)
            store.recordWin(GameId.CARROM_FLICK, score = 400)
            store.advanceToNextLevel(carrom)
        }

        // Verify Home Hub Polished showcase contains all 99 verified Play-Store-grade games
        assertEquals(99, GameCatalog500.polishedReadyGames.size, "Home Hub Polished showcase must list all 99 polished games")

        // Verify Points-to-Chips Free Virtual Bank conversion & free house refill
        val bankStore = freshStore()
        bankStore.completeOnboarding()
        val initialChips = bankStore.state.value.config.casinoChips
        assertEquals(1000, initialChips, "Fresh players start with £1,000 free virtual chips")
        assertFalse(bankStore.convertPointsToChips(100, 500), "Cannot convert points when balance is 0")
        bankStore.recordWin(GameId.POOL_8_BALL, score = 250)
        assertTrue(bankStore.convertPointsToChips(100, 500), "Converting 100 earned pts must succeed")
        assertEquals(1500, bankStore.state.value.config.casinoChips, "Chips should increase by +£500")
        bankStore.claimFreeHouseChips(250)
        assertEquals(1750, bankStore.state.value.config.casinoChips, "Free house refill should add +£250")

        // Verify zero duplicate, zero padded prefix/country clones in player-facing uniqueGames & Kids Safe catalog
        val unique = GameCatalog500.uniqueGames
        val flagships = GameCatalog500.uniqueFlagships
        val kids = GameCatalog500.uniqueKidsSafeGames
        assertTrue(unique.none { it.title.contains(" — ") }, "uniqueGames must contain ZERO suffixed reskin clones")
        assertTrue(unique.none { it.id.startsWith("ps_") }, "uniqueGames must contain ZERO padded prefix-clone filler cards")
        assertEquals(unique.size, unique.map { it.title.lowercase() }.distinct().size, "uniqueGames titles must be 100% unique")
        assertTrue(kids.none { it.title.contains(" — ") }, "Kids Safe must contain ZERO suffixed reskin clones")
        assertEquals(kids.size, kids.map { it.title.lowercase() }.distinct().size, "Kids Safe titles must be 100% unique")
        assertEquals(145, unique.size, "Player-facing catalog must contain exactly 145 real, distinct games (zero padding)")
        assertEquals(145, flagships.size, "Studio Flagships tier must contain 145 zero-twin real games")
        // Ordering check: Polished 1st -> Remaining Studio Flagships 2nd
        val polishedIds = GameCatalog500.POLISHED_READY_IDS
        assertEquals(polishedIds, unique.take(polishedIds.size).map { it.id }, "Polished games must appear 1st in All Games")
        assertTrue(kids.size >= 40, "Kids Safe must offer a healthy real-game shelf, was ${kids.size}")
        println("CATALOG DEDUP VERIFIED: polished=${GameCatalog500.polishedReadyGames.size}, uniqueGames=${unique.size}, uniqueKidsSafe=${kids.size}")

        // 8. Ludo Classic — Board Up + Raised Bottom-Center 3D Ivory Die + 3D Sculpted Teardrop Pawns
        capture("g4_ludo_3d_polished") { store ->
            store.completeOnboarding()
            store.openGame(GameId.LUDO_RACE)
        }

        // 9. Snakes & Ladders — Board Up + Raised Bottom-Center 3D Ivory Die + 3D Shadows
        capture("g5_snakes_3d_shadows") { store ->
            store.completeOnboarding()
            store.openGame(GameId.SNAKES_LADDERS)
        }

        // 10. Block Clear 8x8 with 3D Extruded Acrylic Tiles + Golden Level Target Progress Bar
        capture("g6_block_clear_3d_goal") { store ->
            store.completeOnboarding()
            store.openGame(GameId.BLOCK_CLEAR)
        }

        // 11. Sugar Pop Match-3 with 3D Sculpted Candies + Fixed Praise Slot + 5-Flavor Easy Tier
        capture("g7_sugar_pop_match3_goal") { store ->
            store.completeOnboarding()
            store.openGame(GameId.GEM_CRUSH)
        }

        // 12. Klondike Solitaire with Emerald Baize Gold Watermark + Friendly Easy Deal + Hint/Auto-Finish
        capture("g8_klondike_solitaire_3d") { store ->
            store.completeOnboarding()
            store.openGame(GameId.KLONDIKE_SOLITAIRE)
        }

        // 13. Checkers / Draughts 3D Turned Wood Discs + Cast Shadows + Infinite Level Tier
        capture("g9_checkers_3d_polished") { store ->
            store.completeOnboarding()
            store.openGame(GameId.CHECKERS_BOT)
        }

        // 14. Reversi / Othello 3D Flipping Discs + Live Territory Bar
        capture("g10_reversi_3d_polished") { store ->
            store.completeOnboarding()
            store.openGame(GameId.REVERSI_BOT)
        }

        // 15. 2048 Ceramic Slide 3D Extruded Tiles + Achievable Lv.1 (256) Milestone Bar
        capture("g11_2048_3d_ceramic") { store ->
            store.completeOnboarding()
            store.openGame(GameId.TILE_2048)
        }

        // 16. Five-Letter Word Guess 3D Flip Tiles + Always-Available Smart Hint Bar
        capture("g12_word_guess_3d") { store ->
            store.completeOnboarding()
            store.openGame(GameId.FIVE_LETTER_GUESS)
        }

        // 17. Club 21 Blackjack Luxury Felt + Bankroll Goal Bar + +£250 Borrow + Split/Double/Stepper
        capture("g13_blackjack_club21") { store ->
            store.completeOnboarding()
            val bj = GameCatalog500.byId("club_21_blackjack")!!
            store.openVaultGame(bj)
        }

        // 18. Minesweeper 3D Slate Tiles + Progressive 7x7 Easy + Safe Hint + Swept Progress Bar
        capture("g14_minesweeper_3d") { store ->
            store.completeOnboarding()
            store.openGame(GameId.MINESWEEPER)
        }

        // 19. Four-in-a-Row 3D Sapphire Rack + Turned Gold/Ruby Discs + Infinite AI Tier
        capture("g15_four_in_row_3d") { store ->
            store.completeOnboarding()
            store.openGame(GameId.FOUR_IN_ROW_BOT)
        }

        // 20. Color Flow Neon Glass Pipes + 3D Glowing Gem Nodes + Coverage Bar
        capture("g16_color_flow_neon") { store ->
            store.completeOnboarding()
            store.openGame(GameId.COLOR_FLOW)
        }

        // 21. Brick Breaker Chain Multi-Ball Volley + 3D Glossy HP Bricks + Dotted Laser Aim
        capture("g17_brick_breaker_volley") { store ->
            store.completeOnboarding()
            store.openGame(GameId.BRICK_BREAKER)
        }

        // 22. Color Match 4P Cards Burgundy Velvet Lounge + Lifted Playable Cards + Corner Pips
        capture("g18_color_match_4p_club") { store ->
            store.completeOnboarding()
            val uno = GameCatalog500.byId("color_match_4p_classic")!!
            store.openVaultGame(uno)
        }

        // 23. Kids Safe Mode Deduplicated Hub (Zero Duplicate Clones + Distinct Artwork)
        capture("g19_kids_safe_deduped") { store ->
            store.completeOnboarding()
            store.setKidsSafeMode(true)
        }

        // 24. Dots & Boxes — Cream Paper Grid, Brass Pegs, Chain-Aware AI & Hints
        capture("g20_dots_boxes_paper") { store ->
            store.completeOnboarding()
            store.openGame(GameId.DOTS_AND_BOXES)
        }

        // 25. Mancala (Kalah) — Vertical Rosewood Board, Agate Pebbles & Minimax AI
        capture("g21_mancala_rosewood") { store ->
            store.completeOnboarding()
            store.openGame(GameId.MANCALA_KALAH)
        }

        // 26. Mini 6x6 Sudoku — Unique-Solution Puzzles, 3 Lives, Notes & Hints
        capture("g22_mini_sudoku_6x6") { store ->
            store.completeOnboarding()
            store.openGame(GameId.MINI_SUDOKU_6X6)
        }

        // 27. Yatzy 5-Dice — Full 13-Category Scorecard + Bottom Dice Tray
        capture("g23_yatzy_scorecard") { store ->
            store.completeOnboarding()
            store.openGame(GameId.YATZY_DICE)
        }

        // 28. Classic Snake — Apple Target Levels, 3D Snake & Cross D-Pad
        capture("g24_classic_snake_dpad") { store ->
            store.completeOnboarding()
            store.openGame(GameId.CLASSIC_SNAKE)
        }

        // 29. Spider Solitaire — 1/2/4-Suit, Face-Down Flips, Undo & Smart Hint
        capture("g25_spider_solitaire") { store ->
            store.completeOnboarding()
            store.openGame(GameId.SPIDER_SOLITAIRE)
        }

        // 30. FreeCell Solitaire — 52-Card Classic, Supermove, Auto-Finish & Hint
        capture("g26_freecell") { store ->
            store.completeOnboarding()
            store.openGame(GameId.FREECELL_SOLITAIRE)
        }

        // 31. TriPeaks Solitaire — 3-Peak Pyramid, Combo Multiplier & Wild Card
        capture("g27_tripeaks") { store ->
            store.completeOnboarding()
            store.openGame(GameId.TRIPEAKS_SOLITAIRE)
        }

        // 32. Mahjong Tile Match — 2.5D Layered Ivory Tiles, Solvable Gen & Hint
        capture("g28_mahjong_solitaire") { store ->
            store.completeOnboarding()
            store.openGame(GameId.MAHJONG_PAIRS)
        }

        // 33. Unblock Escape — 6x6 Wooden Rush Hour, Drag Slide & BFS Optimal Hint
        capture("g29_unblock_escape") { store ->
            store.completeOnboarding()
            store.openGame(GameId.UNBLOCK_ESCAPE)
        }

        // 34. Tic-Tac-Toe & 9x9 — Minimax 3x3 + Ultimate 9x9 + 2P & Hint
        capture("g30_tictactoe_ultimate") { store ->
            store.completeOnboarding()
            store.openGame(GameId.ULTIMATE_TTT)
        }

        // 35. Nonogram (Picross) — Pixel-Art 5x5->10x10, 3 Lives & Hint
        capture("g31_nonogram") { store ->
            store.completeOnboarding()
            store.openGame(GameId.NONOGRAM_PICROSS)
        }

        // 36. Crown Queens — Colored Territories, Auto-X, Conflict Glow & Hint
        capture("g32_crown_queens") { store ->
            store.completeOnboarding()
            store.openGame(GameId.CROWN_QUEENS)
        }

        // 37. Naval Fleet Grid — 8x8 Sonar Radar, Hunt/Target AI & Sonar Ping
        capture("g33_naval_fleet") { store ->
            store.completeOnboarding()
            store.openGame(GameId.NAVAL_GRID)
        }

        // 38. Backgammon Classic — Walnut Board, Full Rules & Bottom-Center 3D Dice
        capture("g34_backgammon") { store ->
            store.completeOnboarding()
            store.openGame(GameId.BACKGAMMON_CLASSIC)
        }

        // 39. Piano Tiles Rhythm — 4-Lane Neon Grand Piano
        capture("g35_piano_tiles") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_PIANO_TILES)!!)
        }

        // 40. Hill Climb Buggy — 2D Physics Rolling Hills + Gas/Brake Pedals
        capture("g36_hill_climb") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_HILL_CLIMB)!!)
        }

        // 41. Slingshot Fortress — Pull-Back Dotted Arc & Destructible Castle
        capture("g37_slingshot_fortress") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_SLINGSHOT)!!)
        }

        // 42. Crosswalk Hop — Endless Highway & River Hopper
        capture("g38_crosswalk_hop") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_CROSSWALK)!!)
        }

        // 43. Crowd Gate Rush — Multiplier Gate Swarm Cannon
        capture("g39_crowd_gate") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_CROWD_GATE)!!)
        }

        // 44. Dominoes Draw — Emerald Felt, Ivory Tiles, Boneyard & AI/2P
        capture("g40_dominoes_draw") { store ->
            store.completeOnboarding()
            store.openGame(GameId.DOMINOES_DRAW)
        }

        // 45. Word Search — Cream Paper Grid, Themed Packs & Hint
        capture("g41_word_search") { store ->
            store.completeOnboarding()
            store.openGame(GameId.WORD_SEARCH)
        }

        // 46. Letter Wheel — Words of Wonders Style Wheel & Target Boxes
        capture("g42_letter_wheel") { store ->
            store.completeOnboarding()
            store.openGame(GameId.LETTER_WHEEL)
        }

        // 47. Word Links 4x4 — NYT Connections Style 4-Color Groups
        capture("g43_word_links") { store ->
            store.completeOnboarding()
            store.openGame(GameId.WORD_LINKS_4X4)
        }

        // 48. 15-Slide Puzzle — Mahogany & Ivory Solvable Sliding Tiles
        capture("g44_slide_15") { store ->
            store.completeOnboarding()
            store.openGame(GameId.SLIDE_15)
        }

        // 49. Pro Darts 301 — Bristle Dartboard & Oscillating Crosshair
        capture("g45_pro_darts") { store ->
            store.completeOnboarding()
            store.openGame(GameId.PRO_DARTS)
        }

        // 50. Basketball Hoop Swipe — Sunset Arena & Parabolic Arc
        capture("g46_basketball") { store ->
            store.completeOnboarding()
            store.openGame(GameId.BASKETBALL_SWIPE)
        }

        // 51. Fruit Blade Slice — Dojo Canvas & Katana Swipe Trail
        capture("g47_fruit_slice") { store ->
            store.completeOnboarding()
            store.openGame(GameId.FRUIT_SLICE)
        }

        // 52. Penalty Kick Striker — Floodlit Goal & 5 Target Corners
        capture("g48_penalty_kick") { store ->
            store.completeOnboarding()
            store.openGame(GameId.PENALTY_KICK)
        }

        // 53. Mini Golf 9-Hole — Emerald Fairway & Pull-Back Aim
        capture("g49_mini_golf") { store ->
            store.completeOnboarding()
            store.openGame(GameId.MINI_GOLF_9)
        }

        // 54. Metro 3-Lane Surfer — 3-Lane Rail Runner, Trains & Jump
        capture("g50_metro_surfer") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_METRO_SURFER)!!)
        }

        // 55. Garden Lane Defense — 5x7 Lawn, Sun, Pea/Sun/Wall Plants
        capture("g51_garden_defense") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_GARDEN_DEFENSE)!!)
        }

        // 56. Shadow Blade Survival — Top-Down Action Arena & Auto-Blades
        capture("g52_shadow_survival") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_SHADOW_SURVIVAL)!!)
        }

        // 57. Tricky Brain Riddles — Lateral-Thinking Brain Test
        capture("g53_brain_riddles") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_BRAIN_RIDDLES)!!)
        }

        // 58. Pocket Hotel Tycoon — Cozy Resort & Farm Builder
        capture("g54_hotel_tycoon") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_HOTEL_TYCOON)!!)
        }

        // 59. Pocket Pet Buddy — Interactive Virtual Pet Care
        capture("g55_pet_buddy") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_PET_BUDDY)!!)
        }

        // 60. Royal 777 Spin Slots — Free-Chip 3-Reel Vegas Spinning Machine
        capture("g56_royal_slots") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_ROYAL_SLOTS)!!)
        }

        // 61. European Wheel Roulette — 37-Pocket Wheel & Ivory Ball
        capture("g57_european_roulette") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_ROULETTE)!!)
        }

        // 62. Mega Fortune Spin Wheel — 12-Segment Jackpot Prize Wheel
        capture("g58_mega_fortune_wheel") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_FORTUNE_WHEEL)!!)
        }

        // 63. Royal Video Poker — 5-Card Draw Jacks or Better
        capture("g59_video_poker") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_VIDEO_POKER)!!)
        }

        // 64. Vegas 5-Reel Mega Slots — 5x3 Grid, Wilds & Free Spins
        capture("g60_vegas_5reel") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_VEGAS_5REEL)!!)
        }

        // 65. Plinko Prize Drop — 8-Row Peg Pyramid & x10 Buckets
        capture("g61_plinko_drop") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_PLINKO_DROP)!!)
        }

        // 66. Lucky Crash Rocket — Aviator-Style Rising Multiplier
        capture("g62_crash_rocket") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_CRASH_ROCKET)!!)
        }

        // 67. Hi-Lo Card Streak — Higher or Lower Ladder
        capture("g63_hilo_streak") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_HILO_STREAK)!!)
        }

        // 68. Royal Baccarat Table — Player vs Banker vs Tie x8
        capture("g64_royal_baccarat") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_BACCARAT)!!)
        }

        // 69. Golden Scratch Cards — 3x3 Instant-Win Foil
        capture("g65_scratch_cards") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_SCRATCH_CARDS)!!)
        }

        // 70. Super Over Cricket — India #1 6-Ball Chase
        capture("g66_super_over_cricket") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_CRICKET)!!)
        }

        // 71. Pub Snooker 147 — UK Cue-Sport Classic
        capture("g67_pub_snooker") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_SNOOKER)!!)
        }

        // 72. Bingo 75-Ball Hall — UK & US Classic
        capture("g68_bingo_75") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_BINGO_75)!!)
        }

        // 73. Pro Football Field Goal — US Stadium Kick
        capture("g69_football_fg") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_FOOTBALL_FG)!!)
        }

        // 74. Baseball Home Run Derby — US Stadium Derby
        capture("g70_baseball_hr") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_BASEBALL_HR)!!)
        }

        // 75. Teen Patti Classic — India #1 3-Card Game
        capture("g71_teen_patti") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_TEEN_PATTI)!!)
        }

        // 76. Indian Rummy Classic — Pure Sequence & Meld
        capture("g72_indian_rummy") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_INDIAN_RUMMY)!!)
        }

        // 77. Classic Craps Dice — Vegas 3D Dice
        capture("g73_classic_craps") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_CRAPS)!!)
        }

        // 78. Keno 80 Lucky Draw — 40-Spot Casino Draw
        capture("g74_keno_80") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_KENO)!!)
        }

        // 79. Wheel of Dice Sic Bo — Macau 3-Dice Table
        capture("g75_sic_bo") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_SIC_BO)!!)
        }

        // 80. Color Cannon Blast — Rotating Color Ring Cannon
        capture("g76_color_cannon") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_COLOR_CANNON)!!)
        }

        // 81. One Net Fish Reef — Underwater Net Casting
        capture("g77_one_net_fish") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_ONE_NET_FISH)!!)
        }

        // 82. Save the Doggy — Draw-a-Shield vs Swarming Bees
        capture("g78_save_the_doggy") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_SAVE_DOGGY)!!)
        }

        // 83. Trap Path Hex — 9x9 Hex Meadow Fox Trap
        capture("g79_trap_path_hex") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_TRAP_PATH)!!)
        }

        // 84. Archery Wind Master — Olympic Bullseye Range
        capture("g80_archery_wind") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_ARCHERY_WIND)!!)
        }

        // 85. Texas Hold'em Poker Club — 5-Card Community Board
        capture("g81_texas_holdem") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_TEXAS_HOLDEM)!!)
        }

        // 86. Casino Mines Grid — 5x5 Gem Multiplier
        capture("g82_casino_mines") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_CASINO_MINES)!!)
        }

        // 87. Limbo Target Multiplier — Multiplier Rocket
        capture("g83_limbo_mult") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_LIMBO_MULT)!!)
        }

        // 88. Dragon Tiger Casino — Crimson & Gold 1-Card Duel
        capture("g84_dragon_tiger") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_DRAGON_TIGER)!!)
        }

        // 89. Party Tug of War 2P — Rope-Pull Arena
        capture("g85_tug_of_war") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_TUG_OF_WAR)!!)
        }

        // 90. Three Tiles Zen Match — Layered 3D Ceramic 7-Slot Tray
        capture("g86_three_tiles_zen") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_THREE_TILES)!!)
        }

        // 91. Royal Kingdom Castle Match — Crates, Rockets & King's TNT
        capture("g87_royal_kingdom") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_ROYAL_KINGDOM)!!)
        }

        // 92. Township Farm & City — Zero-Wait 2.5D Farm & Express Train
        capture("g88_township_farm") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_TOWNSHIP_FARM)!!)
        }

        // 93. Neon Cube Jump — Geometry Dash Lite Pads, Portals & Ship Mode
        capture("g89_neon_cube_jump") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId("neon_cube_jump")!!)
        }

        // 94. Gin Rummy Classic — Emerald Parlor Felt
        capture("g90_gin_rummy") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_GIN_RUMMY)!!)
        }

        // 95. Classic Spades 4P — Partnership Trick-Taking
        capture("g91_classic_spades") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_CLASSIC_SPADES)!!)
        }

        // 96. Hearts Moonshot — 4P Hearts Parlor
        capture("g92_hearts_moonshot") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_HEARTS_MOONSHOT)!!)
        }

        // 97. Crazy Eights Parlor — Wild 8 Suit Picker
        capture("g93_crazy_eights") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_CRAZY_EIGHTS)!!)
        }

        // 98. Tile Rummy Classic — Walnut Tabletop Rummikub
        capture("g94_tile_rummy") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_TILE_RUMMY)!!)
        }

        // 99. Kabaddi Raid Sprint — Articulated Raider vs 4-Defender Chain on Pro Mat
        capture("g95_kabaddi_raid") { store ->
            store.completeOnboarding()
            store.openVaultGame(GameCatalog500.byId(PlayStoreExpansion1000.ID_KABADDI_RAID)!!)
        }
    }
}
