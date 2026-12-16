package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** Something that can lie in the barn. [from] is what it takes to make one; [maker] is the building (or "field"). */
class FarmGood(val id: Int, val name: String, val many: String, val seconds: Int, val price: Int, val level: Int, val maker: String, val from: Map<Int, Int> = emptyMap())

/** Something that can stand on the land. [group] 0 work, 1 homes, 2 town, 3 nature. */
class FarmKind(val id: String, val name: String, val w: Int, val d: Int, val price: Int, val level: Int, val group: Int, val people: Int = 0, val joy: Int = 0)

/** [crop] -1 is bare soil. [since]: when the crop was sown or the first job in [queue] was begun, in milliseconds. */
@Serializable data class FarmThing(val id: Int, val kind: String, val x: Int, val y: Int, val crop: Int = -1, val since: Long = 0, val wet: Boolean = false, val queue: List<Int> = emptyList(), val ready: List<Int> = emptyList())
@Serializable data class FarmOrder(val id: Int, val who: Int, val wants: Map<Int, Int>, val pay: Int)
@Serializable data class FarmWagon(val good: Int, val count: Int, val full: Boolean = false)
/** [what] is a good or the index of a kind, or -1. [have] counts up, except for goals that look at the town itself. */
@Serializable data class FarmGoal(val kind: String, val what: Int, val count: Int, val have: Int = 0)

@Serializable
data class FarmState(
    val level: Int, val endless: Boolean, val seed: Int, val coins: Int, val things: List<FarmThing>, val barn: Map<Int, Int>,
    val orders: List<FarmOrder>, val wagons: List<FarmWagon>, val trainBack: Long = 0, val goals: List<FarmGoal>, val land: Set<Int>,
    val next: Int = 1, val earned: Int = 0
)

object FarmTown {
    /** Nine blocks of 6 x 6 tiles with roads between them. */
    const val BLOCK = 6; const val ROAD = 7; const val SIZE = 20; const val SLOTS = 4; const val TRAIN_AWAY = 35_000L

    val Goods = listOf(
        FarmGood(0, "wheat", "wheat", 10, 4, 1, "field"), FarmGood(1, "carrot", "carrots", 18, 7, 1, "field"), FarmGood(2, "corn", "corn", 30, 10, 3, "field"),
        FarmGood(3, "strawberry", "strawberries", 45, 15, 5, "field"), FarmGood(4, "sunflower", "sunflowers", 60, 19, 7, "field"), FarmGood(5, "pumpkin", "pumpkins", 90, 27, 9, "field"),
        FarmGood(6, "egg", "eggs", 20, 14, 2, "coop", mapOf(0 to 1)), FarmGood(7, "milk", "milk", 30, 22, 4, "cows", mapOf(2 to 1)), FarmGood(8, "wool", "wool", 40, 26, 7, "sheep", mapOf(1 to 1)),
        FarmGood(9, "bread", "bread", 15, 18, 2, "bakery", mapOf(0 to 2)), FarmGood(10, "carrot cake", "carrot cakes", 35, 48, 3, "bakery", mapOf(0 to 1, 1 to 2, 6 to 1)),
        FarmGood(11, "strawberry tart", "strawberry tarts", 45, 72, 6, "bakery", mapOf(0 to 1, 3 to 2, 6 to 1)), FarmGood(12, "pumpkin pie", "pumpkin pies", 60, 86, 10, "bakery", mapOf(0 to 2, 5 to 1, 6 to 1)),
        FarmGood(13, "cheese", "cheese", 30, 60, 5, "dairy", mapOf(7 to 2)), FarmGood(14, "ice cream", "ice cream", 40, 58, 6, "dairy", mapOf(7 to 1, 3 to 1)),
        FarmGood(15, "popcorn", "popcorn", 15, 30, 6, "kitchen", mapOf(2 to 2)), FarmGood(16, "strawberry jam", "strawberry jam", 30, 48, 6, "kitchen", mapOf(3 to 2)), FarmGood(17, "sunflower oil", "sunflower oil", 40, 58, 8, "kitchen", mapOf(4 to 2)),
        FarmGood(18, "scarf", "scarves", 40, 72, 8, "tailor", mapOf(8 to 2)), FarmGood(19, "jumper", "jumpers", 60, 108, 9, "tailor", mapOf(8 to 3))
    )
    val Kinds = listOf(
        FarmKind("field", "Field", 1, 1, 10, 1, 0), FarmKind("coop", "Hen house", 2, 2, 60, 2, 0), FarmKind("bakery", "Bakery", 2, 2, 80, 2, 0), FarmKind("cows", "Cow meadow", 3, 3, 150, 4, 0),
        FarmKind("dairy", "Dairy", 2, 2, 220, 5, 0), FarmKind("kitchen", "Jam kitchen", 2, 2, 260, 6, 0), FarmKind("sheep", "Sheep meadow", 3, 3, 320, 7, 0), FarmKind("tailor", "Wool shop", 2, 2, 420, 8, 0),
        FarmKind("cottage", "Cottage", 2, 2, 50, 1, 1, people = 5), FarmKind("townhouse", "Town house", 2, 2, 160, 3, 1, people = 10), FarmKind("villa", "Garden villa", 3, 2, 380, 6, 1, people = 18), FarmKind("flats", "Balcony house", 2, 2, 700, 9, 1, people = 28),
        FarmKind("windmill", "Windmill", 2, 2, 120, 3, 2, joy = 3), FarmKind("shop", "Corner shop", 2, 2, 180, 4, 2, joy = 4), FarmKind("cafe", "Café", 2, 2, 260, 5, 2, joy = 5), FarmKind("school", "School", 3, 2, 420, 7, 2, joy = 7),
        FarmKind("fountain", "Fountain", 2, 2, 240, 6, 2, joy = 4), FarmKind("clock", "Clock tower", 1, 1, 500, 8, 2, joy = 6), FarmKind("pond", "Duck pond", 2, 2, 140, 4, 2, joy = 3),
        FarmKind("tree", "Oak", 1, 1, 8, 1, 3), FarmKind("pine", "Pine", 1, 1, 8, 1, 3), FarmKind("apple", "Apple tree", 1, 1, 12, 2, 3), FarmKind("blossom", "Cherry tree", 1, 1, 14, 3, 3),
        FarmKind("flowers", "Flower bed", 1, 1, 10, 1, 3), FarmKind("bench", "Bench", 1, 1, 15, 2, 3), FarmKind("lamp", "Street lamp", 1, 1, 18, 3, 3), FarmKind("hedge", "Hedge", 1, 1, 8, 2, 3), FarmKind("gnome", "Garden gnome", 1, 1, 25, 4, 3)
    )
    private val byId = Kinds.associateBy { it.id } + mapOf("barn" to FarmKind("barn", "Barn", 2, 2, 0, 99, 4), "farmhouse" to FarmKind("farmhouse", "Farmhouse", 2, 2, 0, 99, 4, people = 4))
    fun kind(id: String): FarmKind = byId.getValue(id)
    fun recipes(maker: String) = Goods.filter { it.maker == maker }
    val LandPrices = listOf(0, 60, 150, 300, 500, 800, 1200, 1700, 2400)

    // ---------- the land ----------
    /** The block a tile belongs to, or -1 for a road and the world outside. */
    fun blockOf(x: Int, y: Int): Int = if (x !in 0 until SIZE || y !in 0 until SIZE || x % ROAD == BLOCK || y % ROAD == BLOCK) -1 else x / ROAD + y / ROAD * 3
    /** Every further building of one kind costs a little more. [owned] counts those that stand already. */
    fun priceOf(s: FarmState, k: FarmKind, owned: Int = s.things.count { it.kind == k.id }): Int = when { s.endless -> 0; k.id == "field" -> k.price + maxOf(0, owned - 9) * 2; k.group == 3 -> k.price; else -> k.price * (10 + 4 * minOf(owned, 30)) / 10 }
    fun landPrice(s: FarmState) = if (s.endless) 0 else LandPrices[s.land.size.coerceAtMost(LandPrices.lastIndex)]
    fun at(s: FarmState, x: Int, y: Int): FarmThing? = s.things.firstOrNull { val k = kind(it.kind); x in it.x until it.x + k.w && y in it.y until it.y + k.d }
    fun fits(s: FarmState, kindId: String, x: Int, y: Int, without: Int = -1): Boolean {
        val k = kind(kindId); val block = blockOf(x, y)
        for (a in x until x + k.w) for (b in y until y + k.d) { if (blockOf(a, b) != block || block !in s.land) return false; val t = at(s, a, b); if (t != null && t.id != without) return false }
        return true
    }
    /** The free place nearest to a tile. */
    fun spot(s: FarmState, kindId: String, x: Int, y: Int, without: Int = -1): Pair<Int, Int>? =
        (0 until SIZE * SIZE).map { it % SIZE to it / SIZE }.filter { fits(s, kindId, it.first, it.second, without) }.minByOrNull { (a, b) -> (a - x) * (a - x) + (b - y) * (b - y) }

    // ---------- a new town ----------
    fun new(level: Int, seed: Int, now: Long, endless: Boolean): FarmState {
        var id = 1; fun t(kind: String, x: Int, y: Int, crop: Int = -1, since: Long = 0) = FarmThing(id++, kind, x, y, crop, since)
        val ripe = now - 600_000
        val start = listOf(t("barn", 7, 7), t("farmhouse", 11, 7), t("field", 9, 10, 0, ripe), t("field", 10, 10, 0, ripe), t("field", 11, 10, 0, ripe), t("field", 9, 11, 0, ripe), t("field", 10, 11), t("field", 11, 11),
            t("tree", 12, 12), t("flowers", 7, 12), t("apple", 7, 10), t("cottage", 7, 14), t("tree", 12, 14), t("pine", 12, 18), t("flowers", 9, 14))
        val s = FarmState(level, endless, seed, if (endless) 0 else 40 + (level - 1).coerceAtMost(12) * 60, start, if (level > 1) mapOf(0 to 4, 1 to 2) else emptyMap(), emptyList(), emptyList(), 0, emptyList(), if (endless) (0..8).toSet() else setOf(4, 7), id)
        return dress(s.copy(goals = goals(s)), now)
    }
    /** Fills the order board and the train. */
    private fun dress(s: FarmState, now: Long): FarmState {
        if (s.endless) return s
        var a = s; while (a.orders.size < 3) a = addOrder(a)
        if (a.level >= 3 && a.wagons.isEmpty() && now >= a.trainBack) a = addTrain(a)
        return a
    }

    // ---------- goals ----------
    private fun kindNo(id: String) = Kinds.indexOfFirst { it.id == id }
    fun goals(s: FarmState): List<FarmGoal> {
        if (s.endless) return emptyList()
        fun g(kind: String, count: Int, what: Int = -1) = FarmGoal(kind, what, count)
        val hand = when (s.level) {
            1 -> listOf(g("grow", 4, 0), g("order", 1), g("grow", 4, 1))
            2 -> listOf(g("own", 1, kindNo("bakery")), g("make", 2, 9), g("own", 1, kindNo("coop")))
            3 -> listOf(g("make", 3, 6), g("grow", 4, 2), g("train", 1))
            4 -> listOf(g("own", 1, kindNo("cows")), g("make", 2, 7), g("land", 3))
            5 -> listOf(g("own", 1, kindNo("dairy")), g("make", 2, 13), g("order", 4))
            6 -> listOf(g("own", 1, kindNo("kitchen")), g("make", 2, 16), g("grow", 8, 3))
            7 -> listOf(g("own", 1, kindNo("sheep")), g("make", 3, 8), g("people", 30))
            8 -> listOf(g("own", 1, kindNo("tailor")), g("make", 2, 18), g("land", 4))
            9 -> listOf(g("grow", 5, 5), g("train", 2), g("people", 45))
            10 -> listOf(g("make", 2, 12), g("order", 6), g("make", 2, 17))
            else -> null
        }
        if (hand != null) return hand
        val r = Random(s.level * 7919 + 5); val more = minOf(6, s.level / 8)
        val crops = Goods.filter { it.maker == "field" }; val made = Goods.filter { it.maker != "field" && it.maker in s.things.map { t -> t.kind } }.ifEmpty { crops }
        val c = crops.random(r); val m = made.random(r); val m2 = made.filter { it.id != m.id }.ifEmpty { crops }.random(r)
        val third = when (s.level % 3) { 0 -> g("train", 2 + more / 3); 1 -> g("order", 5 + more); else -> FarmGoal(if (m2.maker == "field") "grow" else "make", m2.id, 2 + more / 2) }
        // Every few levels the town itself has to grow: a new kind of building, more people or more land.
        val missing = Kinds.firstOrNull { it.group in 0..2 && it.level <= s.level && s.things.none { t -> t.kind == it.id } }
        val grow = when { s.level % 2 == 0 && missing != null -> g("own", 1, kindNo(missing.id)); s.level % 4 == 1 && s.land.size < 9 -> g("land", s.land.size + 1); s.level % 4 == 3 && people(s) < 600 -> g("people", (people(s) + 20) / 5 * 5); else -> null }
        return listOf(g("grow", 8 + more * 2, c.id), FarmGoal(if (m.maker == "field") "grow" else "make", m.id, 3 + more / 2), grow ?: third)
    }
    fun people(s: FarmState) = s.things.sumOf { kind(it.kind).people }
    /** A lively town pays better: one per cent for every two people and for every point of joy. */
    fun bonus(s: FarmState) = (people(s) / 2 + s.things.map { it.kind }.distinct().sumOf { kind(it).joy }).coerceAtMost(100)
    fun have(s: FarmState, g: FarmGoal): Int = minOf(g.count, when (g.kind) { "own" -> s.things.count { it.kind == Kinds[g.what].id }; "people" -> people(s); "land" -> s.land.size; else -> g.have })
    fun done(s: FarmState) = !s.endless && s.goals.all { have(s, it) >= it.count }
    fun words(g: FarmGoal): String = when (g.kind) {
        "grow" -> "Harvest ${g.count} ${Goods[g.what].many}"; "make" -> "${if (Goods[g.what].maker in listOf("coop", "cows", "sheep")) "Collect" else "Make"} ${g.count} ${if (g.count == 1) Goods[g.what].name else Goods[g.what].many}"
        "order" -> if (g.count == 1) "Send the truck" else "Send the truck ${g.count} times"; "train" -> if (g.count == 1) "Fill the train" else "Fill the train ${g.count} times"
        "own" -> "Build a ${Kinds[g.what].name.lowercase()}"; "people" -> "${g.count} people in town"; else -> "Own ${g.count} pieces of land"
    }
    private fun count(s: FarmState, kind: String, what: Int, n: Int = 1) = s.copy(goals = s.goals.map { if (it.kind == kind && (it.what == what || it.what < 0)) it.copy(have = it.have + n) else it })
    /** The town as it goes on into the next level. */
    fun levelUp(s: FarmState, now: Long): FarmState { val n = s.copy(level = s.level + 1, coins = s.coins + gift(s.level)); return dress(n.copy(goals = goals(n)), now) }
    fun gift(level: Int) = 40 + level.coerceAtMost(20) * 15

    // ---------- time ----------
    fun secondsFor(t: FarmThing): Float = Goods[t.crop].seconds * (if (t.wet) .7f else 1f)
    /** 0 just sown, 1 ripe. */
    fun growth(t: FarmThing, now: Long): Float = if (t.crop < 0) 0f else ((now - t.since) / 1000f / secondsFor(t)).coerceIn(0f, 1f)
    fun left(t: FarmThing, now: Long): Int = if (t.crop < 0) 0 else ((1f - growth(t, now)) * secondsFor(t)).let { kotlin.math.ceil(it).toInt() }
    fun jobLeft(t: FarmThing, now: Long): Int = t.queue.firstOrNull()?.let { ((Goods[it].seconds * 1000L - (now - t.since)) / 1000f).let { x -> kotlin.math.ceil(x).toInt().coerceAtLeast(0) } } ?: 0
    fun jobPart(t: FarmThing, now: Long): Float = t.queue.firstOrNull()?.let { ((now - t.since) / 1000f / Goods[it].seconds).coerceIn(0f, 1f) } ?: 0f
    /** Finishes whatever is finished, also after hours away. A clock that was turned back never makes anybody wait longer. */
    fun tick(s: FarmState, now: Long): FarmState {
        var changed = false
        val things = s.things.map { t0 ->
            var t = t0; if (t.since > now) t = t.copy(since = now)
            while (t.queue.isNotEmpty() && now - t.since >= Goods[t.queue[0]].seconds * 1000L) t = t.copy(ready = t.ready + t.queue[0], queue = t.queue.drop(1), since = t.since + Goods[t.queue[0]].seconds * 1000L)
            if (t !== t0) changed = true; t
        }
        val back = s.trainBack.coerceAtMost(now + TRAIN_AWAY); val b = if (changed || back != s.trainBack) s.copy(things = things, trainBack = back) else s
        return if (!s.endless && s.level >= 3 && s.wagons.isEmpty() && now >= back) addTrain(b) else b
    }

    // ---------- fields ----------
    private fun swap(s: FarmState, t: FarmThing) = s.copy(things = s.things.map { if (it.id == t.id) t else it })
    private fun put(s: FarmState, good: Int, n: Int) = s.copy(barn = (s.barn + (good to ((s.barn[good] ?: 0) + n))).filterValues { it > 0 })
    fun canGrow(s: FarmState, good: Int) = Goods[good].maker == "field" && (s.endless || Goods[good].level <= s.level)
    fun sow(s: FarmState, id: Int, crop: Int, now: Long): FarmState? { val t = s.things.firstOrNull { it.id == id } ?: return null; return if (t.kind != "field" || t.crop >= 0 || !canGrow(s, crop)) null else swap(s, t.copy(crop = crop, since = now, wet = false)) }
    /** Every field gives two of its crop. */
    fun reap(s: FarmState, id: Int, now: Long): FarmState? { val t = s.things.firstOrNull { it.id == id } ?: return null; if (t.kind != "field" || t.crop < 0 || growth(t, now) < 1f) return null; return count(put(swap(s, t.copy(crop = -1, wet = false)), t.crop, 2), "grow", t.crop, 2) }
    fun water(s: FarmState, id: Int, now: Long): FarmState? { val t = s.things.firstOrNull { it.id == id } ?: return null; if (t.crop < 0 || t.wet || growth(t, now) >= 1f) return null
        return swap(s, t.copy(wet = true)) }

    // ---------- makers ----------
    fun has(s: FarmState, wants: Map<Int, Int>) = s.endless || wants.all { (g, n) -> (s.barn[g] ?: 0) >= n }
    private fun take(s: FarmState, wants: Map<Int, Int>) = if (s.endless) s else wants.entries.fold(s) { a, (g, n) -> put(a, g, -n) }
    fun make(s: FarmState, id: Int, good: Int, now: Long): FarmState? {
        val t = s.things.firstOrNull { it.id == id } ?: return null; val g = Goods[good]
        if (g.maker != t.kind || (!s.endless && g.level > s.level) || t.queue.size + t.ready.size >= SLOTS || !has(s, g.from)) return null
        return swap(take(s, g.from), t.copy(queue = t.queue + good, since = if (t.queue.isEmpty()) now else t.since))
    }
    fun collect(s: FarmState, id: Int): FarmState? { val t = s.things.firstOrNull { it.id == id } ?: return null; if (t.ready.isEmpty()) return null; return t.ready.fold(swap(s, t.copy(ready = emptyList()))) { a, g -> count(put(a, g, 1), "make", g) } }

    // ---------- building ----------
    fun canBuild(s: FarmState, k: FarmKind) = s.endless || k.level <= s.level
    fun build(s: FarmState, kindId: String, x: Int, y: Int): FarmState? { val k = kind(kindId); val price = priceOf(s, k); if (!canBuild(s, k) || s.coins < price || !fits(s, kindId, x, y)) return null; return s.copy(coins = s.coins - price, things = s.things + FarmThing(s.next, kindId, x, y), next = s.next + 1) }
    fun move(s: FarmState, id: Int, x: Int, y: Int): FarmState? { val t = s.things.firstOrNull { it.id == id } ?: return null; return if (fits(s, t.kind, x, y, id)) swap(s, t.copy(x = x, y = y)) else null }
    /** Gives the full price back, and whatever was in it. The barn and the farmhouse stay. */
    fun remove(s: FarmState, id: Int): FarmState? { val t = s.things.firstOrNull { it.id == id } ?: return null; if (kind(t.kind).group == 4 || (t.kind == "field" && !s.endless && s.things.count { it.kind == "field" } <= 3)) return null
        val kept = if (t.ready.isEmpty()) s else collect(s, id)!!; val back = t.queue.fold(kept) { a, g -> Goods[g].from.entries.fold(a) { b, (f, n) -> if (s.endless) b else put(b, f, n) } }
        return back.copy(things = back.things.filter { it.id != id }, coins = back.coins + priceOf(s, kind(t.kind), s.things.count { it.kind == t.kind } - 1)) }
    fun buyLand(s: FarmState, block: Int): FarmState? { val p = landPrice(s); return if (block in s.land || block !in 0..8 || s.coins < p) null else s.copy(coins = s.coins - p, land = s.land + block) }

    // ---------- truck and train ----------
    /** Only things this town can already make are ever asked for. */
    fun makeable(s: FarmState): List<FarmGood> { val own = s.things.map { it.kind }.toSet(); val out = HashSet<Int>()
        for (g in Goods) if (g.level <= s.level && (g.maker == "field" || g.maker in own) && g.from.keys.all { it in out }) out += g.id
        for (g in Goods) if (g.level <= s.level && (g.maker == "field" || g.maker in own) && g.from.keys.all { it in out }) out += g.id
        return Goods.filter { it.id in out } }
    private fun addOrder(s: FarmState): FarmState {
        val r = Random(s.seed * 31L + s.next * 7L); val can = makeable(s); val asked = s.orders.flatMap { it.wants.keys }.toSet()
        val kinds = (if (s.level == 1) 1 else 1 + r.nextInt(minOf(3, can.size))).coerceAtMost(can.size)
        val pool = can.shuffled(r).sortedBy { (if (it.id in asked) 2 else 0) + (if (it.maker == "field") 1 else 0) * r.nextInt(2) }
        val wants = pool.take(kinds).associate { g -> g.id to if (g.maker == "field") 2 + r.nextInt(2 + minOf(4, s.level / 2)) else 1 + r.nextInt(if (g.price > 60) 1 else 2) }
        val pay = (wants.entries.sumOf { (g, n) -> Goods[g].price * n } * 1.25f + 6).toInt()
        return s.copy(orders = s.orders + FarmOrder(s.next, r.nextInt(10), wants, pay), next = s.next + 1)
    }
    fun pay(s: FarmState, o: FarmOrder) = o.pay + o.pay * bonus(s) / 100
    fun send(s: FarmState, id: Int): FarmState? { val o = s.orders.firstOrNull { it.id == id } ?: return null; if (!has(s, o.wants)) return null; val p = pay(s, o); return addOrder(count(take(s, o.wants), "order", -1).let { it.copy(coins = it.coins + p, earned = it.earned + p, orders = it.orders.filter { q -> q.id != id }) }) }
    fun swapOrder(s: FarmState, id: Int): FarmState? = if (s.orders.none { it.id == id }) null else addOrder(s.copy(orders = s.orders.filter { it.id != id }))
    private fun addTrain(s: FarmState): FarmState { val r = Random(s.seed * 17L + s.next * 13L); val can = makeable(s).shuffled(r).let { l -> (l + l + l).take(3) }
        return s.copy(next = s.next + 1, wagons = can.map { g -> FarmWagon(g.id, if (g.maker == "field") 3 + r.nextInt(3 + minOf(3, s.level / 3)) else 1 + r.nextInt(if (g.price > 60) 1 else 3)) }) }
    fun trainPay(s: FarmState): Int = s.wagons.sumOf { Goods[it.good].price * it.count }.let { (it * 1.7f + 30).toInt().let { p -> p + p * bonus(s) / 100 } }
    /** Loads one wagon. With the third one the train leaves and pays. */
    fun load(s: FarmState, wagon: Int, now: Long): FarmState? { val w = s.wagons.getOrNull(wagon) ?: return null; val want = mapOf(w.good to w.count); if (w.full || !has(s, want)) return null
        val a = take(s, want).copy(wagons = s.wagons.mapIndexed { i, x -> if (i == wagon) x.copy(full = true) else x }); if (!a.wagons.all { it.full }) return a
        val p = trainPay(a); return count(a, "train", -1).copy(coins = a.coins + p, earned = a.earned + p, wagons = emptyList(), trainBack = now + TRAIN_AWAY) }
}
