package com.topgames.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.topgames.core.GameId
import com.topgames.core.SugarPopEngine
import com.topgames.core.VaultGame
import com.topgames.ui.games.Rebuilts
import kotlin.math.roundToInt

/**
 * Game covers kept as finished pictures, so scrolling the lists never draws the art again.
 * A cover is drawn once per game, size and light/dark; the most recent [Max] are kept.
 * Only touched from the main thread: background work hands its pictures back before they go in.
 */
internal object CoverCache {
    const val Max = 64
    /** Off only to measure the old way (each cover drawn as shapes) against this one. */
    var enabled = true
    private val pictures = LinkedHashMap<String, ImageBitmap>()
    fun key(id: String, w: Int, h: Int, dark: Boolean) = "$id|$w|$h|${if (dark) 1 else 0}"
    operator fun get(key: String): ImageBitmap? = pictures.remove(key)?.also { pictures[key] = it }
    operator fun contains(key: String) = key in pictures
    operator fun set(key: String, picture: ImageBitmap) {
        pictures.remove(key); pictures[key] = picture
        while (pictures.size > Max) pictures.remove(pictures.keys.first())
    }
    val size get() = pictures.size
    fun clear() = pictures.clear()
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
    try { drawCoverArt(game, ink); true } catch (e: IllegalStateException) { false }

/** The small word files some covers show words from, read once when the lists first open (the big dictionary is left to the games). */
internal val CoverWordFiles = listOf("common", "answers5", "wheel", "swipe", "themes", "links", "minis", "party", "sayings", "clues")

/** A cover for the lists: drawn once, then shown as a picture. Falls back to [GameCover] for the few that are not plain drawing. */
@Composable
internal fun KeptCover(game: VaultGame, modifier: Modifier = Modifier) {
    if (!CoverCache.enabled || !canKeepCover(game)) { GameCover(game, modifier); return }
    val ink = rememberTextMeasurer(cacheSize = 0)
    val dark = Look.dark
    Spacer(modifier.drawWithCache {
        val w = size.width.roundToInt(); val h = size.height.roundToInt()
        val key = CoverCache.key(game.id, w, h, dark)
        val picture = CoverCache[key] ?: paintCover(game, w, h, this, ink, dark)?.also { CoverCache[key] = it }
        val scene = Scene.forGame(game.id, "own", dark)
        onDrawBehind { val kept = picture ?: CoverCache[key]; if (kept != null) drawImage(kept) else { drawWorldPicture(scene); drawCoverArtSafely(game, ink) } }
    })
}
