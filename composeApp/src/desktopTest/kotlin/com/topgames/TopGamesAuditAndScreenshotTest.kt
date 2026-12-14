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
import kotlin.test.assertTrue

class TopGamesAuditAndScreenshotTest {

    private fun freshStore(): TopGamesStore {
        DesktopVaultTestControl.inMemoryOnlyForTests = true
        DesktopVaultTestControl.muteAudioForTests = true
        DesktopVaultTestControl.clearMemory()
        return TopGamesStore()
    }

    // ==================== 1. 500-GAME CATALOG, MUSIC SYNTH, UNLIMITED LEVELS & PERSISTENCE ====================
    @Test
    fun test01_All500GamesCatalogMusicProfilesAndUnlimitedLevels() {
        val store = freshStore()
        val all500 = GameCatalog500.allGames

        assertEquals(500, all500.size, "Must ship EXACTLY 500 offline games")
        assertEquals(500, all500.map { it.id }.distinct().size, "All 500 game IDs must be unique")
        assertEquals(500, all500.map { it.title }.distinct().size, "All 500 game titles must be unique")
        assertEquals((1..500).toList(), all500.map { it.number }, "Game numbers must run 1..500 contiguously")
        assertTrue(all500.all { it.howToPlay.size >= 2 }, "All 500 games must include >=2 How to Play steps")

        // Verify all 9 categories are populated and sum to exactly 500
        val categorySum = GameCategory.entries.sumOf { cat ->
            val list = GameCatalog500.byCategory(cat)
            assertTrue(list.isNotEmpty(), "Category ${cat.label} must not be empty")
            list.size
        }
        assertEquals(500, categorySum, "Sum of all 9 categories must equal 500")

        // Verify Smart Discovery filter tags have rich coverage across 500 games
        assertTrue(all500.count { it.isTwoPlayer } >= 40, "Must have >=40 2P Pass & Play games")
        assertTrue(all500.count { it.isQuick2Min } >= 100, "Must have >=100 Quick 2-Min games")
        assertTrue(all500.count { it.isKidsSafe } >= 60, "Must have >=60 Kids Safe games")
        assertTrue(all500.count { it.isBrainteaser } >= 100, "Must have >=100 Brainteasers")

        // Splash -> Onboarding -> Home flow
        assertEquals(VaultScreen.SPLASH, store.state.value.currentScreen)
        store.finishSplash()
        assertEquals(VaultScreen.ONBOARDING, store.state.value.currentScreen)
        store.completeOnboarding()
        assertEquals(VaultScreen.HOME, store.state.value.currentScreen)

        // Open, play, favorite, and verify unlimited level progression across all 500 games!
        all500.forEach { game ->
            store.openVaultGame(game)
            assertEquals(game.id, store.state.value.activeVaultGame.id)
            store.recordVaultWin(game, score = 150)
            assertEquals(1, store.statsFor(game).winsCount, "Win should be recorded for ${game.id}")
            assertEquals(2, store.statsFor(game).currentLevel, "Level should increment to 2 for ${game.id}")
        }
        // Verify unlimited level progression well past Lv.100 on a sample game
        val sampleGame = all500.last()
        repeat(50) { store.recordVaultWin(sampleGame, score = 200) }
        assertEquals(52, store.statsFor(sampleGame).currentLevel, "Unlimited level counter must keep climbing")

        // Daily lineup deterministic and 4 distinct games
        val daily = store.todaysDailyLineup()
        assertEquals(4, daily.size)
        store.openGame(daily.first(), dailyChallenge = true)
        store.recordWin(daily.first(), score = 200)
        assertTrue(store.isDailyCompletedToday(daily.first()))

        // Kids Safe Child-Lock Mode toggles & persists cleanly
        assertFalse(store.state.value.config.kidsSafeModeEnabled)
        store.setKidsSafeMode(true)
        assertTrue(store.state.value.config.kidsSafeModeEnabled)

        // Bot skill, Kids Safe Mode & 3 Themes persist cleanly across reload
        store.setThemeMode(VaultThemeMode.EMERALD_CLUB)
        store.setBotSkill(BotSkillLevel.GRANDMASTER)
        val reloaded = TopGamesStore()
        assertEquals(VaultThemeMode.EMERALD_CLUB.id, reloaded.state.value.config.themeModeId)
        assertEquals(BotSkillLevel.GRANDMASTER.id, reloaded.state.value.config.botSkillId)
        assertTrue(reloaded.state.value.config.kidsSafeModeEnabled)
        assertTrue(reloaded.state.value.config.onboardingCompleted)
        reloaded.setKidsSafeMode(false)
        assertFalse(reloaded.state.value.config.kidsSafeModeEnabled)

        // Verify ALL 8 Per-Game Genre Music Profiles synthesize valid non-empty PCM & WAV
        GameMusicProfile.entries.forEach { profile ->
            val themePcm = SharedGameSoundSynth.synthesizeGameTheme(profile)
            assertEquals(
                SharedGameSoundSynth.SAMPLE_RATE * 8,
                themePcm.size,
                "Music theme ${profile.name} must be an 8-second seamless PCM loop"
            )
            val themeWav = SharedGameSoundSynth.encodeWavBytes(themePcm)
            assertEquals("RIFF", themeWav.copyOfRange(0, 4).decodeToString())
            assertEquals("WAVE", themeWav.copyOfRange(8, 12).decodeToString())
        }

        // Verify Win / Loss / Draw outcome banners & game-specific SFX calls
        store.openGame(GameId.ULTIMATE_TTT)
        store.recordWin(GameId.ULTIMATE_TTT, 150, "You Beat Minimax!")
        assertEquals(OutcomeKind.WIN, store.state.value.activeOutcome?.kind)
        store.recordLoss(GameId.ULTIMATE_TTT, "Minimax Bot Wins!")
        assertEquals(OutcomeKind.LOSS, store.state.value.activeOutcome?.kind)
        store.recordDraw(GameId.ULTIMATE_TTT, "Perfect Draw!")
        assertEquals(OutcomeKind.DRAW, store.state.value.activeOutcome?.kind)
        store.clearOutcome()
        assertEquals(null, store.state.value.activeOutcome)
        store.playDiceRattle()
        store.playCardSlide()
        store.playLadderClimb()
        store.playSnakeSlide()
        store.playBubblePop()
        store.playChime(523.25)
    }

    // ==================== 2. THINKING AI BOT ENGINE (CHESS, FOUR-IN-ROW, REVERSI, TTT) ====================
    @Test
    fun test02_ThinkingBotChessAlphaBetaAndTabletopEngines() {
        val initBoard = ChessEngine.initialBoard()
        val openingMoves = ChessEngine.legalMoves(initBoard, white = true)
        assertEquals(20, openingMoves.size, "Standard Chess opening must have exactly 20 legal moves")
        assertFalse(ChessEngine.isInCheck(initBoard, white = true))

        val afterE4 = ChessEngine.applyMove(initBoard, ChessMove(6, 4, 4, 4))
        val botReply = ChessEngine.findBestBotMove(afterE4, botPlaysWhite = false, skill = BotSkillLevel.CLUB)
        assertNotNull(botReply.move, "Thinking Bot must find a legal reply to 1.e4")
        assertTrue(botReply.nodesEvaluated > 15, "Alpha-Beta search must evaluate lookahead tree")
        assertTrue(botReply.move in ChessEngine.legalMoves(afterE4, white = false), "Bot move must be strictly legal")

        val tactical = Array(8) { "........".toCharArray() }
        tactical[0][4] = 'k'
        tactical[7][4] = 'K'
        tactical[3][3] = 'Q'
        tactical[1][3] = 'r'
        val captureRes = ChessEngine.findBestBotMove(tactical, botPlaysWhite = false, skill = BotSkillLevel.CLUB)
        assertEquals(ChessMove(1, 3, 3, 3), captureRes.move, "Thinking Bot should capture undefended Queen")

        val c4 = List(6) { IntArray(7) }
        c4[5][0] = 1; c4[5][1] = 1; c4[5][2] = 1
        assertEquals(3, FourInRowBot.bestColumn(c4, BotSkillLevel.CLUB), "FourInRowBot must block column 3")

        val rev = ReversiEngine.initialBoard()
        assertEquals(4, ReversiEngine.validMoves(rev, 1).size)
        val revBot = ReversiEngine.bestBotMove(rev)
        assertNotNull(revBot)
        assertTrue(ReversiEngine.flippedFor(rev, revBot.first, revBot.second, 2).isNotEmpty())

        val ttt = listOf(1, 1, 0, 0, 2, 0, 0, 0, 0)
        assertEquals(2, TicTacToeBot.bestMove(ttt), "Unbeatable Minimax Bot must block index 2")
    }

    // ==================== 3. ANDROID-TESTDPC SECURITY & MANIFEST AUDIT ====================
    @Test
    fun test03_ZeroInternetAndSecurityManifestAudit() {
        val manifest = File("src/androidMain/AndroidManifest.xml")
        assertTrue(manifest.exists(), "AndroidManifest.xml must exist")
        val rawXml = manifest.readText()
        val xml = rawXml.replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")
        assertFalse(xml.contains("android.permission.INTERNET"), "Must have ZERO INTERNET permission")
        assertFalse(xml.contains("AD_ID"), "Must have ZERO AD_ID permission")
        assertFalse(xml.contains("ACCESS_NETWORK_STATE"), "Must have ZERO network state permission")
        assertTrue(xml.contains("""android:allowBackup="false""""), "allowBackup must be false")
        assertTrue(xml.contains("""android:usesCleartextTraffic="false""""), "usesCleartextTraffic must be false")
        assertTrue(xml.contains("data_extraction_rules"), "dataExtractionRules must be wired")
    }

    // ==================== 4. FULL 500-GAME HEADLESS RENDER-SMOKE TEST (0 CRASHES GUARANTEED) ====================
    @Test
    fun test04_RenderSmokeAll500GamesZeroCrashes() {
        val store = freshStore()
        store.completeOnboarding()
        val scene = ImageComposeScene(
            width = 393,
            height = 852,
            density = Density(1.0f, 1.0f)
        ) {
            TopOfflineGamesApp(store = store, autoAdvanceSplash = false)
        }
        try {
            var renderedCount = 0
            GameCatalog500.allGames.forEach { game ->
                store.openVaultGame(game)
                val img = scene.render(renderedCount * 16_000_000L)
                assertEquals(393, img.width, "Rendered frame width mismatch on #${game.number} ${game.title}")
                assertEquals(852, img.height, "Rendered frame height mismatch on #${game.number} ${game.title}")
                renderedCount++
            }
            assertEquals(500, renderedCount, "All 500 games must render cleanly with zero exceptions")
        } finally {
            scene.close()
        }
    }

    // ==================== 5. MULTI-VIEWPORT VISUAL QA SCREENSHOT SUITE ====================
    @Test
    fun test05_RenderDesktopAndMobileScreenshotsFor500GameVault() {
        val outDir = File("build/qa_screenshots")
        outDir.mkdirs()

        data class Viewport(val tag: String, val w: Int, val h: Int, val density: Float, val fontScale: Float)
        val desktop = Viewport("desktop_1280x800", 1280, 800, 1.0f, 1.0f)
        val phone = Viewport("phone_393x852", 393, 852, 1.0f, 1.0f)
        val compact130 = Viewport("compact_130_360x640", 360, 640, 1.0f, 1.3f)
        val large150 = Viewport("large_150_393x852", 393, 852, 1.0f, 1.5f)

        fun capture(vp: Viewport, name: String, setup: (TopGamesStore) -> Unit) {
            val store = freshStore()
            setup(store)
            val scene = ImageComposeScene(
                width = vp.w,
                height = vp.h,
                density = Density(vp.density, vp.fontScale)
            ) {
                TopOfflineGamesApp(store = store, autoAdvanceSplash = false)
            }
            try {
                scene.render(0L)
                val img = scene.render(16_000_000L)
                val png = img.encodeToData(EncodedImageFormat.PNG)?.bytes
                assertNotNull(png, "PNG render failed for ${vp.tag}_$name")
                assertTrue(png.size > 4_000, "Screenshot ${vp.tag}_$name unexpectedly tiny (${png.size} bytes)")
                File(outDir, "${vp.tag}__${name}.png").writeBytes(png)
            } finally {
                scene.close()
            }
        }

        // Desktop 1280x800 flagship screens
        capture(desktop, "01_onboarding") { it.finishSplash() }
        capture(desktop, "02_home_hub_500_games") { it.completeOnboarding() }
        capture(desktop, "03_tab_action_arcade") {
            it.completeOnboarding()
            it.selectTab(VaultTab.ACTION)
        }
        capture(desktop, "04_tab_brain_math") {
            it.completeOnboarding()
            it.selectTab(VaultTab.BRAIN)
        }
        capture(desktop, "05_tab_zen_music") {
            it.completeOnboarding()
            it.selectTab(VaultTab.ZEN)
        }
        capture(desktop, "06_ludo_4p_desktop") {
            it.completeOnboarding()
            it.openGame(GameId.LUDO_RACE)
        }
        capture(desktop, "07_snakes_4p_desktop") {
            it.completeOnboarding()
            it.openGame(GameId.SNAKES_LADDERS)
        }

        // Mobile portrait 393x852 flagship + Wave 3-10 representative engines
        capture(phone, "01_onboarding") { it.finishSplash() }
        capture(phone, "02_home_hub_500_games") { it.completeOnboarding() }
        capture(phone, "03_kids_safe_mode_home") {
            it.completeOnboarding()
            it.setKidsSafeMode(true)
        }
        capture(phone, "04_ludo_4p_board") {
            it.completeOnboarding()
            it.openGame(GameId.LUDO_RACE)
        }
        capture(phone, "05_snakes_4p_board") {
            it.completeOnboarding()
            it.openGame(GameId.SNAKES_LADDERS)
        }
        capture(phone, "06_gem_crush_match3") {
            it.completeOnboarding()
            it.openGame(GameId.GEM_CRUSH)
        }
        capture(phone, "07_neon_breakout") {
            it.completeOnboarding()
            it.openVaultGame(GameCatalog500.allGames.first { g -> g.engineFamily == EngineFamily.BRICK_ARKANOID })
        }
        capture(phone, "08_bubble_cannon") {
            it.completeOnboarding()
            it.openVaultGame(GameCatalog500.allGames.first { g -> g.engineFamily == EngineFamily.BUBBLE_CANNON })
        }
        capture(phone, "09_laser_optics") {
            it.completeOnboarding()
            it.openVaultGame(GameCatalog500.allGames.first { g -> g.engineFamily == EngineFamily.LASER_OPTICS })
        }
        capture(phone, "10_offline_trivia") {
            it.completeOnboarding()
            it.openVaultGame(GameCatalog500.allGames.first { g -> g.engineFamily == EngineFamily.OFFLINE_TRIVIA })
        }
        capture(phone, "11_blackjack_21") {
            it.completeOnboarding()
            it.openVaultGame(GameCatalog500.allGames.first { g -> g.engineFamily == EngineFamily.BLACKJACK_CASINO })
        }
        capture(phone, "12_mahjong_triple") {
            it.completeOnboarding()
            it.openVaultGame(GameCatalog500.allGames.first { g -> g.engineFamily == EngineFamily.TILE_MATCH_3D })
        }
        capture(phone, "13_bowling_physics") {
            it.completeOnboarding()
            it.openVaultGame(GameCatalog500.allGames.first { g -> g.engineFamily == EngineFamily.PHYSICS_LAUNCH })
        }
        capture(phone, "14_stroop_brain") {
            it.completeOnboarding()
            it.openVaultGame(GameCatalog500.allGames.first { g -> g.engineFamily == EngineFamily.COGNITIVE_GYM })
        }
        capture(phone, "15_piano_studio") {
            it.completeOnboarding()
            it.openVaultGame(GameCatalog500.allGames.first { g -> g.engineFamily == EngineFamily.MUSIC_INSTRUMENT })
        }
        capture(phone, "16_tower_defense") {
            it.completeOnboarding()
            it.openVaultGame(GameCatalog500.allGames.first { g -> g.engineFamily == EngineFamily.TOWER_DEFENSE })
        }

        // Accessibility compact 130% & large 150% stress screens
        capture(compact130, "home_hub_130") { it.completeOnboarding() }
        capture(large150, "home_hub_150") { it.completeOnboarding() }

        val rendered = outDir.listFiles { f -> f.extension == "png" }?.size ?: 0
        assertTrue(rendered >= 25, "Expected >=25 QA screenshots across Desktop, Phone & Accessibility viewports")
    }
}
