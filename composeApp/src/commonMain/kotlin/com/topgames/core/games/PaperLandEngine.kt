package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Paper Land: every player is a little paper block on a sheet of squares. On your own land you are safe; step off and
 * you leave a trail behind you. Come home and everything the trail closes in becomes yours. Run over someone's trail to
 * knock them out; touch your own trail, or have yours cut, and you are out. Win the round by claiming the level's share
 * of the sheet, or by holding the most land when the time is up.
 * The round itself is short, so a save keeps the level and, in Endless, the sheets already won.
 */
@Serializable data class PaperLandState(val level: Int = 1, val endless: Boolean = false, val seed: Int = 1, val sheets: Int = 0, val tries: Int = 0) {
    val isUsable get() = level >= 1 && sheets >= 0 && tries >= 0
}

enum class PaperEvent { CLAIM, KNOCK, OUT, BACK, TURN, WALL, TIME }
class PaperHappening(val event: PaperEvent, val who: Int, val x: Int, val y: Int, val count: Int = 0, val by: Int = 0)

class PaperMover(val id: Int, var x: Int, var y: Int) {
    var px = x; var py = y
    var dir = 0; var want = -1; var next = -1
    var progress = 0f; var speed = 6f
    var alive = true; var away = 0f
    val trail = ArrayList<Int>()
    val plan = ArrayDeque<Int>()
    var knocks = 0; var bump = 0f; var claimed = 0f
}

object PaperLand {
    const val W = 20; const val H = 26; const val HZ = 60; const val ROUND = 100f
    val DX = intArrayOf(1, 0, -1, 0); val DY = intArrayOf(0, 1, 0, -1)

    fun new(level: Int, endless: Boolean, seed: Int) = PaperLandState(level, endless, if (endless) seed else level * 977 + 3)
    /** How hard a round is: for levels it is the level, in Endless it grows with every sheet. */
    fun strength(s: PaperLandState) = if (s.endless) 4 + s.sheets * 2 else s.level
    fun rivals(n: Int) = when { n <= 2 -> 1; n <= 6 -> 2; else -> 3 }
    fun goal(n: Int) = min(60, 16 + n * 2)
    fun aggression(n: Int) = min(.65f, .06f + n * .035f)
    fun rivalSpeed(n: Int) = min(6.2f, 4.6f + n * .08f)
    fun stars(won: Boolean, reached: Boolean, time: Float) = if (!won) 0 else if (reached && time < ROUND * .55f) 3 else if (reached) 2 else 1
}

class PaperRun(val strength: Int, seed: Int) {
    val w = PaperLand.W; val h = PaperLand.H
    val own = IntArray(w * h); val trail = IntArray(w * h)
    /** When a square became its owner's, for the pop-up as land is claimed. */
    val claimAt = FloatArray(w * h) { -9f }
    val movers = ArrayList<PaperMover>()
    val rng = Random(seed)
    val goal = PaperLand.goal(strength)
    var clock = 0f; private set
    var over = false; private set
    var won = false; private set
    var reached = false; private set
    val events = ArrayList<PaperHappening>()
    val player get() = movers[0]

    init {
        spawn(PaperMover(1, w / 2, h - 7).also { it.dir = 3; it.speed = 6.2f })
        repeat(PaperLand.rivals(strength)) { i -> val m = PaperMover(2 + i, 0, 0); m.speed = PaperLand.rivalSpeed(strength); place(m); spawn(m) }
    }

    fun cell(x: Int, y: Int) = y * w + x
    fun inside(x: Int, y: Int) = x in 0 until w && y in 0 until h
    fun count(id: Int) = own.count { it == id }
    fun share(id: Int) = count(id) * 100f / (w * h)

    /** A rival's home: as far from everyone else as can be found. */
    private fun place(m: PaperMover) {
        var best = -1; var bx = 3; var by = 3
        repeat(60) { val x = 3 + rng.nextInt(w - 6); val y = 3 + rng.nextInt(h - 6); var ok = true
            for (dy in -2..2) for (dx in -2..2) if (own[cell(x + dx, y + dy)] != 0 || trail[cell(x + dx, y + dy)] != 0) ok = false
            if (!ok) return@repeat
            val far = movers.filter { it.alive && it !== m }.minOfOrNull { abs(it.x - x) + abs(it.y - y) } ?: 99
            if (far > best) { best = far; bx = x; by = y } }
        m.x = bx; m.y = by; m.px = bx; m.py = by; m.dir = rng.nextInt(4)
    }

    private fun spawn(m: PaperMover) {
        if (m !in movers) movers += m
        for (dy in -1..1) for (dx in -1..1) { val x = m.x + dx; val y = m.y + dy; if (inside(x, y)) { own[cell(x, y)] = m.id; claimAt[cell(x, y)] = if (clock <= 0f) -9f else clock + (abs(dx) + abs(dy)) * .05f } }
        m.alive = true; m.trail.clear(); m.plan.clear(); m.progress = 0f; m.px = m.x; m.py = m.y; m.want = -1; m.next = -1
    }

    /** The player asks to turn. Turning straight back while out on the paper would run over your own trail, so that is not a move. */
    fun steer(d: Int) {
        val m = player; if (!m.alive || over) return
        val base = if (m.want >= 0) m.want else m.dir
        if (d == base) return
        if ((d + 2) % 4 == base && m.trail.isNotEmpty()) return
        if (m.want < 0) m.want = d else m.next = d
        events += PaperHappening(PaperEvent.TURN, 1, m.x, m.y)
    }

    fun step(dt: Float) {
        if (over) return
        clock += dt
        for (m in movers) { m.bump = max(0f, m.bump - dt); m.claimed = max(0f, m.claimed - dt)
            if (!m.alive) { if (m.id != 1) { m.away -= dt; if (m.away <= 0f) { place(m); spawn(m); events += PaperHappening(PaperEvent.BACK, m.id, m.x, m.y) } }; continue }
            m.progress += m.speed * dt
            while (m.progress >= 1f && m.alive && !over) { m.progress -= 1f; advance(m) } }
        val mine = share(1)
        if (!over && mine >= goal) { reached = true; won = true; over = true }
        if (!over && clock >= PaperLand.ROUND) { over = true; val top = movers.drop(1).maxOfOrNull { count(it.id) } ?: 0; won = count(1) > top; events += PaperHappening(PaperEvent.TIME, 1, player.x, player.y) }
    }

    private fun advance(m: PaperMover) {
        if (m.id != 1) think(m)
        if (m.want >= 0) { if ((m.want + 2) % 4 != m.dir || m.trail.isEmpty()) m.dir = m.want; m.want = m.next; m.next = -1 }
        var nx = m.x + PaperLand.DX[m.dir]; var ny = m.y + PaperLand.DY[m.dir]
        if (!inside(nx, ny)) {
            // The edge of the sheet turns you along it, never back over your trail.
            val side = listOf((m.dir + 1) % 4, (m.dir + 3) % 4).sortedBy { d -> val tx = m.x + PaperLand.DX[d]; val ty = m.y + PaperLand.DY[d]; if (!inside(tx, ty)) 9 else if (trail[cell(tx, ty)] == m.id) 5 else rng.nextInt(2) }
            m.dir = side.first(); nx = m.x + PaperLand.DX[m.dir]; ny = m.y + PaperLand.DY[m.dir]; m.bump = .25f
            if (m.id == 1) events += PaperHappening(PaperEvent.WALL, 1, m.x, m.y)
            if (!inside(nx, ny)) return
        }
        m.px = m.x; m.py = m.y; m.x = nx; m.y = ny
        val c = cell(nx, ny)
        // Heads that meet: whoever is out on the paper is out; if both are, both go.
        for (o in movers) if (o !== m && o.alive && o.x == nx && o.y == ny) {
            val mSafe = own[c] == m.id && m.trail.isEmpty(); val oSafe = own[c] == o.id && o.trail.isEmpty()
            if (!oSafe) knock(o, m); if (!mSafe) { knock(m, o); return }
        }
        val t = trail[c]
        if (t != 0) { if (t == m.id) { knock(m, m); return }; movers.firstOrNull { it.id == t && it.alive }?.let { knock(it, m) } }
        if (own[c] == m.id) { if (m.trail.isNotEmpty()) claim(m) }
        else { trail[c] = m.id; m.trail += c }
    }

    private fun knock(v: PaperMover, by: PaperMover) {
        if (!v.alive) return
        v.alive = false; for (c in v.trail) if (trail[c] == v.id) trail[c] = 0; v.trail.clear()
        for (i in own.indices) if (own[i] == v.id) own[i] = 0
        v.away = 3.2f; if (by !== v) by.knocks++
        events += PaperHappening(if (v.id == 1) PaperEvent.OUT else PaperEvent.KNOCK, v.id, v.x, v.y, by = by.id)
        if (v.id == 1) { over = true; won = false }
    }

    /** The trail and everything it closes in become the mover's. */
    private fun claim(m: PaperMover) {
        for (c in m.trail) { own[c] = m.id; trail[c] = 0; claimAt[c] = clock }
        m.trail.clear()
        // Flood from the edges over every square that is not the mover's: whatever the flood cannot reach is closed in.
        val seen = BooleanArray(w * h); val q = IntArray(w * h); var head = 0; var tail = 0
        fun push(i: Int) { if (!seen[i] && own[i] != m.id) { seen[i] = true; q[tail++] = i } }
        for (x in 0 until w) { push(cell(x, 0)); push(cell(x, h - 1)) }; for (y in 0 until h) { push(cell(0, y)); push(cell(w - 1, y)) }
        while (head < tail) { val i = q[head++]; val x = i % w; val y = i / w; if (x > 0) push(i - 1); if (x < w - 1) push(i + 1); if (y > 0) push(i - w); if (y < h - 1) push(i + w) }
        var got = 0; val lost = HashSet<Int>()
        for (i in own.indices) if (!seen[i] && own[i] != m.id) { if (own[i] != 0) lost += own[i]; own[i] = m.id; claimAt[i] = clock + (abs(i % w - m.x) + abs(i / w - m.y)) * .018f; got++ }
        val total = got + 1
        m.claimed = .6f
        events += PaperHappening(PaperEvent.CLAIM, m.id, m.x, m.y, count = total)
        // Someone whose land is all gone is out too.
        for (id in lost) movers.firstOrNull { it.id == id && it.alive && count(id) == 0 }?.let { knock(it, m) }
        // A head closed in by someone else's land is fine: it can still walk out.
    }

    // ---------------- The computer players ----------------

    private fun think(m: PaperMover) {
        val c = cell(m.x, m.y); val home = own[c] == m.id
        val p = player
        // Danger: someone is close to my trail, go home now.
        if (m.trail.isNotEmpty()) {
            val threat = movers.any { o -> o !== m && o.alive && m.trail.any { t -> abs(t % w - o.x) + abs(t / w - o.y) <= 3 } }
            val tooLong = m.trail.size > 10 + strength
            if ((threat || tooLong) && !m.plan.isEmpty() && m.plan.size > 0 && !goingHome(m)) { m.plan.clear() }
            if (threat || tooLong) { if (m.plan.isEmpty()) pathTo(m) { i -> own[i] == m.id }; flagHome(m) }
        }
        // A chance to cut someone's trail.
        if (m.plan.isEmpty() || !goingHome(m)) {
            val near = p.trail.takeIf { p.alive && it.isNotEmpty() }?.minByOrNull { abs(it % w - m.x) + abs(it / w - m.y) }
            if (near != null && abs(near % w - m.x) + abs(near / w - m.y) <= 5 && rng.nextFloat() < PaperLand.aggression(strength) * .35f) { m.plan.clear(); pathTo(m) { it == near } }
        }
        if (m.plan.isEmpty()) {
            if (home && m.trail.isEmpty()) outing(m) else pathTo(m) { i -> own[i] == m.id }.also { flagHome(m) }
        }
        // Never walk onto my own trail or off the sheet.
        var d = m.plan.firstOrNull() ?: m.dir
        if (!safe(m, d)) { m.plan.clear(); d = (0..3).filter { safe(m, it) && (it + 2) % 4 != m.dir }.minByOrNull { k -> if (k == m.dir) 0 else 1 + rng.nextInt(2) } ?: m.dir }
        else m.plan.removeFirst()
        m.want = d
    }

    private val homeFlag = HashSet<Int>()
    private fun flagHome(m: PaperMover) { homeFlag += m.id }
    private fun goingHome(m: PaperMover) = m.id in homeFlag && m.plan.isNotEmpty()

    private fun safe(m: PaperMover, d: Int): Boolean { if ((d + 2) % 4 == m.dir && m.trail.isNotEmpty()) return false; val x = m.x + PaperLand.DX[d]; val y = m.y + PaperLand.DY[d]; return inside(x, y) && trail[cell(x, y)] != m.id }

    /** A loop out into the paper: out, across, and the way home is found when the plan runs out. */
    private fun outing(m: PaperMover) {
        homeFlag -= m.id
        val reach = 3 + rng.nextInt(3 + min(5, strength / 2)); val across = 2 + rng.nextInt(3 + min(4, strength / 3))
        val d1 = (0..3).shuffled(rng).maxByOrNull { d -> var k = 0; var x = m.x; var y = m.y; while (k < 12) { x += PaperLand.DX[d]; y += PaperLand.DY[d]; if (!inside(x, y)) break; k++ }; k + rng.nextInt(3) } ?: 0
        val d2 = if (rng.nextBoolean()) (d1 + 1) % 4 else (d1 + 3) % 4
        repeat(reach) { m.plan += d1 }; repeat(across) { m.plan += d2 }
    }

    /** Fills the plan with the shortest way to a square that [goal] picks, never over the mover's own trail. */
    private fun pathTo(m: PaperMover, goal: (Int) -> Boolean) {
        homeFlag -= m.id
        val from = IntArray(w * h) { -1 }; val q = IntArray(w * h); var head = 0; var tail = 0; val start = cell(m.x, m.y)
        from[start] = start; q[tail++] = start; var found = -1
        while (head < tail) { val i = q[head++]; if (i != start && goal(i)) { found = i; break }
            val x = i % w; val y = i / w
            for (d in 0..3) { if (i == start && (d + 2) % 4 == m.dir && m.trail.isNotEmpty()) continue
                val nx = x + PaperLand.DX[d]; val ny = y + PaperLand.DY[d]; if (!inside(nx, ny)) continue; val j = cell(nx, ny); if (from[j] >= 0 || trail[j] == m.id) continue; from[j] = i; q[tail++] = j } }
        if (found < 0) return
        val dirs = ArrayList<Int>(); var i = found
        while (i != start) { val p = from[i]; val dx = i % w - p % w; val dy = i / w - p / w; dirs += when { dx == 1 -> 0; dy == 1 -> 1; dx == -1 -> 2; else -> 3 }; i = p }
        m.plan.clear(); for (d in dirs.asReversed()) m.plan += d
    }
}
