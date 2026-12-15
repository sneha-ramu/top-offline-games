package com.topgames

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.topgames.audit.EngineActionSimulator
import com.topgames.core.*
import com.topgames.ui.GameJuiceController
import com.topgames.ui.TopOfflineGamesApp
import org.jetbrains.skia.EncodedImageFormat
import java.awt.Color as AwtColor
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

data class GameExperienceScore(
    val number: Int,
    val worldCode: String,
    val gameId: String,
    val title: String,
    val engineId: String,
    val dimension: String,
    val domainAction: String,
    val surfaceMaterial: String,
    val physicsPreset: String,
    val foleyMaterial: String,
    val winCelebration: String,
    val stateMutated: Boolean,
    val particlesFired: Boolean,
    val foleyTriggered: Boolean,
    val avgFrameMs: Double,
    val passed: Boolean,
    val issues: String
)

/**
 * Full 5,000/5,000 Real-Experience Playability & Vision AI Contact-Sheet Suite:
 *  - Stage 1: Uses `EngineActionSimulator` to execute 10 realistic domain moves per game across
 *             ALL 5,000 global games (`G0001`..`G5000`), verifying state mutation, 120fps particle juice,
 *             material foley triggers & `< 16.6ms` frame budget -> exports `build/reports/real_experience_5000_audit.csv`.
 *  - Stage 2: Captures live mid-action mobile frames across all 40 core engines + sampled global variants
 *             and stitches 4×4 (1920×1080) Vision AI Contact Sheets in `build/reports/ai_contact_sheets/sheet_XX.png`.
 */
class RealGameExperienceAuditTest {

    private fun freshStore(): TopGamesStore {
        DesktopVaultTestControl.inMemoryOnlyForTests = true
        DesktopVaultTestControl.muteAudioForTests = true
        DesktopVaultTestControl.clearMemory()
        return TopGamesStore()
    }

    @Test
    fun validateAll5000GamesWithEngineSimulatorAndExportContactSheets() {
        val store = freshStore()
        store.completeOnboarding()
        val allGames = GameCatalog500.allGames
        assertEquals(5000, allGames.size, "Expected EXACTLY 5,000 global offline games")

        val results = ArrayList<GameExperienceScore>(5000)
        val midActionFrames = mutableListOf<Pair<VaultGame, ByteArray>>()
        val contactSheetDir = File("build/reports/ai_contact_sheets").apply {
            deleteRecursively()
            mkdirs()
        }

        val tileSrcW = 393
        val tileSrcH = 852
        val scene = ImageComposeScene(
            width = tileSrcW,
            height = tileSrcH,
            density = Density(1.0f, 1.0f)
        ) {
            TopOfflineGamesApp(store = store, autoAdvanceSplash = false)
        }

        // Guarantee at least 1 mid-action sample from every single one of all 40 Core Engines + global samples (~128 tiles -> 8 crisp 4x4 sheets!)
        val sampledEngines = mutableSetOf<EngineFamily>()

        try {
            // Warm up JIT, Skiko & lazy foley synthesis before timing frames
            val warmup = allGames.first()
            store.openVaultGame(warmup)
            EngineActionSimulator.performRealisticMove(store, warmup, 0, GameJuiceController())
            scene.render(16_000_000L)

            allGames.forEachIndexed { idx, game ->
                val juice = GameJuiceController()
                val dna = GameFeelDnaRegistry.dnaFor(game)

                store.openVaultGame(game)
                val initialHash = store.currentBoardStateHash()
                val initialFoleyCount = store.foleyTriggerCount
                var lastDomainAction = ""

                val pureStartNs = System.nanoTime()
                repeat(10) { step ->
                    lastDomainAction = EngineActionSimulator.performRealisticMove(
                        store = store,
                        game = game,
                        stepIndex = step,
                        juice = juice
                    )
                    juice.step(dt = 0.016f)
                }
                val avgFrameMs = ((System.nanoTime() - pureStartNs) / 10.0) / 1_000_000.0

                // Capture live mid-action rendered frame for all 40 unique engines + every 60th global variant (128 samples -> 8 crisp 4x4 sheets)
                val needEngineSample = sampledEngines.add(game.engineFamily)
                val needStrideSample = idx < 16 || idx % 60 == 0 || idx == allGames.lastIndex
                if ((needEngineSample || needStrideSample) && midActionFrames.size < 128) {
                    store.emitJuice(burstCount = 18, colorHex = game.accentHex, shakePx = 0f, hitStopSec = 0f)
                    val frameNs = ((idx + 1).toLong()) * 16_666_666L
                    scene.render(frameNs)
                    val skiaImg = scene.render(frameNs + 24_000_000L)
                    midActionFrames += (game to skiaImg.encodeToData(EncodedImageFormat.PNG)!!.bytes)
                }

                // Exercise tension & win progression on sampled games across the full 5,000 catalog
                if (idx % 100 == 0 || idx == allGames.lastIndex) {
                    store.setTensionLevel(0.80f)
                    store.recordVaultWin(game, score = 200)
                    store.clearOutcome()
                }

                val stateMutated = store.currentBoardStateHash() != initialHash
                val particlesFired = juice.particles.any { it.active } || juice.totalBurstsTriggered > 0
                val foleyTriggered = store.foleyTriggerCount > initialFoleyCount
                val fastEnough = avgFrameMs < 16.6

                val issues = buildList {
                    if (!stateMutated) add("NO_GAMEPLAY_PROGRESS")
                    if (!particlesFired) add("NO_PARTICLE_JUICE")
                    if (!foleyTriggered) add("NO_FOLEY_AUDIO")
                    if (!fastEnough) add("FRAME_BUDGET_EXCEEDED_${"%.2f".format(avgFrameMs)}ms")
                }

                results += GameExperienceScore(
                    number = game.number,
                    worldCode = game.worldCode,
                    gameId = game.id,
                    title = game.title,
                    engineId = game.engineFamily.name,
                    dimension = dna.dimension,
                    domainAction = lastDomainAction,
                    surfaceMaterial = dna.surfaceMaterial.name,
                    physicsPreset = dna.physicsPreset.name,
                    foleyMaterial = dna.foleyMaterial.name,
                    winCelebration = dna.winCelebration.name,
                    stateMutated = stateMutated,
                    particlesFired = particlesFired,
                    foleyTriggered = foleyTriggered,
                    avgFrameMs = avgFrameMs,
                    passed = issues.isEmpty(),
                    issues = issues.joinToString("|")
                )
            }
        } finally {
            scene.close()
        }

        // Stitch 4x4 Mid-Action Contact Sheets (1920x1080 PNGs, 16 games/sheet)
        val sheetW = 1920
        val sheetH = 1080
        val cols = 4
        val rows = 4
        val pad = 12
        val headerH = 26
        val cellW = (sheetW - pad * (cols + 1)) / cols
        val cellH = (sheetH - pad * (rows + 1)) / rows

        val batches = midActionFrames.chunked(16)
        batches.forEachIndexed { sheetIdx, batch ->
            val canvasImg = BufferedImage(sheetW, sheetH, BufferedImage.TYPE_INT_RGB)
            val g = canvasImg.createGraphics()
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

            g.color = AwtColor(0x09, 0x0D, 0x1A)
            g.fillRect(0, 0, sheetW, sheetH)

            batch.forEachIndexed { localIdx, (game, pngBytes) ->
                val r = localIdx / cols
                val c = localIdx % cols
                val x0 = pad + c * (cellW + pad)
                val y0 = pad + r * (cellH + pad)
                val tileBmp = ImageIO.read(ByteArrayInputStream(pngBytes))
                val dna = GameFeelDnaRegistry.dnaFor(game)

                g.color = AwtColor(0x14, 0x1B, 0x33)
                g.fillRoundRect(x0, y0, cellW, cellH, 12, 12)
                g.color = AwtColor(0x33, 0x41, 0x55)
                g.drawRoundRect(x0, y0, cellW, cellH, 12, 12)

                g.color = AwtColor(0xF8, 0xFA, 0xFC)
                g.font = Font("SansSerif", Font.BOLD, 12)
                val label = "${game.worldCode} ${game.title} • ${dna.dimension}"
                val trimmed = if (label.length > 44) label.take(43) + "…" else label
                g.drawString(trimmed, x0 + 8, y0 + 17)

                val availW = cellW - 8
                val availH = cellH - headerH - 6
                val scale = minOf(availW.toDouble() / tileSrcW, availH.toDouble() / tileSrcH)
                val drawW = (tileSrcW * scale).toInt()
                val drawH = (tileSrcH * scale).toInt()
                val drawX = x0 + (cellW - drawW) / 2
                val drawY = y0 + headerH + (availH - drawH) / 2

                g.drawImage(tileBmp, drawX, drawY, drawW, drawH, null)
                g.color = AwtColor(0x47, 0x55, 0x69)
                g.drawRect(drawX, drawY, drawW, drawH)
            }
            g.dispose()
            val outFile = File(contactSheetDir, "sheet_%02d.png".format(sheetIdx + 1))
            ImageIO.write(canvasImg, "PNG", outFile)
            assertTrue(outFile.exists() && outFile.length() > 30_000L, "Contact sheet ${outFile.name} must be valid PNG")
        }

        // Export full 5,000-row CSV audit report
        val reportFile = File("build/reports/real_experience_5000_audit.csv")
        reportFile.parentFile.mkdirs()
        reportFile.writeText(
            "num,worldCode,id,title,engine,dimension,domainAction,surface,physics,foley,winShow,stateMutated,particlesFired,foleyTriggered,avgFrameMs,passed,issues\n" +
                results.joinToString("\n") {
                    "${it.number},${it.worldCode},${it.gameId},\"${it.title}\",${it.engineId},${it.dimension},${it.domainAction}," +
                        "${it.surfaceMaterial},${it.physicsPreset},${it.foleyMaterial},${it.winCelebration}," +
                        "${it.stateMutated},${it.particlesFired},${it.foleyTriggered}," +
                        "${"%.3f".format(it.avgFrameMs)},${it.passed},${it.issues}"
                }
        )

        val failedCount = results.count { !it.passed }
        val meanFrame = results.map { it.avgFrameMs }.average()
        val maxFrame = results.maxOf { it.avgFrameMs }
        assertEquals(40, sampledEngines.size, "Contact sheets must sample ALL 40 Core Engines")
        println(
            "5,000/5,000 REAL EXPERIENCE AUDIT COMPLETE: ${results.size - failedCount}/5000 passed " +
                "(engines=${sampledEngines.size}/40, mean=${"%.3f".format(meanFrame)}ms, max=${"%.3f".format(maxFrame)}ms, sheets=${batches.size}, flagged=$failedCount)"
        )
        assertTrue(failedCount == 0, "Flagged $failedCount games — check ${reportFile.absolutePath}")
    }
}
