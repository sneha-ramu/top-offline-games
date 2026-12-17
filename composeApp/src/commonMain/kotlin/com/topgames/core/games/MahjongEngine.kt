package com.topgames.core.games

import kotlinx.serialization.Serializable

/**
 * A simplified Japanese mahjong for four. 136 tiles, ids 0..135: kind = id / 4.
 * Kinds 0..8 characters 1-9, 9..17 dots 1-9, 18..26 bamboo 1-9, 27..30 winds east, south, west, north, 31..33 dragons white, green, red.
 */
object MjTiles {
    const val KINDS = 34
    fun kind(t: Int) = t / 4
    fun suit(k: Int) = if (k < 27) k / 9 else 3
    fun number(k: Int) = if (k < 27) k % 9 + 1 else 0
    fun honour(k: Int) = k >= 27
    fun terminal(k: Int) = k < 27 && (k % 9 == 0 || k % 9 == 8)
    fun simple(k: Int) = k < 27 && !terminal(k)
    fun dragon(k: Int) = k >= 31
    fun wind(k: Int) = k in 27..30
    val SuitWords = listOf("characters", "dots", "bamboo")
    val HonourWords = listOf("east wind", "south wind", "west wind", "north wind", "white dragon", "green dragon", "red dragon")
    fun words(k: Int) = if (k < 27) "${number(k)} ${SuitWords[suit(k)]}" else HonourWords[k - 27]
    fun all() = List(136) { it }
    fun counts(tiles: List<Int>): IntArray { val c = IntArray(KINDS); for (t in tiles) c[kind(t)]++; return c }
}

enum class MjMeldKind { CHI, PON, KAN, CLOSED_KAN }
@Serializable data class MjMeld(val kind: MjMeldKind, val tiles: List<Int>, val from: Int = -1) { val open get() = kind != MjMeldKind.CLOSED_KAN }

enum class MjStep { SETUP, TURN, CALL, ROUND, OVER }
enum class MjCall { RON, KAN, PON, CHI }

/** A claim on a discard: who, what, and the tiles from their hand. */
@Serializable data class MjClaim(val who: Int, val call: MjCall, val tiles: List<Int> = emptyList())

/** The end of a hand: who won (or -1 for a draw), from whom (-1 self-drawn), the scoring parts and points. */
@Serializable data class MjResult(val winner: Int = -1, val from: Int = -1, val yaku: List<Pair<String, Int>> = emptyList(), val han: Int = 0, val points: Int = 0, val hand: List<Int> = emptyList(), val tile: Int = -1, val change: List<Int> = emptyList())

@Serializable
data class MjState(
    val level: Int, val endless: Boolean = false, val luck: Long, val people: Int = 1,
    val hands: List<List<Int>> = emptyList(), val melds: List<List<MjMeld>> = List(4) { emptyList() }, val pond: List<List<Int>> = List(4) { emptyList() },
    /** Discards taken by another player: still shown as gone from the pond. */
    val taken: List<Int> = emptyList(),
    val wall: List<Int> = emptyList(), val turn: Int = 0, val step: MjStep = MjStep.SETUP, val drawn: Int = -1,
    val riichi: List<Boolean> = List(4) { false }, val riichiAt: List<Int> = List(4) { -1 }, val sticks: Int = 0,
    val scores: List<Int> = List(4) { 25000 }, val dealer: Int = 0, val hand: Int = 0, val hands4: Int = 4,
    /** While a discard waits for calls: the tile, who threw it, who still has to answer, and the claims so far. */
    val lastDiscard: Int = -1, val discarder: Int = -1, val waiting: List<Int> = emptyList(), val claims: List<MjClaim> = emptyList(),
    /** After a call, the caller must discard without drawing; after a kan they draw a replacement first. */
    val mustDiscard: Boolean = false, val result: MjResult? = null, val tops: List<Int> = List(4) { 0 }, val games: Int = 0,
    val show: Boolean = false, val tick: Int = 0
)

object Mahjong {
    const val DEAD = 14

    fun new(level: Int, endless: Boolean = false, luck: Long, people: Int = 1) = MjState(level, endless, luck, people = people.coerceIn(1, 4))
    fun human(s: MjState, p: Int) = p < s.people
    /** The wind a seat plays as this hand: the dealer is east. */
    fun seatWind(s: MjState, p: Int) = 27 + (p - s.dealer + 4) % 4
    fun liveLeft(s: MjState) = (s.wall.size - DEAD).coerceAtLeast(0)

    /** A new game: four hands, each player dealing once. */
    fun begin(s: MjState) = deal(s.copy(scores = List(4) { 25000 }, dealer = 0, hand = 0, sticks = 0, result = null, games = s.games))

    fun deal(s: MjState): MjState {
        val r = CardRandom(s.luck); val wall = shuffle(MjTiles.all(), r)
        val hands = List(4) { p -> wall.subList(p * 13, p * 13 + 13).sortedBy { it } }
        val t = s.copy(luck = r.state, hands = hands, wall = wall.drop(52), melds = List(4) { emptyList() }, pond = List(4) { emptyList() }, taken = emptyList(), riichi = List(4) { false }, riichiAt = List(4) { -1 },
            turn = s.dealer, step = MjStep.TURN, drawn = -1, lastDiscard = -1, discarder = -1, waiting = emptyList(), claims = emptyList(), mustDiscard = false, result = null, hand = s.hand + 1, tick = s.tick + 1)
        return draw(t)
    }
    private fun shuffle(l: List<Int>, r: CardRandom): List<Int> { val a = l.toMutableList(); for (i in a.size - 1 downTo 1) { val j = r.next(i + 1); val x = a[i]; a[i] = a[j]; a[j] = x }; return a }

    /** The player whose turn it is takes the next tile; with the live wall gone the hand is a draw. */
    private fun draw(s: MjState, replacement: Boolean = false): MjState {
        if (!replacement && liveLeft(s) == 0) return endDraw(s)
        val t = if (replacement) s.wall.last() else s.wall.first(); val wall = if (replacement) s.wall.dropLast(1) else s.wall.drop(1)
        return s.copy(wall = wall, hands = s.hands.put(s.turn, s.hands[s.turn] + t), drawn = t, step = MjStep.TURN, mustDiscard = false, tick = s.tick + 1)
    }

    // ---------- Shapes ----------

    /** Shanten of the standard shape (4 sets and a pair): -1 complete, 0 ready, more is further. [open] = sets already called. */
    fun shanten(c: IntArray, open: Int): Int {
        var best = 8
        fun dfs(start: Int, m: Int, t: Int, p: Int) {
            var i = start; while (i < 34 && c[i] == 0) i++
            if (i == 34) { val mm = m + open; val tt = minOf(t, 4 - mm); val v = 8 - 2 * mm - tt - p; if (v < best) best = v; return }
            if (c[i] >= 3) { c[i] -= 3; dfs(i, m + 1, t, p); c[i] += 3 }
            if (i < 27 && i % 9 <= 6 && c[i + 1] > 0 && c[i + 2] > 0) { c[i]--; c[i + 1]--; c[i + 2]--; dfs(i, m + 1, t, p); c[i]++; c[i + 1]++; c[i + 2]++ }
            if (c[i] >= 2) { c[i] -= 2; if (p == 0) dfs(i, m, t, 1); dfs(i, m, t + 1, p); c[i] += 2 }
            if (i < 27 && i % 9 <= 7 && c[i + 1] > 0) { c[i]--; c[i + 1]--; dfs(i, m, t + 1, p); c[i]++; c[i + 1]++ }
            if (i < 27 && i % 9 <= 6 && c[i + 2] > 0) { c[i]--; c[i + 2]--; dfs(i, m, t + 1, p); c[i]++; c[i + 2]++ }
            c[i]--; dfs(i, m, t, p); c[i]++
        }
        dfs(0, 0, 0, 0); return best
    }
    /** Shanten for seven pairs (only with no calls). */
    fun shantenPairs(c: IntArray): Int { val pairs = c.count { it >= 2 }; val kinds = c.count { it >= 1 }; return 6 - pairs + maxOf(0, 7 - kinds) }
    fun shantenOf(hand: List<Int>, melds: List<MjMeld>): Int { val c = MjTiles.counts(hand); val std = shanten(c, melds.size); return if (melds.isEmpty()) minOf(std, shantenPairs(c)) else std }
    fun complete(hand: List<Int>, melds: List<MjMeld>) = shantenOf(hand, melds) == -1
    /** The kinds that would complete a 13-tile hand. */
    fun waits(hand: List<Int>, melds: List<MjMeld>): List<Int> { val c = MjTiles.counts(hand); return (0 until 34).filter { k -> c[k] < 4 && run { c[k]++; val ok = shanten(c, melds.size) == -1 || melds.isEmpty() && shantenPairs(c) == -1 && c.all { it == 0 || it == 2 }; c[k]--; ok } } }

    /** Whether the concealed tiles can be split into triplets and one pair only (for all triplets). */
    private fun allTriplets(c: IntArray) = c.count { it == 2 } == 1 && c.all { it == 0 || it == 2 || it == 3 }
    private fun sevenPairs(c: IntArray, melds: List<MjMeld>) = melds.isEmpty() && c.count { it == 2 } == 7

    /** The scoring parts of a finished hand: name and han. Empty means it has no yaku and can't win. */
    fun yaku(s: MjState, p: Int, hand: List<Int>, selfDrawn: Boolean): List<Pair<String, Int>> {
        val melds = s.melds[p]; val closed = melds.none { it.open }; val c = MjTiles.counts(hand)
        val all = hand + melds.flatMap { it.tiles }; val kinds = all.map { MjTiles.kind(it) }
        val out = mutableListOf<Pair<String, Int>>()
        if (s.riichi[p]) out += "Riichi" to 1
        if (selfDrawn && closed) out += "Self-drawn" to 1
        if (kinds.all { MjTiles.simple(it) }) out += "All simples" to 1
        val triplets = (0 until 34).filter { c[it] >= 3 } + melds.filter { it.kind != MjMeldKind.CHI }.map { MjTiles.kind(it.tiles[0]) }
        for (k in triplets.distinct()) {
            if (MjTiles.dragon(k)) out += "Dragon triplet" to 1
            if (k == 27) out += "Round wind" to 1
            if (k == seatWind(s, p)) out += "Seat wind" to 1
        }
        val pairs = sevenPairs(c, melds)
        if (pairs) out += "Seven pairs" to 2
        else if (melds.none { it.kind == MjMeldKind.CHI } && allTriplets(c)) out += "All triplets" to 2
        val suits = kinds.filter { it < 27 }.map { MjTiles.suit(it) }.toSet()
        if (suits.size == 1) { if (kinds.any { MjTiles.honour(it) }) out += "Half flush" to (if (closed) 3 else 2) else out += "Full flush" to (if (closed) 6 else 5) }
        return out
    }
    /** Points for a ron by a non-dealer at [han]; the dealer gets half as much again. */
    fun basePoints(han: Int) = when { han <= 0 -> 0; han == 1 -> 1000; han == 2 -> 2000; han == 3 -> 3900; han == 4 -> 7700; han == 5 -> 8000; han <= 7 -> 12000; han <= 10 -> 16000; else -> 24000 }
    fun points(han: Int, dealer: Boolean) = if (dealer) (basePoints(han) * 3 / 2 + 99) / 100 * 100 else basePoints(han)

    // ---------- Your own turn ----------

    fun canTsumo(s: MjState, p: Int) = s.step == MjStep.TURN && s.turn == p && !s.mustDiscard && complete(s.hands[p], s.melds[p]) && yaku(s, p, s.hands[p], true).isNotEmpty()
    fun tsumo(s: MjState, p: Int): MjState? = if (!canTsumo(s, p)) null else win(s, p, -1, s.drawn)

    /** Kinds that can be made a kan now: four in the hand, or a called triplet plus the fourth. */
    fun ownKans(s: MjState, p: Int): List<Int> {
        if (s.step != MjStep.TURN || s.turn != p || s.mustDiscard || liveLeft(s) == 0) return emptyList()
        val c = MjTiles.counts(s.hands[p]); val four = (0 until 34).filter { c[it] == 4 }
        // In riichi a closed kan is allowed only with the tile just drawn and without changing the waits.
        if (s.riichi[p]) return four.filter { k -> MjTiles.kind(s.drawn) == k && waits(s.hands[p] - s.drawn, s.melds[p]) == waits(s.hands[p].filter { MjTiles.kind(it) != k }, s.melds[p] + MjMeld(MjMeldKind.CLOSED_KAN, emptyList())) }
        val added = s.melds[p].filter { it.kind == MjMeldKind.PON }.map { MjTiles.kind(it.tiles[0]) }.filter { c[it] >= 1 }
        return four + added
    }
    fun ownKan(s: MjState, p: Int, k: Int): MjState? {
        if (k !in ownKans(s, p)) return null
        val hand = s.hands[p]; val c = MjTiles.counts(hand)
        val t = if (c[k] == 4) s.copy(hands = s.hands.put(p, hand.filter { MjTiles.kind(it) != k }), melds = s.melds.put(p, s.melds[p] + MjMeld(MjMeldKind.CLOSED_KAN, hand.filter { MjTiles.kind(it) == k })))
        else { val i = s.melds[p].indexOfFirst { it.kind == MjMeldKind.PON && MjTiles.kind(it.tiles[0]) == k }; val tile = hand.first { MjTiles.kind(it) == k }
            s.copy(hands = s.hands.put(p, hand - tile), melds = s.melds.put(p, s.melds[p].put(i, s.melds[p][i].copy(kind = MjMeldKind.KAN, tiles = s.melds[p][i].tiles + tile)))) }
        return draw(t, replacement = true)
    }

    /** Whether discarding [tile] would leave the hand ready, so riichi can be declared with it. */
    fun riichiTiles(s: MjState, p: Int): List<Int> {
        if (s.step != MjStep.TURN || s.turn != p || s.riichi[p] || s.mustDiscard || s.melds[p].any { it.open } || s.scores[p] < 1000 || liveLeft(s) < 4) return emptyList()
        return s.hands[p].filter { t -> waits(s.hands[p] - t, s.melds[p]).isNotEmpty() }
    }
    /** Discards a tile. With [riichi], declares a ready hand, staking 1000 points. In riichi only the tile just drawn can go. */
    fun discard(s: MjState, p: Int, tile: Int, riichi: Boolean = false): MjState? {
        if (s.step != MjStep.TURN || s.turn != p || tile !in s.hands[p]) return null
        if (s.riichi[p] && tile != s.drawn) return null
        if (riichi && tile !in riichiTiles(s, p)) return null
        var t = s.copy(hands = s.hands.put(p, (s.hands[p] - tile).sortedBy { it }), pond = s.pond.put(p, s.pond[p] + tile), drawn = -1, lastDiscard = tile, discarder = p, mustDiscard = false, tick = s.tick + 1)
        if (riichi) t = t.copy(riichi = t.riichi.put(p, true), riichiAt = t.riichiAt.put(p, s.pond[p].size), scores = t.scores.put(p, t.scores[p] - 1000), sticks = t.sticks + 1)
        val who = (1..3).map { (p + it) % 4 }.filter { options(t, it).isNotEmpty() }
        return if (who.isEmpty()) next(t) else t.copy(step = MjStep.CALL, waiting = who, claims = emptyList())
    }
    private fun next(s: MjState) = draw(s.copy(turn = (s.discarder + 1) % 4, waiting = emptyList(), claims = emptyList()))

    // ---------- Calls ----------

    /** Furiten: a player can't win on a discard if any of their waits is in their own pond. */
    fun furiten(s: MjState, p: Int): Boolean { val w = waits(s.hands[p], s.melds[p]); return s.pond[p].any { MjTiles.kind(it) in w } }

    /** What player [p] may do with the last discard: each call with the tiles it would use (chi may have several ways). */
    fun options(s: MjState, p: Int): List<MjClaim> {
        val t = s.lastDiscard; if (t < 0 || p == s.discarder) return emptyList(); val k = MjTiles.kind(t); val hand = s.hands[p]; val out = mutableListOf<MjClaim>()
        if (complete(hand + t, s.melds[p]) && !furiten(s, p) && yaku(s, p, hand + t, false).isNotEmpty()) out += MjClaim(p, MjCall.RON)
        if (s.riichi[p] || liveLeft(s) == 0) return out
        val same = hand.filter { MjTiles.kind(it) == k }
        if (same.size >= 3) out += MjClaim(p, MjCall.KAN, same.take(3))
        if (same.size >= 2) out += MjClaim(p, MjCall.PON, same.take(2))
        if (p == (s.discarder + 1) % 4 && k < 27) {
            val n = k % 9; fun has(d: Int) = n + d in 0..8 && hand.any { MjTiles.kind(it) == k + d }
            fun tile(d: Int) = hand.first { MjTiles.kind(it) == k + d }
            for ((a, b) in listOf(-2 to -1, -1 to 1, 1 to 2)) if (has(a) && has(b)) out += MjClaim(p, MjCall.CHI, listOf(tile(a), tile(b)))
        }
        return out
    }
    /** Player [p] answers the discard: a claim (one of their [options]) or null to pass. */
    fun answer(s: MjState, p: Int, claim: MjClaim?): MjState {
        if (s.step != MjStep.CALL || p !in s.waiting) return s
        if (claim != null && claim !in options(s, p)) return s
        val t = s.copy(waiting = s.waiting - p, claims = if (claim != null) s.claims + claim else s.claims, tick = s.tick + 1)
        // Once everyone has answered (or a win has been claimed by the nearest player), the strongest claim is taken.
        if (t.waiting.isNotEmpty() && !(claim?.call == MjCall.RON && t.waiting.none { w -> options(t, w).any { it.call == MjCall.RON } && seatAfter(t, w) < seatAfter(t, p) })) return t
        return resolve(t)
    }
    private fun seatAfter(s: MjState, p: Int) = (p - s.discarder + 4) % 4
    private fun resolve(s: MjState): MjState {
        val ron = s.claims.filter { it.call == MjCall.RON }.minByOrNull { seatAfter(s, it.who) }
        if (ron != null) return win(s, ron.who, s.discarder, s.lastDiscard)
        val c = s.claims.firstOrNull { it.call == MjCall.KAN || it.call == MjCall.PON } ?: s.claims.firstOrNull { it.call == MjCall.CHI } ?: return next(s)
        val p = c.who; val tiles = (c.tiles + s.lastDiscard).sortedBy { it }
        val kind = when (c.call) { MjCall.CHI -> MjMeldKind.CHI; MjCall.PON -> MjMeldKind.PON; else -> MjMeldKind.KAN }
        val t = s.copy(hands = s.hands.put(p, s.hands[p] - c.tiles.toSet()), melds = s.melds.put(p, s.melds[p] + MjMeld(kind, tiles, s.discarder)), taken = s.taken + s.lastDiscard,
            turn = p, step = MjStep.TURN, waiting = emptyList(), claims = emptyList(), drawn = -1, mustDiscard = true, tick = s.tick + 1)
        return if (kind == MjMeldKind.KAN) draw(t, replacement = true) else t
    }

    // ---------- The end of a hand ----------

    private fun win(s: MjState, p: Int, from: Int, tile: Int): MjState {
        val hand = if (from < 0) s.hands[p] else s.hands[p] + tile
        val y = yaku(s, p, hand, from < 0); val han = y.sumOf { it.second }; val dealer = p == s.dealer; val pts = points(han, dealer)
        val change = MutableList(4) { 0 }
        if (from >= 0) { change[from] -= pts; change[p] += pts }
        else { val each = ((pts + 2) / 3 + 99) / 100 * 100; for (q in 0 until 4) if (q != p) { change[q] -= each; change[p] += each } }
        change[p] += s.sticks * 1000
        val scores = s.scores.mapIndexed { q, v -> v + change[q] }
        return finishHand(s.copy(scores = scores, sticks = 0, result = MjResult(p, from, y, han, pts, hand.sortedBy { it }, tile, change), step = MjStep.ROUND, waiting = emptyList(), claims = emptyList(), tick = s.tick + 1))
    }
    private fun endDraw(s: MjState) = finishHand(s.copy(result = MjResult(change = List(4) { 0 }), step = MjStep.ROUND, waiting = emptyList(), claims = emptyList(), tick = s.tick + 1))
    private fun finishHand(s: MjState): MjState {
        if (s.hand >= s.hands4 || s.scores.any { it < 0 }) {
            val top = place(s).first()
            return s.copy(step = MjStep.OVER, tops = s.tops.put(top, s.tops[top] + 1), games = s.games + 1)
        }
        return s
    }
    /** Seats in order of points, the earlier seat first on a tie. */
    fun place(s: MjState) = (0 until 4).sortedWith(compareBy<Int>({ -s.scores[it] }, { it }))
    fun nextHand(s: MjState) = if (s.step == MjStep.ROUND) deal(s.copy(dealer = (s.dealer + 1) % 4)) else s

    /** A level asks you to finish in the top two (early levels) or first. */
    fun needPlace(level: Int) = if (level <= 3) 2 else 1
    fun youWon(s: MjState) = s.step == MjStep.OVER && place(s).indexOf(0) < needPlace(s.level)
    fun stars(s: MjState) = when (place(s).indexOf(0)) { 0 -> if (s.scores[0] >= 35000) 3 else 2; else -> 1 }

    private fun <T> List<T>.put(i: Int, v: T) = mapIndexed { k, x -> if (k == i) v else x }
}

/** The computer players: they see only their own hand, the calls and the ponds. */
object MjBot {
    private fun value(s: MjState, p: Int, k: Int) = MjTiles.dragon(k) || k == 27 || k == Mahjong.seatWind(s, p)

    /** The tile to discard: the one that keeps the hand closest to ready, and when someone is in riichi, a safe one if the hand is far off. */
    fun pick(s: MjState, p: Int): Int {
        val hand = s.hands[p]; if (s.riichi[p]) return s.drawn
        val melds = s.melds[p]; val careful = s.level >= 3 || s.endless
        val threat = (0 until 4).filter { it != p && s.riichi[it] }
        val scored = hand.distinctBy { MjTiles.kind(it) }.map { t -> val rest = hand - t; t to Mahjong.shantenOf(rest, melds) }
        val best = scored.minOf { it.second }
        if (careful && threat.isNotEmpty() && best >= 1) {
            val safe = hand.filter { t -> threat.all { q -> s.pond[q].any { MjTiles.kind(it) == MjTiles.kind(t) } } }
            if (safe.isNotEmpty()) return safe.minBy { t -> Mahjong.shantenOf(hand - t, melds) }
        }
        val c = MjTiles.counts(hand)
        // Among the best, throw the loneliest tile: honours with no partner first (but keep valuable pairs), then terminals.
        fun lonely(t: Int): Int { val k = MjTiles.kind(t); var near = (c[k] - 1) * 3
            if (k < 27) for (d in listOf(-2, -1, 1, 2)) { val n = k % 9 + d; if (n in 0..8) near += c[k + d] * (if (kotlin.math.abs(d) == 1) 2 else 1) }
            if (value(s, p, k) && c[k] >= 2) near += 4; if (MjTiles.simple(k)) near += 1; return near }
        return scored.filter { it.second == best }.map { it.first }.minWith(compareBy<Int>({ lonely(it) }, { -it }))
    }
    /** Riichi whenever the hand is ready and closed (weaker players sometimes forget). */
    fun riichi(s: MjState, p: Int, t: Int) = t in Mahjong.riichiTiles(s, p) && (s.level >= 2 || s.tick % 3 != 0)

    /** One step on the computer's own turn. */
    fun turn(s: MjState, p: Int): MjState {
        Mahjong.tsumo(s, p)?.let { return it }
        Mahjong.ownKans(s, p).firstOrNull()?.let { k -> if (!s.riichi[p] || true) Mahjong.ownKan(s, p, k)?.let { return it } }
        val t = pick(s, p)
        return Mahjong.discard(s, p, t, riichi(s, p, t)) ?: Mahjong.discard(s, p, t)!!
    }
    /** The computer's answer to a discard: always a win; a pon of a valuable tile; other calls only when the hand already has an easy way to score. */
    fun answer(s: MjState, p: Int): MjClaim? {
        val opts = Mahjong.options(s, p); opts.firstOrNull { it.call == MjCall.RON }?.let { return it }
        val k = MjTiles.kind(s.lastDiscard); val hand = s.hands[p]
        val before = Mahjong.shantenOf(hand, s.melds[p])
        for (o in opts) {
            if (o.call == MjCall.KAN) continue
            val rest = hand - o.tiles.toSet(); val melds = s.melds[p] + MjMeld(MjMeldKind.PON, emptyList())
            // The tile after calling: the best discard must leave the hand closer.
            val after = rest.minOfOrNull { t -> Mahjong.shantenOf(rest - t, melds) } ?: 9
            val valued = o.call == MjCall.PON && value(s, p, k)
            val simples = (hand + s.lastDiscard + s.melds[p].flatMap { it.tiles }).count { !MjTiles.simple(MjTiles.kind(it)) } <= 1 && s.level >= 3
            if (after < before && (valued || simples || s.melds[p].any { m -> m.kind != MjMeldKind.CHI && value(s, p, MjTiles.kind(m.tiles[0])) })) return o
        }
        return null
    }
}
