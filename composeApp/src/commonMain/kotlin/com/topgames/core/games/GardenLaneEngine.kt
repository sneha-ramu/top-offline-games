package com.topgames.core.games

import kotlin.math.abs
import kotlin.random.Random
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

@Serializable data class GardenHelper(val kind: Int, val lane: Int, val cell: Int, var hp: Float, var wait: Float, var age: Float = 0f, var act: Float = 9f)
/** [pos] counts cells from our hedge (0) to the far end (8). [held]: how long he still shivers, [back]: how far he is still flying backwards. */
@Serializable data class GardenPest(val id: Int, val kind: Int, val lane: Int, var pos: Float, var hp: Float, val full: Float, var held: Float = 0f, var back: Float = 0f, var hurt: Float = 9f, var bite: Boolean = false, var walk: Float = 0f)
@Serializable data class GardenShot(val kind: Int, var lane: Float, var pos: Float, val goal: Int = -1, val from: Float = 0f, val to: Float = 0f, var age: Float = 0f)
@Serializable data class GardenSun(val id: Int, val lane: Float, val pos: Float, val worth: Int, var age: Float = 0f, val drop: Boolean = true)
@Serializable data class GardenCome(val at: Float, val lane: Int, val kind: Int, val flag: Boolean = false)

@Serializable data class LawnState(
    val level: Int, val endless: Boolean, val seed: Int, var sun: Int, var time: Float = 0f, var wave: Int = 0, var next: Int = 0, var ids: Int = 1, var sky: Float = 4f, var lost: Boolean = false, var score: Int = 0,
    var plan: MutableList<GardenCome> = mutableListOf(), var helpers: MutableList<GardenHelper> = mutableListOf(), var pests: MutableList<GardenPest> = mutableListOf(), var shots: MutableList<GardenShot> = mutableListOf(), var suns: MutableList<GardenSun> = mutableListOf(),
    /** The hedgehogs at the end of each lane: -1 asleep, otherwise how far they have rolled; 99 gone. */
    var hogs: MutableList<Float> = mutableListOf(-1f, -1f, -1f, -1f, -1f), var rest: MutableList<Float> = MutableList(8) { 0f }
) { @Transient val events = ArrayList<GardenEvent>(); @Transient var dice = Random(seed) }
class GardenEvent(val kind: String, val lane: Float, val pos: Float, val n: Int = 0)

object GardenLane {
    const val LANES = 5; const val CELLS = 8
    const val LILY = 0; const val BERRY = 1; const val STUMP = 2; const val MINT = 3; const val BOUNCE = 4; const val CAN = 5; const val HIVE = 6; const val CORN = 7
    const val SNAIL = 0; const val BEETLE = 1; const val GRUB = 2; const val MOLE = 3; const val MOTH = 4; const val BOSS = 5
    val Names = listOf("Lamp lily", "Berry bud", "Old stump", "Cool mint", "Boing cap", "Splash can", "Bee house", "Corn pop"); val Cost = intArrayOf(50, 100, 50, 125, 75, 125, 175, 225); private val Opens = intArrayOf(1, 1, 2, 3, 5, 7, 9, 12)
    val Says = listOf("Makes sun drops.", "Throws berries up its lane.", "Stands in the way and is hard to eat.", "Throws cold leaves that slow them down.", "Bounces a visitor two steps back.", "Splashes everybody close in front of it.", "Its bees fly to any lane.", "Throws popcorn that hits a whole group.")
    private val Hp = floatArrayOf(5f, 6f, 34f, 6f, 9f, 8f, 7f, 7f); private val Every = floatArrayOf(11f, 1.35f, 0f, 1.9f, 5f, 1.5f, 2.6f, 2.9f); val Ready = floatArrayOf(5f, 4f, 9f, 6f, 9f, 6f, 8f, 9f)
    private val PestHp = floatArrayOf(9f, 6f, 15f, 13f, 8f, 95f); private val Pace = floatArrayOf(.20f, .36f, .24f, .30f, .27f, .12f); private val Bite = floatArrayOf(1.1f, 1.0f, 2.2f, 1.5f, 0f, 5f)

    fun opens(kind: Int) = Opens[kind]
 fun owned(s: LawnState) = (0 until 8).filter { s.endless || s.level >= Opens[it] }
 fun hp(kind: Int) = Hp[kind]
    fun new(level: Int, seed: Int, endless: Boolean): LawnState { val s = LawnState(level, endless, seed, if (endless) 200 else 150 + minOf(level, 15) * 5); if (endless) more(s) else plan(s); return s }
    /** The first ten levels bring more each time, after that it rises slowly. */
    private fun load(n: Int) = if (n <= 10) n.toFloat() else 10f + (n - 10) * .45f
    private fun kinds(n: Int): List<Int> = buildList { add(SNAIL); if (n >= 2) { add(BEETLE); add(SNAIL) }; if (n >= 4) add(GRUB); if (n >= 6) add(MOLE); if (n >= 8) add(MOTH); if (n >= 10) { add(GRUB); add(BEETLE) } }
    /** Three waves. Each begins quietly; between them there is time to plant. The lanes are drawn so that nobody is surprised by three in one lane early on. */
    private fun plan(s: LawnState) { val r = Random(s.seed * 17 + s.level); val n = s.level; val f = load(n); val many = minOf(5 + (f * 1.25f).toInt(), 44); val all = kinds(n); var t = 17f; var lane = r.nextInt(5); var done = 0
        for (w in 0..2) { val share = if (w == 2) many - done else (many * (if (w == 0) .22f else .32f)).toInt().coerceAtLeast(1); val gap = maxOf(1.1f, (if (w == 0) 8.5f else if (w == 1) 5.2f else 3.0f) - f * .10f); for (k in 0 until share) { lane = if (n <= 2 && w < 2) (lane + 1 + r.nextInt(2)) % 5 else r.nextInt(5); s.plan += GardenCome(t, lane, if (w == 0 && k < 2) SNAIL else all.random(r), k == 0 && w > 0); t += gap * (.7f + r.nextFloat() * .6f) }; done += share; t += maxOf(6f, 11f - f * .2f) * 1.5f }
        if (n % 10 == 0) s.plan += GardenCome(t - 4f, r.nextInt(5), BOSS) }
    private fun more(s: LawnState) { val w = ++s.wave; val r = Random(s.seed * 131 + w); val all = kinds(1 + w); var t = (s.plan.lastOrNull()?.at ?: 8f) + 9f; val many = minOf(3 + (w * 1.15f).toInt(), 40); val gap = maxOf(.55f, 4.6f - w * .16f); for (k in 0 until many) { s.plan += GardenCome(t, r.nextInt(5), all.random(r), k == 0 && w > 1); t += gap * (.6f + r.nextFloat() * .8f) }; if (w % 8 == 0) s.plan += GardenCome(t, r.nextInt(5), BOSS) }

    fun at(s: LawnState, lane: Int, cell: Int) = s.helpers.firstOrNull { it.lane == lane && it.cell == cell }
    fun can(s: LawnState, kind: Int) = kind in owned(s) && s.sun >= Cost[kind] && s.rest[kind] <= 0f
    fun plant(s: LawnState, kind: Int, lane: Int, cell: Int): Boolean { if (!can(s, kind) || lane !in 0 until LANES || cell !in 0 until CELLS || at(s, lane, cell) != null) return false; s.sun -= Cost[kind]; s.rest[kind] = Ready[kind]; s.helpers += GardenHelper(kind, lane, cell, Hp[kind], if (kind == LILY) 5.5f else .5f); s.events += GardenEvent("plant", lane + 0f, cell + .5f, kind); return true }
    fun dig(s: LawnState, lane: Int, cell: Int): Boolean { val h = at(s, lane, cell) ?: return false; s.helpers -= h; val back = (Cost[h.kind] * .5f * h.hp / Hp[h.kind]).toInt(); s.sun += back; s.events += GardenEvent("dig", lane + 0f, cell + .5f, back); return true }
    fun take(s: LawnState, u: GardenSun) { if (s.suns.remove(u)) { s.sun += u.worth; s.events += GardenEvent("sun", u.lane, u.pos, u.worth) } }
    fun under(p: GardenPest) = p.kind == MOLE && p.pos > 4.4f
    private fun speed(s: LawnState, p: GardenPest) = Pace[p.kind] * (if (p.held > 0f) .45f else 1f)

    fun step(s: LawnState, dt: Float) {
        if (s.lost) return; val r = s.dice; s.time += dt; for (k in 0..7) if (s.rest[k] > 0f) s.rest[k] -= dt
        s.sky -= dt; if (s.sky <= 0f) { s.sky = 8f; s.suns += GardenSun(s.ids++, .2f + r.nextFloat() * 3.6f, 1.5f + r.nextFloat() * 5f, 25) }
        // A drop that nobody picks up comes by itself after a while, so nothing is ever lost.
        for (u in s.suns.toList()) { u.age += dt; if (u.age > 7f) take(s, u) }
        while (s.next < s.plan.size && s.plan[s.next].at <= s.time) { val c = s.plan[s.next++]; val k = if (s.endless) 1f + maxOf(0, s.wave - 4) * .085f + maxOf(0, s.wave - 20) * .10f else 1f + minOf(s.level, 40) * .012f; val hp = PestHp[c.kind] * k; s.pests += GardenPest(s.ids++, c.kind, c.lane, 8.7f + r.nextFloat() * .3f, hp, hp); if (c.flag) s.events += GardenEvent("wave", 2f, 7f, s.wave); if (c.kind == BOSS) s.events += GardenEvent("boss", c.lane + 0f, 8f) }
        if (s.endless && s.next >= s.plan.size - 2 && s.pests.size < 14) { more(s); s.events += GardenEvent("more", 2f, 7f, s.wave) }
        if (s.endless && s.plan.size > 200) { s.plan = s.plan.drop(s.next).toMutableList(); s.next = 0 }
        // The helpers do their work.
        for (h in s.helpers) { h.age += dt; h.act += dt; h.wait -= dt; if (h.wait > 0f) continue; val mid = h.cell + .5f; fun ahead(far: Float, fly: Boolean = true) = s.pests.any { it.lane == h.lane && it.pos > mid - .3f && it.pos < minOf(8.4f, mid + far) && !under(it) && (fly || it.kind != MOTH) }
            when (h.kind) { LILY -> { h.wait = Every[LILY]; h.act = 0f; s.suns += GardenSun(s.ids++, h.lane + (r.nextFloat() - .5f) * .5f, mid + (r.nextFloat() - .2f) * .4f, 25, drop = false); s.events += GardenEvent("glow", h.lane + 0f, mid) }
                BERRY, MINT -> if (ahead(9f)) { h.wait = Every[h.kind]; h.act = 0f; s.shots += GardenShot(h.kind, h.lane + 0f, mid + .25f); s.events += GardenEvent("throw", h.lane + 0f, mid, h.kind) } else h.wait = .12f
                BOUNCE -> { val p = s.pests.firstOrNull { it.lane == h.lane && it.kind != MOTH && it.kind != BOSS && !under(it) && it.pos - mid in -.4f.. .75f }; if (p != null) { h.wait = Every[BOUNCE]; h.act = 0f; p.back = 2.2f; hurt(s, p, 2f); s.events += GardenEvent("boing", h.lane + 0f, mid) } else h.wait = .08f }
                CAN -> if (ahead(2.7f)) { h.wait = Every[CAN]; h.act = 0f; for (p in s.pests.toList()) if (p.lane == h.lane && !under(p) && p.pos - mid in -.3f..2.7f) hurt(s, p, 1.7f); s.events += GardenEvent("splash", h.lane + 0f, mid) } else h.wait = .12f
                HIVE -> { val p = s.pests.filter { !under(it) && it.pos < 8.4f }.minByOrNull { it.pos }; if (p != null) { h.wait = Every[HIVE]; h.act = 0f; s.shots += GardenShot(HIVE, h.lane + 0f, mid, p.id); s.events += GardenEvent("bee", h.lane + 0f, mid) } else h.wait = .2f }
                CORN -> { val p = s.pests.filter { it.lane == h.lane && !under(it) && it.pos in mid + .6f..8.3f }.minByOrNull { it.pos }; if (p != null) { h.wait = Every[CORN]; h.act = 0f; s.shots += GardenShot(CORN, h.lane + 0f, mid, -1, mid, p.pos - (if (p.bite) 0f else speed(s, p) * .9f)); s.events += GardenEvent("throw", h.lane + 0f, mid, CORN) } else h.wait = .15f } } }
        // What flies.
        for (q in s.shots.toList()) { q.age += dt; when (q.kind) {
            BERRY, MINT -> { q.pos += dt * 5.2f; val p = s.pests.filter { it.lane == q.lane.toInt() && !under(it) && abs(it.pos - q.pos) < (if (it.kind == BOSS) .55f else .30f) }.minByOrNull { it.pos }; if (p != null) { s.shots -= q; if (q.kind == MINT) p.held = 3.2f; hurt(s, p, if (q.kind == MINT) .9f else 1f); s.events += GardenEvent("hit", q.lane, q.pos, q.kind) } else if (q.pos > 8.8f) s.shots -= q }
            HIVE -> { val p = s.pests.firstOrNull { it.id == q.goal && !under(it) } ?: s.pests.filter { !under(it) && it.pos < 8.6f }.minByOrNull { abs(it.lane - q.lane) + abs(it.pos - q.pos) }; if (p == null) { if (q.age > 1.2f) s.shots -= q } else { val dl = p.lane - q.lane; val dp = p.pos - q.pos; val d = kotlin.math.sqrt(dl * dl + dp * dp); if (d < .25f) { s.shots -= q; hurt(s, p, 2.4f); s.events += GardenEvent("sting", q.lane, q.pos) } else { q.lane += dl / d * dt * 4.2f; q.pos += dp / d * dt * 4.2f } } }
            CORN -> { q.pos = q.from + (q.to - q.from) * (q.age / .9f).coerceAtMost(1f); if (q.age >= .9f) { s.shots -= q; for (p in s.pests.toList()) if (abs(p.lane - q.lane) < 1.2f && abs(p.pos - q.to) < 1.05f && !under(p)) hurt(s, p, if (abs(p.lane - q.lane) < .5f) 4f else 2f); s.events += GardenEvent("pop", q.lane, q.to) } } } }
        // The visitors walk, nibble, dig and flutter.
        for (p in s.pests.toList()) { if (p.hp <= 0f) continue; p.hurt += dt; if (p.held > 0f) p.held -= dt; if (p.back > 0f) { val d = minOf(p.back, dt * 5.5f); p.back -= d; p.pos = minOf(8.8f, p.pos + d); continue }
            val h = if (p.kind == MOTH || under(p)) null else s.helpers.filter { it.lane == p.lane && it.cell + .5f < p.pos + .1f && p.pos - (it.cell + .5f) < (if (p.kind == BOSS) .80f else .56f) }.maxByOrNull { it.cell }; p.bite = h != null
            if (h != null) { h.hp -= Bite[p.kind] * dt * if (p.held > 0f) .5f else 1f; p.walk += dt * 1.5f; if (h.hp <= 0f) { s.helpers -= h; s.events += GardenEvent("eaten", h.lane + 0f, h.cell + .5f, h.kind) } } else { val was = under(p); p.pos -= speed(s, p) * dt; p.walk += speed(s, p) * dt * 4.4f; if (was && !under(p)) s.events += GardenEvent("dug", p.lane + 0f, p.pos) }
            if (p.pos < -.15f && s.hogs[p.lane] < 0f) { s.hogs[p.lane] = -.1f + .1f; s.events += GardenEvent("hog", p.lane + 0f, 0f) } else if (p.pos < -.75f) { s.lost = true; s.events += GardenEvent("lost", p.lane + 0f, 0f); return } }
        for (l in 0 until LANES) if (s.hogs[l] in 0f..98f) { val old = s.hogs[l]; s.hogs[l] = old + dt * 5.5f; for (p in s.pests.toList()) if (p.lane == l && p.pos < s.hogs[l] + .35f) hurt(s, p, if (p.kind == BOSS) 2.2f else 99f); if (s.hogs[l] > 9.4f) s.hogs[l] = 99f }
    }
    private fun hurt(s: LawnState, p: GardenPest, d: Float) { if (p.hp <= 0f) return; p.hp -= d; p.hurt = 0f; if (p.hp <= 0f) { s.pests -= p; s.score += if (p.kind == BOSS) 100 else 5 + p.kind * 2; s.events += GardenEvent("gone", p.lane + 0f, p.pos, p.kind) } }
    fun won(s: LawnState) = !s.endless && !s.lost && s.next >= s.plan.size && s.pests.isEmpty()
    fun part(s: LawnState) = if (s.plan.isEmpty()) 0f else ((s.next - s.pests.size * .6f) / s.plan.size).coerceIn(0f, 1f)
    fun stars(s: LawnState) = s.hogs.count { it < 0f }.let { if (it == 5) 3 else if (it >= 3) 2 else 1 }
    fun photo(s: LawnState) = s.copy(plan = s.plan.toMutableList(), helpers = s.helpers.map { it.copy() }.toMutableList(), pests = s.pests.map { it.copy() }.toMutableList(), shots = s.shots.map { it.copy() }.toMutableList(), suns = s.suns.map { it.copy() }.toMutableList(), hogs = s.hogs.toMutableList(), rest = s.rest.toMutableList())
}
