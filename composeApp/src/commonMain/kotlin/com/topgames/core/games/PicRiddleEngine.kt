package com.topgames.core.games

import kotlinx.serialization.Serializable
import kotlin.random.Random

/**
 * Picture Riddles: a row of small pictures stands for a word or a phrase ("sun" + "flower" = SUNFLOWER).
 * The player spells the answer with letter tiles: the answer's letters plus a few spare ones, shuffled.
 * One riddle a level, in a gentle order, and round again forever with fresh tiles; endless picks at random.
 */
@Serializable
data class PicRiddleState(
    val level: Int = 1,
    val endless: Boolean = false,
    /** Riddle number in [PicRiddle.Riddles]. */
    val riddle: Int = 0,
    /** The tiles to pick from, in their places. */
    val tiles: List<Char> = emptyList(),
    /** For each gap of the answer (spaces left out), the tile put there, or -1. */
    val slots: List<Int> = emptyList(),
    /** Gaps filled by Hint: fixed, and honey coloured. */
    val given: List<Int> = emptyList(),
    val tries: Int = 0,
    val hints: Int = 0,
    val solved: Int = 0,
    val streak: Int = 0,
    val done: Boolean = false,
    val seed: Int = 1
) {
    val isUsable get() = riddle in PicRiddle.Riddles.indices && slots.size == PicRiddle.Riddles[riddle].letters.length && tiles.isNotEmpty() &&
        slots.all { it == -1 || it in tiles.indices } && slots.filter { it >= 0 }.toSet().size == slots.count { it >= 0 }
    val r get() = PicRiddle.Riddles[riddle]
    val full get() = slots.none { it < 0 }
    val spelled get() = slots.joinToString("") { if (it < 0) "_" else tiles[it].toString() }
}

class PicRiddleItem(val kind: String, val answer: String, val pictures: List<String>) {
    /** The letters to spell, spaces left out. */
    val letters = answer.filter { it != ' ' }
}

object PicRiddle {
    val Kinds = mapOf("W" to "Word", "F" to "Food", "A" to "Animal", "T" to "Thing", "P" to "Place", "S" to "Saying", "M" to "Film-style title")

    // Every riddle written for this game. kind | ANSWER | pictures, left to right.
    // A picture can carry a colour (blob:blue) or be a number (n2). Film-style titles are made up for this game.
    private val Book = """
        W|SUNFLOWER|sun flower
        W|RAINBOW|rain bow
        W|SNOWMAN|snow man
        T|FOOTBALL|foot ball
        A|STARFISH|star fish
        W|DOGHOUSE|dog house
        F|CUPCAKE|cup cake
        A|BUTTERFLY|butter fly
        W|MOONLIGHT|moon bulb
        P|LIGHTHOUSE|bulb house
        S|TIME FLIES|clock fly
        F|PANCAKE|pan cake
        W|SNOWBALL|snow ball
        A|FIREFLY|fire fly
        T|DOORBELL|door bell
        F|PINEAPPLE|pine apple
        W|HORSESHOE|horse shoe
        A|CATFISH|cat fish
        T|RAINCOAT|rain coat
        F|HOT DOG|fire dog
        T|EARRING|ear ring
        T|TOOTHBRUSH|tooth brush
        P|TREEHOUSE|tree house
        F|WATERMELON|drop melon
        T|MAILBOX|mail box
        A|SEAHORSE|sea horse
        S|NIGHT OWL|moon owl
        W|SEASHELL|sea shell
        A|GOLDFISH|gold fish
        M|ROBOT GARDEN|robot flower
        T|SUNGLASSES|sun glasses
        F|CHEESECAKE|cheese cake
        A|HONEYBEE|honey bee
        W|BIRDHOUSE|bird house
        S|COLD FEET|snow foot foot
        F|EGGPLANT|egg plant
        W|HOUSEBOAT|house boat
        M|MOON KING|moon crown
        T|FISHBOWL|fish bowl
        F|PEANUT|pea nut
        W|STARLIGHT|star bulb
        A|JELLYFISH|jelly fish
        S|HEART OF GOLD|heart gold
        W|FIREMAN|fire man
        F|STRAWBERRY|straw berry
        T|HANDBAG|hand bag
        M|ROCKET DOG|rocket dog
        W|COWBOY|cow boy
        P|ICELAND|ice island
        A|SHEEPDOG|sheep dog
        F|APPLE PIE|apple pie
        W|BOOKWORM|book worm
        T|EGGCUP|egg cup
        S|BREAK THE ICE|hammer ice
        W|SUNLIGHT|sun bulb
        F|CORN DOG|corn dog
        A|HORSEFLY|horse fly
        T|KEYRING|key ring
        M|GHOST BUS|ghost bus
        W|RAINDROP|rain drop
        F|SNOW CONE|snow cone
        S|ON CLOUD NINE|cloud n9
        T|HONEYCOMB|honey comb
        W|BUTTERCUP|butter cup
        P|GREENLAND|blob:green island
        A|BLUEBIRD|blob:blue bird
        F|FISHCAKE|fish cake
        M|BEE CASTLE|bee castle
        T|SNOWSHOE|snow shoe
        W|SUNRISE|sun up
        S|PIECE OF CAKE|piece cake
        A|HOUSEFLY|house fly
        F|BLUEBERRY|blob:blue berry
        T|KEYBOARD|key board
        W|FIREBALL|fire ball
        M|FISH TRAIN|fish train
        T|CUPBOARD|cup board
        F|CORNBREAD|corn bread
        S|APPLE OF MY EYE|apple eye
        A|BLACKBIRD|blob:black bird
        W|EGGSHELL|egg shell
        P|BOOKSHOP|book shop
        T|COWBELL|cow bell
        F|MOONCAKE|moon cake
        S|SUNNY SIDE UP|sun egg up
        M|SPACE COWS|rocket cow cow
        W|NUTSHELL|nut shell
        A|SUNFISH|sun fish
        T|PAINTBRUSH|blob:red brush
        W|MILKMAN|milk man
        F|BUTTERMILK|butter milk
        S|TIME IS MONEY|clock coin
        W|NOTEBOOK|note book
        A|SONGBIRD|note bird
        P|WALES|whale whale
        T|FIREWOOD|fire log
        M|RAIN KING|rain crown
        W|BLUEBELL|blob:blue bell
        F|BANANA BREAD|banana bread
        S|TOP DOG|up dog
        T|SUNHAT|sun hat
        A|EARTHWORM|globe worm
        P|RAINFOREST|rain forest
        W|MAILMAN|mail man
        T|HANDBELL|hand bell
        S|CAT NAP|cat bed
        M|CAKE PLANET|cake globe
        F|FISH PIE|fish pie
        T|CANDLELIGHT|candle bulb
        P|LOG CABIN|log house
        S|IN HOT WATER|fire drop
        A|DOGFISH|dog fish
        W|SNOWSTORM|snow cloud bolt
        M|THE CLOCK TREE|clock tree
        T|HOUSE KEY|house key
        P|FLOWER SHOP|flower shop
        S|HEART TO HEART|heart n2 heart
        F|BUTTERNUT|butter nut
        W|GREENHOUSE|blob:green house
        M|STAR FARM|star farm
        T|TOP HAT|up hat
        P|FARMHOUSE|farm house
        S|EYE TO EYE|eye n2 eye
        T|SUNBED|sun bed
        M|SNOW ROCKET|snow rocket
        S|HAND IN HAND|hand hand
        P|BUS STOP|bus stop
        M|ICE CASTLE|ice castle
        T|CAR KEY|car key
        F|HONEY CAKE|honey cake
        S|UPS AND DOWNS|up down
        M|KITE KINGDOM|kite crown castle
        T|BALLOON|ball moon
        S|RAIN OR SHINE|rain sun
        W|STARSHIP|star boat
        M|GOLD MOUNTAIN|gold mountain
        P|CHILE|chili
        A|CATERPILLAR|cat pillar
        S|OVER THE MOON|up moon
        W|PIGGY BANK|pig coin
        M|THE CANDLE SHIP|candle boat
        T|LIPSTICK|lips stick
        S|HEART OF STONE|heart rock
        F|ICED TEA|ice cup
        M|HEART ROBOT|heart robot
        W|DOORSTEP|door step
        S|WHEN PIGS FLY|pig fly
        P|SNOW HILL|snow mountain
        M|KING OF CAKES|crown cake cake
        T|BOWTIE|bow tie
        W|LADYBIRD|lady bird
        S|SNOWED UNDER|snow down
        M|STAR TRAIN|star train
        M|FIRE KITE|fire kite
        T|STOPWATCH|stop watch
        S|BUSY BEE|clock bee
        A|BULLFROG|bull frog
        M|MOUNTAIN OWL|mountain owl
        P|ISLAND OF BELLS|island bell bell
        T|TOOTHPICK|tooth pick
        M|THE SLEEPY ROBOT|bed robot
        F|CHEESEBOARD|cheese board
        S|ONCE IN A BLUE MOON|n1 blob:blue moon
        W|KEYHOLE|key hole
        M|CROWN OF STARS|crown star star
        T|RAINHAT|rain hat
        A|SEA COW|sea cow
        W|BEDBUG|bed bug
        M|THE BALLOON BEAR|ball moon bear
        S|SECOND HAND|n2 hand
        M|COW ON THE MOON|cow up moon
        T|FIRE ENGINE|fire car
        S|BRAIN WAVE|brain sea
        M|OWL POST|owl mail
        W|PANCAKE DAY|pan cake sun
        M|GOLDEN TRAIN|gold train
        M|ROBOT RAIN|robot rain
        P|BEACH HOUSE|island house
        T|BOOKCASE|book box
        W|TREETOP|tree up
        M|ISLAND OF KITES|island kite kite
        F|APPLE CAKE|apple cake
        W|SUNBURN|sun fire
        M|THE OWL SHIP|owl boat
        W|SNOWDROP|snow drop
        S|ALL EARS|ear ear ear
        M|NIGHT FOREST|moon forest
        T|EYE DROPS|eye drop drop
        W|FOOTSTEP|foot step
        S|RING A BELL|ring bell
        M|THE CHEESE MOON|cheese moon
        W|HANDBALL|hand ball
        F|JELLY CAKE|jelly cake
        T|FISHING BOAT|fish boat
        M|GHOST ISLAND|ghost island
        W|SHOEBOX|shoe box
        M|ROBOT DOG RACE|robot dog flag
        W|BREADBOX|bread box
        S|STAR STRUCK|star bolt
        P|HILLTOP|mountain up
        M|SECRET OF THE KEY|key lock
    """.trimIndent()

    val Riddles: List<PicRiddleItem> by lazy {
        Book.lines().filter { it.isNotBlank() }.map { l -> val f = l.split('|').map { it.trim() }; PicRiddleItem(Kinds[f[0]] ?: "Word", f[1], f[2].split(' ').filter { it.isNotEmpty() }) }
    }

    private const val Spare = "AEIOURSTLNDHMCBGPKWY"

    /** The tiles: the answer's letters and a few spare ones, shuffled; long answers get fewer spares. */
    fun tilesFor(item: PicRiddleItem, r: Random): List<Char> {
        val n = item.letters.length; val total = when { n <= 6 -> 12; n <= 10 -> 14; else -> (n + 3).coerceAtMost(20).let { if (it % 2 == 1) it + 1 else it } }
        val spare = (0 until (total - n).coerceAtLeast(2)).map { Spare[r.nextInt(Spare.length)] }
        return (item.letters.toList() + spare).shuffled(r)
    }

    fun riddleFor(level: Int) = (level - 1).mod(Riddles.size)

    fun new(level: Int, endless: Boolean = false, seed: Int = 1, solved: Int = 0, streak: Int = 0, avoid: Int = -1): PicRiddleState {
        val r = Random(seed * 17 + level)
        val i = if (endless) { var k: Int; do { k = r.nextInt(Riddles.size) } while (k == avoid && Riddles.size > 1); k } else riddleFor(level)
        val item = Riddles[i]
        return PicRiddleState(level, endless, i, tilesFor(item, r), List(item.letters.length) { -1 }, emptyList(), 0, 0, solved, streak, false, seed)
    }

    /** Puts a tile in the first empty gap. Any tile may go anywhere: nothing is blocked. */
    fun put(s: PicRiddleState, tile: Int): PicRiddleState {
        if (s.done || tile !in s.tiles.indices || tile in s.slots) return s
        val gap = s.slots.indexOf(-1); if (gap < 0) return s
        return s.copy(slots = s.slots.toMutableList().also { it[gap] = tile })
    }
    /** Takes a tile back out of a gap (not one written in by Hint). */
    fun takeBack(s: PicRiddleState, gap: Int): PicRiddleState {
        if (s.done || gap !in s.slots.indices || s.slots[gap] < 0 || gap in s.given) return s
        return s.copy(slots = s.slots.toMutableList().also { it[gap] = -1 })
    }
    fun clear(s: PicRiddleState) = if (s.done) s else s.copy(slots = s.slots.mapIndexed { i, v -> if (i in s.given) v else -1 })

    fun isRight(s: PicRiddleState) = s.full && s.spelled == s.r.letters

    /** When every gap is filled: right finishes the riddle; wrong counts a try and leaves the letters for the player to change. */
    fun check(s: PicRiddleState): PicRiddleState {
        if (s.done || !s.full) return s
        return if (isRight(s)) s.copy(done = true, solved = s.solved + 1, streak = s.streak + 1) else s.copy(tries = s.tries + 1, streak = 0)
    }

    /** Hint: writes the right letter into the first gap that is empty or wrong, taking that tile from wherever it is. */
    fun hint(s: PicRiddleState): PicRiddleState {
        if (s.done) return s
        val want = s.r.letters
        val gap = s.slots.indices.firstOrNull { it !in s.given && (s.slots[it] < 0 || s.tiles[s.slots[it]] != want[it]) } ?: return s
        val used = s.slots.toMutableList()
        // The tile for it: a free one with that letter, or one sitting in a wrong gap.
        val free = s.tiles.indices.firstOrNull { s.tiles[it] == want[gap] && it !in used }
        val tile = free ?: s.tiles.indices.first { t -> s.tiles[t] == want[gap] && used.indexOf(t).let { g -> g >= 0 && g !in s.given && (s.tiles[t] != want[g] || g > gap) } }
        val from = used.indexOf(tile); if (from >= 0) used[from] = -1
        used[gap] = tile
        return s.copy(slots = used, given = s.given + gap, hints = s.hints + 1)
    }

    fun shuffle(s: PicRiddleState): PicRiddleState {
        if (s.done) return s
        val order = s.tiles.indices.shuffled(Random(s.seed + s.tries * 31 + s.hints * 7 + s.slots.sumOf { it + 2 }))
        val where = order.withIndex().associate { (newI, oldI) -> oldI to newI }
        return s.copy(tiles = order.map { s.tiles[it] }, slots = s.slots.map { if (it < 0) -1 else where.getValue(it) })
    }

    fun stars(s: PicRiddleState) = when { s.hints == 0 && s.tries == 0 -> 3; s.hints <= 1 -> 2; else -> 1 }
    fun score(s: PicRiddleState) = (50 + s.r.letters.length * 5 - s.hints * 10 - s.tries * 5).coerceAtLeast(10)
}
