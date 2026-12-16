package com.topgames.core.games

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** Somebody who stays at the hotel. [act] is one of the numbers in [PocketHotel]. */
@Serializable data class HotelGuest(val id: Int, val who: Int, var x: Float, var y: Float, var act: Int = 0, var room: Int = -1, var seat: Int = -1, var timer: Float = 0f, var mood: Float = 1f, var path: MutableList<Float> = mutableListOf(), var left: Boolean = false, var back: Boolean = true, var walk: Float = 0f, var moving: Boolean = false, var served: Int = 0)
/** [job] 0 the player's manager, 1 at the desk, 2 cleans, 3 brings coffee and towels. */
@Serializable data class HotelWorker(val job: Int, var x: Float, var y: Float, var path: MutableList<Float> = mutableListOf(), var left: Boolean = false, var back: Boolean = false, var walk: Float = 0f, var moving: Boolean = false, var held: Int = 0, var count: Int = 0, var timer: Float = 0f, var aim: Int = -1)
/** [mess] 0 clean, 1 in use, 2 to be cleaned. */
@Serializable data class HotelRoom(var open: Boolean = false, var mess: Int = 0, var stars: Int = 1, var part: Float = 0f, var tip: Int = 0)
/** A place on the floor where money opens something new. [what] like "room3", "desk", "cafe", "pool", "cleaner", "waiter", "star2". */
@Serializable data class HotelPad(val what: String, val price: Int, var paid: Int = 0)
data class HotelEvent(val kind: String, val x: Float, val y: Float, val n: Int = 0)

/** The whole hotel. It changes in place sixty times a second; [PocketHotel.copy] makes a still copy for saving. */
@Serializable data class HotelState(
    val level: Int, val endless: Boolean, val seed: Int, var theme: Int, var coins: Int, val rooms: List<HotelRoom>, var guests: MutableList<HotelGuest> = mutableListOf(), var workers: MutableList<HotelWorker> = mutableListOf(),
    var pads: MutableList<HotelPad> = mutableListOf(), var plan: MutableList<String> = mutableListOf(), var cafe: Boolean = false, var pool: Boolean = false, var desk: Float = 0f, var next: Float = 1f, var ids: Int = 1,
    var happy: Int = 0, var earned: Int = 0, var moodSum: Float = 0f, var hotel: Int = 1, val wantGuests: Int = 0, val wantOpen: Int = 0, var opened: Int = 0, var rolls: Int = 0
) { @Transient val events = ArrayList<HotelEvent>() }

/** Rules of a small hotel seen from above: 13 by 13 tiles, six rooms along the two back walls, a desk, a café corner and a pool. Nobody is ever sent away. */
object PocketHotel {
    const val W = 13; const val H = 13; private const val GW = 26; private const val GH = 31
    const val QUEUE = 0; const val WAIT = 1; const val TO_ROOM = 2; const val SLEEP = 3; const val TO_SEAT = 4; const val THIRSTY = 5; const val DRINK = 6; const val TO_POOL = 7; const val TOWEL = 8; const val SWIM = 9; const val LEAVE = 10
    const val COFFEE = 1; const val TOWELS = 2
    val Seats = listOf(0.75f to 2.75f, 2.25f to 3.25f, 3.25f to 1.75f); val Beds = listOf(8.75f to 7.25f, 8.75f to 8.75f, 8.75f to 10.25f)
    const val DESK_X = 6.75f; const val DOOR_X = 7f
    /** Corner of a room. Rooms 0 to 2 stand on the right back wall, 3 to 5 on the left one. */
    fun corner(r: Int) = if (r < 3) 4f + 3 * r to 0f else 0f to 4f + 3 * (r - 3)
    fun middle(r: Int) = corner(r).let { (x, y) -> if (r < 3) x + 2.45f to y + 2.25f else x + 2.3f to y + 2.45f }
    fun roomAt(x: Float, y: Float): Int = (0..5).firstOrNull { r -> val (a, b) = corner(r); x > a && x < a + 3 && y > b && y < b + 3 } ?: -1

    // ---------- a new hotel ----------
    private val Steps = listOf("room", "desk", "room", "cafe", "cleaner", "room", "pool", "waiter", "room", "cleaner")
    fun new(level: Int, seed: Int, endless: Boolean): HotelState {
        val n = level.coerceAtLeast(1); val rnd = Random(seed * 31 + n)
        // Where to begin and what to open: later hotels already have more of the basics.
        val begin = if (endless) 1 else minOf(3, 1 + n / 3); val rooms = List(6) { HotelRoom() }; val order = if (n % 2 == 1) listOf(0, 3, 1, 4, 2, 5) else listOf(3, 0, 4, 1, 5, 2); for (k in 0 until begin) rooms[order[k]].open = true
        val s = HotelState(n, endless, seed, (n - 1) % 6, 0, rooms, wantGuests = if (endless) 0 else minOf(30, 3 + n * 2), wantOpen = 0)
        val closed = order.drop(begin).toMutableList(); val plan = ArrayList<String>()
        if (n >= 4 && !endless) { s.workers += HotelWorker(1, DESK_X, 5.4f) } else if (n == 3 && !endless) plan += "desk"
        var steps = Steps.toList().filter { !(n >= 3 && !endless && it == "desk") }; if (n >= 3 && !endless) { val c = listOf("cafe", "pool")[rnd.nextInt(2)]; steps = listOf("room", c, "cleaner", "room", if (c == "cafe") "pool" else "cafe", "waiter", "room", "cleaner") }
        for (k in steps) if (k == "room") { if (closed.isNotEmpty()) plan += "room${closed.removeAt(0)}" } else plan += k
        val many = if (endless) plan.size else when (n) { 1 -> 2; 2 -> 4; else -> minOf(plan.size, 3 + n / 3) }
        s.plan = plan.take(many).toMutableList(); s.coins = if (n == 1) 0 else 10 + minOf(60, n * 4)
        return s.copy(wantOpen = if (endless) 0 else many).also { it.workers.add(0, HotelWorker(0, 6.0f, 8.0f)); refill(it) }
    }
    /** The next hotel of the endless game: everything new, a little grander. */
    private fun moveOn(s: HotelState) { val f = new(1, s.seed + s.hotel, true); s.hotel++; s.theme = (s.hotel - 1) % 6; s.rooms.forEachIndexed { k, r -> val o = f.rooms[k]; r.open = o.open; r.mess = 0; r.stars = 1; r.part = 0f; r.tip = 0 }; s.guests.clear(); s.workers = f.workers; s.pads.clear(); s.plan = f.plan; s.cafe = false; s.pool = false; s.desk = 0f; refill(s); s.events += HotelEvent("hotel", 6.5f, 6.5f, s.hotel) }

    fun copy(s: HotelState) = s.copy(rooms = s.rooms.map { it.copy() }, guests = s.guests.map { it.copy(path = it.path.toMutableList()) }.toMutableList(), workers = s.workers.map { it.copy(path = it.path.toMutableList()) }.toMutableList(), pads = s.pads.map { it.copy() }.toMutableList(), plan = s.plan.toMutableList())

    /** Grander hotels cost and pay more. */
    private fun rate(s: HotelState) = 1f + (s.hotel - 1) * .35f
    fun price(s: HotelState, what: String): Int { val base = when { what.startsWith("star") -> 60 + 45 * s.rooms[what.last().digitToInt()].stars * s.rooms[what.last().digitToInt()].stars; what.startsWith("room") -> 22 + 16 * s.opened; what == "desk" -> 40 + 6 * s.opened; what == "cafe" -> 50 + 8 * s.opened; what == "pool" -> 70 + 10 * s.opened; what == "next" -> 900; else -> 55 + 9 * s.opened }
        val easy = if (s.endless) 1f else if (s.level <= 2) .8f else 1f + minOf(s.level, 30) * .012f; return (base * rate(s) * easy).toInt() / 5 * 5 }
    fun padAt(what: String): Pair<Float, Float> = when { what.startsWith("room") -> what.last().digitToInt().let { r -> val (x, y) = corner(r); if (r < 3) x + 1.5f to 4.0f else 4.0f to y + 1.5f }; what.startsWith("star") -> middle(what.last().digitToInt()).let { (x, y) -> x to y }; what == "desk" -> 9.0f to 5.6f; what == "cafe" -> 4.6f to 2.9f + .9f; what == "pool" -> 8.4f to 7.4f; what == "cleaner" -> 4.8f to 7.4f; what == "waiter" -> 4.8f to 9.4f; else -> 8.9f to 12.2f }
    /** One or two offers lie open at a time, so there is always a clear next step. */
    private fun refill(s: HotelState) {
        if (s.endless && s.plan.isEmpty() && s.pads.isEmpty()) { val shut = s.rooms.indices.firstOrNull { !s.rooms[it].open }; val r = s.rooms.indices.filter { s.rooms[it].stars < 4 }.minByOrNull { s.rooms[it].stars * 10 + it }; s.plan += if (shut != null) "room$shut" else if (r != null) "star$r" else "next" }
        val most = if (s.level <= 2 && !s.endless) 1 else 2
        while (s.pads.size < most && s.plan.isNotEmpty()) { val w = s.plan.removeAt(0); s.pads += HotelPad(w, price(s, w)) }
    }
    fun done(s: HotelState) = !s.endless && s.opened >= s.wantOpen && s.happy >= s.wantGuests
    fun stars(s: HotelState) = if (s.happy == 0 || s.moodSum / s.happy > .62f) 3 else 2

    // ---------- where one can walk ----------
    /** Half-tile squares that are taken, and walls between squares. Worked out again when something opens. */
    class Floor(val taken: BooleanArray, val wallX: BooleanArray, val wallY: BooleanArray)
    fun floor(s: HotelState): Floor {
        val t = BooleanArray(GW * GH); val wx = BooleanArray((GW + 1) * GH); val wy = BooleanArray(GW * (GH + 1))
        fun fill(x0: Float, y0: Float, x1: Float, y1: Float) { for (y in (y0 * 2).toInt() until (y1 * 2).toInt()) for (x in (x0 * 2).toInt() until (x1 * 2).toInt()) t[y * GW + x] = true }
        fun alongY(x: Float, y0: Float, y1: Float) { for (y in (y0 * 2).toInt() until (y1 * 2).toInt()) wx[y * (GW + 1) + (x * 2).toInt()] = true }
        fun alongX(y: Float, x0: Float, x1: Float) { for (x in (x0 * 2).toInt() until (x1 * 2).toInt()) wy[(y * 2).toInt() * GW + x] = true }
        for (r in 0..5) { val (x, y) = corner(r); if (!s.rooms[r].open) { fill(x, y, x + 3, y + 3); continue }
            if (r < 3) { alongY(x, 0f, 3f); alongY(x + 3, 0f, 3f); alongX(3f, x, x + 1); alongX(3f, x + 2, x + 3); fill(x + .5f, 0f, x + 2f, 2f) } else { alongX(y, 0f, 3f); alongX(y + 3, 0f, 3f); alongY(3f, y, y + 1); alongY(3f, y + 2, y + 3); fill(0f, y + .5f, 2f, y + 2f) } }
        if (s.cafe) { fill(.5f, 0f, 2.5f, 1f); for ((x, y) in Seats) fill(x + .25f, y - .25f, x + .75f, y + .25f) } else fill(0f, 0f, 4f, 4f)
        if (s.pool) { fill(9.5f, 6.5f, 12.5f, 11.5f); fill(10.5f, 5f, 11.5f, 5.5f) } else fill(9f, 6.5f, 13f, 11.5f)
        fill(5.5f, 6f, 8f, 6.5f); fill(10.5f, 12f, 12.5f, 12.5f); fill(5f, 12.5f, 5.5f, 13f); fill(8.5f, 12.5f, 9f, 13f); alongX(13f, 0f, 6f); alongX(13f, 8f, 13f); fill(0f, 13f, 5f, 15.5f); fill(9f, 13f, 13f, 15.5f)
        return Floor(t, wx, wy)
    }
    private fun cell(x: Float, y: Float) = (y * 2).toInt().coerceIn(0, GH - 1) * GW + (x * 2).toInt().coerceIn(0, GW - 1)
    private fun open(f: Floor, c: Int, dx: Int, dy: Int): Boolean { val x = c % GW; val y = c / GW; val nx = x + dx; val ny = y + dy; if (nx !in 0 until GW || ny !in 0 until GH) return false
        if (dx != 0 && dy != 0) return open(f, c, dx, 0) && open(f, c, 0, dy) && open(f, c + dx, 0, dy) && open(f, c + dy * GW, dx, 0)
        if (f.taken[ny * GW + nx]) return false; return if (dx != 0) !f.wallX[y * (GW + 1) + maxOf(x, nx)] else !f.wallY[maxOf(y, ny) * GW + x] }
    /** The shortest way as a list of x and y, ending exactly at the target if that can be reached, else as near as possible. */
    fun way(f: Floor, x: Float, y: Float, tx: Float, ty: Float): MutableList<Float> {
        val from = cell(x, y); val to = cell(tx, ty); val came = IntArray(GW * GH) { -1 }; val q = IntArray(GW * GH); var head = 0; var tail = 0; q[tail++] = from; came[from] = from; var best = from; var bestD = Float.MAX_VALUE
        while (head < tail) { val c = q[head++]; val d = hypot(c % GW * .5f + .25f - tx, c / GW * .5f + .25f - ty); if (d < bestD) { bestD = d; best = c }; if (c == to) break
            for (k in 0..7) { val dx = intArrayOf(1, -1, 0, 0, 1, 1, -1, -1)[k]; val dy = intArrayOf(0, 0, 1, -1, 1, -1, 1, -1)[k]; if (!open(f, c, dx, dy)) continue; val n = c + dy * GW + dx; if (came[n] < 0) { came[n] = c; q[tail++] = n } } }
        val cells = ArrayList<Int>(); var c = if (came[to] >= 0) to else best; while (c != from) { cells.add(0, c); c = came[c] }
        // Leave out corners that are not needed.
        val out = mutableListOf<Float>(); var at = from; var k = 0
        while (k < cells.size) { var j = k; while (j + 1 < cells.size && clear(f, at, cells[j + 1])) j++; out += cells[j] % GW * .5f + .25f; out += cells[j] / GW * .5f + .25f; at = cells[j]; k = j + 1 }
        if (came[to] >= 0) { if (out.size >= 2) { out[out.size - 2] = tx; out[out.size - 1] = ty } else { out += tx; out += ty } }
        return out
    }
    private fun clear(f: Floor, a: Int, b: Int): Boolean { var c = a; var n = 0; while (c != b && n++ < 60) { val dx = b % GW - c % GW; val dy = b / GW - c / GW; if (dx != 0 && dy != 0 && abs(dx) != abs(dy)) { val sx = if (abs(dx) > abs(dy)) (if (dx > 0) 1 else -1) else 0; val sy = if (abs(dy) > abs(dx)) (if (dy > 0) 1 else -1) else 0; if (!open(f, c, sx, sy)) return false; c += sy * GW + sx; continue }; val sx = dx.coerceIn(-1, 1); val sy = dy.coerceIn(-1, 1); if (!open(f, c, sx, sy)) return false; c += sy * GW + sx }; return c == b }

    // ---------- the player ----------
    fun boss(s: HotelState) = s.workers.first { it.job == 0 }
    fun send(s: HotelState, f: Floor, x: Float, y: Float) { val m = boss(s); m.path = way(f, m.x, m.y, x.coerceIn(.2f, 12.8f), y.coerceIn(.2f, 14.6f)) }
    /** Walks straight in a direction for one step, sliding along walls. */
    fun push(s: HotelState, f: Floor, dx: Float, dy: Float, dt: Float) { val m = boss(s); m.path.clear(); val l = hypot(dx, dy); if (l < .01f) return; val v = SPEED * dt * minOf(1f, l) / l
        fun free(x: Float, y: Float): Boolean { if (x < .2f || y < .2f || x > 12.8f || y > 14.8f) return false; val a = cell(m.x, m.y); val b = cell(x, y); if (a == b) return true; return open(f, a, b % GW - a % GW, b / GW - a / GW) }
        fun edge(v: Float) = if (v > 0) .20f else -.20f
        val nx = m.x + dx * v; val ny = m.y + dy * v; var go = false; if (abs(dx) > .02f && free(nx + edge(dx), m.y)) { m.x = nx; go = true }; if (abs(dy) > .02f && free(m.x, ny + edge(dy))) { m.y = ny; go = true }
        face(m, dx, dy); m.moving = go; if (go) m.walk += dt * 2.3f }
    private fun face(m: HotelWorker, dx: Float, dy: Float) { if (abs(dx - dy) > .15f * (abs(dx) + abs(dy))) m.left = dx - dy < 0; if (abs(dx + dy) > .15f * (abs(dx) + abs(dy))) m.back = dx + dy < 0 }

    private const val SPEED = 3.7f
    private fun stroll(m: HotelWorker, v: Float, dt: Float) { if (m.path.size < 2) { return }; var left = v * dt; m.moving = true; m.walk += dt * v * .62f; while (left > 0 && m.path.size >= 2) { val dx = m.path[0] - m.x; val dy = m.path[1] - m.y; val d = hypot(dx, dy); if (d > .02f) face(m, dx, dy); if (d <= left) { m.x = m.path[0]; m.y = m.path[1]; m.path.removeAt(0); m.path.removeAt(0); left -= d } else { m.x += dx / d * left; m.y += dy / d * left; left = 0f } }; if (m.path.isEmpty()) m.moving = false }
    private fun stroll(g: HotelGuest, v: Float, dt: Float): Boolean { if (g.path.size < 2) { g.moving = false; return true }; var left = v * dt; g.moving = true; g.walk += dt * v * .66f; while (left > 0 && g.path.size >= 2) { val dx = g.path[0] - g.x; val dy = g.path[1] - g.y; val d = hypot(dx, dy); if (d > .02f) { if (abs(dx - dy) > .1f * d) g.left = dx - dy < 0; if (abs(dx + dy) > .1f * d) g.back = dx + dy < 0 }; if (d <= left) { g.x = g.path[0]; g.y = g.path[1]; g.path.removeAt(0); g.path.removeAt(0); left -= d } else { g.x += dx / d * left; g.y += dy / d * left; left = 0f } }; if (g.path.isEmpty()) { g.moving = false; return true }; return false }

    private fun pay(s: HotelState, n: Int, x: Float, y: Float) { val k = (n * rate(s)).toInt().coerceAtLeast(1); s.coins += k; s.earned += k; s.events += HotelEvent("coins", x, y, k) }
    private fun roll(s: HotelState): Random { s.rolls++; return Random(s.seed * 7919 + s.rolls * 104729) }
    private fun near(m: HotelWorker, x: Float, y: Float, r: Float) = abs(m.x - x) < r && abs(m.y - y) < r
    fun atDesk(m: HotelWorker) = m.x > 5.3f && m.x < 8.2f && m.y > 4.75f && m.y < 6.05f

    // ---------- one step of time ----------
    /** Returns true when the floor has changed, so that ways must be worked out with a new [floor]. */
    fun step(s: HotelState, f: Floor, dt: Float, pushed: Boolean = false): Boolean {
        var changed = false; val boss = boss(s); boss.moving = pushed && boss.moving; stroll(boss, SPEED, dt)
        // New guests come while there is room in the queue.
        val line = s.guests.filter { it.act == QUEUE || it.act == WAIT }; s.next -= dt
        if (s.next <= 0f && line.size < 3) { val r = roll(s); s.guests += HotelGuest(s.ids++, r.nextInt(10), DOOR_X - .4f + r.nextFloat() * .8f, 15.2f); s.next = (if (s.level == 1 && !s.endless) 5f else 4f) + r.nextFloat() * 3f - minOf(2.2f, s.rooms.count { it.open } * .4f) }
        line.forEachIndexed { k, g -> val ty = 7.15f + k * .8f; if (g.act == QUEUE && g.path.isEmpty()) { if (hypot(g.x - DESK_X, g.y - ty) > .05f) g.path = way(f, g.x, g.y, DESK_X, ty) else { g.act = WAIT; g.back = true; g.left = false } } else if (g.act == WAIT && g.y > ty + .1f) { g.act = QUEUE; g.path = mutableListOf(DESK_X, ty) } }
        // The desk.
        val first = s.guests.firstOrNull { it.act == WAIT }; val free = s.rooms.indices.firstOrNull { s.rooms[it].open && s.rooms[it].mess == 0 }; val someone = s.workers.any { (it.job == 0 || it.job == 1) && atDesk(it) && !it.moving }
        if (first != null && first.y < 7.3f && free != null && someone) { s.desk += dt; if (s.desk > 1.1f) { s.desk = 0f; first.act = TO_ROOM; first.room = free; first.timer = 0f; s.rooms[free].mess = 1; val (x, y) = middle(free); first.path = way(f, first.x, first.y, x, y); pay(s, 10 + 4 * s.rooms[free].stars, DESK_X, 6.2f); s.events += HotelEvent("bell", DESK_X, 6.2f) } } else s.desk = maxOf(0f, s.desk - dt * 2)
        // Guests.
        val gone = ArrayList<HotelGuest>()
        for (g in s.guests) { when (g.act) {
            QUEUE -> stroll(g, 2.2f, dt); WAIT -> { g.moving = false; g.timer += dt; if (g.timer > 16f) g.mood = maxOf(.4f, g.mood - dt * .02f) }
            TO_ROOM -> if (stroll(g, 2.2f, dt)) { g.act = SLEEP; g.timer = 7f + (g.id * 7 % 5) * .7f }
            SLEEP -> { g.timer -= dt; if (g.timer <= 0f) { val r = s.rooms[g.room]; r.mess = 2; r.part = 0f; r.tip += ((4 + 2 * r.stars) * (.5f + g.mood * .5f)).toInt(); s.events += HotelEvent("wake", g.x, g.y); after(s, f, g) } }
            TO_SEAT -> if (stroll(g, 2.2f, dt)) { g.act = THIRSTY; g.timer = 0f; g.left = false; g.back = false }
            TO_POOL -> if (stroll(g, 2.2f, dt)) { g.act = TOWEL; g.timer = 0f; g.left = false; g.back = false }
            THIRSTY, TOWEL -> { g.timer += dt; if (g.timer > 22f) g.mood = maxOf(.4f, g.mood - dt * .015f); if (g.timer > 75f) { g.act = LEAVE; g.seat = -1; g.path = way(f, g.x, g.y, DOOR_X, 15.3f) } }
            DRINK -> { g.timer -= dt; if (g.timer <= 0f) { pay(s, 9, g.x, g.y); g.seat = -1; g.act = LEAVE; g.path = way(f, g.x, g.y, DOOR_X, 15.3f); s.events += HotelEvent("heart", g.x, g.y) } }
            SWIM -> { g.timer -= dt; if (g.timer <= 0f) { pay(s, 12, g.x, g.y); g.seat = -1; g.act = LEAVE; g.path = way(f, g.x, g.y, DOOR_X, 15.3f); s.events += HotelEvent("heart", g.x, g.y) } }
            LEAVE -> if (stroll(g, 2.4f, dt)) { gone += g; s.happy++; s.moodSum += g.mood }
        } }
        s.guests.removeAll(gone)
        // Whatever the manager stands next to gets done; the helpers do their own jobs.
        for (m in s.workers) {
            if (m.job == 2) clean(s, f, m, dt); if (m.job == 3) serve(s, f, m, dt); if (m.job == 1 && m.path.isEmpty() && !atDesk(m)) m.path = way(f, m.x, m.y, DESK_X, 5.5f); if (m.job != 0) { if (m.path.isEmpty()) m.moving = false; stroll(m, 2.7f, dt) }
            if (m.job == 0) { val r = roomAt(m.x, m.y); if (r >= 0 && s.rooms[r].open) { val room = s.rooms[r]; if (room.tip > 0) { pay(s, room.tip, m.x, m.y); room.tip = 0 }; if (room.mess == 2) { room.part += dt / 1.5f; if (room.part >= 1f) tidy(s, r) } } }
            if (m.job == 0 || m.job == 3) hand(s, m, dt)
        }
        s.rooms.forEachIndexed { r, room -> if (room.mess == 2 && room.part > 0f && s.workers.none { it.job in listOf(0, 2) && roomAt(it.x, it.y) == r }) room.part = maxOf(0f, room.part - dt * .3f) }
        // Money runs into the pad one stands on.
        val pad = if (boss.moving) null else s.pads.firstOrNull { p -> val (x, y) = padAt(p.what); near(boss, x, y, .62f) && s.coins > 0 }
        if (pad != null) { val give = minOf(s.coins, pad.price - pad.paid, maxOf(1, (pad.price * dt / 1.1f).toInt() + if (roll(s).nextFloat() < (pad.price * dt / 1.1f) % 1f) 1 else 0)); s.coins -= give; pad.paid += give; if (give > 0 && s.rolls % 5 == 0) s.events += HotelEvent("give", boss.x, boss.y); if (pad.paid >= pad.price) { s.pads.remove(pad); open(s, pad.what); refill(s); changed = true } }
        return changed
    }
    private fun after(s: HotelState, f: Floor, g: HotelGuest) {
        val r = roll(s); val seat = if (s.cafe) Seats.indices.firstOrNull { k -> s.guests.none { it.seat == k && it.act in TO_SEAT..DRINK } } else null; val sun = if (s.pool) Beds.indices.firstOrNull { k -> s.guests.none { it.seat == k && it.act in TO_POOL..SWIM } } else null
        when { seat != null && (sun == null || r.nextBoolean()) && r.nextFloat() < .8f -> { g.act = TO_SEAT; g.seat = seat; g.path = way(f, g.x, g.y, Seats[seat].first, Seats[seat].second) }
            sun != null && r.nextFloat() < .85f -> { g.act = TO_POOL; g.seat = sun; g.path = way(f, g.x, g.y, Beds[sun].first, Beds[sun].second) }
            else -> { g.act = LEAVE; g.path = way(f, g.x, g.y, DOOR_X, 15.3f); s.events += HotelEvent("heart", g.x, g.y) } }
        g.room = -1
    }
    private fun tidy(s: HotelState, r: Int) { s.rooms[r].mess = 0; s.rooms[r].part = 0f; val (x, y) = middle(r); if (s.rooms[r].tip > 0) { pay(s, s.rooms[r].tip, x, y); s.rooms[r].tip = 0 }; s.events += HotelEvent("clean", x, y, r) }
    /** Takes cups at the counter and towels at the shelf, and gives them to whoever is close. */
    private fun hand(s: HotelState, m: HotelWorker, dt: Float) {
        val most = 3; val cup = s.cafe && m.x < 3.1f && m.y < 2.0f && m.y > .9f; val shelf = s.pool && m.x > 10.0f && m.x < 12.0f && m.y in 4.2f..5.05f
        if (cup || shelf) { val kind = if (cup) COFFEE else TOWELS; if (m.held != kind) { m.held = kind; m.count = 0; m.timer = 0f }; if (m.count < most) { m.timer += dt; if (m.timer > .42f) { m.timer = 0f; m.count++; s.events += HotelEvent("take", m.x, m.y, kind) } } }
        if (m.count > 0) s.guests.firstOrNull { g -> (if (m.held == COFFEE) g.act == THIRSTY else g.act == TOWEL) && hypot(g.x - m.x, g.y - m.y) < 1.15f }?.let { g -> m.count--; g.act = if (m.held == COFFEE) DRINK else SWIM; g.timer = if (m.held == COFFEE) 4f else 8f; s.events += HotelEvent("serve", g.x, g.y, m.held); if (m.count == 0) m.held = 0 }
    }
    private fun clean(s: HotelState, f: Floor, m: HotelWorker, dt: Float) {
        if (m.aim >= 0 && s.rooms[m.aim].mess != 2) m.aim = -1
        if (m.aim < 0) { val r = s.rooms.indices.filter { s.rooms[it].mess == 2 && s.workers.none { w -> w !== m && w.job == 2 && w.aim == it } }.minByOrNull { val (x, y) = middle(it); hypot(x - m.x, y - m.y) }; if (r != null) { m.aim = r; val (x, y) = middle(r); m.path = way(f, m.x, m.y, x, y) } else if (m.path.isEmpty() && hypot(m.x - 4.8f, m.y - 6.4f) > .6f) m.path = way(f, m.x, m.y, 4.8f, 6.4f) }
        else if (m.path.isEmpty()) { val (x, y) = middle(m.aim); if (hypot(m.x - x, m.y - y) > .3f) m.path = way(f, m.x, m.y, x, y) else { val room = s.rooms[m.aim]; room.part += dt / 2.6f; if (room.part >= 1f) { tidy(s, m.aim); m.aim = -1 } } }
    }
    private fun serve(s: HotelState, f: Floor, m: HotelWorker, dt: Float) {
        if (m.path.isNotEmpty()) return; val thirsty = s.guests.filter { it.act == THIRSTY }; val wet = s.guests.filter { it.act == TOWEL }
        val g = if (m.count > 0) (if (m.held == COFFEE) thirsty else wet).firstOrNull() else null
        if (g != null) { m.path = way(f, m.x, m.y, g.x + (if (m.held == COFFEE) 0f else -.6f), g.y + if (m.held == COFFEE) .6f else 0f); return }
        val kind = if (thirsty.isNotEmpty()) COFFEE else if (wet.isNotEmpty()) TOWELS else 0; if (kind == 0) { if (hypot(m.x - 8.6f, m.y - 4.4f) > .6f) m.path = way(f, m.x, m.y, 8.6f, 4.4f); return }
        val (x, y) = if (kind == COFFEE) 1.75f to 1.4f else 11f to 4.6f; if (hypot(m.x - x, m.y - y) > .3f) m.path = way(f, m.x, m.y, x, y)
    }
    private fun open(s: HotelState, what: String) {
        val (x, y) = padAt(what); s.opened++; s.events += HotelEvent("open", x, y, s.opened)
        when { what.startsWith("room") -> s.rooms[what.last().digitToInt()].open = true; what.startsWith("star") -> s.rooms[what.last().digitToInt()].stars++; what == "cafe" -> s.cafe = true; what == "pool" -> s.pool = true; what == "next" -> moveOn(s)
            what == "desk" -> s.workers += HotelWorker(1, x, y); what == "cleaner" -> s.workers += HotelWorker(2, x, y); what == "waiter" -> s.workers += HotelWorker(3, x, y) }
        // Nobody may be left standing in a new wall or table.
        val f = floor(s); val b = boss(s); if (f.taken[cell(b.x, b.y)]) { val w = way(f, DOOR_X, 12f, b.x, b.y); if (w.size >= 2) { b.x = w[w.size - 2]; b.y = w[w.size - 1] } }
    }
    fun padName(what: String) = when { what.startsWith("room") -> "New room"; what.startsWith("star") -> "Finer room"; what == "desk" -> "Receptionist"; what == "cafe" -> "Café"; what == "pool" -> "Pool"; what == "cleaner" -> "Cleaner"; what == "waiter" -> "Waiter"; else -> "A new hotel" }
    val Names = listOf("Seaside hotel", "Mountain hotel", "City hotel", "Desert hotel", "Snowy hotel", "Forest hotel")

    /** What needs doing most, as a place on the floor: used for the pointing arrow. */
    fun wish(s: HotelState): Triple<String, Float, Float>? {
        val helpDesk = s.workers.any { it.job == 1 }; val helpClean = s.workers.any { it.job == 2 }; val helpServe = s.workers.any { it.job == 3 }; val m = boss(s)
        s.pads.firstOrNull { s.coins >= it.price - it.paid }?.let { val (x, y) = padAt(it.what); return Triple("pad", x, y) }
        if (!helpServe) { s.guests.firstOrNull { it.act == THIRSTY }?.let { g -> return if (m.held == COFFEE && m.count > 0) Triple("serve", g.x, g.y + .6f) else Triple("cup", 1.75f, 1.4f) }; s.guests.firstOrNull { it.act == TOWEL }?.let { g -> return if (m.held == TOWELS && m.count > 0) Triple("serve", g.x - .6f, g.y) else Triple("towel", 11f, 4.6f) } }
        if (!helpDesk && s.guests.any { it.act == WAIT } && s.rooms.any { it.open && it.mess == 0 }) return Triple("desk", DESK_X, 5.5f)
        if (!helpClean) s.rooms.indices.firstOrNull { s.rooms[it].mess == 2 }?.let { val (x, y) = middle(it); return Triple("clean", x, y) }
        s.rooms.indices.firstOrNull { s.rooms[it].tip > 0 }?.let { val (x, y) = middle(it); return Triple("tip", x, y) }
        if (!helpDesk) return Triple("desk", DESK_X, 5.5f)
        return null
    }
}
