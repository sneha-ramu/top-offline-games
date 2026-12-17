package com.topgames.core.games

import kotlinx.serialization.Serializable

/** A sticker stuck on a page: what it is, where (0..1 across and down the picture), which way it faces. */
@Serializable
data class PlacedSticker(val id: Int, val kind: Int, val x: Float, val y: Float, val flip: Boolean = false)

@Serializable
data class StickerPage(val scene: Int, val stickers: List<PlacedSticker> = emptyList())

@Serializable
data class StickerBookState(
    val level: Int = 1,
    val endless: Boolean = false,
    /** The page that is open. */
    val scene: Int = 0,
    val pages: List<StickerPage> = emptyList(),
    val play: Int = 0,
    val playAtLevel: Int = 0,
    val nextId: Int = 1
) {
    val isUsable get() = scene in 0 until StickerBook.SCENES && level >= 1 && pages.all { p -> p.scene in 0 until StickerBook.SCENES && p.stickers.size <= StickerBook.MOST && p.stickers.all { it.kind in 0 until StickerBook.KINDS && it.x in 0f..1f && it.y in 0f..1f } } &&
        pages.map { it.scene }.toSet().size == pages.size && pages.flatMap { p -> p.stickers.map { it.id } }.all { it < nextId }
}

object StickerBook {
    const val SCENES = 6
    /** Sixteen animals (as in the toddler kit), then twenty-four things. */
    const val ANIMALS = 16
    const val KINDS = 40
    const val MOST = 40
    val SceneNames = listOf("farm", "sea", "space", "city", "jungle", "snow")
    val ThingNames = listOf("tree", "flower", "sun", "cloud", "fish", "boat", "shell", "starfish", "octopus", "crab", "rocket", "planet", "star", "moon", "space friend", "flying saucer", "car", "bus", "house", "balloon", "rainbow", "butterfly", "mushroom", "snowman")
    val Trays = listOf(
        listOf(2, 3, 5, 4, 15, 1, 0, 34, 16, 17, 18, 37),
        listOf(20, 24, 25, 23, 22, 21, 13, 4, 19, 18, 36, 35),
        listOf(26, 27, 28, 29, 30, 31, 11, 12, 10, 36, 35, 19),
        listOf(32, 33, 34, 16, 35, 1, 0, 10, 14, 18, 19, 17),
        listOf(7, 8, 12, 6, 9, 14, 16, 17, 37, 38, 18, 36),
        listOf(39, 13, 11, 14, 10, 9, 16, 34, 28, 29, 19, 35)
    )

    fun need(level: Int) = (8 + 3 * level).coerceAtMost(30)
    fun open(s: StickerBookState) = if (s.endless) SCENES else s.level.coerceIn(1, SCENES)
    fun page(s: StickerBookState, scene: Int = s.scene): List<PlacedSticker> = s.pages.firstOrNull { it.scene == scene }?.stickers ?: emptyList()
    private fun withPage(s: StickerBookState, list: List<PlacedSticker>) = s.copy(pages = s.pages.filter { it.scene != s.scene } + StickerPage(s.scene, list))

    /** Sticks a sticker from this page's tray. A full page lets the oldest sticker go to make room. */
    fun place(s: StickerBookState, kind: Int, x: Float, y: Float): StickerBookState {
        if (kind !in Trays[s.scene] || s.scene >= open(s)) return s
        val list = (page(s) + PlacedSticker(s.nextId, kind, x.coerceIn(0f, 1f), y.coerceIn(0f, 1f), flip = x > .6f)).takeLast(MOST)
        return withPage(s, list).copy(nextId = s.nextId + 1)
    }
    fun move(s: StickerBookState, id: Int, x: Float, y: Float): StickerBookState =
        if (page(s).none { it.id == id }) s else withPage(s, page(s).filter { it.id != id } + page(s).first { it.id == id }.copy(x = x.coerceIn(0f, 1f), y = y.coerceIn(0f, 1f)))
    fun remove(s: StickerBookState, id: Int) = if (page(s).none { it.id == id }) s else withPage(s, page(s).filter { it.id != id })
    fun flip(s: StickerBookState, id: Int) = if (page(s).none { it.id == id }) s else withPage(s, page(s).map { if (it.id == id) it.copy(flip = !it.flip) else it })
    fun clear(s: StickerBookState) = withPage(s, emptyList())
    fun scene(s: StickerBookState, i: Int) = if (i in 0 until open(s)) s.copy(scene = i) else s

    fun touch(s: StickerBookState) = s.copy(play = s.play + 1)
    fun levelDone(s: StickerBookState) = !s.endless && s.play - s.playAtLevel >= need(s.level)
    fun progress(s: StickerBookState) = if (s.endless) 1f else ((s.play - s.playAtLevel) / need(s.level).toFloat()).coerceIn(0f, 1f)
    fun atLevel(s: StickerBookState, level: Int): StickerBookState = if (s.endless || level == s.level) s else s.copy(level = level, playAtLevel = s.play)
    /** What the next level opens: a page, or a present once all six are open. */
    fun nextOpen(s: StickerBookState): Int = if (s.level < SCENES) s.level else -1
    fun name(kind: Int) = if (kind < ANIMALS) listOf("cat", "dog", "cow", "pig", "duck", "sheep", "frog", "lion", "elephant", "owl", "bunny", "bear", "monkey", "penguin", "fox", "chick")[kind] else ThingNames[kind - ANIMALS]
}
