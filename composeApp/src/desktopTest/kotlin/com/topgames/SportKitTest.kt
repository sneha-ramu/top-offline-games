package com.topgames

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import com.topgames.core.games.*
import com.topgames.ui.games.*
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.*

class SportKitTest {
    /** All key moves on one sheet (SHOTS=dir), from behind and from the front. */
    @Test fun poses() {
        val dir = System.getenv("SHOTS") ?: return
        val bat = Kit(Color(0xFF2E6BE6), trim = Color(0xFFFFD45E), hat = Hat.HELMET, pads = true, gloves = Color(0xFFF2F1EC), number = 7)
        val bowl = Kit(Color(0xFFD8344A), trim = Color.White, hat = Hat.NONE)
        val keep = Kit(Color(0xFFF2B72E), trousers = Color(0xFF20242E), hat = Hat.NONE, shorts = true, socks = Color(0xFF20242E), gloves = Color(0xFF4BC17A), sleeves = true)
        val rows = listOf<Triple<Kit, Boolean, (Int) -> Pose>>(
            Triple(bat, true) { i -> if (i == 0) Moves.guard(0f) else if (i == 1) Moves.lifted else Moves.drive.at((i - 1) * .07f) },
            Triple(bat, true) { i -> Moves.loft.at(i * .08f) }, Triple(bat, true) { i -> Moves.cut.at(i * .08f) }, Triple(bat, true) { i -> Moves.pull.at(i * .08f) },
            Triple(bowl, false) { i -> Moves.bowl.at(-.62f + i * .16f) }, Triple(bowl, false) { i -> Moves.run(i / 8f) },
            Triple(bowl, false) { i -> listOf(Moves.stand, Moves.ready(0f), Moves.cheer(.3f), Moves.sad, Moves.pickUp.at(0f), Moves.catchIt.at(0f), Moves.throwIt.at(-.2f), Moves.throwIt.at(.02f))[i] },
            Triple(keep, false) { i -> Moves.kick.at(-.34f + i * .12f) }, Triple(keep, false) { i -> Moves.dive(i / 7f, if (i % 2 == 0) .9f else .1f) }
        )
        for ((name, view) in listOf("behind" to 0f, "front" to PI.toFloat(), "side" to PI.toFloat() / 2)) {
            val w = 1760; val cell = 220
            val scene = ImageComposeScene(w, cell * rows.size, Density(1f)) {
                val ink = rememberTextMeasurer()
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(Color(0xFF3E9E52))
                    rows.forEachIndexed { r, (kit, hasBat, pose) -> for (i in 0 until 8) translate(i * cell.toFloat(), r * cell.toFloat()) { clipRect(0f, 0f, cell - 2f, cell - 2f) {
                        val cam = SportCamera(); cam.zoom = 2.6f; cam.fit(Size(cell.toFloat(), cell.toFloat())); cam.look(V3(0f, 1.9f, -6f), V3(0f, .95f, 0f))
                        drawFigure(cam, V3(if (r == 8) -.9f else 0f, 0f, 0f), view + (if (r < 4) PI.toFloat() / 2 else 0f), pose(i), kit, withBat = hasBat, ink = ink)
                    } } }
                }
            }
            scene.render(0).close(); File(dir, "poses_$name.png").writeBytes(scene.render(16_000_000).encodeToData(EncodedImageFormat.PNG)!!.bytes); scene.close()
        }
    }

    @Test fun nothingGoesThroughAWall() {
        val d = Disc(.5f, .5f, .03f); d.vx = 60f; d.vy = 37f
        val t = DiscTable(listOf(d, Disc(.3f, .3f, .03f), Disc(.8f, .7f, .03f)), listOf(Wall(0f, 0f, 1f, 0f), Wall(1f, 0f, 1f, 1f), Wall(1f, 1f, 0f, 1f), Wall(0f, 1f, 0f, 0f)), slide = .2f, cushion = .98f)
        repeat(2000) { t.step(1 / 120f); for (q in t.discs) assertTrue(q.x in .029f.rangeTo(.971f) && q.y in .029f.rangeTo(.971f), "left the table at ${q.x} ${q.y}") }
    }

    @Test fun aHeadOnHitHandsOverAllSpeedAndTheAimLineTellsTheTruth() {
        val a = Disc(0f, 0f, .1f); val b = Disc(1f, .07f, .1f); val t = DiscTable(listOf(a, b), emptyList(), slide = 0f, bounce = 1f)
        val m = assertNotNull(t.look(a, 1f, 0f)); assertSame(b, m.disc); assertEquals(.2f, hypot(m.x - b.x, m.y - b.y), 1e-4f)
        a.vx = 8f; repeat(30) { t.step(1 / 120f) }
        val lx = b.x - 1f; val ly = b.y - .07f; assertEquals((b.y - .07f) / hypot(lx, ly), -m.ny, .01f, "the hit ball goes where the line said")
        assertEquals(64f, a.vx * a.vx + a.vy * a.vy + b.vx * b.vx + b.vy * b.vy, .1f); assertTrue(abs(a.vx * b.vx + a.vy * b.vy) < .05f, "equal balls part at a right angle")
    }

    @Test fun aPoolBallFollowsOrComesBack() {
        fun run(spin: Float): Float { val a = Disc(0f, 0f, .1f); val b = Disc(.5f, 0f, .1f); a.vx = 4f; a.ux = 4f * spin; val t = DiscTable(listOf(a, b), emptyList(), rolls = true); repeat(400) { t.step(1 / 240f) }; return a.x }
        assertTrue(run(1f) > .5f, "top spin follows"); assertTrue(run(-1f) < .25f, "back spin comes back")
    }

    /** People tap right on "Tap when you are ready": the words must let the touch through to the game. */
    @Test fun notesLetTouchesThrough() {
        var touched = 0
        val scene = androidx.compose.ui.ImageComposeScene(400, 400) {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
                androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) if (awaitPointerEvent().type == androidx.compose.ui.input.pointer.PointerEventType.Press) touched++ } })
                NotePill("Tap when you are ready", androidx.compose.ui.Alignment.Center)
            }
        }
        for (i in 1..5) scene.render(i * 16_000_000L).close()
        scene.sendPointerEvent(androidx.compose.ui.input.pointer.PointerEventType.Press, androidx.compose.ui.geometry.Offset(200f, 200f)); scene.render(96_000_000L).close(); scene.close()
        assertEquals(1, touched, "the note swallows the touch")
    }
}
