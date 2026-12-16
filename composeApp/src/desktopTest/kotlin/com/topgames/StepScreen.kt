package com.topgames

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import com.topgames.core.*
import com.topgames.ui.TopOfflineGamesApp
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Delay
import kotlinx.coroutines.DisposableHandle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.Runnable
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.coroutines.CoroutineContext

/**
 * Like GameScreen, but everything runs on the test's own thread and by the test's own clock, also every delay() and long press.
 * Use it for games with holds or pauses: the result is the same on a fast and on a very busy computer.
 */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class StepScreen(
    private val name: String, val game: VaultGame, private val dark: Boolean = false, private val w: Int = 1080, private val h: Int = 2340, density: Float = 2.75f,
    guide: Boolean = false, level: Int = 1, endless: Boolean = false, save: String? = null, options: String? = null
) : AutoCloseable {
    val store: TopGamesStore
    private val scene: ImageComposeScene
    private val clock = StepClock()
    private var now = 0L

    init {
        DesktopVaultTestControl.inMemoryOnlyForTests = true; DesktopVaultTestControl.muteAudioForTests = true
        DesktopVaultTestControl.fixedHour = if (dark) 22 else 13; DesktopVaultTestControl.clearMemory()
        if (level > 1) LocalVaultStorage().saveConfigJson("""{"hasSeenOnboarding":true,"audioPrefsVersion":2,"statsByGame":{"${game.id}":{"currentLevel":$level}}}""")
        if (save != null) LocalVaultStorage().saveSlot(if (endless) "${game.id}__endless" else game.id, save)
        if (options != null) LocalVaultStorage().saveSlot("${game.id}__options", options)
        store = TopGamesStore().also {
            it.finishSplash(); it.completeOnboarding(); if (!guide) it.markGuideSeen(game.id)
            it.setBrightness(if (dark) "dark" else "light"); it.setEndless(game.id, endless); it.openVaultGame(game); it.clearToast()
        }
        scene = ImageComposeScene(w, h, Density(density), coroutineContext = clock) { TopOfflineGamesApp(store) }
        wait(600)
    }

    /** Lets [ms] pass, one picture every [step] milliseconds. Work on other threads gets a moment too. */
    fun wait(ms: Int, step: Int = 32) { var left = ms; while (left > 0) { val d = minOf(step, left); left -= d; now += d; clock.until(now); scene.render(now * 1_000_000L).close(); clock.until(now) } }
    /** Waits until work in the background is done, at most [most] real milliseconds. */
    fun until(most: Int = 20000, done: () -> Boolean) { var n = 0; while (!done() && n < most) { Thread.sleep(10); n += 10; wait(16) } }
    private fun at(x: Float, y: Float) = Offset(x * w, y * h)
    private fun send(t: PointerEventType, x: Float, y: Float) { scene.sendPointerEvent(t, at(x, y), timeMillis = now); clock.until(now) }
    fun press(x: Float, y: Float) = send(PointerEventType.Press, x, y)
    fun move(x: Float, y: Float) = send(PointerEventType.Move, x, y)
    fun release(x: Float, y: Float) = send(PointerEventType.Release, x, y)
    fun tap(x: Float, y: Float) { press(x, y); wait(48); release(x, y); wait(64) }
    /** Goes through [points] without lifting; [hold] runs before the finger goes up. */
    fun draw(points: List<Pair<Float, Float>>, each: Int = 80, hold: (() -> Unit)? = null) {
        press(points[0].first, points[0].second); wait(32)
        for ((a, b) in points.zipWithNext()) for (k in 1..4) { move(a.first + (b.first - a.first) * k / 4, a.second + (b.second - a.second) * k / 4); wait(each / 4) }
        hold?.invoke(); release(points.last().first, points.last().second); wait(64)
    }
    fun key(k: Key) { for (t in listOf(KeyEventType.KeyDown, KeyEventType.KeyUp)) { scene.sendKeyEvent(KeyEvent(k, t)); clock.until(now) }; wait(48) }

    fun shot(what: String) {
        val dir = System.getenv("SHOTS") ?: return
        wait(16); File(dir, "${name}_${if (dark) "dark" else "light"}_$what.png").writeBytes(scene.render(now * 1_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes)
    }
    override fun close() { scene.close(); clock.until(now); DesktopVaultTestControl.fixedHour = null }
}

@OptIn(InternalCoroutinesApi::class, ExperimentalCoroutinesApi::class)
private class StepClock : CoroutineDispatcher(), Delay {
    private class Job(val at: Long, val order: Long, val run: () -> Unit, var off: Boolean = false)
    private val jobs = java.util.PriorityQueue<Job>(compareBy<Job> { it.at }.thenBy { it.order }); private var now = 0L; private var n = 0L
    private fun add(wait: Long, run: () -> Unit) = synchronized(jobs) { Job(now + wait.coerceIn(0L, 1L shl 40), n++, run).also { jobs += it } }
    override fun dispatch(context: CoroutineContext, block: Runnable) { add(0) { block.run() } }
    override fun scheduleResumeAfterDelay(timeMillis: Long, continuation: CancellableContinuation<Unit>) { val j = add(timeMillis) { with(continuation) { resumeUndispatched(Unit) } }; continuation.invokeOnCancellation { j.off = true } }
    override fun invokeOnTimeout(timeMillis: Long, block: Runnable, context: CoroutineContext): DisposableHandle { val j = add(timeMillis) { block.run() }; return DisposableHandle { j.off = true } }
    fun until(t: Long) { while (true) { val j = synchronized(jobs) { jobs.peek()?.takeIf { it.at <= t }?.also { jobs.poll(); now = maxOf(now, it.at) } } ?: break; if (!j.off) j.run() }; synchronized(jobs) { now = t } }
}
