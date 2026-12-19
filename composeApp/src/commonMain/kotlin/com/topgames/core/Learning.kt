package com.topgames.core

import kotlin.random.Random

enum class LearnerBand(val label: String) {
    ALL("All"), TODDLER("2–3"), PRESCHOOL("4–5"), JUNIOR("6–8"), FAMILY("9+");

    companion object {
        fun from(key: String) = entries.firstOrNull { it.name == key } ?: ALL
    }
}

internal enum class Lesson(val label: String, val band: LearnerBand, val prompt: String) {
    FRIENDS("Find a friend", LearnerBand.TODDLER, "Find my twin"),
    SHADOW("Shadow play", LearnerBand.TODDLER, "Who made this shadow?"),
    BIG("Growing tall", LearnerBand.TODDLER, "Tap the biggest"),
    BASKETS("Berry pairs", LearnerBand.TODDLER, "Find the same bunch"),
    SMALL("Tiny tails", LearnerBand.TODDLER, "Tap the smallest"),
    SHAPES("Shape post", LearnerBand.TODDLER, "Which block fits?"),
    BUBBLES("Bubble steps", LearnerBand.TODDLER, "Pop biggest to smallest"),
    SOCKS("Lost socks", LearnerBand.TODDLER, "Find the matching sock"),
    TRAIL("Follow the trail", LearnerBand.TODDLER, "Tap in the same order"),
    WAKE("Sleepy friends", LearnerBand.TODDLER, "Wake the sleepy friend"),
    INSIDE("Basket buddies", LearnerBand.TODDLER, "Who is in the basket?"),
    FIREFLY("Firefly night", LearnerBand.TODDLER, "Find the glowing bug"),
    SNACK("Lunch box", LearnerBand.TODDLER, "Pick a fruit"),
    WEATHER("Weather bag", LearnerBand.TODDLER, "What will you need?"),
    GARDEN("First sprouts", LearnerBand.TODDLER, "Tap in growing order"),
    SHOAL("Follow the fish", LearnerBand.TODDLER, "Which way is it going?"),
    MEND("Fix my ride", LearnerBand.TODDLER, "Find the missing part"),
    HOMES("Animal homes", LearnerBand.TODDLER, "Where do I live?"),
    JUICE("Juice bar", LearnerBand.TODDLER, "Which glass has more?"),
    BRIDGE("Rainbow bridge", LearnerBand.TODDLER, "Fill the gap"),
    THREAD("Bead detective", LearnerBand.TODDLER, "Find the broken string"),
    SPOTS("Ladybird twins", LearnerBand.TODDLER, "Which wings match?"),
    RAIL("Little station", LearnerBand.TODDLER, "Shortest train first"),
    CUT("Fruit slices", LearnerBand.TODDLER, "Which fruit is it?"),
    STRING("Balloon trail", LearnerBand.TODDLER, "Find the star’s balloon"),
    BRUSH("Brush time", LearnerBand.TODDLER, "Which tooth needs a brush?"),
    MOOD("Feeling faces", LearnerBand.TODDLER, "Who feels the same?"),
    PAINT("Mix my paint", LearnerBand.TODDLER, "What colour will we make?"),
    TILT("See-saw pals", LearnerBand.TODDLER, "Who is lower down?"),
    TRIPS("Off we go", LearnerBand.TODDLER, "What travels here?"),
    MOONS("Moon glow", LearnerBand.TODDLER, "Dark to bright"),
    TRACKS("Tiny tracks", LearnerBand.TODDLER, "Who left these prints?"),
    BLOOM("Bee café", LearnerBand.TODDLER, "Find the open flower"),
    RAIN("Dry duck", LearnerBand.TODDLER, "Who is under cover?"),
    HATCH("Hello chick", LearnerBand.TODDLER, "Egg to chick"),
    SIGNAL("Ready to roll", LearnerBand.TODDLER, "Which car can go?"),
    SHARE("Bunny lunch", LearnerBand.TODDLER, "One carrot each"),
    KEY("Tiny locksmith", LearnerBand.TODDLER, "Which key fits?"),
    STACK("Build a tower", LearnerBand.TODDLER, "Widest block first"),
    SNAIL("Snail picnic", LearnerBand.TODDLER, "Find a clear path"),
    PARCEL("Birthday post", LearnerBand.TODDLER, "Lid and bow together"),
    MELT("Ice to water", LearnerBand.TODDLER, "Ice first, puddle last"),
    HIDE("Kitten grove", LearnerBand.TODDLER, "Cat between the trees"),
    WINGS("Butterfly mirror", LearnerBand.TODDLER, "Find matching wings"),
    WISH("Make a wish", LearnerBand.TODDLER, "All candles out"),
    ZIP("Zip it up", LearnerBand.TODDLER, "Find the zipped coat"),
    DIVE("Pond divers", LearnerBand.TODDLER, "Fish under the water"),
    BEAM("Harbour lights", LearnerBand.TODDLER, "Light up the boat"),
    TUNNEL("Tunnel trip", LearnerBand.TODDLER, "From outside to inside"),
    LID("Kitchen lids", LearnerBand.TODDLER, "Find a lid that fits"),
    ROPE("Teddy rescue", LearnerBand.TODDLER, "Find the unbroken rope"),
    CORN("Popcorn time", LearnerBand.TODDLER, "From seed to popcorn"),
    PENCIL("Ready to draw", LearnerBand.TODDLER, "Which pencil has a point?"),
    POUR("Catch the drops", LearnerBand.TODDLER, "Which cup fills up?"),
    ROLL("Roll down the hill", LearnerBand.TODDLER, "Find the round toy"),
    SLIDE("Playground slide", LearnerBand.TODDLER, "From top to bottom"),
    FLAG("Flag makers", LearnerBand.TODDLER, "Find the missing flag"),
    ORBIT("Blast off", LearnerBand.TODDLER, "From the ground to space"),
    BALANCE("Fruit scales", LearnerBand.TODDLER, "Find the level scales"),
    POST("Letter time", LearnerBand.TODDLER, "Which slot is wide enough?"),
    DRUM("Tiny drummer", LearnerBand.TODDLER, "One beat for each dot"),
    WINDOW("Owl hotel", LearnerBand.TODDLER, "Light the owl’s room"),
    TOSS("Ring toss", LearnerBand.TODDLER, "Find the ring on the peg"),
    SNOW("Snow friend", LearnerBand.TODDLER, "Build a snowman"),
    BREEZE("Wind patrol", LearnerBand.TODDLER, "Which way is the wind?"),
    CUPCAKE("Cupcake shop", LearnerBand.TODDLER, "Decorate a cupcake"),
    MIRROR("Lake mirror", LearnerBand.TODDLER, "Find the true reflection"),
    LADDER("Kitten rescue", LearnerBand.TODDLER, "Which ladder reaches?"),
    TOOL("Little helpers", LearnerBand.TODDLER, "Which tool do we need?"),
    WASH("Clean paws", LearnerBand.TODDLER, "Wash the muddy paw"),
    STARS("Star trails", LearnerBand.TODDLER, "Match the star path"),
    PIPE("Little plumber", LearnerBand.TODDLER, "Join the water pipes"),
    MISSING("Toy detective", LearnerBand.TODDLER, "Which toy is missing?"),
    FLOAT("Bath boats", LearnerBand.TODDLER, "Which boat is floating?"),
    APPLE("Crunch time", LearnerBand.TODDLER, "Eat the apple in order"),
    STOOL("Where’s my ball?", LearnerBand.TODDLER, "Find the ball under the stool"),
    WHEEL("Wheel workshop", LearnerBand.TODDLER, "Find the unbroken wheel"),
    BEADS("Tiny abacus", LearnerBand.TODDLER, "Match the number of beads"),
    FLUTE("Pipes in a row", LearnerBand.TODDLER, "Tap from shortest to tallest"),
    HELMET("Helmet check", LearnerBand.TODDLER, "Who is wearing a helmet?"),
    CASTLE("Sandcastle day", LearnerBand.TODDLER, "Build a sandcastle"),
    PUPPY("Puppy paths", LearnerBand.TODDLER, "Which path goes to the bone?"),
    ZOOM("Toy close-up", LearnerBand.TODDLER, "Which toy can you see?"),
    PEG("Laundry day", LearnerBand.TODDLER, "Which towel is pegged up?"),
    ROBOT("Robot recharge", LearnerBand.TODDLER, "Empty to full"),
    PATCH("Teddy mender", LearnerBand.TODDLER, "Whose patch covers the tear?"),
    POTTERY("Clay studio", LearnerBand.TODDLER, "Make a pot"),
    LUGGAGE("Lost luggage", LearnerBand.TODDLER, "Which bag matches the ticket?"),
    KITE("Kite strings", LearnerBand.TODDLER, "Which kite is tied to the reel?"),
    PEAS("Pea pod pals", LearnerBand.TODDLER, "Fill the empty spaces"),
    BOOKMARK("Story time", LearnerBand.TODDLER, "Which book has a ribbon inside?"),
    YARN("Yarn ball", LearnerBand.TODDLER, "Wind up the yarn"),
    TENT("Camp out", LearnerBand.TODDLER, "Put up a tent"),
    LANTERN("Lantern parade", LearnerBand.TODDLER, "Which lanterns are glowing?"),
    JELLY("Jelly race", LearnerBand.TODDLER, "Find the longest arms"),
    WELLIES("Welly walk", LearnerBand.TODDLER, "Find the boots pointing apart"),
    GLIDER("Paper wings", LearnerBand.TODDLER, "Fold a paper plane"),
    SCOOPS("Ice cream café", LearnerBand.TODDLER, "Make this ice cream"),
    PERCH("Perch pals", LearnerBand.TODDLER, "Which bird is lowest?"),
    PICNIC_RUG("Picnic rug", LearnerBand.TODDLER, "Which rug has twins?"),
    MARBLE_RUN("Marble run", LearnerBand.TODDLER, "Find the unbroken track"),
    CHRYSALIS("Butterfly day", LearnerBand.TODDLER, "Grow a butterfly"),
    BISCUIT("Biscuit tin", LearnerBand.TODDLER, "Which biscuit fits the hole?"),
    BELLS("Bell parade", LearnerBand.TODDLER, "One bell for each ribbon"),
    SUNFLOWERS("Sunny patch", LearnerBand.TODDLER, "Which flower has more leaves?"),
    ODD("Spot the visitor", LearnerBand.PRESCHOOL, "Which one is different?"),
    PATTERN("Animal parade", LearnerBand.PRESCHOOL, "Who comes next?"),
    COUNT("Count the berries", LearnerBand.PRESCHOOL, "How many berries?"),
    LETTERS("Letter pairs", LearnerBand.PRESCHOOL, "Find the little letter"),
    MEMORY("Hide and seek", LearnerBand.PRESCHOOL, "Who was hiding here?"),
    NEXT("Alphabet train", LearnerBand.JUNIOR, "Which letter comes next?"),
    SUM("Add it up", LearnerBand.JUNIOR, "How many altogether?"),
    TAKE("Take away", LearnerBand.JUNIOR, "How many are left?"),
    STEPS("Number trail", LearnerBand.JUNIOR, "What comes next?"),
    ORDER("Staircase", LearnerBand.JUNIOR, "Tap from lowest to highest"),
    MORE("Picnic time", LearnerBand.TODDLER, "Tap the most berries"),
    INITIAL("First letter", LearnerBand.PRESCHOOL, "Which letter starts my name?"),
    DOTS("Fill the basket", LearnerBand.PRESCHOOL, "Find this many berries"),
    WORDS("Animal words", LearnerBand.JUNIOR, "Find my name"),
    SPELL("Missing letter", LearnerBand.JUNIOR, "Fill in the missing letter"),
    TIMES("Times tables", LearnerBand.JUNIOR, "How many altogether?"),
    CLOCK("Tell the time", LearnerBand.JUNIOR, "What time is it?"),
    DIVIDE("Fair shares", LearnerBand.FAMILY, "Divide into equal groups"),
    GAP("Mystery number", LearnerBand.FAMILY, "Find the missing number"),
    PERCENT("Percentages", LearnerBand.FAMILY, "Find the value"),
    REVERSE("Countdown", LearnerBand.FAMILY, "Keep counting backwards"),
    MIX("Mental maths", LearnerBand.FAMILY, "Solve the sum"),
    SCRAMBLE("Word scramble", LearnerBand.FAMILY, "Which word uses these letters?")

}

internal enum class Picture { FACE, SHADOW, BERRIES, TYPE, CLOCK, SLOT, BLOCK, BUBBLE, SOCK, ASLEEP, IN_BASKET, BESIDE_BASKET, FIREFLY, LIT_FIREFLY, FRUIT, SKY, GEAR, PLANT, FISH, ARROW, VEHICLE, PART, CRITTER, HOME, GLASS, ARCH, STRIPE, THREAD, LADYBIRD, TRAIN, SLICE, STRINGS, BALLOON, TOOTH, FEELING, BEAR_MOOD, PAINT_PAIR, MIXED_PAINT, SEESAW, RIDER, ROUTE, RIDE, MOON, PRINT, WALKER, FLOWER, CANOPY, EGG, LIGHTS, CARROTS, LOCK, KEY, PLANK, SNAIL, PARCEL, MELT, HIDE, WINGS, WISH, ZIP, DIVE, BEAM, TUNNEL, POT, LID, ROPE, CORN, PENCIL, POUR, ROLL, SLIDE, FLAG, ORBIT, BALANCE, POST, DOTS, DRUM, OWL, WINDOW, TOSS, SNOW, WINDSOCK, WIND_ARROW, CUPCAKE, MIRROR, LADDER, JOB, TOOL, WASH, STARS, PIPE, TOY, FLOAT, APPLE, STOOL, WHEEL, BEADS, FLUTE, HELMET, CASTLE, PUPPY, ZOOM, PEG, ROBOT, PATCH, POTTERY, TICKET, LUGGAGE, KITE, POD, PEAS, BOOKMARK, YARN, TENT, STAR_ROW, LANTERN, JELLY, WELLIES, GLIDER, SCOOP_CARD, SCOOPS, PERCH, PICNIC_RUG, MARBLE_RUN, CHRYSALIS, CUTOUT, BISCUIT, RIBBONS, BELLS, SUNFLOWERS }
internal val animalNames = listOf("Fox", "Bear", "Rabbit", "Frog", "Mouse", "Lion")
internal data class LearningTile(
    val picture: Picture, val value: Int = 0, val label: String = "", val scale: Float = 1f
)
internal data class LearningRound(val clue: List<LearningTile>, val choices: List<LearningTile>, val answers: List<Int>)

/** All answers refer to positions after shuffling. No network or stored identity is needed. */
internal fun Lesson.round(step: Int, random: Random, level: Long = 1): LearningRound {
    // Ease into more options, then tighten the distinctions. The numerical ranges
    // are bounded for readability, while the sequence of boards has no final level.
    val difficulty = (level - 1).coerceIn(0, if (band == LearnerBand.FAMILY) 60 else 18).toInt()
    val n = when {
        band == LearnerBand.TODDLER -> if (step + 2 * difficulty < 4) 2 else 3
        this == Lesson.ODD || this == Lesson.PATTERN -> 3
        difficulty == 0 && step < 3 -> 2
        this == Lesson.WORDS || this == Lesson.SCRAMBLE || this == Lesson.CLOCK -> 3
        difficulty >= 3 && step + difficulty >= 7 -> 4
        else -> 3
    }
    fun text(s: String) = LearningTile(Picture.TYPE, label = s)
    fun face(i: Int) = LearningTile(Picture.FACE, i)
    fun berries(i: Int) = LearningTile(Picture.BERRIES, i)
    fun pick(clue: List<LearningTile>, options: List<LearningTile>): LearningRound {
        val indices = options.indices.shuffled(random)
        return LearningRound(clue, indices.map(options::get), listOf(indices.indexOf(0)))
    }
    fun number(clue: LearningTile, right: Int, range: IntRange): LearningRound {
        val near = (6 - difficulty / 2).coerceAtLeast(n)
        val wrong = range.filter { it != right && kotlin.math.abs(it - right) <= near }
        val choices = listOf(right) + (if (difficulty == 0 || wrong.size < n-1) range.filter { it != right } else wrong).shuffled(random).take(n-1)
        return pick(listOf(clue), choices.map { text(it.toString()) })
    }
    val pals = (0..5).shuffled(random).take(n).map(::face)
    val first = pals.first()
    return when (this) {
        Lesson.SHAPES -> {
            val shapes = (0..4).shuffled(random).take(n)
            pick(listOf(LearningTile(Picture.SLOT, shapes.first())), shapes.map { LearningTile(Picture.BLOCK, it) })
        }
        Lesson.BUBBLES -> {
            val sizes = if (n == 2) listOf(.5f, 1f) else listOf(.4f, .7f, 1f)
            val tiles = sizes.shuffled(random).map { LearningTile(Picture.BUBBLE, scale = it) }
            LearningRound(emptyList(), tiles, tiles.indices.sortedByDescending { tiles[it].scale })
        }
        Lesson.SOCKS -> {
            val socks = (0..5).shuffled(random).take(n).map { LearningTile(Picture.SOCK, it) }
            pick(listOf(socks.first()), socks)
        }
        Lesson.FIREFLY -> {
            val bugs = (0..4).shuffled(random).take(n).mapIndexed { index, colour ->
                LearningTile(if (index == 0) Picture.LIT_FIREFLY else Picture.FIREFLY, colour)
            }
            pick(emptyList(), bugs)
        }
        Lesson.SNACK -> {
            val fruit = LearningTile(Picture.FRUIT, random.nextInt(4))
            val other = listOf(
                LearningTile(Picture.SOCK, random.nextInt(6)),
                LearningTile(Picture.BLOCK, random.nextInt(5)),
                LearningTile(Picture.BUBBLE)
            ).shuffled(random)
            pick(emptyList(), listOf(fruit) + other.take(n - 1))
        }
        Lesson.WEATHER -> {
            val days = (0..2).shuffled(random).take(n)
            pick(listOf(LearningTile(Picture.SKY, days.first())), days.map { LearningTile(Picture.GEAR, it) })
        }
        Lesson.GARDEN -> {
            val colour = random.nextInt(4)
            val stages = if (n == 3) listOf(0, 1, 2) else listOf(0, 1, 2).shuffled(random).take(2)
            val tiles = stages.shuffled(random).map { LearningTile(Picture.PLANT, colour * 3 + it) }
            LearningRound(emptyList(), tiles, tiles.indices.sortedBy { tiles[it].value % 3 })
        }
        Lesson.HOMES, Lesson.BRIDGE -> {
            val homes = this == Lesson.HOMES
            val start = if (homes) 0 else 2
            val target = (start + step + 2 * ((level - 1) % 3).toInt()) % 3
            val values = listOf(target) + (0..2).filter { it != target }.shuffled(random).take(n - 1)
            val clue = LearningTile(if (homes) Picture.CRITTER else Picture.ARCH, target)
            pick(listOf(clue), values.map { LearningTile(if (homes) Picture.HOME else Picture.STRIPE, it) })
        }
        Lesson.JUICE -> {
            val fills = if (n == 2) listOf(1, random.nextInt(3, 5)) else listOf(1, 2, 4)
            val flavour = random.nextInt(4)
            pick(emptyList(), fills.reversed().map { LearningTile(Picture.GLASS, flavour * 5 + it) })
        }
        Lesson.THREAD -> {
            val shades = (0..3).shuffled(random)
            pick(emptyList(), List(n) { i -> LearningTile(Picture.THREAD, shades[i] * 2 + if (i == 0) 1 else 0) })
        }
        Lesson.KEY -> {
            val teeth = (1..3).shuffled(random).take(n)
            pick(listOf(LearningTile(Picture.LOCK, teeth.first())), teeth.map { LearningTile(Picture.KEY, it) })
        }
        Lesson.STACK -> {
            val widths = if (n == 2) listOf(1, 3) else listOf(1, 2, 3)
            val colours = (0..3).shuffled(random)
            val items = widths.shuffled(random).mapIndexed { i, width -> LearningTile(Picture.PLANK, colours[i] * 4 + width) }
            LearningRound(emptyList(), items, items.indices.sortedByDescending { items[it].value % 4 })
        }
        Lesson.LUGGAGE -> {
            // Two punched holes, with six possible arrangements on the same four marks.
            val pairs = listOf(3, 5, 6, 9, 10, 12).shuffled(random).take(n)
            pick(listOf(LearningTile(Picture.TICKET, pairs.first())), pairs.map { LearningTile(Picture.LUGGAGE, it) })
        }
        Lesson.PEAS -> {
            val amounts = (1..3).shuffled(random).take(n)
            pick(listOf(LearningTile(Picture.POD, amounts.first())), amounts.map { LearningTile(Picture.PEAS, it) })
        }
        Lesson.LANTERN -> {
            val lights = (1..6).shuffled(random).take(n)
            pick(listOf(LearningTile(Picture.STAR_ROW, lights.first())), lights.map { LearningTile(Picture.LANTERN, it) })
        }
        Lesson.BISCUIT, Lesson.BELLS -> {
            val shapes = this == Lesson.BISCUIT
            val values = (0..2).shuffled(random).take(n)
            val clue = LearningTile(if (shapes) Picture.CUTOUT else Picture.RIBBONS, values.first())
            pick(listOf(clue), values.map { LearningTile(if (shapes) Picture.BISCUIT else Picture.BELLS, it) })
        }
        Lesson.SUNFLOWERS -> {
            val leaves = (1..4).shuffled(random).take(n).sortedDescending()
            pick(emptyList(), leaves.map { LearningTile(Picture.SUNFLOWERS, it) })
        }
        Lesson.SCOOPS -> {
            // Each order contains two different decorations. A reversed order is a different cone.
            val orders = (0..8).filter { it / 3 != it % 3 }.shuffled(random).take(n)
            pick(listOf(LearningTile(Picture.SCOOP_CARD, orders.first())), orders.map { LearningTile(Picture.SCOOPS, it) })
        }
        Lesson.PERCH -> {
            val branches = (0..3).shuffled(random).take(n).sortedDescending()
            pick(emptyList(), branches.map { LearningTile(Picture.PERCH, it) })
        }
        Lesson.JELLY -> {
            val lengths = (0..3).shuffled(random).take(n).sortedDescending()
            pick(emptyList(), lengths.map { LearningTile(Picture.JELLY, it) })
        }
        Lesson.ZOOM -> {
            val toys = (0..3).shuffled(random).take(n)
            pick(listOf(LearningTile(Picture.ZOOM, toys.first())), toys.map { LearningTile(Picture.TOY, it) })
        }
        Lesson.BEADS -> {
            val counts = (1..(if (n == 2) 2 else 3)).shuffled(random)
            // Change the arrangement between the example and the answers.
            pick(listOf(LearningTile(Picture.BEADS, counts.first() + 3)), counts.map { LearningTile(Picture.BEADS, it) })
        }
        Lesson.MISSING -> {
            val toys = (0..3).shuffled(random).take(n).map { LearningTile(Picture.TOY, it) }
            pick(toys.drop(1), toys)
        }
        Lesson.STARS -> {
            val paths = (0..4).shuffled(random).take(n).map { LearningTile(Picture.STARS, it) }
            pick(listOf(paths.first()), paths)
        }
        Lesson.TOOL -> {
            val jobs = (0..2).shuffled(random).take(n)
            pick(listOf(LearningTile(Picture.JOB, jobs.first())),
                jobs.map { LearningTile(Picture.TOOL, it) })
        }
        Lesson.WINDOW -> {
            val rooms = (0..3).shuffled(random).take(n)
            pick(listOf(LearningTile(Picture.OWL, rooms.first())),
                rooms.map { LearningTile(Picture.WINDOW, it) })
        }
        Lesson.BREEZE -> {
            // Begin with opposite winds. Add a still, hanging sock as a third case.
            val directions = (0 until n).shuffled(random)
            pick(listOf(LearningTile(Picture.WINDSOCK, directions.first())),
                directions.map { LearningTile(Picture.WIND_ARROW, it) })
        }
        Lesson.DRUM -> {
            val colour = random.nextInt(4) * 3
            val counts = (0..2).shuffled(random).take(n)
            pick(listOf(LearningTile(Picture.DOTS, counts.first())),
                counts.map { LearningTile(Picture.DRUM, colour + it) })
        }
        Lesson.FLAG -> {
            // Follow the motif on a short line of pennants. All flags use the same fabric.
            val fabric = random.nextInt(4) * 3
            val order = (0..2).shuffled(random)
            val flags = order.take(n).map { LearningTile(Picture.FLAG, fabric + it) }
            val clue = if (n == 2) listOf(flags[0], flags[0])
                       else listOf(flags[1], flags[0], flags[1])
            pick(clue, flags)
        }
        Lesson.LID -> {
            val size = random.nextInt(3)
            val colour = random.nextInt(4) * 3
            val widths = listOf(size) + (0..2).filter { it != size }.shuffled(random).take(n - 1)
            pick(listOf(LearningTile(Picture.POT, colour + size)), widths.map { LearningTile(Picture.LID, colour + it) })
        }
        Lesson.ZIP, Lesson.DIVE, Lesson.BEAM, Lesson.ROPE, Lesson.PENCIL, Lesson.POUR, Lesson.ROLL,
        Lesson.MARBLE_RUN, Lesson.WELLIES, Lesson.PICNIC_RUG, Lesson.BOOKMARK, Lesson.PATCH, Lesson.KITE, Lesson.HELMET, Lesson.PUPPY, Lesson.PEG, Lesson.STOOL, Lesson.WHEEL, Lesson.PIPE, Lesson.FLOAT, Lesson.MIRROR, Lesson.LADDER, Lesson.BALANCE, Lesson.POST, Lesson.TOSS -> {
            val picture = when (this) {
                Lesson.ZIP -> Picture.ZIP
                Lesson.DIVE -> Picture.DIVE
                Lesson.MARBLE_RUN -> Picture.MARBLE_RUN
                Lesson.WELLIES -> Picture.WELLIES
                Lesson.PICNIC_RUG -> Picture.PICNIC_RUG
                Lesson.BOOKMARK -> Picture.BOOKMARK
                Lesson.PATCH -> Picture.PATCH
                Lesson.KITE -> Picture.KITE
                Lesson.HELMET -> Picture.HELMET
                Lesson.PUPPY -> Picture.PUPPY
                Lesson.PEG -> Picture.PEG
                Lesson.STOOL -> Picture.STOOL
                Lesson.WHEEL -> Picture.WHEEL
                Lesson.PIPE -> Picture.PIPE
                Lesson.FLOAT -> Picture.FLOAT
                Lesson.MIRROR -> Picture.MIRROR
                Lesson.LADDER -> Picture.LADDER
                Lesson.TOSS -> Picture.TOSS
                Lesson.BALANCE -> Picture.BALANCE
                Lesson.POST -> Picture.POST
                Lesson.POUR -> Picture.POUR
                Lesson.ROLL -> Picture.ROLL
                Lesson.ROPE -> Picture.ROPE
                Lesson.PENCIL -> Picture.PENCIL
                else -> Picture.BEAM
            }
            val colour = random.nextInt(4)
            val states = listOf(0) + listOf(1, 2).shuffled(random).take(n - 1)
            pick(emptyList(), states.map { LearningTile(picture, colour * 3 + it) })
        }
        Lesson.CHRYSALIS, Lesson.GLIDER, Lesson.YARN, Lesson.TENT, Lesson.POTTERY, Lesson.CASTLE, Lesson.ROBOT, Lesson.APPLE, Lesson.FLUTE, Lesson.WASH, Lesson.CUPCAKE, Lesson.SNOW, Lesson.ORBIT, Lesson.SLIDE, Lesson.CORN, Lesson.TUNNEL -> {
            val stages = if (n == 2) listOf(0, 2) else listOf(0, 1, 2)
            val colour = random.nextInt(4)
            val picture = when (this) {
                Lesson.CHRYSALIS -> Picture.CHRYSALIS
                Lesson.GLIDER -> Picture.GLIDER
                Lesson.YARN -> Picture.YARN
                Lesson.TENT -> Picture.TENT
                Lesson.POTTERY -> Picture.POTTERY
                Lesson.CASTLE -> Picture.CASTLE
                Lesson.ROBOT -> Picture.ROBOT
                Lesson.APPLE -> Picture.APPLE
                Lesson.FLUTE -> Picture.FLUTE
                Lesson.WASH -> Picture.WASH
                Lesson.CUPCAKE -> Picture.CUPCAKE
                Lesson.SNOW -> Picture.SNOW
                Lesson.ORBIT -> Picture.ORBIT
                Lesson.SLIDE -> Picture.SLIDE
                Lesson.CORN -> Picture.CORN
                else -> Picture.TUNNEL
            }
            val items = stages.shuffled(random).map { LearningTile(picture, colour * 3 + it) }
            LearningRound(emptyList(), items, items.indices.sortedBy { items[it].value % 3 })
        }
        Lesson.MELT -> {
            val stages = if (n == 2) listOf(0, 2) else listOf(0, 1, 2)
            val tray = random.nextInt(4)
            val items = stages.shuffled(random).map { LearningTile(Picture.MELT, tray * 3 + it) }
            LearningRound(emptyList(), items, items.indices.sortedBy { items[it].value % 3 })
        }
        Lesson.WINGS -> {
            val spots = random.nextInt(1, 4)
            val counts = listOf(spots) + (1..3).filter { it != spots }.shuffled(random).take(n - 1)
            pick(emptyList(), counts.map { LearningTile(Picture.WINGS, spots * 10 + it) })
        }
        Lesson.HIDE, Lesson.WISH -> {
            val picture = if (this == Lesson.HIDE) Picture.HIDE else Picture.WISH
            val palette = random.nextInt(4)
            val states = listOf(0) + listOf(1, 2).shuffled(random).take(n - 1)
            pick(emptyList(), states.map { LearningTile(picture, palette * 3 + it) })
        }
        Lesson.SNAIL, Lesson.PARCEL -> {
            val picture = if (this == Lesson.SNAIL) Picture.SNAIL else Picture.PARCEL
            val colours = (0..3).shuffled(random)
            val states = listOf(0) + listOf(1, 2).shuffled(random).take(n - 1)
            pick(emptyList(), states.mapIndexed { i, state -> LearningTile(picture, colours[i] * 3 + state) })
        }
        Lesson.RAIN, Lesson.SIGNAL -> {
            // The scene can change colour without changing which action is correct.
            val picture = if (this == Lesson.RAIN) Picture.CANOPY else Picture.LIGHTS
            val colours = (0..3).shuffled(random)
            val states = listOf(0) + listOf(1, 2).shuffled(random).take(n - 1)
            pick(emptyList(), states.mapIndexed { i, state -> LearningTile(picture, colours[i] * 3 + state) })
        }
        Lesson.HATCH -> {
            val stages = if (n == 2) listOf(0, 2) else listOf(0, 1, 2)
            val shade = random.nextInt(3)
            val items = stages.shuffled(random).map { LearningTile(Picture.EGG, 3 * shade + it) }
            LearningRound(emptyList(), items, items.indices.sortedBy { items[it].value % 3 })
        }
        Lesson.SHARE -> {
            val guests = 2 + random.nextInt(2)
            val counts = listOf(guests) + listOf(guests - 1, guests + 1).shuffled(random).take(n - 1)
            pick(emptyList(), counts.map { LearningTile(Picture.CARROTS, guests * 5 + it) })
        }
        Lesson.TRIPS, Lesson.TRACKS -> {
            val travel = this == Lesson.TRIPS
            val clue = if (travel) Picture.ROUTE else Picture.PRINT
            val option = if (travel) Picture.RIDE else Picture.WALKER
            val target = ((level - 1) % 3 + step).toInt() % 3
            val rest = (0..2).filterNot { it == target }.shuffled(random).take(n - 1)
            pick(listOf(LearningTile(clue, target)), (listOf(target) + rest).map { LearningTile(option, it) })
        }
        Lesson.MOONS -> {
            val phases = if (n == 2) listOf(0, 3) else (0..3).shuffled(random).take(3)
            val moons = phases.shuffled(random).map { LearningTile(Picture.MOON, it) }
            LearningRound(emptyList(), moons, moons.indices.sortedBy { moons[it].value })
        }
        Lesson.BLOOM -> {
            val colours = (0..3).shuffled(random).take(n)
            pick(emptyList(), colours.mapIndexed { i, colour ->
                LearningTile(Picture.FLOWER, colour + if (i == 0) 4 else 0)
            })
        }
        Lesson.BRUSH -> {
            val clean = (0..2).shuffled(random).take(n - 1)
            val stained = 3 + random.nextInt(3)
            pick(emptyList(), (listOf(stained) + clean).map { LearningTile(Picture.TOOTH, it) })
        }
        Lesson.MOOD, Lesson.PAINT -> {
            val target = (step + ((level - 1) % 3).toInt()) % 3
            val others = (0..2).filterNot { it == target }.shuffled(random).take(n - 1)
            val faceGame = this == Lesson.MOOD
            val clue = if (faceGame) Picture.FEELING else Picture.PAINT_PAIR
            val choice = if (faceGame) Picture.BEAR_MOOD else Picture.MIXED_PAINT
            pick(listOf(LearningTile(clue, target)), (listOf(target) + others).map { LearningTile(choice, it) })
        }
        Lesson.TILT -> {
            // Both animals can sit on either side and either end can be lower.
            val left = random.nextInt(2)
            val right = 1 - left
            val low = random.nextInt(2)
            pick(listOf(LearningTile(Picture.SEESAW, left * 2 + low)),
                (if (low == 0) listOf(left, right) else listOf(right, left)).map { LearningTile(Picture.RIDER, it) })
        }
        Lesson.SPOTS -> {
            // Each wing has one to three spots. Only one pair is symmetric.
            val dots = (1..3).shuffled(random)
            val pairs = listOf(dots[0] to dots[0], dots[1] to dots[2], dots[0] to dots[1])
            pick(emptyList(), pairs.take(n).map { (a, b) -> LearningTile(Picture.LADYBIRD, 10 * a + b) })
        }
        Lesson.RAIL -> {
            val lengths = if (n == 2) listOf(1, 3) else listOf(1, 2, 3)
            val colour = random.nextInt(4)
            val trains = lengths.shuffled(random).map { LearningTile(Picture.TRAIN, colour * 4 + it) }
            LearningRound(emptyList(), trains, trains.indices.sortedBy { trains[it].value })
        }
        Lesson.CUT -> {
            val target = (step + 2 * ((level - 1) % 3).toInt()) % 3
            val values = listOf(target) + (0..2).filter { it != target }.shuffled(random).take(n - 1)
            pick(listOf(LearningTile(Picture.SLICE, target)), values.map { LearningTile(Picture.FRUIT, it) })
        }
        Lesson.STRING -> {
            // The lower star can be on either side of the balloon. Follow the curved cord.
            val target = random.nextInt(n)
            val answers = listOf(target) + (0 until n).filter { it != target }.shuffled(random)
            val clue = LearningTile(Picture.STRINGS, 10 * n + target + 3 * random.nextInt(2))
            pick(listOf(clue), answers.map { LearningTile(Picture.BALLOON, it) })
        }
        Lesson.SHOAL -> {
            // The first questions use left and right as a pair. Later add vertical travel.
            val directions = if (n == 2) listOf(0, 2).shuffled(random) else (0..3).shuffled(random).take(n)
            val fish = LearningTile(Picture.FISH, random.nextInt(4) * 4 + directions.first())
            pick(listOf(fish), directions.map { LearningTile(Picture.ARROW, it) })
        }
        Lesson.MEND -> {
            // Rotate the target across five-question boundaries. Keep colour, distractors
            // and answer positions seeded so reopening a question restores the same board.
            val target = (step + 2 * ((level - 1) % 3).toInt()) % 3
            val rides = listOf(target) + (0..2).filter { it != target }.shuffled(random).take(n - 1)
            val vehicle = LearningTile(Picture.VEHICLE, random.nextInt(4) * 3 + rides.first())
            pick(listOf(vehicle), rides.map { LearningTile(Picture.PART, it) })
        }
        Lesson.WAKE -> pick(emptyList(), pals.mapIndexed { i, pal ->
            if (i == 0) pal.copy(picture = Picture.ASLEEP) else pal
        })
        Lesson.INSIDE -> pick(emptyList(), pals.mapIndexed { i, pal ->
            pal.copy(picture = if (i == 0) Picture.IN_BASKET else Picture.BESIDE_BASKET)
        })
        Lesson.TRAIL -> {
            val order = pals.indices.shuffled(random)
            LearningRound(order.map { pals[it] }, pals, order)
        }
        Lesson.FRIENDS, Lesson.MEMORY -> pick(listOf(first), pals)
        Lesson.SHADOW -> pick(listOf(first.copy(picture = Picture.SHADOW)), pals)
        Lesson.BIG, Lesson.SMALL -> {
            val gap = (.31f - .009f * difficulty).coerceAtLeast(.17f)
            val scales = if (n == 2) listOf(1f, .46f) else listOf(1f, 1f-gap, 1f-gap*2)
            pick(emptyList(), (if (this == Lesson.BIG) scales else scales.reversed()).map { first.copy(scale = it) })
        }
        Lesson.BASKETS -> {
            val bunches = (1..minOf(9, 3+difficulty)).shuffled(random).take(n).map(::berries)
            pick(listOf(bunches.first()), bunches)
        }
        Lesson.ODD -> pick(emptyList(), listOf(first, pals[1], pals[1]))
        Lesson.PATTERN -> {
            val b = pals[1]
            pick(if (step % 2 == 0) listOf(first,b,first,b,text("?")) else listOf(b,first,first,b,text("?")), pals)
        }
        Lesson.COUNT -> {
            val count = random.nextInt(1, minOf(10, 5 + difficulty))
            number(berries(count), count, 1..9)
        }
        Lesson.LETTERS, Lesson.NEXT -> {
            val letter = random.nextInt(if (this == Lesson.LETTERS) 26 else 24)
            val lower = this == Lesson.LETTERS
            val right = if (lower) letter else letter + 2
            val options = listOf(right) + (0..25).filter { it != right }.shuffled(random).take(n-1)
            val clue = if (lower) ('A' + letter).toString() else "${'A' + letter}   ${'B' + letter}   ?"
            pick(listOf(text(clue)), options.map { text(((if (lower) 'a' else 'A') + it).toString()) })
        }
        Lesson.SUM, Lesson.TAKE -> {
            val x = random.nextInt(1, 10 + difficulty)
            val y = random.nextInt(1, 10 + difficulty / 2)
            if (this == Lesson.SUM) number(text("$x + $y"), x + y, 2..(18 + 2*difficulty))
            else number(text("${x+y} − $x"), y, 1..(10 + difficulty))
        }
        Lesson.STEPS -> {
            val x = random.nextInt(1, 8 + difficulty)
            val d = random.nextInt(1, minOf(11, 3 + difficulty))
            number(text("$x  ${x+d}  ${x+2*d}  ?"), x + 3*d, 4..(10 + difficulty + d*3))
        }
        Lesson.MORE -> pick(emptyList(), (1..minOf(9, 4+difficulty)).shuffled(random).take(n).sortedDescending().map(::berries))
        Lesson.INITIAL, Lesson.WORDS, Lesson.SPELL -> {
            val name = animalNames[first.value].uppercase()
            if (this == Lesson.WORDS) pick(listOf(first), pals.map { text(animalNames[it.value]) })
            else {
                val pos = if (this == Lesson.INITIAL) 0 else random.nextInt(name.length)
                val missing = name[pos]
                val clue = if (this == Lesson.INITIAL) listOf(first) else listOf(first, text(name.replaceRange(pos, pos + 1, "_")))
                val letters = listOf(missing) + ('A'..'Z').filter { it != missing }.shuffled(random).take(n-1)
                pick(clue, letters.map { text(it.toString()) })
            }
        }
        Lesson.DOTS -> {
            val values = (1..minOf(9, 4+difficulty)).shuffled(random).take(n)
            pick(listOf(text(values.first().toString())), values.map(::berries))
        }
        Lesson.TIMES -> {
            val x = if (difficulty < 2) listOf(2,3,5,10)[step % 4] else random.nextInt(2, 7 + minOf(6, difficulty))
            val y = random.nextInt(1, 11)
            pick(listOf(text("$x × $y")), listOf(x*y, x*(y+1), x*(y-1), x*(y+2)).take(n).map { text(it.toString()) })
        }
        Lesson.CLOCK -> {
            val hours = (1..12).shuffled(random).take(n)
            pick(listOf(LearningTile(Picture.CLOCK, hours.first())), hours.map { text("$it:00") })
        }
        Lesson.DIVIDE, Lesson.GAP, Lesson.PERCENT, Lesson.REVERSE, Lesson.MIX -> {
            val a = random.nextInt(2, 11 + difficulty)
            val b = random.nextInt(2, 9 + difficulty)
            val c = random.nextInt(2, 10 + difficulty * 5)
            val (prompt, solution) = when (this) {
                Lesson.DIVIDE -> "${a*b} ÷ $b" to a
                Lesson.GAP -> "$a + ? = ${a+c}" to c
                Lesson.PERCENT -> {
                    val percent = listOf(10, 20, 25, 50, 75)[random.nextInt(5)]
                    "$percent% of ${c*20}" to (percent*c/5)
                }
                Lesson.REVERSE -> "${c+3*a}  ${c+2*a}  ${c+a}  ?" to c
                else -> "$a × $b + $c" to (a*b+c)
            }
            number(text(prompt), solution, (solution-5).coerceAtLeast(1)..(solution+5))
        }
        Lesson.SCRAMBLE -> {
            val group = if (difficulty < 3) listOf("trail","coast","float","chair","paint","dream","tiger","brush","dance","ocean")
                else listOf("planet","rocket","valley","island","bucket","silver","travel","picnic","bridge","garden")
            val choices = group.shuffled(random).take(n)
            val right = choices.first()
            var shuffled = right.toList().shuffled(random).joinToString("")
            if (shuffled == right) shuffled = right.reversed()
            pick(listOf(text(shuffled.uppercase())), choices.map { text(it) })
        }
        Lesson.ORDER -> {
            val values = (1..(10 + difficulty*5)).shuffled(random).take(n)
            LearningRound(emptyList(), values.map { text(it.toString()) }, values.indices.sortedBy { values[it] })
        }
    }
}

internal fun TopGamesConfig.learnerProgress(lesson: Lesson): Long =
    learnerSteps[lesson.name]?.coerceAtLeast(0L) ?: 0L

internal fun practiceKey(activity: String) = "learner_practice_$activity"

internal fun Lesson.question(completed: Long) = question(completed, false)
internal fun Lesson.question(completed: Long, practice: Boolean): LearningRound {
    val seed = completed * 7919L + name.hashCode() * 104729L + if (practice) 3571L else 0L
    return round((completed % 5).toInt(), Random(seed), completed / 5 + 1)
}

internal enum class PlayTable(val label: String, val band: LearnerBand, val art: Int) {
    CALL("Forest phone", LearnerBand.TODDLER, 0),
    DRAW("Glow drawing", LearnerBand.TODDLER, 2),
    ECHO("Echo band", LearnerBand.PRESCHOOL, 3)
}

internal fun echoSequence(stage: Long) = echoSequence(stage, false)
internal fun echoSequence(stage: Long, practice: Boolean): List<Int> {
    val random = Random(stage * 104729L + if (practice) 587L else 27L)
    return List(2 + minOf(8L, stage / 2).toInt()) { random.nextInt(if (stage < 2) 3 else 4) }
}
