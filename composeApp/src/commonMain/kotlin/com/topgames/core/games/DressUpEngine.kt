package com.topgames.core.games

import kotlinx.serialization.Serializable

/** One thing a friend wears: its place on the body, which piece it is, and its colour. */
@Serializable
data class DressWorn(val slot: Int, val item: Int, val colour: Int = 0)

/** What one friend has on. Each friend keeps their own outfit. */
@Serializable
data class DressOutfit(val friend: Int, val worn: List<DressWorn> = emptyList())

/** A photo from the photo booth: who, in which weather, wearing what. */
@Serializable
data class DressPhoto(val friend: Int, val weather: Int, val worn: List<DressWorn>, val n: Int)

@Serializable
data class DressState(
    val level: Int = 1,
    val endless: Boolean = false,
    /** The friend being dressed: one of the sixteen animals. */
    val friend: Int = DressUp.BEAR,
    /** 0 sunny, 1 rain, 2 snow, 3 windy leaves, 4 starry night. */
    val weather: Int = 0,
    val outfits: List<DressOutfit> = emptyList(),
    val photos: List<DressPhoto> = emptyList(),
    /** Touches that did something, all together, and when this level began. */
    val play: Int = 0,
    val playAtLevel: Int = 0,
    /** The drawer that is open. */
    val tab: Int = 0,
    val shots: Int = 0
) {
    val isUsable get() = weather in 0 until DressUp.WEATHERS && tab in 0..DressUp.FRIENDS_TAB && friend in 0..15 && level >= 1 &&
        outfits.all { o -> o.worn.all { it.item in DressUp.Items.indices && DressUp.Items[it.item].slot == it.slot } && o.worn.map { it.slot }.toSet().size == o.worn.size }
}

/** A piece to wear: where it goes, its name, the weather it suits (bits of [DressUp.SUN]..), and its own colour. */
data class DressItem(val slot: Int, val name: String, val suits: Int)

object DressUp {
    const val HEAD = 0; const val EYES = 1; const val NECK = 2; const val BODY = 3; const val FEET = 4; const val HAND = 5; const val BACK = 6
    const val SLOTS = 7
    const val FRIENDS_TAB = SLOTS // One additional drawer, after all clothing slots.
    const val WEATHERS = 5
    const val SUN = 1; const val RAIN = 2; const val SNOW = 4; const val WIND = 8; const val NIGHT = 16
    const val BEAR = 11
    val SlotNames = listOf("Hats", "Glasses", "Neck", "Tops", "Shoes", "Hands", "Backs")
    val WeatherNames = listOf("sunny", "rainy", "snowy", "windy", "starry night")
    val Outings = listOf("the beach", "the puddles", "the snowy hill", "the windy park", "the star party")

    val Items = listOf(
        DressItem(HEAD, "sun hat", SUN), DressItem(HEAD, "woolly hat", SNOW or WIND), DressItem(HEAD, "rain hat", RAIN), DressItem(HEAD, "crown", NIGHT), DressItem(HEAD, "cap", SUN or WIND),
        DressItem(EYES, "sunglasses", SUN), DressItem(EYES, "round glasses", 0), DressItem(EYES, "star glasses", NIGHT),
        DressItem(NECK, "scarf", SNOW or WIND), DressItem(NECK, "bow tie", NIGHT), DressItem(NECK, "flower garland", SUN),
        DressItem(BODY, "striped top", SUN), DressItem(BODY, "raincoat", RAIN or WIND), DressItem(BODY, "puffy coat", SNOW or WIND), DressItem(BODY, "party dress", NIGHT),
        DressItem(FEET, "wellies", RAIN), DressItem(FEET, "snow boots", SNOW), DressItem(FEET, "sandals", SUN), DressItem(FEET, "trainers", WIND),
        DressItem(HAND, "umbrella", RAIN), DressItem(HAND, "balloon", NIGHT or WIND), DressItem(HAND, "ice cream", SUN), DressItem(HAND, "mittens", SNOW),
        DressItem(BACK, "cape", NIGHT), DressItem(BACK, "backpack", WIND or SUN)
    )
    /** Open from the start. */
    val Starters = listOf(0, 2, 5, 11, 12, 15, 19, 21)
    /** Opened one by one as levels are played: pieces, with a new friend every third time. */
    val Unlocks: List<Int> = run {
        val pieces = listOf(1, 13, 8, 16, 22, 3, 23, 20, 9, 7, 17, 4, 10, 14, 6, 18, 24)
        val friends = listOf(10, 0, 13, 14, 3, 12, 7, 1)   // bunny, cat, penguin, fox, pig, monkey, lion, dog
        val out = ArrayList<Int>(); var p = 0; var f = 0
        while (p < pieces.size || f < friends.size) { repeat(2) { if (p < pieces.size) out += pieces[p++] }; if (f < friends.size) out += 100 + friends[f++] }
        out
    }
    /** Colours a piece can be, tapped through on the friend. More open after everything else. */
    const val COLOURS = 6

    fun need(level: Int) = (10 + level.coerceIn(1, 7) * 4).coerceAtMost(36)
    private fun opened(s: DressState) = if (s.endless) Unlocks.size + COLOURS else (s.level - 1).coerceAtLeast(0)
    fun items(s: DressState): Set<Int> = Starters.toSet() + Unlocks.take(opened(s)).filter { it < 100 }
    fun friends(s: DressState): List<Int> = listOf(BEAR) + Unlocks.take(opened(s)).filter { it >= 100 }.map { it - 100 }
    fun colours(s: DressState): Int = (2 + (opened(s) - Unlocks.size).coerceAtLeast(0)).coerceAtMost(COLOURS)
    /** What the next level opens: a piece, a friend (100 + animal), a colour (-1), or a present (-2) once all is open. */
    fun nextOpen(s: DressState): Int = Unlocks.getOrNull(opened(s)) ?: if (colours(s) < COLOURS) -1 else -2

    fun outfit(s: DressState, friend: Int = s.friend): List<DressWorn> = s.outfits.firstOrNull { it.friend == friend }?.worn ?: emptyList()
    private fun withOutfit(s: DressState, worn: List<DressWorn>) = s.copy(outfits = s.outfits.filter { it.friend != s.friend } + DressOutfit(s.friend, worn.sortedBy { it.slot }))

    /** Puts a piece on, in place of whatever was in its place. */
    fun wear(s: DressState, item: Int, colour: Int = 0): DressState {
        if (item !in Items.indices || item !in items(s)) return s
        val slot = Items[item].slot
        return withOutfit(s, outfit(s).filter { it.slot != slot } + DressWorn(slot, item, colour.coerceIn(0, colours(s) - 1)))
    }
    fun takeOff(s: DressState, slot: Int): DressState = withOutfit(s, outfit(s).filter { it.slot != slot })
    fun clear(s: DressState): DressState = withOutfit(s, emptyList())
    /** The next colour of the piece in [slot]. */
    fun recolour(s: DressState, slot: Int): DressState {
        if (outfit(s).none { it.slot == slot }) return s
        return withOutfit(s, outfit(s).map { if (it.slot == slot) it.copy(colour = (it.colour + 1) % colours(s)) else it })
    }
    fun weather(s: DressState, w: Int) = s.copy(weather = ((w % WEATHERS) + WEATHERS) % WEATHERS)
    fun friend(s: DressState, f: Int) = if (f in friends(s)) s.copy(friend = f) else s

    /** A photo for the album. The album keeps the twelve newest. */
    fun snap(s: DressState): DressState = s.copy(photos = (listOf(DressPhoto(s.friend, s.weather, outfit(s), s.shots + 1)) + s.photos).take(12), shots = s.shots + 1)

    /** How many of the pieces on suit the weather. */
    fun suiting(s: DressState): Int = outfit(s).count { Items[it.item].suits and (1 shl s.weather) != 0 }
    /** Ready for the outing: two or more pieces that suit the weather. Never needed; it only makes the friend dance. */
    fun ready(s: DressState) = suiting(s) >= 2

    fun touch(s: DressState) = s.copy(play = s.play + 1)
    fun levelDone(s: DressState) = !s.endless && s.play - s.playAtLevel >= need(s.level)
    fun progress(s: DressState) = if (s.endless) 1f else ((s.play - s.playAtLevel) / need(s.level).toFloat()).coerceIn(0f, 1f)
    /** The wardrobe as it was, moved on to [level]. Everything worn stays on. */
    fun atLevel(s: DressState, level: Int): DressState = if (s.endless || level == s.level) s else s.copy(level = level, playAtLevel = s.play)

    /** A friend who has nothing on yet starts in something simple, so the first look is already cheerful. */
    fun start(level: Int, endless: Boolean): DressState {
        val s = DressState(level = level, endless = endless)
        return wear(wear(s, 11), 0)
    }

    fun openName(code: Int) = when { code >= 100 -> "a new friend"; code == -1 -> "a new colour"; code == -2 -> "a present"; else -> "the ${Items[code].name}" }
}
