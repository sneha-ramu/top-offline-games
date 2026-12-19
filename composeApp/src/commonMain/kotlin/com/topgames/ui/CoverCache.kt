@file:OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)

package com.topgames.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.topgames.core.GameId
import com.topgames.core.SugarPopEngine
import com.topgames.core.VaultGame
import com.topgames.core.games.WordBank
import com.topgames.ui.games.Rebuilts
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import topofflinegames.composeapp.generated.resources.Res
import kotlin.concurrent.Volatile
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/**
 * Where covers are painted ahead of the scroll. Android and desktop: a background thread, so the main thread only
 * shows finished pictures. iOS: null, meaning the main thread between frames, a few milliseconds at a time.
 */
internal expect val CoverPaintDispatcher: CoroutineDispatcher?

/** Runs [block] holding [lock]: `synchronized` where covers are painted on another thread; on iOS covers stay on the main thread. */
internal expect fun <T> locked(lock: Any, block: () -> T): T

/**
 * Game covers kept as finished pictures, so scrolling the lists never draws the art again.
 * A cover is kept per game, size and light/dark, up to [Budget] bytes; the least recently used go first.
 * The painter fills it from a background thread and the lists read it on the main thread, so every touch is locked.
 */
internal val LocalCoverScrolling = staticCompositionLocalOf<() -> Boolean> { { false } }
internal object CoverCache {
    val completed = mutableIntStateOf(0)
    /** About 90 phone-sized covers (435 x 308 pixels): the first six of every row on Home, with room to spare. */
    const val Budget = 48L * 1024 * 1024
    /** Off only to measure the old way (each cover drawn as shapes) against this one. */
    var enabled = true
    private val pictures = LinkedHashMap<String, ImageBitmap>()
    private var bytes = 0L
    private fun ImageBitmap.bytes() = width.toLong() * height * 4
    fun key(id: String, w: Int, h: Int, dark: Boolean) = "$id|$w|$h|${if (dark) 1 else 0}"
    operator fun get(key: String): ImageBitmap? = locked(pictures) { pictures.remove(key)?.also { pictures[key] = it } }
    operator fun contains(key: String) = locked(pictures) { key in pictures }
    operator fun set(key: String, picture: ImageBitmap) = locked(pictures) {
        pictures.remove(key)?.let { bytes -= it.bytes() }
        pictures[key] = picture; bytes += picture.bytes()
        while (bytes > Budget && pictures.size > 1) pictures.remove(pictures.keys.first())?.let { bytes -= it.bytes() }
    }
    /** How many covers of this size fit in the budget while keeping [spare] of it free for covers asked for during a scroll. */
    fun fits(w: Int, h: Int, spare: Double = .15): Int = if (w <= 0 || h <= 0) 0 else (Budget * (1 - spare) / (w.toLong() * h * 4)).toInt()
    val size get() = locked(pictures) { pictures.size }
    fun clear() = locked(pictures) { pictures.clear(); bytes = 0L }
}

/** One cover to paint ahead. [soon] ones (on screen or about to be) jump ahead of the plan made at start. */
internal class CoverOrder(val game: VaultGame, val w: Int, val h: Int, val dark: Boolean, val soon: Boolean) {
    val key = CoverCache.key(game.id, w, h, dark)
}

/**
 * Paints covers ahead of the scroll while Home is on screen, nearest first, off the main thread where it can.
 * Game screens share some drawing kits with the covers (card faces, cloth) and those kits are not made for two threads,
 * so the painter works only while Home shows: [stop] is called before a game opens and waits for the cover in hand.
 */
internal object CoverPainter {
    private val paint = Any()
    private val queue = ArrayDeque<CoverOrder>()
    private val queued = HashSet<String>()
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private var runs = 0
    private var allowed = 0

    /** True while the painter runs on Home. Read on the main thread to choose between asking for a cover and painting it there. */
    @Volatile var active = false
        private set

    /** Asks for covers. [CoverOrder.soon] ones go to the front, in the order given; the rest wait at the back. */
    fun want(orders: List<CoverOrder>) {
        if (orders.isEmpty()) return
        locked(queue) {
            for (o in orders.filter { it.soon }.asReversed()) { if (!queued.add(o.key)) queue.removeAll { it.key == o.key }; queue.addFirst(o) }
            for (o in orders) if (!o.soon && queued.add(o.key)) queue.addLast(o)
        }
        wake.trySend(Unit)
    }

    private fun next(): CoverOrder? = locked(queue) { queue.removeFirstOrNull()?.also { queued -= it.key } }

    /** Stops painting and waits for the cover in hand, so nothing is drawn on another thread once a game opens. */
    fun stop() {
        locked(paint) { allowed = 0; active = false }
        locked(queue) { queue.clear(); queued.clear() }
    }

    /** Runs until Home goes away (its effect is cancelled) or [stop]. Reads the small word files first, then paints. */
    suspend fun run(density: Density, fonts: FontFamily.Resolver) {
        val mine = locked(paint) { runs += 1; allowed = runs; active = true; runs }
        try {
            withContext(Dispatchers.Default) {
                for (n in CoverWordFiles) if (!WordBank.has(n)) runCatching { WordBank.install(n, Res.readBytes("files/words/$n.txt").decodeToString()) }
            }
            val where = CoverPaintDispatcher
            if (where != null) withContext(where) { paintAll(mine, density, fonts, onMain = false) } else paintAll(mine, density, fonts, onMain = true)
        } finally {
            locked(paint) { if (allowed == mine) { allowed = 0; active = false } }
        }
    }

    private suspend fun paintAll(mine: Int, density: Density, fonts: FontFamily.Resolver, onMain: Boolean) {
        val ink = TextMeasurer(fonts, density, LayoutDirection.Ltr, 0)
        var slice = TimeSource.Monotonic.markNow()
        while (true) {
            val order = next()
            if (order == null) { wake.receive(); continue }
            if (order.key in CoverCache) continue
            var stopped = false
            val picture = locked(paint) {
                if (allowed != mine) { stopped = true; null }
                else runCatching { paintCover(order.game, order.w, order.h, density, ink, order.dark) }.getOrNull()
            }
            if (stopped) return
            if (picture != null) {
                CoverCache[order.key] = picture
                CoverCache.completed.intValue++
            }
            if (!onMain) yield() else if (slice.elapsedNow() >= 4.milliseconds) { withFrameNanos { }; slice = TimeSource.Monotonic.markNow() }
        }
    }

    /** Covers drawn as shapes straight on screen go through here too, so two threads never use the drawing kits at once. */
    fun <T> drawing(block: () -> T): T = locked(paint, block)
}

/** Whether a game's cover is plain drawing (and so can be kept as a picture). */
internal fun canKeepCover(game: VaultGame): Boolean =
    game.id == GameId.GEM_CRUSH.id || game.id in Rebuilts || hasDrawnCover(game.id) || game.legacyGameId?.let { it in DrawnCovers } == true

/** The pieces standing on a cover's world. */
internal fun DrawScope.drawCoverArt(game: VaultGame, ink: TextMeasurer) {
    if (game.id == GameId.GEM_CRUSH.id) {
        val u = minOf(size.width * .30f, size.height * .50f); val c = Offset(size.width / 2, size.height * .50f)
        drawSweet(2, 0, c + Offset(-u * 1.02f, -u * .30f), u * .86f)
        drawSweet(3, SugarPopEngine.ROW, c + Offset(u * 1.04f, -u * .22f), u * .88f)
        drawSweet(4, 0, c + Offset(-u * .56f, u * .44f), u * .92f)
        drawSweet(5, 0, c + Offset(u * .58f, u * .46f), u * .92f)
        drawSweet(0, 0, c + Offset(0f, -u * .22f), u * 1.22f)
        return
    }
    val accent = Color(game.accentHex)
    Rebuilts[game.id]?.let { r -> r.cover(this, ink); return }
    if (hasDrawnCover(game.id)) drawNamedCover(game.id, accent, ink)
    else game.legacyGameId?.let { if (it in DrawnCovers) drawGamePieces(it, accent, ink) }
}

/** Draws one cover into a new picture. Safe off the main thread when given its own [ink]. */
internal fun paintCover(game: VaultGame, w: Int, h: Int, density: Density, ink: TextMeasurer, dark: Boolean): ImageBitmap? {
    if (w <= 0 || h <= 0 || !canKeepCover(game)) return null
    val picture = ImageBitmap(w, h)
    var whole = true
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(picture), Size(w.toFloat(), h.toFloat())) {
        drawWorldPicture(Scene.forGame(game.id, "own", dark))
        whole = drawCoverArtSafely(game, ink)
    }
    return picture.takeIf { whole }
}

/** Draws a cover's pieces; false when they cannot be drawn yet (a word cover before its word file is read). */
internal fun DrawScope.drawCoverArtSafely(game: VaultGame, ink: TextMeasurer): Boolean =
    CoverPainter.drawing { try { drawCoverArt(game, ink); true } catch (e: IllegalStateException) { false } }

/** The small word files some covers show words from, read once when the lists first open (the big dictionary is left to the games). */
internal val CoverWordFiles = listOf("common", "answers5", "wheel", "swipe", "themes", "links", "minis", "party", "sayings", "clues")

/**
 * A cover for the lists, shown as a finished picture. Falls back to [GameCover] for the few that are not plain drawing.
 * While Home's painter runs, a cover it has not made yet is drawn as shapes for now (on a phone the graphics chip draws
 * shapes, so this is light) and asked for at the front of the queue; elsewhere it is painted here once and kept.
 */
@Composable
internal fun KeptCover(game: VaultGame, modifier: Modifier = Modifier) {
    if (!CoverCache.enabled || !canKeepCover(game)) { GameCover(game, modifier); return }
    val scrolling = LocalCoverScrolling.current
    val ink = rememberTextMeasurer(cacheSize = 0)
    val dark = Look.dark
    Spacer(modifier.drawWithCache {
        val w = size.width.roundToInt(); val h = size.height.roundToInt()
        val key = CoverCache.key(game.id, w, h, dark)
        val picture = CoverCache[key]
            ?: if (CoverPainter.active) { CoverPainter.want(listOf(CoverOrder(game, w, h, dark, soon = true))); null }
            else paintCover(game, w, h, this, ink, dark)?.also { CoverCache[key] = it }
        val scene = Scene.forGame(game.id, "own", dark)
        onDrawBehind {
            val kept = picture ?: CoverCache[key]
            if (kept != null) drawImage(kept)
            else if (scrolling() && CoverPainter.active) {
                // Do not wait on the paint lock during a fling. Only incomplete covers
                // watch for a background raster to become available.
                CoverCache.completed.intValue
                drawRect(Color(game.accentHex).copy(alpha = .20f))
                drawCircle(Color(game.accentHex).copy(alpha = .42f), size.minDimension * .23f, center)
            } else {
                drawWorldPicture(scene)
                drawCoverArtSafely(game, ink)
            }
        }
    })
}
