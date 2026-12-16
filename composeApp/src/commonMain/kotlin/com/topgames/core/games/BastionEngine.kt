package com.topgames.core.games

import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** A tower on build place [pad]. [aim] is where it last looked, in degrees; [act] counts seconds since it last fired. */
@Serializable data class BastionTower(val pad: Int, val kind: Int, var level: Int = 1, var wait: Float = .4f, var aim: Float = 90f, var spent: Int = 0, var act: Float = 9f, var age: Float = 0f)
/** A creature [d] cells along the road. [slow] seconds of frost left at strength [chill]; [stun] seconds standing dazed. */
@Serializable data class BastionFoe(val id: Int, val kind: Int, var d: Float, var hp: Float, val full: Float, var slow: Float = 0f, var chill: Float = 0f, var stun: Float = 0f, var hurt: Float = 9f, var walk: Float = 0f, val side: Float = 0f)
/** Something in the air. Homing shots follow [goal]; thrown ones land on (tx, ty) after [long] seconds. */
@Serializable data class BastionShot(val kind: Int, val level: Int, val fx: Float, val fy: Float, var tx: Float, var ty: Float, val goal: Int, val dmg: Float, val long: Float, var age: Float = 0f)
@Serializable data class BastionSpawn(val at: Float, val kind: Int)

@Serializable data class BastionState(
    val level: Int, val endless: Boolean, val seed: Int, val map: Int, val flip: Boolean, var gold: Int, var hearts: Int = Bastion.HEARTS,
    /** Waves begun so far; [waves] how many the level has (0 in endless). */
    var wave: Int = 0, val waves: Int = 0, var time: Float = 0f, var waveTime: Float = 0f,
    /** Seconds until the next wave comes by itself; below zero the first wave waits for the player. */
    var next: Float = -1f, var waveSize: Int = 1, var spawns: MutableList<BastionSpawn> = mutableListOf(), var ids: Int = 1, var hero: Float = 0f, var score: Int = 0, var lost: Boolean = false,
    var towers: MutableList<BastionTower> = mutableListOf(), var foes: MutableList<BastionFoe> = mutableListOf(), var shots: MutableList<BastionShot> = mutableListOf(),
    /** Where the hero's blow will fall, and in how many seconds (below zero: nothing coming). */
    var blowX: Float = 0f, var blowY: Float = 0f, var blowIn: Float = -1f
) { @Transient val events = ArrayList<BastionEvent>(); @Transient var dice = Random(seed * 3 + 1) }

class BastionEvent(val kind: String, val x: Float, val y: Float, val n: Int = 0, val path: List<Float> = emptyList())

/** One map: the cells, the road through them from the top to the gate at the bottom, and the build places beside it. */
class BastionMap(val rows: List<String>) {
    val w = rows[0].length; val h = rows.size
    val road = ArrayList<Pair<Float, Float>>(); val pads = ArrayList<Pair<Float, Float>>()
    private val lengths = ArrayList<Float>()
    val long: Float
    fun cell(x: Int, y: Int) = if (x in 0 until w && y in 0 until h) rows[y][x] else ' '
    fun isRoad(x: Int, y: Int) = cell(x, y).let { it == '#' || it == 'S' || it == 'G' }
    init {
        var sx = 0; var sy = 0
        for (y in 0 until h) for (x in 0 until w) { val c = rows[y][x]; if (c == 'S') { sx = x; sy = y }; if (c == 'o') pads += (x + .5f) to (y + .5f) }
        val cells = ArrayList<Pair<Int, Int>>(); var x = sx; var y = sy; val seen = HashSet<Int>()
        while (true) { cells += x to y; seen += y * w + x; if (cell(x, y) == 'G') break
            val n = listOf(0 to 1, 1 to 0, -1 to 0, 0 to -1).map { (dx, dy) -> x + dx to y + dy }.firstOrNull { (a, b) -> isRoad(a, b) && (b * w + a) !in seen } ?: break; x = n.first; y = n.second }
        road += (sx + .5f) to -1.0f; for ((a, b) in cells) road += (a + .5f) to (b + .5f); road += (cells.last().first + .5f) to (h + .9f)
        var sum = 0f; lengths += 0f; for (i in 1 until road.size) { val dx = road[i].first - road[i - 1].first; val dy = road[i].second - road[i - 1].second; sum += sqrt(dx * dx + dy * dy); lengths += sum }; long = sum
    }
    val gate get() = road[road.size - 2]
    /** The point [d] cells along the road, moved sideways by [side]. */
    fun at(d: Float, side: Float = 0f): Pair<Float, Float> {
        val dd = d.coerceIn(0f, long); var i = 1; while (i < lengths.size - 1 && lengths[i] < dd) i++
        val a = road[i - 1]; val b = road[i]; val seg = (lengths[i] - lengths[i - 1]).coerceAtLeast(.0001f); val k = (dd - lengths[i - 1]) / seg
        val dx = (b.first - a.first) / seg; val dy = (b.second - a.second) / seg
        return (a.first + (b.first - a.first) * k - dy * side) to (a.second + (b.second - a.second) * k + dx * side)
    }
    /** The way the road runs at [d]: 0 down, 1 right, 2 up, 3 left. */
    fun heading(d: Float): Int { val p = at(d - .05f); val q = at(d + .05f); val dx = q.first - p.first; val dy = q.second - p.second; return if (abs(dx) > abs(dy)) (if (dx > 0) 1 else 3) else (if (dy > 0) 0 else 2) }
}

object Bastion {
    const val HEARTS = 20
    const val ARROW = 0; const val CANNON = 1; const val FROST = 2; const val BOLT = 3; const val MORTAR = 4
    const val GOBLIN = 0; const val WOLF = 1; const val KNIGHT = 2; const val BAT = 3; const val SLIME = 4; const val BLOB = 5; const val TROLL = 6
    val Names = listOf("Archers", "Cannon", "Frost", "Lightning", "Mortar")
    val Says = listOf("Quick arrows at anything, in the air too.", "Heavy balls that hit a small group.", "Cold shards slow everything down.", "A spark that jumps to the next one.", "Shells from far away for a big group.")
    val FoeNames = listOf("Goblin", "Wolf", "Shield knight", "Bat", "Slime", "Little slime", "Troll")
    private val Cost = intArrayOf(70, 110, 90, 140, 160)
    private val Up = arrayOf(intArrayOf(60, 95), intArrayOf(90, 135), intArrayOf(70, 110), intArrayOf(110, 160), intArrayOf(120, 175))
    private val Range = arrayOf(floatArrayOf(2.3f, 2.5f, 2.75f), floatArrayOf(2.0f, 2.15f, 2.35f), floatArrayOf(2.0f, 2.2f, 2.45f), floatArrayOf(2.2f, 2.4f, 2.65f), floatArrayOf(3.6f, 3.9f, 4.3f))
    private val Dmg = arrayOf(floatArrayOf(4f, 6.5f, 10f), floatArrayOf(10f, 16f, 24f), floatArrayOf(1.6f, 2.4f, 3.4f), floatArrayOf(8f, 12f, 17f), floatArrayOf(17f, 26f, 38f))
    private val Every = arrayOf(floatArrayOf(.62f, .55f, .48f), floatArrayOf(1.6f, 1.5f, 1.4f), floatArrayOf(1.0f, .95f, .9f), floatArrayOf(1.35f, 1.25f, 1.15f), floatArrayOf(2.9f, 2.7f, 2.5f))
    private val Opens = intArrayOf(1, 1, 2, 3, 4)
    private val FoeHp = floatArrayOf(14f, 10f, 40f, 12f, 24f, 9f, 420f); private val FoePace = floatArrayOf(.85f, 1.45f, .58f, 1.05f, .68f, 1.0f, .42f)
    private val Bounty = intArrayOf(5, 5, 11, 6, 6, 3, 70); private val Bite = intArrayOf(1, 1, 2, 1, 1, 1, 6); private val Armour = floatArrayOf(0f, 0f, .4f, 0f, 0f, 0f, .25f)
    const val HERO_WAIT = 24f; const val HERO_REACH = 1.45f

    val Maps: List<BastionMap> = listOf(
        listOf("..S....", ".o#o...", "..#....", ".o####o", ".....#.", ".o..o#.", ".#####.", ".#..o..", "o#.o...", ".####o.", "...oG.."),
        listOf(".....S.", ".o.o.#o", ".#####.", ".#o..o.", ".#..o..", ".####o.", "o...#..", ".o..#o.", "..###..", ".o#..o.", "..Go..."),
        listOf("...S...", "..o#o..", "...#...", ".o.#o..", ".###o..", ".#.o...", ".#o....", ".####o.", "o...#..", "...o#o.", "....G.."),
        listOf("So.....", "#o.o...", "######o", "o...o#.", ".o...#.", ".#####.", ".#o..o.", ".#o....", ".#####o", "o.o.o#.", ".....G."),
        listOf(".S..WW.", ".#o.WW.", ".#..W..", ".####o.", ".o..#.W", "WW..#oW", "W.###..", "W.#o...", ".o####.", "...o.#.", "....oG."),
        listOf("......S", ".o..o.#", "#######", "#.o.o..", "#o.....", "######.", "o.o.o#.", ".....#o", ".#####.", ".#o.o.o", ".G....."),
        listOf("...S...", ".o.#o..", ".###...", ".#.oo..", ".#.....", ".#####.", "o.o.o#.", "..o..#o", ".#####.", ".#.o.o.", ".G....."),
        listOf("S.o.o..", "#######", ".o.o.o#", "......#", ".######", ".#.o.o.", ".#.....", ".######", ".o.o.o#", ".....o#", "......G")
    ).map { BastionMap(it) }
    private val flipped = Maps.map { m -> BastionMap(m.rows.map { it.reversed() }) }
    fun map(s: BastionState) = if (s.flip) flipped[s.map] else Maps[s.map]

    fun opens(kind: Int) = Opens[kind]
    fun owned(s: BastionState) = (0..4).filter { s.endless || s.level >= Opens[it] }
    fun cost(kind: Int) = Cost[kind]
    fun upCost(t: BastionTower) = if (t.level >= 3) 0 else Up[t.kind][t.level - 1]
    fun range(kind: Int, level: Int) = Range[kind][level - 1]
    fun damage(kind: Int, level: Int) = Dmg[kind][level - 1]
    fun refund(t: BastionTower) = (t.spent * .7f).toInt()
    fun flies(kind: Int) = kind == BAT
    fun hp(kind: Int) = FoeHp[kind]
    fun pace(kind: Int) = FoePace[kind]

    fun new(level: Int, seed: Int, endless: Boolean): BastionState {
        val r = Random(seed * 13 + level); val n = level
        val m = if (endless) r.nextInt(Maps.size) else if (n <= 3) n - 1 else (n * 5 + r.nextInt(3)) % Maps.size
        val waves = if (endless) 0 else minOf(4 + n / 2, 12)
        return BastionState(level, endless, seed, m, if (n <= 2 && !endless) false else r.nextBoolean(), if (endless) 260 else 230 + minOf(n, 24) * 6, waves = waves)
    }

    private fun kinds(n: Int) = buildList { add(GOBLIN); add(GOBLIN); if (n >= 2) add(WOLF); if (n >= 3) add(BAT); if (n >= 4) add(KNIGHT); if (n >= 6) add(SLIME); if (n >= 9) { add(KNIGHT); add(WOLF) } }
    /** Weight of each kind when a wave is filled. */
    private val Weight = floatArrayOf(1f, 1f, 3.2f, 1.3f, 2.2f, .5f, 30f)
    private fun plan(s: BastionState, w: Int): MutableList<BastionSpawn> {
        val r = Random(s.seed * 7 + w * 131 + s.level * 17); val n = if (s.endless) 1 + w / 2 else s.level; val all = kinds(if (s.endless) 1 + w else n)
        var budget = 5f + w * 2.4f + n * 1.1f + (if (s.endless) w * w * .06f else 0f); val gap = maxOf(.42f, 1.05f - n * .012f - w * .01f); var t = .5f; val out = ArrayList<BastionSpawn>()
        if (w <= 2 && !s.endless) budget = minOf(budget, 6f + minOf(n, 20) * .5f + (w - 1) * 4f)
        while (budget > 0f) { val k = all.random(r); val many = 2 + r.nextInt(if (k == KNIGHT) 2 else 4); repeat(many) { if (budget > 0f) { out += BastionSpawn(t, k); budget -= Weight[k]; t += gap * (if (k == WOLF) .6f else 1f) * (.8f + r.nextFloat() * .4f) } }; t += gap * 1.6f }
        val boss = if (s.endless) w % 10 == 0 else s.level % 5 == 0 && w == s.waves
        if (boss) out += BastionSpawn(t + 1f, TROLL)
        return out
    }
    private fun toughness(s: BastionState) = if (s.endless) 1f + (s.wave - 1) * .085f + maxOf(0, s.wave - 15) * .06f + maxOf(0, s.wave - 30) * .08f else 1f + minOf(s.level - 1, 28) * .05f + maxOf(0, s.level - 29) * .02f + (s.wave - 1) * .03f

    fun pad(s: BastionState, i: Int) = map(s).pads[i]
    fun towerAt(s: BastionState, pad: Int) = s.towers.firstOrNull { it.pad == pad }
    fun canBuild(s: BastionState, kind: Int) = kind in owned(s) && s.gold >= Cost[kind]
    fun build(s: BastionState, pad: Int, kind: Int): Boolean { if (!canBuild(s, kind) || pad !in map(s).pads.indices || towerAt(s, pad) != null) return false
        s.gold -= Cost[kind]; s.towers += BastionTower(pad, kind, spent = Cost[kind]); val p = pad(s, pad); s.events += BastionEvent("build", p.first, p.second, kind); return true }
    fun upgrade(s: BastionState, pad: Int): Boolean { val t = towerAt(s, pad) ?: return false; val c = upCost(t); if (t.level >= 3 || s.gold < c) return false
        s.gold -= c; t.level++; t.spent += c; t.age = 0f; val p = pad(s, pad); s.events += BastionEvent("upgrade", p.first, p.second, t.level); return true }
    fun sell(s: BastionState, pad: Int): Boolean { val t = towerAt(s, pad) ?: return false; s.towers -= t; val back = refund(t); s.gold += back; val p = pad(s, pad); s.events += BastionEvent("sell", p.first, p.second, back); return true }

    /** Starts the next wave now. Early calls pay a little gold for the time saved. */
    fun call(s: BastionState): Boolean { if (s.lost || (!s.endless && s.wave >= s.waves)) return false; if (s.spawns.isNotEmpty() && s.wave > 0) return false
        val bonus = if (s.next > 0f && s.wave > 0) (s.next * 2f).toInt() else 0; s.gold += bonus; begin(s); if (bonus > 0) s.events += BastionEvent("early", 0f, 0f, bonus); return true }
    private fun begin(s: BastionState) { s.wave++; s.waveTime = 0f; s.spawns = plan(s, s.wave); s.waveSize = s.spawns.size.coerceAtLeast(1); s.next = 0f; s.events += BastionEvent("wave", 0f, 0f, s.wave) }
    fun heroReady(s: BastionState) = s.hero <= 0f && !s.lost
    fun strike(s: BastionState, x: Float, y: Float): Boolean { if (!heroReady(s)) return false; s.hero = HERO_WAIT; s.blowX = x; s.blowY = y; s.blowIn = .55f; s.events += BastionEvent("call", x, y); return true }

    fun place(s: BastionState, f: BastionFoe) = map(s).at(f.d, f.side)
    private fun pace(f: BastionFoe) = FoePace[f.kind] * (if (f.stun > 0f) 0f else 1f) * (if (f.slow > 0f) 1f - f.chill else 1f)

    fun step(s: BastionState, dt: Float) {
        if (s.lost) return; val m = map(s); s.time += dt; if (s.hero > 0f) s.hero -= dt
        // Waves: the plan of the current one comes out bit by bit; then a pause, and the next comes by itself.
        if (s.wave > 0) { s.waveTime += dt; val k = toughness(s)
            while (s.spawns.isNotEmpty() && s.spawns[0].at <= s.waveTime) { val c = s.spawns.removeAt(0); val hp = FoeHp[c.kind] * k; s.foes += BastionFoe(s.ids++, c.kind, 0f, hp, hp, side = (s.dice.nextFloat() - .5f) * .34f); if (c.kind == TROLL) s.events += BastionEvent("boss", m.road[1].first, 0f) }
            val more = s.endless || s.wave < s.waves
            if (s.spawns.isEmpty() && more) { if (s.next <= 0f) s.next = if (s.foes.isEmpty()) 6f else 14f; s.next -= dt; if (s.foes.isEmpty() && s.next > 5f) s.next = 5f; if (s.next <= 0f) { if (s.wave > 0) { s.gold += 10 + s.wave * 3; s.events += BastionEvent("bonus", 0f, 0f, 10 + s.wave * 3) }; begin(s) } }
        }
        // The hero's blow.
        if (s.blowIn >= 0f) { s.blowIn -= dt; if (s.blowIn < 0f) { val d = 38f + (if (s.endless) s.wave * 2.5f else s.level * 4f); for (f in s.foes.toList()) { val p = place(s, f); val dx = p.first - s.blowX; val dy = p.second - s.blowY; if (dx * dx + dy * dy < HERO_REACH * HERO_REACH) { f.stun = maxOf(f.stun, 1.2f); hurt(s, f, d, -1) } }; s.events += BastionEvent("blow", s.blowX, s.blowY) } }
        // Towers look for the creature furthest along the road in reach.
        for (t in s.towers) { t.act += dt; t.age += dt; t.wait -= dt; val p = m.pads[t.pad]; val reach = Range[t.kind][t.level - 1]
            val air = t.kind != CANNON && t.kind != MORTAR
            val goal = s.foes.filter { f -> (air || !flies(f.kind)) && f.hp > 0f && f.d > .3f && place(s, f).let { q -> val dx = q.first - p.first; val dy = q.second - p.second; val dd = dx * dx + dy * dy; dd <= reach * reach && (t.kind != MORTAR || dd > 1f) } }.maxByOrNull { it.d }
            if (goal != null) { val q = place(s, goal); t.aim = (kotlin.math.atan2(q.second - p.second, q.first - p.first) * 180f / kotlin.math.PI.toFloat()) }
            if (t.wait > 0f || goal == null) { if (t.wait < 0f) t.wait = 0f; continue }
            t.wait = Every[t.kind][t.level - 1]; t.act = 0f; val dmg = Dmg[t.kind][t.level - 1]
            when (t.kind) {
                ARROW -> s.shots += BastionShot(ARROW, t.level, p.first, p.second - .35f, 0f, 0f, goal.id, dmg, .22f)
                FROST -> s.shots += BastionShot(FROST, t.level, p.first, p.second - .45f, 0f, 0f, goal.id, dmg, .30f)
                CANNON, MORTAR -> { val long = if (t.kind == CANNON) .5f else 1.15f; val ahead = m.at(goal.d + pace(goal) * long, goal.side); s.shots += BastionShot(t.kind, t.level, p.first, p.second - .3f, ahead.first, ahead.second, -1, dmg, long) }
                BOLT -> { val hit = ArrayList<BastionFoe>(); var at: BastionFoe = goal; val path = arrayListOf(p.first, p.second - .7f); var power = dmg
                    repeat(2 + t.level) { if (at !in hit) { hit += at; val q = place(s, at); path += q.first; path += q.second - .2f; hurt(s, at, power, BOLT); power *= .78f
                        at = s.foes.filter { it !in hit && it.hp > 0f }.minByOrNull { place(s, it).let { o -> val dx = o.first - q.first; val dy = o.second - q.second; dx * dx + dy * dy } }?.takeIf { place(s, it).let { o -> val dx = o.first - q.first; val dy = o.second - q.second; dx * dx + dy * dy < 1.9f * 1.9f } } ?: at } }
                    s.events += BastionEvent("zap", p.first, p.second, t.level, path) }
            }
            if (t.kind != BOLT) s.events += BastionEvent("fire", p.first, p.second, t.kind)
        }
        // Shots fly.
        for (q in s.shots.toList()) { q.age += dt
            if (q.goal >= 0) { val f = s.foes.firstOrNull { it.id == q.goal }; if (f != null) { val o = place(s, f); q.tx = o.first; q.ty = o.second - .2f } }
            if (q.age < q.long) continue; s.shots -= q
            when (q.kind) {
                ARROW, FROST -> { val f = s.foes.firstOrNull { it.id == q.goal } ?: continue; if (q.kind == FROST) { f.chill = maxOf(f.chill, .32f + q.level * .08f); f.slow = 1.6f }; hurt(s, f, q.dmg, q.kind); s.events += BastionEvent("hit", q.tx, q.ty, q.kind) }
                CANNON, MORTAR -> { val r = if (q.kind == CANNON) .85f else 1.15f + q.level * .06f; for (f in s.foes.toList()) { if (flies(f.kind)) continue; val o = place(s, f); val dx = o.first - q.tx; val dy = o.second - q.ty; val dd = dx * dx + dy * dy; if (dd < r * r) hurt(s, f, q.dmg * (if (dd < r * r * .25f) 1f else .65f), q.kind) }; s.events += BastionEvent("boom", q.tx, q.ty, q.kind) }
            }
        }
        // Creatures walk; whoever reaches the gate takes some of its strength.
        for (f in s.foes.toList()) { if (f.hp <= 0f) continue; f.hurt += dt; if (f.stun > 0f) f.stun -= dt; if (f.slow > 0f) { f.slow -= dt; if (f.slow <= 0f) f.chill = 0f }
            val v = pace(f); f.d += v * dt; f.walk += v * dt * 2.2f + (if (flies(f.kind)) dt * 1.6f else 0f)
            if (f.d >= m.long - .4f) { s.foes -= f; s.hearts = maxOf(0, s.hearts - Bite[f.kind]); val g = m.gate; s.events += BastionEvent("leak", g.first, g.second, Bite[f.kind]); if (s.hearts <= 0) { s.lost = true; s.events += BastionEvent("lost", g.first, g.second); return } } }
    }

    private fun hurt(s: BastionState, f: BastionFoe, d: Float, by: Int) {
        if (f.hp <= 0f) return; val armour = if (by == CANNON || by == MORTAR || by < 0) Armour[f.kind] * .3f else Armour[f.kind]
        f.hp -= d * (1f - armour); f.hurt = 0f
        if (f.hp <= 0f) { s.foes -= f; s.gold += Bounty[f.kind]; s.score += Bounty[f.kind] * 2; val p = place(s, f); s.events += BastionEvent("gone", p.first, p.second, f.kind)
            if (f.kind == SLIME) for (k in intArrayOf(-1, 1)) { val hp = FoeHp[BLOB] * toughness(s); s.foes += BastionFoe(s.ids++, BLOB, (f.d + k * .18f).coerceAtLeast(.1f), hp, hp, side = f.side + k * .12f) } }
    }

    fun won(s: BastionState) = !s.endless && !s.lost && s.wave >= s.waves && s.spawns.isEmpty() && s.foes.isEmpty()
    fun part(s: BastionState) = if (s.endless || s.waves == 0 || s.wave == 0) 0f else ((s.wave - 1) + 1f - s.spawns.size / s.waveSize.toFloat()) / s.waves
    fun stars(s: BastionState) = if (s.hearts >= HEARTS - 1) 3 else if (s.hearts >= 10) 2 else 1
    fun photo(s: BastionState) = s.copy(spawns = s.spawns.toMutableList(), towers = s.towers.map { it.copy() }.toMutableList(), foes = s.foes.map { it.copy() }.toMutableList(), shots = s.shots.map { it.copy() }.toMutableList())
}
