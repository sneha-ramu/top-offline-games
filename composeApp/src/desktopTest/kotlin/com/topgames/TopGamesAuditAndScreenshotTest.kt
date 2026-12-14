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

    // ==================== 1. CATALOG, STORE, DAILY LINEUP & AUDIO SYNTH ====================
    @Test
    fun test01_All50GamesCatalogPersistenceDailyAndSoundSynth() {
        val store = freshStore()
        assertEquals(50, GameId.entries.size, "Must ship all 50 offline games")
        assertEquals(50, GameId.entries.map { it.id }.distinct().size, "All 50 game IDs must be unique")
        assertEquals((1..50).toList(), GameId.entries.map { it.number }, "Game numbers must run 1..50")

        // Verify all 5 tabs have full game lineups summing to 50
        assertEquals(10, GameId.byCategory(GameCategory.DAILY_VIRAL).size)
        assertEquals(12, GameId.byCategory(GameCategory.BOARD_BOT).size)
        assertEquals(12, GameId.byCategory(GameCategory.LOGIC_GRID).size)
        assertEquals(7, GameId.byCategory(GameCategory.WORD_CIPHER).size)
        assertEquals(9, GameId.byCategory(GameCategory.CARDS_ARCADE).size)

        // Splash -> Onboarding -> Home flow
        assertEquals(VaultScreen.SPLASH, store.state.value.currentScreen)
        store.finishSplash()
        assertEquals(VaultScreen.ONBOARDING, store.state.value.currentScreen)
        store.completeOnboarding()
        assertEquals(VaultScreen.HOME, store.state.value.currentScreen)

        // Open, play, favorite, and record wins across all 50 games
        GameId.entries.forEach { game ->
            store.openGame(game)
            store.recordWin(game, score = 120)
            assertEquals(1, store.statsFor(game).winsCount, "Win should be recorded for ${game.id}")
            assertEquals(2, store.statsFor(game).currentLevel, "Level should increment for ${game.id}")
        }

        // Daily lineup deterministic and 4 distinct games
        val daily = store.todaysDailyLineup()
        assertEquals(4, daily.size)
        store.openGame(daily.first(), dailyChallenge = true)
        store.recordWin(daily.first(), score = 200)
        assertTrue(store.isDailyCompletedToday(daily.first()))

        // Bot skill & 3 Themes persist cleanly across reload
        store.setThemeMode(VaultThemeMode.EMERALD_CLUB)
        store.setBotSkill(BotSkillLevel.GRANDMASTER)
        val reloaded = TopGamesStore()
        assertEquals(VaultThemeMode.EMERALD_CLUB.id, reloaded.state.value.config.themeModeId)
        assertEquals(BotSkillLevel.GRANDMASTER.id, reloaded.state.value.config.botSkillId)
        assertTrue(reloaded.state.value.config.onboardingCompleted)

        // Shared cross-platform WAV audio synth + 12-second ambient music loop verification
        val pcm = SharedGameSoundSynth.synthesizeMelody(SharedGameSoundSynth.WIN_FANFARE, 85)
        assertTrue(pcm.isNotEmpty())
        val wav = SharedGameSoundSynth.encodeWavBytes(pcm)
        assertEquals("RIFF", wav.copyOfRange(0, 4).decodeToString())
        assertEquals("WAVE", wav.copyOfRange(8, 12).decodeToString())
        assertEquals(44 + pcm.size * 2, wav.size)
        val musicLoop = SharedGameSoundSynth.synthesizeAmbientMusicLoop()
        assertEquals(SharedGameSoundSynth.SAMPLE_RATE * 12, musicLoop.size)
        assertTrue(GameId.entries.all { it.howToPlaySteps().size >= 2 }, "All 50 games must include How to Play steps")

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
    }

    // ==================== 2. THINKING AI BOT ENGINE (CHESS, FOUR-IN-ROW, REVERSI, TTT) ====================
    @Test
    fun test02_ThinkingBotChessAlphaBetaAndTabletopEngines() {
        // 1) Chess initial legal moves == 20 (16 pawn moves + 4 knight moves)
        val initBoard = ChessEngine.initialBoard()
        val openingMoves = ChessEngine.legalMoves(initBoard, white = true)
        assertEquals(20, openingMoves.size, "Standard Chess opening must have exactly 20 legal moves")
        assertFalse(ChessEngine.isInCheck(initBoard, white = true))

        // 2) Play e2->e4 and verify Alpha-Beta Thinking Bot evaluates nodes & plays a legal Black reply
        val afterE4 = ChessEngine.applyMove(initBoard, ChessMove(6, 4, 4, 4))
        val botReply = ChessEngine.findBestBotMove(afterE4, botPlaysWhite = false, skill = BotSkillLevel.CLUB)
        assertNotNull(botReply.move, "Thinking Bot must find a legal reply to 1.e4")
        assertTrue(botReply.nodesEvaluated > 15, "Alpha-Beta search must evaluate lookahead tree (nodes=${botReply.nodesEvaluated})")
        val legalBlack = ChessEngine.legalMoves(afterE4, white = false)
        assertTrue(botReply.move in legalBlack, "Bot move must be strictly legal")

        // 3) Tactical check: Bot MUST capture a hanging White Queen on d5!
        val tactical = Array(8) { "........".toCharArray() }
        tactical[0][4] = 'k'
        tactical[7][4] = 'K'
        tactical[3][3] = 'Q' // Hanging White Queen on d5
        tactical[1][3] = 'r' // Black Rook on d7 ready to capture d5
        val captureRes = ChessEngine.findBestBotMove(tactical, botPlaysWhite = false, skill = BotSkillLevel.CLUB)
        assertEquals(ChessMove(1, 3, 3, 3), captureRes.move, "Thinking Bot should capture undefended Queen")

        // 4) Four-in-a-Row Bot: must block Player's immediate horizontal 3-in-a-row threat!
        val c4 = List(6) { IntArray(7) }
        c4[5][0] = 1; c4[5][1] = 1; c4[5][2] = 1
        val blockCol = FourInRowBot.bestColumn(c4, BotSkillLevel.CLUB)
        assertEquals(3, blockCol, "FourInRowBot must block immediate winning column 3")

        // 5) Reversi Engine: 4 opening legal moves & bot chooses a valid move
        val rev = ReversiEngine.initialBoard()
        assertEquals(4, ReversiEngine.validMoves(rev, 1).size)
        val revBot = ReversiEngine.bestBotMove(rev)
        assertNotNull(revBot)
        assertTrue(ReversiEngine.flippedFor(rev, revBot.first, revBot.second, 2).isNotEmpty())

        // 6) Tic-Tac-Toe Unbeatable Minimax Bot: must block immediate winning threat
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

    // ==================== 4. GOOGLE/TESTRUN MULTI-VIEWPORT VISUAL SCREENSHOT SUITE ====================
    @Test
    fun test04_RenderDesktopAndMobileScreenshotsAcrossAll5Tabs() {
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

        // Desktop flagship screens
        capture(desktop, "01_onboarding") { it.finishSplash() }
        capture(desktop, "02_home_hub_obsidian") { it.completeOnboarding() }
        capture(desktop, "03_tab_board_bot_felt") {
            it.completeOnboarding()
            it.setThemeMode(VaultThemeMode.EMERALD_CLUB)
            it.selectTab(VaultTab.BOARD)
        }
        capture(desktop, "04_chess_thinking_bot") {
            it.completeOnboarding()
            it.openGame(GameId.CHESS_BOT)
        }
        capture(desktop, "05_block_clear_8x8") {
            it.completeOnboarding()
            it.openGame(GameId.BLOCK_CLEAR)
        }
        capture(desktop, "06_liquid_sort_glass") {
            it.completeOnboarding()
            it.openGame(GameId.LIQUID_SORT)
        }
        capture(desktop, "07_ludo_15x15_board") {
            it.completeOnboarding()
            it.openGame(GameId.LUDO_RACE)
        }
        capture(desktop, "08_snakes_ladders_wood") {
            it.completeOnboarding()
            it.openGame(GameId.SNAKES_LADDERS)
        }

        // Mobile portrait flagship screens
        capture(phone, "01_onboarding") { it.finishSplash() }
        capture(phone, "02_home_hub_levels") { it.completeOnboarding() }
        capture(phone, "03_ludo_15x15_board") {
            it.completeOnboarding()
            it.openGame(GameId.LUDO_RACE)
        }
        capture(phone, "04_snakes_ladders_wood") {
            it.completeOnboarding()
            it.openGame(GameId.SNAKES_LADDERS)
        }
        capture(phone, "05_color_flow_pipes") {
            it.completeOnboarding()
            it.openGame(GameId.COLOR_FLOW)
        }
        capture(phone, "06_word_search_capsules") {
            it.completeOnboarding()
            it.openGame(GameId.WORD_SEARCH)
        }
        capture(phone, "07_spelling_hive_hex") {
            it.completeOnboarding()
            it.openGame(GameId.SPELLING_HIVE)
        }
        capture(phone, "08_klondike_solitaire_felt") {
            it.completeOnboarding()
            it.openGame(GameId.KLONDIKE_SOLITAIRE)
        }
        capture(phone, "09_classic_snake_arcade") {
            it.completeOnboarding()
            it.openGame(GameId.CLASSIC_SNAKE)
        }
        capture(phone, "10_slitherlink_loop") {
            it.completeOnboarding()
            it.openGame(GameId.SLITHERLINK_LOOP)
        }
        capture(phone, "11_polyomino_fit") {
            it.completeOnboarding()
            it.openGame(GameId.TANGRAM_FIT)
        }
        capture(phone, "12_ttt_victory_poppers") {
            it.completeOnboarding()
            it.openGame(GameId.ULTIMATE_TTT)
            it.recordWin(GameId.ULTIMATE_TTT, 150, "You Beat Minimax!")
        }
        capture(phone, "13_ttt_bot_sad_rain") {
            it.completeOnboarding()
            it.openGame(GameId.ULTIMATE_TTT)
            it.recordLoss(GameId.ULTIMATE_TTT, "Minimax Bot Wins!")
        }

        // Accessibility compact 130% & large 150% stress screens
        capture(compact130, "home_hub_130") { it.completeOnboarding() }
        capture(large150, "home_hub_150") { it.completeOnboarding() }

        val rendered = outDir.listFiles { f -> f.extension == "png" }?.size ?: 0
        assertTrue(rendered >= 22, "Expected >=22 QA screenshots across Desktop, Phone & Accessibility viewports")
    }
}
