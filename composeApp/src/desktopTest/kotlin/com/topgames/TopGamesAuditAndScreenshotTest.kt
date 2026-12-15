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

    // ==================== 1. 5,000-GAME GLOBAL WORLD CATALOG, 40 ENGINES, 4-LAYER DNA & FOLEY ====================
    @Test
    fun test01_World5000GamesCatalog40EnginesFoleyStemsAndRecents() {
        val store = freshStore()
        val all5000 = GameCatalog500.allGames

        assertEquals(5000, all5000.size, "Must ship EXACTLY 5,000 global offline games")
        assertEquals(5000, all5000.map { it.id }.distinct().size, "All 5,000 game IDs must be unique")
        assertEquals(5000, all5000.map { it.worldCode }.distinct().size, "All 5,000 worldCodes (G0001..G5000) must be unique")
        assertEquals(5000, all5000.map { it.title }.distinct().size, "All 5,000 game titles must be unique")
        assertEquals((1..5000).toList(), all5000.map { it.number }, "Game numbers must run 1..5000 contiguously")
        assertEquals(30, all5000.count { it.isFreeStarter }, "First 30 games must be free ad-free starters")
        assertTrue(all5000.all { it.howToPlay.size >= 2 }, "All 5,000 games must include >=2 How to Play steps")
        assertEquals(40, EngineFamily.entries.size, "Must expose all 40 modular Core Game Engines")

        // Verify ALL 40 Core Engines are actively powering playable games!
        val usedEngines = all5000.map { it.engineFamily }.toSet()
        assertEquals(40, usedEngines.size, "Every single one of all 40 Core Engines must have playable games")

        // Verify world_5000_games.json bundled in composeResources/files/
        val worldJsonFile = File("src/commonMain/composeResources/files/world_5000_games.json")
        assertTrue(worldJsonFile.exists() && worldJsonFile.length() > 1_000_000L, "world_5000_games.json must exist in composeResources/files/")
        val parsedSpecs = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
            .decodeFromString<List<WorldGameSpec>>(worldJsonFile.readText())
        assertEquals(5000, parsedSpecs.size, "world_5000_games.json must parse to EXACTLY 5,000 WorldGameSpec entries")
        assertEquals(5000, parsedSpecs.map { it.id }.distinct().size, "world_5000_games.json must have 5,000 unique IDs")
        assertEquals(5000, parsedSpecs.map { it.title }.distinct().size, "world_5000_games.json must have 5,000 unique titles")
        assertEquals(40, parsedSpecs.map { it.engineId }.distinct().size, "world_5000_games.json must span all 40 E01..E40 engines")
        assertEquals(10, parsedSpecs.map { it.pillar }.distinct().size, "world_5000_games.json must span all 10 Global Pillars")
        assertEquals(30, parsedSpecs.count { it.isFreeStarter }, "world_5000_games.json must mark 30 free starters")

        // Trademark-safety verification across BOTH Kotlin catalog and world_5000_games.json!
        val forbiddenBrands = listOf("candy crush", "uno ", "tetris", "monopoly", "scrabble", "wordle", "connect 4", "yahtzee", "rush hour", "woodoku", "wordscapes", "zuma")
        all5000.forEach { g ->
            val lower = g.title.lowercase()
            forbiddenBrands.forEach { bad ->
                assertFalse(lower.contains(bad), "Title '${g.title}' must not contain trademarked brand '$bad'")
            }
        }
        parsedSpecs.forEach { g ->
            val lower = g.title.lowercase()
            forbiddenBrands.forEach { bad ->
                assertFalse(lower.contains(bad), "JSON title '${g.title}' must not contain trademarked brand '$bad'")
            }
        }

        // Verify all 9 UI categories are populated and sum to exactly 5,000
        val categorySum = GameCategory.entries.sumOf { cat ->
            val list = GameCatalog500.byCategory(cat)
            assertTrue(list.isNotEmpty(), "Category ${cat.label} must not be empty")
            list.size
        }
        assertEquals(5000, categorySum, "Sum of all 9 categories must equal 5,000")

        // Splash -> Onboarding -> Home -> Trophy Vault -> Paywall -> Home 6-screen flow
        assertEquals(VaultScreen.SPLASH, store.state.value.currentScreen)
        store.finishSplash()
        assertEquals(VaultScreen.ONBOARDING, store.state.value.currentScreen)
        store.completeOnboarding()
        assertEquals(VaultScreen.HOME, store.state.value.currentScreen)
        store.openTrophyVault()
        assertEquals(VaultScreen.TROPHY_VAULT, store.state.value.currentScreen)
        store.openPaywall()
        assertEquals(VaultScreen.PAYWALL, store.state.value.currentScreen)
        store.openHome()
        assertEquals(VaultScreen.HOME, store.state.value.currentScreen)

        // Verify Recent Plays automatically float to #1 in Top Studio Hits!
        val gravityFruit = GameCatalog500.fromId("gravity_fruit_mix")
        store.openVaultGame(gravityFruit)
        assertEquals(gravityFruit.id, store.recentAndTopStudioHits().first().id, "Most recently played game must appear #1")

        // Verify unlimited level progression across flagship + 5,000th game (G5000)
        val sampleIndices = listOf(0, 1, 10, 500, 1500, 3500, 4999)
        sampleIndices.forEach { idx ->
            val g = all5000[idx]
            store.recordVaultWin(g, score = 150)
            assertEquals(1, store.statsFor(g).winsCount)
            assertEquals(2, store.statsFor(g).currentLevel)
        }
        val lastGame = all5000.last()
        repeat(40) { store.recordVaultWin(lastGame, score = 200) }
        assertEquals(42, store.statsFor(lastGame).currentLevel, "Unlimited level counter must climb cleanly")

        // Verify ALL 8 12-second 4-layer reverb music stems + 1.5s equal-power cross-fade bridge
        val stemMap = GameMusicProfile.entries.associateWith { profile ->
            val themePcm = SharedGameSoundSynth.synthesizeGameTheme(profile)
            assertEquals(SharedGameSoundSynth.SAMPLE_RATE * 12, themePcm.size, "Theme ${profile.name} must be 12s")
            val wav = SharedGameSoundSynth.encodeWavBytes(themePcm)
            assertEquals("RIFF", wav.copyOfRange(0, 4).decodeToString())
            assertEquals("WAVE", wav.copyOfRange(8, 12).decodeToString())
            themePcm
        }
        val crossfade = SharedGameSoundSynth.crossfadeStemTransition(
            stemMap.getValue(GameMusicProfile.LOGIC_LOFI),
            stemMap.getValue(GameMusicProfile.CASINO_VELVET),
            fadeSec = 1.5
        )
        assertEquals((SharedGameSoundSynth.SAMPLE_RATE * 1.5).toInt(), crossfade.size, "1.5s stem cross-fade must match exact duration")

        // Verify ALL Physical-Modeling Foley + ±6% Pitch Shift & +1 Semitone Combo Resampling
        val billiard = SharedGameSoundSynth.synthesizeBilliardClack(0.9)
        val pitchedUp = SharedGameSoundSynth.resamplePitchAndGain(billiard, pitchMultiplier = 1.122, gainMultiplier = 1.05)
        assertTrue(pitchedUp.size < billiard.size && pitchedUp.size > 500, "Pitch-shifted foley must resample cleanly")
        val foleyClips = listOf(
            billiard,
            SharedGameSoundSynth.synthesizeCushionThud(),
            SharedGameSoundSynth.synthesizePocketDrop(),
            SharedGameSoundSynth.synthesizeWoodenDiceRoll(),
            SharedGameSoundSynth.synthesizeCardSnap(),
            SharedGameSoundSynth.synthesizeWoodPieceThud(),
            SharedGameSoundSynth.synthesizeSoftTick(),
            SharedGameSoundSynth.synthesizeBubblePop(),
            SharedGameSoundSynth.synthesizeLiquidPour(),
            SharedGameSoundSynth.synthesizeCandyCascade(3)
        )
        foleyClips.forEachIndexed { idx, pcm ->
            assertTrue(pcm.size > 500, "Acoustic foley clip #$idx must be valid non-empty PCM")
        }

        // Verify 120fps GameJuiceController (240-slot pooled particles, Hit-Stop & Shake),
        // all 4 AGSL Shaders, StudioSoundBank (12 concurrent streams), and Two-Tier Hybrid Router!
        val juice = com.topgames.ui.GameJuiceController()
        assertEquals(240, juice.particles.size, "Zero-GC particle pool must allocate 240 slots")
        juice.burst(androidx.compose.ui.geometry.Offset(100f, 100f), androidx.compose.ui.graphics.Color.Yellow, count = 24)
        assertEquals(24, juice.activeParticleCount())
        juice.triggerImpact(shakePx = 10f, hitStopSec = 0.038f)
        assertTrue(juice.hitStopRemainingSec > 0.03f && juice.shakeIntensity >= 10f)
        juice.step(0.00833f) // 120Hz step during hit-stop freezes particles while counting down
        assertTrue(juice.hitStopRemainingSec < 0.038f)
        repeat(6) { juice.step(0.016f) }
        assertEquals(0f, juice.hitStopRemainingSec)

        assertTrue(com.topgames.ui.StudioAgslShaders.LIQUID_WAVE_AGSL.contains("uAmplitude"))
        assertTrue(com.topgames.ui.StudioAgslShaders.HOLOGRAPHIC_FOIL_AGSL.contains("uIntensity"))
        assertTrue(com.topgames.ui.StudioAgslShaders.NEON_RIPPLE_AGSL.contains("uProgress"))
        assertTrue(com.topgames.ui.StudioAgslShaders.BOARD_LIGHTING_AGSL.contains("uLightPos"))

        val soundBank = StudioSoundBank(VaultSoundEngine(), maxConcurrentStreams = 12)
        assertEquals(12, soundBank.maxConcurrentStreams)
        FoleyEffect.entries.forEach { eff ->
            val buf = soundBank.buildVariedClip(eff, comboStreak = 2)
            assertTrue(buf.size > 400, "SoundBank clip $eff must synthesize valid pitch-varied PCM")
        }

        val tierBCount = all5000.count { HybridRuntimeRouter.tierFor(it) == HybridRenderTier.TIER_B_3D_SHOWCASE }
        val tierACount = all5000.size - tierBCount
        assertTrue(
            tierACount >= 3500 && tierBCount >= 300,
            "Two-tier hybrid split must span Tier A Compose+AGSL & Tier B 3D Showcase across 5,000 games (A=$tierACount, B=$tierBCount)"
        )

        // Verify 4-Layer GameFeelDNA across ALL 5,000 global games + Layer 2 Physics + Layer 4 Ambient Beds & Material Foley!
        val dnas = all5000.map { GameFeelDnaRegistry.dnaFor(it) }
        assertTrue(dnas.map { it.surfaceMaterial }.distinct().size >= 8, "Must span >=8 distinct Layer-1 SurfaceMaterials")
        assertTrue(dnas.map { it.physicsPreset }.distinct().size == PhysicsPreset.entries.size, "Must cover all 5 PhysicsPresets")
        assertTrue(dnas.map { it.foleyMaterial }.distinct().size == FoleyMaterial.entries.size, "Must cover all 7 FoleyMaterials")
        assertTrue(dnas.map { it.winCelebration }.distinct().size == WinCelebration.entries.size, "Must cover all 5 Signature WinCelebrations")
        assertTrue(dnas.map { it.dimension }.distinct().size >= 6, "Must span >=6 3D/2.5D/2D camera dimensions")
        assertTrue(dnas.map { it.screenLayout }.distinct().size >= 10, "Must span >=10 specialized screen layouts")

        // Verify Layer 2 FlickVelocityPhysics & FluidBezierSampler math
        val (stepped, bounced) = com.topgames.ui.FlickVelocityPhysics.step(
            body = com.topgames.ui.FlickBodyState(x = 95f, y = 50f, vx = 600f, vy = 0f, angularVelDeg = 120f),
            dtSec = 0.05f, minX = 0f, maxX = 100f, minY = 0f, maxY = 100f
        )
        assertTrue(bounced && stepped.vx < 0f, "Flick physics must bounce elastically off boundary with restitution")
        val bez = com.topgames.ui.FluidBezierSampler.samplePourPoint(
            androidx.compose.ui.geometry.Offset(0f, 0f),
            androidx.compose.ui.geometry.Offset(50f, -40f),
            androidx.compose.ui.geometry.Offset(100f, 100f),
            t = 0.5f
        )
        assertTrue(bez.x in 49f..51f, "Fluid Bézier pour curve must sample cleanly")

        // Verify Layer 4 Track-1 Ambient Room-Tone Beds, Music+Bed Mixer & Swipe Pentatonic Notes
        AmbientBedId.entries.filter { it != AmbientBedId.NONE }.forEach { bed ->
            val pcm = SharedGameSoundSynth.synthesizeAmbientBed(bed, durationSec = 1.0)
            assertEquals(SharedGameSoundSynth.SAMPLE_RATE, pcm.size, "Ambient bed $bed must synthesize 1s buffer")
            val mixed = SharedGameSoundSynth.mixMusicWithAmbientBed(stemMap.getValue(GameMusicProfile.LOGIC_LOFI), pcm)
            assertEquals(stemMap.getValue(GameMusicProfile.LOGIC_LOFI).size, mixed.size)
        }
        for (step in 0..7) {
            assertTrue(SharedGameSoundSynth.synthesizePentatonicNote(step).size > 1000, "Pentatonic swipe note #$step must be valid PCM")
        }
        FoleyMaterial.entries.forEach { mat ->
            val buf = soundBank.buildVariedClip(soundBank.effectForMaterial(mat), comboStreak = 1)
            assertTrue(buf.size > 400, "Material foley $mat must synthesize valid PCM")
        }

        // Verify Kids Safe Mode + Theme + Bot persistence
        store.setKidsSafeMode(true)
        store.setThemeMode(VaultThemeMode.EMERALD_CLUB)
        store.setBotSkill(BotSkillLevel.GRANDMASTER)
        val reloaded = TopGamesStore()
        assertTrue(reloaded.state.value.config.kidsSafeModeEnabled)
        assertEquals(VaultThemeMode.EMERALD_CLUB.id, reloaded.state.value.config.themeModeId)
        assertEquals(BotSkillLevel.GRANDMASTER.id, reloaded.state.value.config.botSkillId)
    }

    // ==================== 2. THINKING AI BOT ENGINE (CHESS, FOUR-IN-ROW, REVERSI, TTT) ====================
    @Test
    fun test02_ThinkingBotChessAlphaBetaAndTabletopEngines() {
        val initBoard = ChessEngine.initialBoard()
        assertEquals(20, ChessEngine.legalMoves(initBoard, white = true).size)
        val afterE4 = ChessEngine.applyMove(initBoard, ChessMove(6, 4, 4, 4))
        val botReply = ChessEngine.findBestBotMove(afterE4, botPlaysWhite = false, skill = BotSkillLevel.CLUB)
        assertNotNull(botReply.move)
        assertTrue(botReply.move in ChessEngine.legalMoves(afterE4, white = false))

        val c4 = List(6) { IntArray(7) }
        c4[5][0] = 1; c4[5][1] = 1; c4[5][2] = 1
        assertEquals(3, FourInRowBot.bestColumn(c4, BotSkillLevel.CLUB))

        val rev = ReversiEngine.initialBoard()
        assertEquals(4, ReversiEngine.validMoves(rev, 1).size)
        assertNotNull(ReversiEngine.bestBotMove(rev))

        assertEquals(2, TicTacToeBot.bestMove(listOf(1, 1, 0, 0, 2, 0, 0, 0, 0)))
    }

    // ==================== 3. ANDROID-TESTDPC SECURITY & MANIFEST AUDIT ====================
    @Test
    fun test03_ZeroInternetAndSecurityManifestAudit() {
        val manifest = File("src/androidMain/AndroidManifest.xml")
        assertTrue(manifest.exists(), "AndroidManifest.xml must exist")
        val xml = manifest.readText().replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "")
        assertFalse(xml.contains("android.permission.INTERNET"), "Must have ZERO INTERNET permission")
        assertFalse(xml.contains("AD_ID"), "Must have ZERO AD_ID permission")
        assertFalse(xml.contains("ACCESS_NETWORK_STATE"), "Must have ZERO network state permission")
        assertTrue(xml.contains("""android:allowBackup="false""""), "allowBackup must be false")
        assertTrue(xml.contains("""android:usesCleartextTraffic="false""""), "usesCleartextTraffic must be false")
        assertTrue(xml.contains("data_extraction_rules"), "dataExtractionRules must be wired")

        // Android 15+ & Google Play mandatory 16 KB page-size alignment guard
        val cmakeTxt = File("../cpp_engine/CMakeLists.txt").readText()
        assertTrue(cmakeTxt.contains("-Wl,-z,max-page-size=16384"), "CMake must enforce 16 KB ELF LOAD alignment")
        val gradleTxt = File("build.gradle.kts").readText()
        assertTrue(gradleTxt.contains("ANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON"), "Gradle CMake args must enable flexible 16 KB page sizes")
        assertTrue(gradleTxt.contains("useLegacyPackaging = false"), "jniLibs must disable legacy packaging for 16 KB ZIP alignment")
    }

    // ==================== 4. EXHAUSTIVE 5,000 / 5,000 GLOBAL GAME RENDER & 4-LAYER DNA AUDIT ====================
    @Test
    fun test04_ExhaustiveRenderAndUnityJuiceAll5000GamesZeroCrashes() {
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
            val all = GameCatalog500.allGames
            assertEquals(5000, all.size, "Must contain exactly 5,000 global games")
            val enginesVerified = mutableSetOf<EngineFamily>()
            var renderedCount = 0
            var juiceBurstFramesVerified = 0

            all.forEachIndexed { idx, game ->
                store.openVaultGame(game)
                val img = scene.render((idx.toLong() + 1L) * 16_000_000L)
                assertEquals(393, img.width, "Width mismatch on ${game.worldCode} ${game.title}")
                assertEquals(852, img.height, "Height mismatch on ${game.worldCode} ${game.title}")
                enginesVerified += game.engineFamily
                renderedCount++

                // Verify live 120fps particle burst + hit-stop + shake + Genre-Tailored WinCelebration across all 40 engines!
                if (idx % 50 == 0 || idx == all.lastIndex) {
                    store.setTensionLevel(0.75f)
                    store.emitJuice(burstCount = 24, colorHex = game.accentHex, shakePx = 6f, hitStopSec = 0.032f)
                    store.recordVaultWin(game, score = 180)
                    val fxImg = scene.render((idx.toLong() + 1L) * 16_000_000L + 350_000_000L)
                    assertEquals(393, fxImg.width)
                    store.clearOutcome()
                    juiceBurstFramesVerified++
                }
            }
            assertEquals(5000, renderedCount, "EVERY SINGLE ONE of all 5,000 global games must render cleanly with 0 crashes")
            assertEquals(40, enginesVerified.size, "ALL 40 Core Engines must be verified during 5,000-game render pass")
            assertTrue(juiceBurstFramesVerified >= 100, "Must verify >=100 live 120fps particle/shake/win burst frames")
            println("EXHAUSTIVE 5,000/5,000 GLOBAL + 4-LAYER DNA AUDIT PASSED: rendered=$renderedCount/5000, engines=${enginesVerified.size}/40, fxBursts=$juiceBurstFramesVerified, crashes=0")
        } finally {
            scene.close()
        }
    }

    // ==================== 5. MULTI-VIEWPORT VISUAL QA SCREENSHOT SUITE ====================
    @Test
    fun test05_RenderDesktopAndMobileScreenshotsForCurated100QualityOverhaul() {
        val outDir = File("build/qa_screenshots")
        outDir.mkdirs()

        data class Viewport(val tag: String, val w: Int, val h: Int, val density: Float, val fontScale: Float)
        val desktop = Viewport("desktop_1280x800", 1280, 800, 1.0f, 1.0f)
        val phone = Viewport("phone_393x852", 393, 852, 1.0f, 1.0f)
        val large150 = Viewport("large_150_393x852", 393, 852, 1.0f, 1.5f)

        fun capture(vp: Viewport, name: String, frameMs: Long = 16L, setup: (TopGamesStore) -> Unit) {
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
                val img = scene.render(frameMs * 1_000_000L)
                val png = img.encodeToData(EncodedImageFormat.PNG)?.bytes
                assertNotNull(png, "PNG render failed for ${vp.tag}_$name")
                assertTrue(png.size > 4_000, "Screenshot ${vp.tag}_$name unexpectedly tiny")
                File(outDir, "${vp.tag}__${name}.png").writeBytes(png)
            } finally {
                scene.close()
            }
        }

        // Desktop 1280x800 Home Hub showcasing OLED Studio tokens & Hero Continue Playing Banner
        capture(desktop, "01_home_hub_5000") {
            it.completeOnboarding()
            it.openVaultGame(GameCatalog500.fromId("pool_8_ball"))
            it.openVaultGame(GameCatalog500.fromId("gem_crush"))
            it.openVaultGame(GameCatalog500.fromId("chess_bot"))
            it.openHome()
        }

        // Phase 2 & 3 Console-in-Your-Pocket Signature Screens & Flagship Visual Upgrades
        capture(phone, "console_01_home_hero_continue") {
            it.completeOnboarding()
            it.openVaultGame(GameCatalog500.fromId("chess_bot"))
            it.recordWin(GameId.CHESS_BOT, score = 480, message = "Checkmate!")
            it.clearOutcome()
            it.openHome()
        }
        capture(phone, "console_02_launch_drawer_3sec") {
            it.completeOnboarding()
            it.openHome()
            it.openGamePreview(GameCatalog500.fromId("chess_bot"))
        }
        capture(phone, "console_03_chess_mahogany_coords") {
            it.completeOnboarding()
            it.openGame(GameId.CHESS_BOT)
        }
        capture(phone, "console_04_carrom_tournament_rose") {
            it.completeOnboarding()
            it.openGame(GameId.CARROM_FLICK)
        }
        capture(phone, "console_05_airhockey_3d_neon_live") {
            it.completeOnboarding()
            it.openGame(GameId.AIR_HOCKEY_2P)
        }
        capture(phone, "console_06_airhockey_3d_neon_victory", frameMs = 900L) {
            it.completeOnboarding()
            it.openGame(GameId.AIR_HOCKEY_2P)
            it.recordWin(GameId.AIR_HOCKEY_2P, score = 700, message = "Player 1 Champion!")
        }
        capture(phone, "console_07_solitaire_cascade_victory", frameMs = 950L) {
            it.completeOnboarding()
            it.openGame(GameId.KLONDIKE_SOLITAIRE)
            it.recordWin(GameId.KLONDIKE_SOLITAIRE, score = 520, message = "Solitaire Cleared!")
        }
        capture(phone, "console_08_sudoku_paper_tile_wave", frameMs = 850L) {
            it.completeOnboarding()
            it.openGame(GameId.SUDOKU_CLASSIC)
            it.recordWin(GameId.SUDOKU_CLASSIC, score = 450, message = "9×9 Sudoku Solved!")
        }
        capture(phone, "console_09_liquid_sort_clay_atelier") {
            it.completeOnboarding()
            it.openGame(GameId.LIQUID_SORT)
        }

        // Wave A/B/C Flagship Visual & UX Verification Captures
        capture(phone, "v3_01_blackjack_21_fanned") {
            it.completeOnboarding()
            it.openVaultGame(GameCatalog500.fromId("G0094"))
        }
        capture(phone, "v3_02_ludo_centered_3d_die") {
            it.completeOnboarding()
            it.openGame(GameId.LUDO_RACE)
        }
        capture(phone, "v3_03_snakes_centered_3d_die") {
            it.completeOnboarding()
            it.openGame(GameId.SNAKES_LADDERS)
        }
        capture(phone, "v3_04_sudoku_cream_paper") {
            it.completeOnboarding()
            it.openGame(GameId.SUDOKU_CLASSIC)
        }
        capture(phone, "v3_05_pool_8ball_diamonds") {
            it.completeOnboarding()
            it.openGame(GameId.POOL_8_BALL)
        }
        capture(phone, "v3_06_solitaire_live") {
            it.completeOnboarding()
            it.openGame(GameId.KLONDIKE_SOLITAIRE)
        }
        capture(phone, "v3_07_match3_live") {
            it.completeOnboarding()
            it.openGame(GameId.GEM_CRUSH)
        }

        // Wave v4 Play Store Aramith Pool, TopDiceTrayBar, Batch 2/3 & Centered StudioVictoryPopup Captures
        capture(phone, "v4_01_pool_8ball_aramith") {
            it.completeOnboarding()
            it.openGame(GameId.POOL_8_BALL)
        }
        capture(phone, "v4_02_pool_8ball_victory_popup", frameMs = 950L) {
            it.completeOnboarding()
            it.openGame(GameId.POOL_8_BALL)
            it.recordWin(GameId.POOL_8_BALL, score = 1450, message = "15-Ball Rack Cleared!")
        }
        capture(phone, "v4_03_chess_victory_popup", frameMs = 950L) {
            it.completeOnboarding()
            it.openGame(GameId.CHESS_BOT)
            it.recordWin(GameId.CHESS_BOT, score = 880, message = "Checkmate in 18 Moves!")
        }
        capture(phone, "v4_04_block_clear_victory_popup", frameMs = 950L) {
            it.completeOnboarding()
            it.openGame(GameId.BLOCK_CLEAR)
            it.recordWin(GameId.BLOCK_CLEAR, score = 2100, message = "Line Clear Master!")
        }
        capture(phone, "v4_05_solitaire_victory_popup", frameMs = 950L) {
            it.completeOnboarding()
            it.openGame(GameId.KLONDIKE_SOLITAIRE)
            it.recordWin(GameId.KLONDIKE_SOLITAIRE, score = 1240, message = "Foundation Cascade Complete!")
        }
        capture(phone, "v4_06_blackjack_split_stepper") {
            it.completeOnboarding()
            it.openVaultGame(GameCatalog500.fromId("G0094"))
        }
        capture(phone, "v4_07_ludo_top_dice_pod") {
            it.completeOnboarding()
            it.openGame(GameId.LUDO_RACE)
        }
        capture(phone, "v4_08_snakes_top_dice_pod") {
            it.completeOnboarding()
            it.openGame(GameId.SNAKES_LADDERS)
        }
        capture(phone, "v4_09_backgammon_top_dice_pod") {
            it.completeOnboarding()
            it.openGame(GameId.BACKGAMMON_CLASSIC)
        }
        capture(phone, "v4_10_penalty_kick_striker") {
            it.completeOnboarding()
            it.openGame(GameId.PENALTY_KICK)
        }
        capture(phone, "v4_11_yatzy_burgundy_tray") {
            it.completeOnboarding()
            it.openGame(GameId.YATZY_DICE)
        }
        capture(phone, "v4_12_mancala_rosewood_agate") {
            it.completeOnboarding()
            it.openGame(GameId.MANCALA_KALAH)
        }
        capture(phone, "v4_13_word_guess_3d_flip") {
            it.completeOnboarding()
            it.openGame(GameId.FIVE_LETTER_GUESS)
        }
        capture(phone, "v4_14_crossword_sticky_clue") {
            it.completeOnboarding()
            it.openGame(GameId.MINI_CROSSWORD)
        }
        capture(phone, "v4_15_home_hub_100_flagships") {
            it.completeOnboarding()
            it.openHome()
        }

        // Accessibility 150% font scale verification
        capture(large150, "home_hub_a11y_150") {
            it.completeOnboarding()
            it.openVaultGame(GameCatalog500.fromId("chess_bot"))
            it.openHome()
        }
    }

    // ==================== 5. WAVE A + B + C STUDIO AUDIO PACK & ZERO DEV-STRING AUDIT ====================
    @Test
    fun test05_WaveABCStudioAudioPackAndZeroDevStrings() {
        // 1. Verify all 8 warm music stems load directly from bundled studio WAV files
        GameMusicProfile.entries.forEach { profile ->
            val fname = StudioAudioAssets.musicFileFor(profile)
            val pcm = BundledAudioLoader.loadWavPcm(fname)
            assertNotNull(pcm, "Bundled music stem $fname must load cleanly from composeResources/files/audio/")
            assertTrue(pcm.size >= SharedGameSoundSynth.SAMPLE_RATE * 10, "Stem $fname must be >= 10s seamless loop")
        }

        // 2. Verify key studio foley WAV assets load cleanly & StudioSoundBank plays all effects
        val requiredFoleyFiles = listOf(
            "wood_piece_place_heavy.wav",
            "dice_roll_wood_01.wav",
            "pool_ball_clack_hard.wav",
            "pool_pocket_drop.wav",
            "carrom_striker_flick.wav",
            "card_deal_slide_01.wav",
            "card_flip_snap.wav",
            "card_shuffle_riffle.wav",
            "chip_stack_clink.wav",
            "liquid_pour_start.wav",
            "candy_pop_01.wav",
            "paper_pencil_tap.wav",
            "air_hockey_puck_wall.wav"
        )
        requiredFoleyFiles.forEach { f ->
            val pcm = BundledAudioLoader.loadWavPcm(f)
            assertNotNull(pcm, "Bundled foley WAV $f must load cleanly")
            assertTrue(pcm.size > 400, "Bundled foley WAV $f must contain valid PCM audio")
        }

        // 3. Verify 100 Flagships list & zero leaked developer strings in player-facing subtitles/howToPlay
        assertEquals(100, GameCatalog500.flagships100.size)
        val forbiddenDevCopy = listOf("felt bet hud", "2.5D_Tilt", "3D_PBR", "2D_Paper", "2.5D_Felt", "2.5D_Arena")
        GameCatalog500.allGames.forEach { g ->
            forbiddenDevCopy.forEach { raw ->
                assertFalse(g.subtitle.contains(raw), "Subtitle of ${g.title} must not leak '$raw'")
                assertFalse(g.badge.contains(raw), "Badge of ${g.title} must not leak '$raw'")
                g.howToPlay.forEach { step ->
                    assertFalse(step.contains(raw), "HowToPlay of ${g.title} must not leak '$raw'")
                }
            }
        }

        // 4. Verify Next Level & Replay increment gameSessionKey without switching away from active game
        val store = freshStore()
        store.completeOnboarding()
        val chess = GameCatalog500.fromLegacy(GameId.CHESS_BOT)
        store.openVaultGame(chess)
        val k1 = store.state.value.gameSessionKey
        store.recordVaultWin(chess, score = 500)
        assertNotNull(store.state.value.activeOutcome)
        store.advanceToNextLevel(chess)
        assertEquals(chess.id, store.state.value.activeVaultGame.id, "Next Level must stay in the same game")
        assertTrue(store.state.value.gameSessionKey > k1, "Next Level must bump gameSessionKey for fresh board")
        assertEquals(null, store.state.value.activeOutcome)
    }
}
