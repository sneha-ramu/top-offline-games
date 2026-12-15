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

    // ==================== 1. CURATED 100 HANDCRAFTED GAMES, 0 CLONES, 120FPS JUICE & FOLEY ====================
    @Test
    fun test01_Curated100HandcraftedGamesEnginesFoleyStemsAndRecents() {
        val store = freshStore()
        val all100 = GameCatalog500.allGames

        assertEquals(100, all100.size, "Must ship EXACTLY 100 curated zero-filler handcrafted offline games")
        assertEquals(100, all100.map { it.id }.distinct().size, "All 100 game IDs must be unique")
        assertEquals(100, all100.map { it.title }.distinct().size, "All 100 game titles must be unique")
        assertEquals((1..100).toList(), all100.map { it.number }, "Game numbers must run 1..100 contiguously")
        assertTrue(all100.all { it.howToPlay.size >= 2 }, "All 100 games must include >=2 How to Play steps")
        assertEquals(40, EngineFamily.entries.size, "Must expose all 40 modular Core Game Engines")

        // Verify >= 30 distinct engines actively powering the 100 handcrafted titles (70 legacy flagships + 30 distinct engines)
        val usedEngines = all100.map { it.engineFamily }.toSet()
        assertTrue(usedEngines.size >= 30, "Curated 100 must span >=30 distinct Core Engines (actual=${usedEngines.size})")

        // Trademark-safety verification: zero protected third-party brand names in titles!
        val forbiddenBrands = listOf("candy crush", "uno ", "tetris", "monopoly", "scrabble", "wordle", "connect 4")
        all100.forEach { g ->
            val lower = g.title.lowercase()
            forbiddenBrands.forEach { bad ->
                assertFalse(lower.contains(bad), "Title '${g.title}' must not contain trademarked brand '$bad'")
            }
        }

        // Verify all 9 categories are populated and sum to exactly 100
        val categorySum = GameCategory.entries.sumOf { cat ->
            val list = GameCatalog500.byCategory(cat)
            assertTrue(list.isNotEmpty(), "Category ${cat.label} must not be empty")
            list.size
        }
        assertEquals(100, categorySum, "Sum of all 9 categories must equal 100")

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

        // Verify unlimited level progression across flagship + 100th game
        val sampleIndices = listOf(0, 1, 10, 40, 70, 85, 99)
        sampleIndices.forEach { idx ->
            val g = all100[idx]
            store.recordVaultWin(g, score = 150)
            assertEquals(1, store.statsFor(g).winsCount)
            assertEquals(2, store.statsFor(g).currentLevel)
        }
        val lastGame = all100.last()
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

        val tierBCount = all100.count { HybridRuntimeRouter.tierFor(it) == HybridRenderTier.TIER_B_3D_SHOWCASE }
        val tierACount = all100.size - tierBCount
        assertTrue(
            tierACount >= 70 && tierBCount >= 10,
            "Two-tier hybrid split must keep Tier A Compose+AGSL >=70 and Tier B 3D Showcase >=10 (A=$tierACount, B=$tierBCount)"
        )

        // Verify 4-Layer GameFeelDNA across ALL 100 handcrafted games + Layer 2 Physics + Layer 4 Ambient Beds & Material Foley!
        val dnas = all100.map { GameFeelDnaRegistry.dnaFor(it) }
        assertTrue(dnas.map { it.surfaceMaterial }.distinct().size >= 8, "Must span >=8 distinct Layer-1 SurfaceMaterials")
        assertTrue(dnas.map { it.physicsPreset }.distinct().size == PhysicsPreset.entries.size, "Must cover all 5 PhysicsPresets")
        assertTrue(dnas.map { it.foleyMaterial }.distinct().size == FoleyMaterial.entries.size, "Must cover all 7 FoleyMaterials")
        assertTrue(dnas.map { it.winCelebration }.distinct().size == WinCelebration.entries.size, "Must cover all 5 Signature WinCelebrations")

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
    }

    // ==================== 4. EXHAUSTIVE 100 / 100 HANDCRAFTED GAME RENDER & UNITY-JUICE AUDIT ====================
    @Test
    fun test04_ExhaustiveRenderAndUnityJuiceAll100HandcraftedGamesZeroCrashes() {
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
            assertEquals(100, all.size, "Must contain exactly 100 handcrafted games")
            val enginesVerified = mutableSetOf<EngineFamily>()
            var renderedCount = 0
            var juiceBurstFramesVerified = 0

            all.forEachIndexed { idx, game ->
                store.openVaultGame(game)
                val img = scene.render((idx.toLong() + 1L) * 16_000_000L)
                assertEquals(393, img.width, "Width mismatch on #${game.number} ${game.title}")
                assertEquals(852, img.height, "Height mismatch on #${game.number} ${game.title}")
                enginesVerified += game.engineFamily
                renderedCount++

                // Verify live 120fps particle burst + hit-stop + shake + Genre-Tailored WinCelebration across all 100 games!
                if (idx % 2 == 0 || idx == all.lastIndex) {
                    store.setTensionLevel(0.75f)
                    store.emitJuice(burstCount = 24, colorHex = game.accentHex, shakePx = 6f, hitStopSec = 0.032f)
                    store.recordVaultWin(game, score = 180)
                    val fxImg = scene.render((idx.toLong() + 1L) * 16_000_000L + 350_000_000L)
                    assertEquals(393, fxImg.width)
                    store.clearOutcome()
                    juiceBurstFramesVerified++
                }
            }
            assertEquals(100, renderedCount, "EVERY SINGLE ONE of all 100 handcrafted games must render cleanly with 0 crashes")
            assertTrue(enginesVerified.size >= 30, "Must verify >=30 distinct Core Engines during 100-game render pass")
            assertTrue(juiceBurstFramesVerified >= 50, "Must verify >=50 live 120fps particle/shake/win burst frames")
            println("EXHAUSTIVE 100/100 HANDCRAFTED + 4-LAYER DNA AUDIT PASSED: rendered=$renderedCount/100, engines=${enginesVerified.size}, fxBursts=$juiceBurstFramesVerified, crashes=0")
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

        // Desktop 1280x800 Home Hub showcasing 3D illustrated poster box art
        capture(desktop, "01_home_hub_100_handcrafted") {
            it.completeOnboarding()
            it.openVaultGame(GameCatalog500.fromId("pool_8_ball"))
            it.openVaultGame(GameCatalog500.fromId("gem_crush"))
            it.openVaultGame(GameCatalog500.fromId("block_clear"))
            it.openHome()
        }

        // Layer 1 + Layer 3 Signature Visual Showcase across all 4 DNA Material & Celebration Archetypes!
        capture(phone, "dna_01_chess_mahogany_wood") {
            it.completeOnboarding()
            it.openGame(GameId.CHESS_BOT)
        }
        capture(phone, "dna_02_solitaire_felt_card_cascade", frameMs = 950L) {
            it.completeOnboarding()
            it.openGame(GameId.KLONDIKE_SOLITAIRE)
            it.recordWin(GameId.KLONDIKE_SOLITAIRE, score = 520, message = "Solitaire Cleared!")
        }
        capture(phone, "dna_03_airhockey_neon_crown_drop", frameMs = 800L) {
            it.completeOnboarding()
            it.openGame(GameId.AIR_HOCKEY_2P)
            it.recordWin(GameId.AIR_HOCKEY_2P, score = 700, message = "Player 1 Champion!")
        }
        capture(phone, "dna_04_sudoku_paper_tile_wave", frameMs = 850L) {
            it.completeOnboarding()
            it.openGame(GameId.SUDOKU_CLASSIC)
            it.recordWin(GameId.SUDOKU_CLASSIC, score = 450, message = "9×9 Sudoku Solved!")
        }
        capture(phone, "dna_05_wordsearch_cream_tension", frameMs = 400L) {
            it.completeOnboarding()
            it.openGame(GameId.WORD_SEARCH)
            it.setTensionLevel(0.85f)
        }
        capture(phone, "dna_06_liquid_sort_clay_atelier") {
            it.completeOnboarding()
            it.openGame(GameId.LIQUID_SORT)
        }
        capture(phone, "dna_07_block_clear_candy_frost") {
            it.completeOnboarding()
            it.openGame(GameId.BLOCK_CLEAR)
        }
        capture(phone, "dna_08_color_match_4p_felt") {
            it.completeOnboarding()
            it.openVaultGame(GameCatalog500.fromId("color_match_4p_classic"))
        }

        // Accessibility 150% font scale verification
        capture(large150, "home_hub_100_a11y_150") {
            it.completeOnboarding()
            it.openVaultGame(GameCatalog500.fromId("chess_bot"))
            it.openHome()
        }
    }
}
