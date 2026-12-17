package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Beat Pads: sixteen pads and a sixteen-step loop. [pattern] holds one number per pad; bit k is on when that pad sounds on
 * step k. A lesson gives a [target] groove on some [tracks]; the level is done when the player's loop plays the same on them.
 * Tracks in [hidden] are not written out: the player finds them by listening, and Hint writes out one step at a time ([shown]).
 */
@Serializable
data class BeatPadsState(
    val level: Int = 1,
    val endless: Boolean = false,
    val kit: Int = 0,
    val bpm: Int = 96,
    val pattern: List<Int> = List(BeatPads.PADS) { 0 },
    val target: List<Int> = List(BeatPads.PADS) { 0 },
    val tracks: List<Int> = emptyList(),
    val hidden: List<Int> = emptyList(),
    val shown: List<Int> = List(BeatPads.PADS) { 0 },
    val name: String = "",
    val selected: Int = 0,
    val hints: Int = 0,
    /** Loops played through, for the score. */
    val bars: Int = 0,
    val seed: Int = 1
) {
    val isUsable get() = pattern.size == BeatPads.PADS && target.size == BeatPads.PADS && shown.size == BeatPads.PADS && kit in 0..2 && bpm in BeatPads.SLOWEST..BeatPads.FASTEST &&
        selected in 0 until BeatPads.PADS && tracks.all { it in 0 until BeatPads.PADS } && (endless || tracks.isNotEmpty())
}

/** One saved beat in the jam shelf. */
@Serializable
data class BeatPadsSaved(val name: String, val kit: Int, val bpm: Int, val pattern: List<Int>)

object BeatPads {
    const val PADS = 16
    const val STEPS = 16
    const val SLOWEST = 60
    const val FASTEST = 160
    val Kits = listOf("Lo-fi", "Electro", "Island")
    val KitFiles = listOf("lofi", "electro", "island")
    val Names = listOf("Kick", "Snare", "Clap", "Hat", "Open hat", "Tom", "Rim", "Shaker", "Bass A", "Bass C", "Bass D", "Bass E", "Keys A", "Keys C", "Keys E", "Keys G")
    val Short = listOf("Kick", "Snare", "Clap", "Hat", "Open", "Tom", "Rim", "Shake", "A", "C", "D", "E", "A", "C", "E", "G")
    /** 0 drums, 1 more drums, 2 bass, 3 keys: the four rows of pads. */
    fun group(pad: Int) = pad / 4

    fun file(kit: Int, pad: Int) = "beat_${KitFiles[kit]}_${pad + 1}.wav"
    fun on(mask: Int, step: Int) = (mask shr step) and 1 == 1
    fun stepDelayMs(bpm: Int) = 60_000.0 / bpm / 4.0

    // -------------------- LESSONS --------------------

    private val Codes = listOf("K", "S", "C", "H", "O", "T", "R", "Z", "B1", "B2", "B3", "B4", "M1", "M2", "M3", "M4")
    /** name | kit | tempo | pad:pattern; ... written by hand, from very easy to a whole band. */
    private val Lessons = """
        Four on the floor|1|100|K:x...x...x...x...
        First backbeat|0|90|K:x.......x.......;S:....x.......x...
        Steady hats|0|92|K:x.......x.......;S:....x.......x...;H:x.x.x.x.x.x.x.x.
        Disco lights|1|112|K:x...x...x...x...;O:..x...x...x...x.;C:....x.......x...
        Head nod|0|86|K:x......x..x.....;S:....x.......x...;H:x.x.x.x.x.x.x.x.
        Island bounce|2|100|K:x..x..x.x..x..x.;R:....x.......x...;Z:x.x.x.x.x.x.x.x.
        Walking bass|0|92|K:x.......x.......;S:....x.......x...;B1:x.....x.........;B3:........x.......;B4:............x..x
        Half time|0|78|K:x.....x...x.....;S:........x.......;H:x.x.x.x.x.x.x.x.
        Clap along|1|118|K:x...x...x...x...;C:....x.......x...;H:..x...x...x...x.;B1:x..x..x.x..x..x.
        Little tune|2|96|K:x.......x.......;M1:x.......x.......;M2:....x...........;M3:............x...;M4:......x.......x.
        Rim and shaker|2|104|K:x..x....x..x....;R:x..x..x...x..x..;Z:xxxxxxxxxxxxxxxx
        Night drive|1|122|K:x...x...x...x...;H:x.xxx.xxx.xxx.xx;S:....x.......x...;B1:x.x.x.x.x.x.x.x.
        Tom roll|0|96|K:x.......x.......;S:....x.......x...;T:.............xxx;H:x.x.x.x.x.x.x...
        Sunday keys|0|84|K:x.......x..x....;S:....x.......x...;M1:x...............;M2:..x.......x.....;M3:....x.......x...
        Off the beat|2|108|K:x...x...x...x...;O:..x...x...x...x.;R:...x..x....x..x.;B2:x.......x.......;B4:....x.......x...
        Full band|0|94|K:x......x..x.....;S:....x.......x...;H:x.x.x.x.x.x.x.x.;B1:x.........x.....;B3:.......x........;M3:....x.......x...
    """.trimIndent().lines().filter { it.isNotBlank() }

    val handLessons get() = Lessons.size

    private class Lesson(val name: String, val kit: Int, val bpm: Int, val parts: Map<Int, Int>)

    private fun parse(line: String): Lesson {
        val f = line.trim().split('|'); val parts = HashMap<Int, Int>()
        for (p in f[3].split(';')) { val (code, steps) = p.split(':'); var m = 0; steps.forEachIndexed { i, ch -> if (ch == 'x') m = m or (1 shl i) }; parts[Codes.indexOf(code.trim())] = m }
        return Lesson(f[0], f[1].toInt(), f[2].toInt(), parts)
    }

    private val KickIdeas = listOf("x...x...x...x...", "x.......x.......", "x......x..x.....", "x..x..x.x..x..x.", "x.....x...x.....", "x.......x..x....", "x..x....x.x.....")
    private val SnareIdeas = listOf("....x.......x...", "........x.......", "....x.......x..x", "....x..x....x...")
    private val HatIdeas = listOf("x.x.x.x.x.x.x.x.", "..x...x...x...x.", "x.xxx.xxx.xxx.xx", "xxxxxxxxxxxxxxxx", "x.x.x.x.x.x.x...")
    private val TuneWords = listOf("Blue", "Morning", "Velvet", "Paper", "Sunny", "Midnight", "Lazy", "Golden", "Rainy", "Neon", "Coconut", "Cloud", "Honey", "Lemon", "Moon", "River")
    private val GrooveWords = listOf("groove", "shuffle", "bounce", "stroll", "drive", "sway", "skip", "roll", "glide", "jam")

    private fun mask(s: String): Int { var m = 0; s.forEachIndexed { i, ch -> if (ch == 'x') m = m or (1 shl i) }; return m }

    /** A new groove for every level after the written ones: drums first, then more parts, and later a part to find by ear. */
    private fun made(level: Int): Lesson {
        val r = Random(level * 7919 + 13); val parts = LinkedHashMap<Int, Int>()
        parts[0] = mask(KickIdeas[r.nextInt(KickIdeas.size)]); parts[if (r.nextBoolean()) 1 else 2] = mask(SnareIdeas[r.nextInt(SnareIdeas.size)])
        val want = (3 + (level - Lessons.size) / 8).coerceAtMost(6)
        val extras = listOf(3, 4, 5, 6, 7, 8, 12).shuffled(r)
        for (pad in extras) {
            if (parts.size >= want) break
            parts[pad] = when (pad) {
                3 -> mask(HatIdeas[r.nextInt(HatIdeas.size)])
                4 -> mask("..x...x...x...x.")
                5 -> mask(listOf(".............xxx", "..........x...x.", ".......x.....xx.")[r.nextInt(3)])
                6, 7 -> { var m = 0; for (i in 0 until STEPS) if (r.nextFloat() < (if (pad == 7) .55f else .28f)) m = m or (1 shl i); m or 1 }
                8 -> bassLine(r, parts)
                else -> tune(r, parts)
            }
        }
        return Lesson("${TuneWords[r.nextInt(TuneWords.size)]} ${GrooveWords[r.nextInt(GrooveWords.size)]}", r.nextInt(3), 80 + r.nextInt(9) * 5, parts)
    }

    /** A bass line in A minor pentatonic: mostly on the kicks, each note one of the four bass pads. */
    private fun bassLine(r: Random, parts: MutableMap<Int, Int>): Int {
        val kick = parts[0] ?: 1; var used = 0
        for (i in 0 until STEPS) if (on(kick, i) || (i % 4 == 2 && r.nextFloat() < .25f)) { val pad = 8 + listOf(0, 0, 1, 2, 3)[r.nextInt(5)]; if (pad != 8) parts[pad] = (parts[pad] ?: 0) or (1 shl i) else used = used or (1 shl i) }
        return used or 1
    }
    private fun tune(r: Random, parts: MutableMap<Int, Int>): Int {
        var first = 0
        for (i in 0 until STEPS step 2) if (r.nextFloat() < .45f) { val pad = 12 + r.nextInt(4); if (pad == 12) first = first or (1 shl i) else parts[pad] = (parts[pad] ?: 0) or (1 shl i) }
        return first or 1
    }

    private fun lesson(level: Int) = if (level <= Lessons.size) parse(Lessons[level - 1]) else made(level)

    fun hiddenCount(level: Int) = when { level < 12 -> 0; level < 30 -> 1; else -> 2 }

    fun new(level: Int, endless: Boolean = false, seed: Int = 1): BeatPadsState {
        if (endless) {
            // Free jam starts with a friendly beat to play over.
            val start = parse(Lessons[2]); val p = List(PADS) { start.parts[it] ?: 0 }
            return BeatPadsState(1, true, 0, 92, p, List(PADS) { 0 }, emptyList(), emptyList(), List(PADS) { 0 }, "Free jam", 0, 0, 0, seed)
        }
        val l = lesson(level); val tracks = l.parts.keys.sorted()
        val r = Random(level * 31 + 7)
        // Parts to find by ear: never the kick, and never more than half of the groove.
        val hidden = tracks.filter { it != 0 }.shuffled(r).take(minOf(hiddenCount(level), (tracks.size - 1) / 2)).sorted()
        return BeatPadsState(level, false, l.kit, l.bpm, List(PADS) { 0 }, List(PADS) { l.parts[it] ?: 0 }, tracks, hidden, List(PADS) { 0 }, l.name, tracks.first(), 0, 0, seed)
    }

    fun toggle(s: BeatPadsState, pad: Int, step: Int): BeatPadsState {
        if (pad !in 0 until PADS || step !in 0 until STEPS) return s
        return s.copy(pattern = s.pattern.toMutableList().also { it[pad] = it[pad] xor (1 shl step) })
    }
    /** Recording while the loop plays: a pad hit lands on the step nearest in time. Never takes a step away. */
    fun record(s: BeatPadsState, pad: Int, step: Int) = if (on(s.pattern[pad], step)) s else toggle(s, pad, step)
    fun clear(s: BeatPadsState) = s.copy(pattern = List(PADS) { 0 })

    fun matches(s: BeatPadsState) = !s.endless && s.tracks.isNotEmpty() && s.tracks.all { s.pattern[it] == s.target[it] }
    /** How many steps of the lesson are right, and how many there are: wrong extra steps count against. */
    fun progress(s: BeatPadsState): Pair<Int, Int> {
        var right = 0; var total = 0
        for (t in s.tracks) { val want = s.target[t]; val have = s.pattern[t]; total += (want).countOneBits(); right += (want and have).countOneBits(); right -= (have and want.inv()).countOneBits() }
        return right.coerceAtLeast(0) to total
    }

    /** One step the player has not got right yet, as (pad, step): first on the parts written out, then those found by ear. */
    fun wrongStep(s: BeatPadsState): Pair<Int, Int>? {
        for (t in s.tracks.sortedBy { it in s.hidden }) { val diff = s.target[t] xor s.pattern[t]; if (diff != 0) return t to diff.countTrailingZeroBits() }
        return null
    }
    /** Hint: writes out one more step of a part found by ear, or points at one wrong step. The player still makes every change. */
    fun hint(s: BeatPadsState): Pair<BeatPadsState, Pair<Int, Int>?> {
        val miss = wrongStep(s) ?: return s to null
        val (pad, step) = miss
        val shown = if (pad in s.hidden) s.shown.toMutableList().also { it[pad] = it[pad] or (s.target[pad] and (1 shl step)) } else s.shown
        return s.copy(hints = s.hints + 1, shown = shown, selected = pad) to miss
    }

    fun stars(s: BeatPadsState) = (3 - s.hints / 2).coerceIn(1, 3)
    fun score(s: BeatPadsState) = 100 + s.tracks.sumOf { (s.target[it]).countOneBits() } * 5 - s.hints * 10

    fun tempo(s: BeatPadsState, by: Int) = s.copy(bpm = (s.bpm + by).coerceIn(SLOWEST, FASTEST))
}

