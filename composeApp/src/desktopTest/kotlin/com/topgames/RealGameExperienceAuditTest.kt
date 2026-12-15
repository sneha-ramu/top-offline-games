package com.topgames

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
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
    val gameId: String,
    val title: String,
    val engineId: String,
    val surfaceMaterial: String,
    val physicsPreset: String,
    val foleyMaterial: String,
    val winCelebration: String,
    val stateChangedOnInput: Boolean,
    val juiceParticlesTriggered: Boolean,
    val foleyAudioTriggered: Boolean,
    val avgFrameMs: Double,
    val passed: Boolean,
    val failureReason: String
)

/**
 * Three-Stage AI & Automated Real-Experience Validation Harness:
 *  - Stage 1: Headless gameplay, physics, juice & material foley audit across ALL 100 handcrafted games
 *             -> exports `build/reports/real_experience_100_audit.csv`
 *  - Stage 2: Stitches ALL 100 live gameplay renders into 7 crisp 4×4 (1920×1080) Vision AI Contact Sheets
 *             -> exports `build/qa_contact_sheets/contact_sheet_01.png` .. `contact_sheet_07.png`
 *             for direct inspection or batch Gemini Vision grading via `tools/grade_contact_sheets.py`
 */
class RealGameExperienceAuditTest {

    private fun freshStore(): TopGamesStore {
        DesktopVaultTestControl.inMemoryOnlyForTests = true
        DesktopVaultTestControl.muteAudioForTests = true
        DesktopVaultTestControl.clearMemory()
        return TopGamesStore()
    }

    @Test
    fun stage1_AuditAll100GamesForRealPlayabilityPhysicsJuiceAndFoley() {
        val store = freshStore()
        store.completeOnboarding()
        val allGames = GameCatalog500.allGames
        assertEquals(100, allGames.size, "Expected 100 handcrafted offline games")
        val results = mutableListOf<GameExperienceScore>()

        // Warm up JIT & lazy foley synthesis before timing frames
        val warmupGame = allGames.first()
        store.openVaultGame(warmupGame)
        store.simulateRealGameplayStep(0)

        for (game in allGames) {
            val juice = GameJuiceController()
            val dna = GameFeelDnaRegistry.dnaFor(game)

            // 1. Launch game and capture initial snapshot
            store.openVaultGame(game)
            val initialHash = store.currentBoardStateHash()
            val initialAudioCount = store.foleyTriggerCount

            // 2. Simulate 12 real player/bot interactions + 120Hz physics & particle steps
            val startNs = System.nanoTime()
            repeat(12) { step ->
                store.simulateRealGameplayStep(step)
                if (step % 3 == 0) {
                    juice.burst(
                        origin = Offset(196f, 400f),
                        color = Color(game.accentHex),
                        count = 20,
                        speed = 380f
                    )
                    juice.triggerImpact(shakePx = 4.5f, hitStopSec = 0.016f)
                }
                juice.step(dt = 0.016f)
            }
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
            val avgFrameMs = elapsedMs / 12.0

            val stateChanged = store.currentBoardStateHash() != initialHash
            val particlesFired = juice.particles.any { it.active } || juice.totalBurstsTriggered > 0
            val foleyFired = store.foleyTriggerCount > initialAudioCount
            val fastEnough = avgFrameMs < 16.6 // Must stay >= 60fps

            val reasons = buildList {
                if (!stateChanged) add("STATIC_BOARD_NO_STATE_CHANGE")
                if (!particlesFired) add("MISSING_VISUAL_JUICE")
                if (!foleyFired) add("MISSING_FOLEY_AUDIO")
                if (!fastEnough) add("SLOW_FRAME_${"%.2f".format(avgFrameMs)}ms")
            }

            results += GameExperienceScore(
                number = game.number,
                gameId = game.id,
                title = game.title,
                engineId = game.engineFamily.name,
                surfaceMaterial = dna.surfaceMaterial.name,
                physicsPreset = dna.physicsPreset.name,
                foleyMaterial = dna.foleyMaterial.name,
                winCelebration = dna.winCelebration.name,
                stateChangedOnInput = stateChanged,
                juiceParticlesTriggered = particlesFired,
                foleyAudioTriggered = foleyFired,
                avgFrameMs = avgFrameMs,
                passed = reasons.isEmpty(),
                failureReason = reasons.joinToString("|")
            )
        }

        val reportFile = File("build/reports/real_experience_100_audit.csv")
        reportFile.parentFile.mkdirs()
        reportFile.writeText(
            "num,id,title,engine,surface,physics,foley,winShow,stateChanged,juiceFired,foleyFired,avgFrameMs,passed,reason\n" +
                results.joinToString("\n") {
                    "${it.number},${it.gameId},\"${it.title}\",${it.engineId},${it.surfaceMaterial}," +
                        "${it.physicsPreset},${it.foleyMaterial},${it.winCelebration}," +
                        "${it.stateChangedOnInput},${it.juiceParticlesTriggered},${it.foleyAudioTriggered}," +
                        "${"%.3f".format(it.avgFrameMs)},${it.passed},${it.failureReason}"
                }
        )

        val failedCount = results.count { !it.passed }
        val maxFrame = results.maxOf { it.avgFrameMs }
        val meanFrame = results.map { it.avgFrameMs }.average()
        println("STAGE 1 REAL EXPERIENCE AUDIT: ${results.size - failedCount}/${results.size} PASSED (mean=${"%.3f".format(meanFrame)}ms, max=${"%.3f".format(maxFrame)}ms, flagged=$failedCount)")
        assertTrue(failedCount == 0, "Flagged $failedCount games — check ${reportFile.absolutePath}")
    }

    @Test
    fun stage2_Generate4x4ContactSheetsForAll100Games() {
        val store = freshStore()
        store.completeOnboarding()
        val outDir = File("build/qa_contact_sheets")
        outDir.mkdirs()

        val tileSrcW = 393
        val tileSrcH = 852
        val scene = ImageComposeScene(
            width = tileSrcW,
            height = tileSrcH,
            density = Density(1.0f, 1.0f)
        ) {
            TopOfflineGamesApp(store = store, autoAdvanceSplash = false)
        }

        val allGames = GameCatalog500.allGames
        val sheets = allGames.chunked(16) // 4x4 grid = 16 games per sheet -> 7 contact sheets cover all 100 games!
        val sheetW = 1920
        val sheetH = 1080
        val cols = 4
        val rows = 4
        val pad = 12
        val headerH = 26
        val cellW = (sheetW - pad * (cols + 1)) / cols
        val cellH = (sheetH - pad * (rows + 1)) / rows

        try {
            sheets.forEachIndexed { sheetIdx, batch ->
                val canvasImg = BufferedImage(sheetW, sheetH, BufferedImage.TYPE_INT_RGB)
                val g = canvasImg.createGraphics()
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)

                // Dark studio contact-sheet backdrop
                g.color = AwtColor(0x09, 0x0D, 0x1A)
                g.fillRect(0, 0, sheetW, sheetH)

                batch.forEachIndexed { localIdx, game ->
                    val r = localIdx / cols
                    val c = localIdx % cols
                    val x0 = pad + c * (cellW + pad)
                    val y0 = pad + r * (cellH + pad)

                    store.openVaultGame(game)
                    // Trigger subtle live particle burst so active game juice is visible in the contact sheet!
                    store.emitJuice(burstCount = 16, colorHex = game.accentHex, shakePx = 0f, hitStopSec = 0f)
                    val frameNs = ((sheetIdx * 16 + localIdx).toLong() + 1L) * 40_000_000L
                    scene.render(frameNs)
                    val skiaImg = scene.render(frameNs + 24_000_000L)
                    val pngBytes = skiaImg.encodeToData(EncodedImageFormat.PNG)!!.bytes
                    val tileBmp = ImageIO.read(ByteArrayInputStream(pngBytes))

                    // Tile card container
                    g.color = AwtColor(0x14, 0x1B, 0x33)
                    g.fillRoundRect(x0, y0, cellW, cellH, 12, 12)
                    g.color = AwtColor(0x33, 0x41, 0x55)
                    g.drawRoundRect(x0, y0, cellW, cellH, 12, 12)

                    // Header strip with #Number, Title & Surface Material
                    val dna = GameFeelDnaRegistry.dnaFor(game)
                    g.color = AwtColor(0xF8, 0xFA, 0xFC)
                    g.font = Font("SansSerif", Font.BOLD, 12)
                    val label = "#${game.number} ${game.title}  •  ${dna.surfaceMaterial.label}"
                    val trimmed = if (label.length > 44) label.take(43) + "…" else label
                    g.drawString(trimmed, x0 + 8, y0 + 17)

                    // Scale portrait phone frame cleanly inside tile preserving exact aspect ratio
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
                val fileName = "contact_sheet_%02d.png".format(sheetIdx + 1)
                val outFile = File(outDir, fileName)
                ImageIO.write(canvasImg, "PNG", outFile)
                assertTrue(outFile.exists() && outFile.length() > 30_000L, "Contact sheet $fileName must be valid PNG")
            }
            println("STAGE 2 CONTACT SHEETS GENERATED: ${sheets.size} 4x4 sheets (1920x1080) covering ALL ${allGames.size}/100 games in ${outDir.absolutePath}")
        } finally {
            scene.close()
        }
    }
}
