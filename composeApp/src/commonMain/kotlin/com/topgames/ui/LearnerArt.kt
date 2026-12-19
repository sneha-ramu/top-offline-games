package com.topgames.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.topgames.core.*

internal val forestInk = Color(0xFF173C45)
private val fur = listOf(0xFFE88242, 0xFFB86C48, 0xFFB174CF, 0xFF42AD88, 0xFF73ABDE, 0xFFEAA039)


private val swimDirections = listOf("right", "down", "left", "up")

internal fun LearningTile.description(): String = when (picture) {
    Picture.FACE -> animalNames[value] + when {
        scale <= .5f -> ", small"
        scale < 1f -> ", medium"
        else -> ", full size"
    }
    Picture.SHADOW -> "Silhouette of a ${animalNames[value].lowercase()}"
    Picture.BERRIES -> if (value == 1) "One berry" else "$value berries"
    Picture.CLOCK -> "Clock showing $value o’clock"
    Picture.SLOT -> "Opening shaped like a ${shapeNames[value]}"
    Picture.BLOCK -> shapeNames[value]
    Picture.BUBBLE -> if (scale > .85f) "Big bubble" else if (scale > .55f) "Medium bubble" else "Small bubble"
    Picture.SOCK -> sockNames[value]
    Picture.CRITTER -> listOf("Blue bird", "Honeybee", "Spider")[value]
    Picture.HOME -> listOf("A nest of twigs", "A beehive", "A spider web")[value]
    Picture.GLASS -> listOf("", "Quarter full glass", "Half full glass", "Three-quarter full glass", "Full glass")[value % 5]
    Picture.ARCH -> "Rainbow with a gap in the ${rainbowNames[value]} stripe"
    Picture.STRIPE -> rainbowNames[value]
    Picture.THREAD -> if (value % 2 == 1) "Broken string of beads" else "Unbroken string of beads, pattern ${value / 2 + 1}"
    Picture.LOCK -> if (value == 1) "Lock with one slot" else "Lock with $value slots"
    Picture.KEY -> if (value == 1) "Key with one tooth" else "Key with $value teeth"
    Picture.PLANK -> listOf("", "Narrow", "Medium", "Wide")[value % 4] + " block"
    Picture.SNAIL -> listOf("Clear path to the leaf", "Stone near the snail", "Stone near the leaf")[value % 3]
    Picture.PARCEL -> listOf("Box with lid and bow", "Box without a bow", "Open box with a bow beside it")[value % 3]
    Picture.POUR -> listOf("Cup under the drops", "Cup left of the drops", "Cup right of the drops")[value % 3]
    Picture.ROLL -> listOf("Round ball", "Square block", "Triangular block")[value % 3]
    Picture.SLIDE -> listOf("Bunny at the top", "Bunny halfway down", "Bunny on the grass")[value % 3]
    Picture.FLAG -> listOf("Flag with a dot", "Flag with stripes", "Flag with a cross")[value % 3]
    Picture.WELLIES -> listOf("Toes pointing apart", "Both toes pointing left", "Both toes pointing right")[value % 3]
    Picture.MARBLE_RUN -> listOf("Complete track", "Gap near the marble", "Gap near the cup")[value % 3]
    Picture.CHRYSALIS -> listOf("Caterpillar", "Chrysalis", "Butterfly")[value % 3]
    Picture.BISCUIT, Picture.CUTOUT -> {
        val form = listOf("Star", "Round", "Square")[value]
        if (picture == Picture.CUTOUT) "$form opening" else "$form biscuit"
    }
    Picture.BELLS -> if (value == 0) "One bell" else "${value + 1} bells"
    Picture.RIBBONS -> if (value == 0) "One ribbon" else "${value + 1} ribbons"
    Picture.SUNFLOWERS -> if (value == 1) "One leaf" else "$value leaves"
    Picture.GLIDER -> listOf("Sheet of paper", "Corners folded in", "Paper plane with wings")[value % 3]
    Picture.SCOOP_CARD, Picture.SCOOPS -> {
        val symbols = listOf("star", "circle", "square")
        "${symbols[value / 3]} above ${symbols[value % 3]}"
    }
    Picture.PERCH -> "Bird on branch ${value + 1} from the top"
    Picture.PICNIC_RUG -> {
        val symbols = listOf("star", "circle", "square")
        "Rug with ${symbols[value / 3 % 3]} and ${symbols[(value / 3 + value % 3) % 3]}"
    }
    Picture.BOOKMARK -> listOf("Ribbon inside book", "Ribbon to the left of book", "Ribbon to the right of book")[value % 3]
    Picture.YARN -> listOf("Loose yarn", "Small ball of yarn", "Large ball of yarn")[value % 3]
    Picture.TENT -> listOf("Tent poles on the grass", "Standing poles", "Covered tent")[value % 3]
    Picture.STAR_ROW, Picture.LANTERN -> {
        val lights = listOf("left", "middle", "right").filterIndexed { i, _ -> (value and (1 shl i)) != 0 }
        "Stars on the " + lights.joinToString(" and ")
    }
    Picture.JELLY -> "Jellyfish with " + listOf("tiny", "short", "long", "very long")[value] + " arms"
    Picture.PATCH -> listOf("Patch covers the tear", "Patch left of the tear", "Patch right of the tear")[value % 3]
    Picture.POTTERY -> listOf("Ball of clay", "Plain clay pot", "Painted pot")[value % 3]
    Picture.TICKET, Picture.LUGGAGE -> {
        val item = if (picture == Picture.TICKET) "Ticket" else "Bag"
        val holes = (0..3).filter { value and (1 shl it) != 0 }.joinToString(" and ") { (it + 1).toString() }
        "$item with holes at $holes from the left"
    }
    Picture.KITE -> listOf("String tied to the reel", "String broken in the middle", "String ends beside the reel")[value % 3]
    Picture.POD -> if (value == 1) "One space in the pod" else "$value spaces in the pod"
    Picture.PEAS -> if (value == 1) "One pea" else "$value peas"
    Picture.HELMET -> listOf("Helmet on head", "Helmet beside the rider", "Helmet above the rider")[value % 3]
    Picture.CASTLE -> listOf("Pile of sand", "Sand tower", "Finished castle with a flag")[value % 3]
    Picture.PUPPY -> listOf("Path to the bone", "Path to a ball", "Path to a flower")[value % 3]
    Picture.ZOOM -> listOf("Curved stripes", "Two triangles with a red seam", "Wheel and a window", "A handle above an oval")[value]
    Picture.PEG -> listOf("Peg holding the towel", "Peg beside the towel", "Towel below the line")[value % 3]
    Picture.ROBOT -> listOf("Empty battery", "One bar", "Three bars")[value % 3]
    Picture.APPLE -> listOf("Whole apple", "Apple with one side eaten", "Apple core")[value % 3]
    Picture.STOOL -> listOf("Ball under the stool", "Ball on the stool", "Ball beside the stool")[value % 3]
    Picture.WHEEL -> listOf("Complete tyre", "Tyre with a gap at the top", "Tyre with a gap at the bottom")[value % 3]
    Picture.BEADS -> (if (value > 3) "Across" else "Up") + " · " + listOf("one bead", "two beads", "three beads")[(value - 1) % 3]
    Picture.FLUTE -> listOf("Short pipe", "Middle pipe", "Tall pipe")[value % 3]
    Picture.WASH -> listOf("Muddy paw", "Paw covered in soap", "Clean paw")[value % 3]
    Picture.STARS -> listOf("Mountain", "Valley", "Steps", "Zigzag", "Square")[value] + " of stars"
    Picture.PIPE -> listOf("Pipe across", "Pipe with a gap", "Pipe turned upright")[value % 3]
    Picture.TOY -> listOf("Striped ball", "Kite", "Toy car", "Spinning top")[value]
    Picture.FLOAT -> listOf("Boat on the surface", "Boat under water", "Boat above the water")[value % 3]
    Picture.CUPCAKE -> listOf("Plain cupcake", "Cupcake with icing", "Iced cupcake with a cherry")[value % 3]
    Picture.MIRROR -> listOf("Sail reflected below", "Sail on opposite side", "Reflection missing a sail")[value % 3]
    Picture.LADDER -> listOf("Ladder reaches kitten", "Ladder too short", "Ladder beside kitten")[value % 3]
    Picture.JOB -> listOf("Picture to paint", "Bowl of soup", "Flower in a pot")[value]
    Picture.TOOL -> listOf("Paintbrush", "Spoon", "Watering can")[value]
    Picture.OWL, Picture.WINDOW -> {
        val who = if (picture == Picture.OWL) "Owl" else "Light"
        val room = listOf("top left", "top right", "bottom left", "bottom right")[value]
        "$who in the $room window"
    }
    Picture.TOSS -> listOf("Peg inside ring", "Ring left of peg", "Ring right of peg")[value % 3]
    Picture.SNOW -> listOf("One snowball", "Snowman with a head", "Snowman with hat and scarf")[value % 3]
    Picture.WINDSOCK -> listOf("Sock blowing left", "Sock blowing right", "Sock hanging down")[value]
    Picture.WIND_ARROW -> listOf("Wind to the left", "Wind to the right", "Still air")[value]
    Picture.ORBIT -> listOf("Rocket on the pad", "Rocket by the clouds", "Rocket among stars")[value % 3]
    Picture.BALANCE -> listOf("Both trays level", "Left tray lower", "Right tray lower")[value % 3]
    Picture.POST -> listOf("Wide slot", "Narrow slot", "Closed slot")[value % 3]
    Picture.DOTS -> if (value == 0) "One dot" else "${value + 1} dots"
    Picture.DRUM -> if (value % 3 == 0) "One drumstick" else "${value % 3 + 1} drumsticks"
    Picture.POT, Picture.LID -> listOf("Narrow", "Medium", "Wide")[value % 3] + if (picture == Picture.POT) " pot" else " lid"
    Picture.ROPE -> listOf("Rope in one piece", "Gap near the bear", "Gap near the ring")[value % 3]
    Picture.CORN -> listOf("Corn kernel", "Corn cracking open", "Fluffy popcorn")[value % 3]
    Picture.PENCIL -> listOf("Pointed pencil", "Flat pencil", "Broken pencil")[value % 3]
    Picture.ZIP -> listOf("Coat zipped to the top", "Coat halfway zipped", "Coat wide open")[value % 3]
    Picture.DIVE -> listOf("Fish swimming under water", "Fish at the surface", "Fish jumping above water")[value % 3]
    Picture.BEAM -> listOf("Light on the boat", "Light above the boat", "Light off")[value % 3]
    Picture.TUNNEL -> listOf("Car outside the tunnel", "Car halfway into the tunnel", "Car inside the tunnel")[value % 3]
    Picture.MELT -> listOf("Big ice cube", "Small ice cube in water", "Puddle of water")[value % 3]
    Picture.HIDE -> listOf("Kitten between the trees", "Kitten left of both trees", "Kitten right of both trees")[value % 3]
    Picture.WINGS -> "Butterfly with ${value / 10} spots on the left and ${value % 10} on the right"
    Picture.WISH -> listOf("Both candles out", "One candle burning", "Two candles burning")[value % 3]
    Picture.CANOPY -> listOf("Duck under", "Duck left of", "Duck right of")[value % 3] +
        " the " + listOf("pink", "blue", "purple", "green")[value / 3] + " umbrella"
    Picture.LIGHTS -> listOf("Pink", "Blue", "Purple", "Green")[value / 3] + " car, " +
        listOf("green arrow", "red stop bar", "amber dot")[value % 3]
    Picture.EGG -> listOf("Whole egg", "Cracked egg", "Chick out of the shell")[value % 3]
    Picture.CARROTS -> "${value / 5} bunnies and ${value % 5} " + if (value % 5 == 1) "carrot" else "carrots"
    Picture.ROUTE -> listOf("Waves at sea", "Clouds in the sky", "A road through the grass")[value]
    Picture.RIDE -> listOf("Sailing boat", "Hot air balloon", "Car")[value]
    Picture.MOON -> listOf("Dark moon", "Thin crescent", "Half lit moon", "Fully lit moon")[value]
    Picture.PRINT -> listOf("Paw prints with round pads", "Three narrow toes", "Wide sole with a square heel")[value]
    Picture.WALKER -> listOf("Cat with a soft paw", "Chick with three toes", "Rain boot with a heel")[value]
    Picture.FLOWER -> listOf("Pink", "Purple", "Orange", "Blue")[value % 4] +
        if (value >= 4) " flower with open petals" else " closed flower bud"
    Picture.TOOTH -> (if (value >= 3) "Tooth with crumbs" else "Clean tooth") + listOf(" on pink", " on blue", " on green")[value % 3]
    Picture.FEELING, Picture.BEAR_MOOD -> listOf("Happy", "Sad", "Surprised")[value] +
        if (picture == Picture.FEELING) " face" else " bear"
    Picture.PAINT_PAIR -> listOf("Red circle and yellow square", "Yellow square and blue triangle", "Blue triangle and red circle")[value]
    Picture.MIXED_PAINT -> listOf("Orange with circle and square", "Green with square and triangle", "Purple with triangle and circle")[value]
    Picture.RIDER -> if (value == 0) "Rabbit" else "Bear"
    Picture.SEESAW -> if (value / 2 == value % 2) "Rabbit below the bear" else "Bear below the rabbit"
    Picture.LADYBIRD -> "Ladybird with ${value / 10} spots on the left and ${value % 10} on the right"
    Picture.TRAIN -> "Train with ${value % 4} cars"
    Picture.SLICE -> listOf("Red peel with a pale core and two seeds", "Orange peel with eight juicy sections", "Green rind with pink flesh and black seeds")[value]
    Picture.BALLOON -> balloonNames[value]
    Picture.STRINGS -> "A gold star tied to the ${balloonNames[value % 10 % 3]}"
    Picture.FISH -> "Fish facing ${swimDirections[value % 4]}"
    Picture.ARROW -> "Arrow pointing ${swimDirections[value]}"
    Picture.VEHICLE -> listOf("Car with a missing wheel", "Boat with a bare mast", "Helicopter missing its top blades")[value % 3]
    Picture.PART -> listOf("Wheel", "Sail", "Rotor blades")[value]
    Picture.SKY -> listOf("Rain", "Bright sunshine", "Snow")[value]
    Picture.GEAR -> listOf("Umbrella", "Sunglasses", "Warm mittens")[value]
    Picture.PLANT -> listOf("Seed in soil", "Sprout with leaves", "Open flower")[value % 3]
    Picture.FRUIT -> fruitNames[value]
    Picture.LIT_FIREFLY -> "Firefly with a glowing tail and stars"
    Picture.FIREFLY -> "Firefly with an unlit tail"
    Picture.ASLEEP -> "Sleeping ${animalNames[value].lowercase()}, eyes closed"
    Picture.IN_BASKET -> "${animalNames[value]} inside the basket"
    Picture.BESIDE_BASKET -> "${animalNames[value]} beside the basket"
    Picture.TYPE -> label
}

@Composable
internal fun LearnerArt(tile: LearningTile, modifier: Modifier) {
    if (tile.picture == Picture.TYPE) {
        BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
            // The clue is a single large symbol or short expression, kept inside its card.
            val width = maxWidth.value / (.68f * tile.label.length.coerceAtLeast(1))
            val em = minOf(width, maxHeight.value * .65f, 62f) / androidx.compose.ui.platform.LocalDensity.current.fontScale
            Text(tile.label, color = forestInk, fontSize = em.sp, lineHeight = (em * 1.12f).sp,
                fontWeight = FontWeight.Black, maxLines = 1)
        }
    } else Canvas(modifier.semantics { contentDescription = tile.description() }) {
        val unit = size.minDimension * tile.scale / 100f
        withTransform({
            translate(center.x - 50 * unit, center.y - 50 * unit)
            scale(unit, unit, Offset.Zero)
        }) {
            if (tile.picture == Picture.BERRIES) berries(tile.value)
            else if (tile.picture == Picture.BLOCK || tile.picture == Picture.SLOT) shapePost(tile.value, tile.picture == Picture.SLOT)
            else if (tile.picture == Picture.BUBBLE) soapBubble()
            else if (tile.picture == Picture.CRITTER || tile.picture == Picture.HOME) animalHomes(tile)
            else if (tile.picture == Picture.GLASS) juiceGlass(tile.value)
            else if (tile.picture == Picture.ARCH || tile.picture == Picture.STRIPE) rainbowGap(tile)
            else if (tile.picture == Picture.THREAD) beadString(tile.value)
            else if (tile.picture == Picture.LOCK || tile.picture == Picture.KEY) keyTile(tile.value, tile.picture == Picture.LOCK)
            else if (tile.picture == Picture.PLANK) plankTile(tile.value)
            else if (tile.picture == Picture.SNAIL) snailTile(tile.value)
            else if (tile.picture == Picture.PARCEL) parcelTile(tile.value)
            else if (tile.picture == Picture.POUR) waterCup(tile.value)
            else if (tile.picture == Picture.ROLL) rollingToy(tile.value)
            else if (tile.picture == Picture.SLIDE) playgroundSlide(tile.value)
            else if (tile.picture == Picture.FLAG) patternedFlag(tile.value)
            else if (tile.picture == Picture.WELLIES) wellyWalk(tile.value)
            else if (tile.picture == Picture.MARBLE_RUN) marbleTrack(tile.value)
            else if (tile.picture == Picture.CHRYSALIS) butterflyDay(tile.value)
            else if (tile.picture == Picture.BISCUIT || tile.picture == Picture.CUTOUT) biscuitTin(tile.value, tile.picture == Picture.CUTOUT)
            else if (tile.picture == Picture.BELLS || tile.picture == Picture.RIBBONS) bellParade(tile.value + 1, tile.picture == Picture.RIBBONS)
            else if (tile.picture == Picture.SUNFLOWERS) sunnyPatch(tile.value)
            else if (tile.picture == Picture.GLIDER) paperWings(tile.value)
            else if (tile.picture == Picture.SCOOPS || tile.picture == Picture.SCOOP_CARD) scoopOrder(tile.value, tile.picture == Picture.SCOOP_CARD)
            else if (tile.picture == Picture.PERCH) perchPals(tile.value)
            else if (tile.picture == Picture.PICNIC_RUG) picnicRug(tile.value)
            else if (tile.picture == Picture.BOOKMARK) storyRibbon(tile.value)
            else if (tile.picture == Picture.YARN) woolBall(tile.value)
            else if (tile.picture == Picture.TENT) campTent(tile.value)
            else if (tile.picture == Picture.STAR_ROW || tile.picture == Picture.LANTERN) lanternRow(tile.value, tile.picture == Picture.LANTERN)
            else if (tile.picture == Picture.JELLY) jellyRace(tile.value)
            else if (tile.picture == Picture.PATCH) mendTeddy(tile.value)
            else if (tile.picture == Picture.POTTERY) clayStudio(tile.value)
            else if (tile.picture == Picture.TICKET || tile.picture == Picture.LUGGAGE) bagTicket(tile.value, tile.picture == Picture.LUGGAGE)
            else if (tile.picture == Picture.KITE) tiedKite(tile.value)
            else if (tile.picture == Picture.POD || tile.picture == Picture.PEAS) peaPod(tile.value, tile.picture == Picture.POD)
            else if (tile.picture == Picture.HELMET) helmetCheck(tile.value)
            else if (tile.picture == Picture.CASTLE) sandcastle(tile.value)
            else if (tile.picture == Picture.PUPPY) puppyPaths(tile.value)
            else if (tile.picture == Picture.ZOOM) toyLens(tile.value)
            else if (tile.picture == Picture.PEG) laundryDay(tile.value)
            else if (tile.picture == Picture.ROBOT) robotCharge(tile.value)
            else if (tile.picture == Picture.APPLE) appleBites(tile.value)
            else if (tile.picture == Picture.STOOL) stoolBall(tile.value)
            else if (tile.picture == Picture.WHEEL) wheelWorkshop(tile.value)
            else if (tile.picture == Picture.BEADS) tinyAbacus(tile.value)
            else if (tile.picture == Picture.FLUTE) flutePipe(tile.value)
            else if (tile.picture == Picture.WASH) washPaw(tile.value)
            else if (tile.picture == Picture.STARS) starTrail(tile.value)
            else if (tile.picture == Picture.PIPE) pipeLink(tile.value)
            else if (tile.picture == Picture.TOY) lostToy(tile.value)
            else if (tile.picture == Picture.FLOAT) bathBoat(tile.value)
            else if (tile.picture == Picture.CUPCAKE) cupcake(tile.value)
            else if (tile.picture == Picture.MIRROR) lakeMirror(tile.value)
            else if (tile.picture == Picture.LADDER) kittenLadder(tile.value)
            else if (tile.picture == Picture.JOB || tile.picture == Picture.TOOL) littleHelper(tile.value, tile.picture == Picture.TOOL)
            else if (tile.picture == Picture.OWL || tile.picture == Picture.WINDOW) owlHotel(tile.value, tile.picture == Picture.OWL)
            else if (tile.picture == Picture.TOSS) ringToss(tile.value)
            else if (tile.picture == Picture.SNOW) snowFriend(tile.value)
            else if (tile.picture == Picture.WINDSOCK) windSock(tile.value)
            else if (tile.picture == Picture.WIND_ARROW) windDirection(tile.value)
            else if (tile.picture == Picture.ORBIT) launchRocket(tile.value)
            else if (tile.picture == Picture.BALANCE) fruitScales(tile.value)
            else if (tile.picture == Picture.POST) letterSlot(tile.value)
            else if (tile.picture == Picture.DOTS) beatDots(tile.value)
            else if (tile.picture == Picture.DRUM) tinyDrum(tile.value)
            else if (tile.picture == Picture.LID || tile.picture == Picture.POT) kitchenPot(tile.value, tile.picture == Picture.LID)
            else if (tile.picture == Picture.ROPE) teddyLine(tile.value)
            else if (tile.picture == Picture.CORN) cornPop(tile.value)
            else if (tile.picture == Picture.PENCIL) pencilTip(tile.value)
            else if (tile.picture == Picture.ZIP) coatZip(tile.value)
            else if (tile.picture == Picture.DIVE) pondDiver(tile.value)
            else if (tile.picture == Picture.BEAM) harbourLight(tile.value)
            else if (tile.picture == Picture.TUNNEL) tunnelTrip(tile.value)
            else if (tile.picture == Picture.MELT) iceTray(tile.value)
            else if (tile.picture == Picture.HIDE) kittenGrove(tile.value)
            else if (tile.picture == Picture.WINGS) mirrorWings(tile.value)
            else if (tile.picture == Picture.WISH) wishCake(tile.value)
            else if (tile.picture == Picture.CANOPY) duckTile(tile.value)
            else if (tile.picture == Picture.LIGHTS) trafficTile(tile.value)
            else if (tile.picture == Picture.EGG) hatchTile(tile.value)
            else if (tile.picture == Picture.CARROTS) shareTile(tile.value)
            else if (tile.picture == Picture.ROUTE || tile.picture == Picture.RIDE) travelTile(tile)
            else if (tile.picture == Picture.MOON) moonTile(tile.value)
            else if (tile.picture == Picture.PRINT || tile.picture == Picture.WALKER) footprintTile(tile)
            else if (tile.picture == Picture.FLOWER) bloomTile(tile.value)
            else if (tile.picture == Picture.TOOTH) toothTime(tile.value)
            else if (tile.picture == Picture.FEELING || tile.picture == Picture.BEAR_MOOD) feelingFace(tile.value, tile.picture == Picture.BEAR_MOOD)
            else if (tile.picture == Picture.PAINT_PAIR || tile.picture == Picture.MIXED_PAINT) mixPaint(tile)
            else if (tile.picture == Picture.SEESAW || tile.picture == Picture.RIDER) seeSaw(tile)
            else if (tile.picture == Picture.LADYBIRD) spottedWings(tile.value)
            else if (tile.picture == Picture.TRAIN) littleTrain(tile.value)
            else if (tile.picture == Picture.SLICE) fruitCut(tile.value)
            else if (tile.picture == Picture.STRINGS || tile.picture == Picture.BALLOON) balloonTrail(tile)
            else if (tile.picture == Picture.FISH || tile.picture == Picture.ARROW) swimDirection(tile)
            else if (tile.picture == Picture.VEHICLE || tile.picture == Picture.PART) rideParts(tile)
            else if (tile.picture == Picture.SKY) weatherDay(tile.value)
            else if (tile.picture == Picture.GEAR) weatherGear(tile.value)
            else if (tile.picture == Picture.PLANT) gardenStage(tile.value)
            else if (tile.picture == Picture.FRUIT) lunchFruit(tile.value)
            else if (tile.picture == Picture.FIREFLY || tile.picture == Picture.LIT_FIREFLY) {
                firefly(tile.value, tile.picture == Picture.LIT_FIREFLY)
            }
            else if (tile.picture == Picture.SOCK) sock(tile.value)
            else if (tile.picture == Picture.IN_BASKET || tile.picture == Picture.BESIDE_BASKET) {
                picnicBasket(tile.value, tile.picture == Picture.IN_BASKET)
            }
            else if (tile.picture == Picture.CLOCK) {
                val pivot = Offset(50f, 50f)
                drawCircle(forestInk, 49f, pivot)
                drawCircle(Color.White, 45f, pivot)
                repeat(12) { i ->
                    rotate(i * 30f, pivot) {
                        drawLine(forestInk, Offset(50f, 8f), Offset(50f, if (i % 3 == 0) 17f else 12f), 2.8f)
                    }
                }
                drawLine(forestInk, pivot, Offset(50f, 17f), 3f, StrokeCap.Round)
                rotate(tile.value * 30f, pivot) { drawLine(Color(0xFFC74635), pivot, Offset(50f, 27f), 6f, StrokeCap.Round) }
                drawCircle(forestInk, 4f, pivot)
            } else forestFriend(tile.value, tile.picture == Picture.SHADOW, tile.picture == Picture.ASLEEP)
        }
    }
}

private fun DrawScope.berries(count: Int) {
    val columns = if (count == 1) 1 else if (count <= 4) 2 else 3
    val rows = (count + columns - 1) / columns
    val side = 94f / columns
    val r = side * .385f
    for (i in 0 until count) {
        val row = i / columns
        val inRow = minOf(columns, count - columns * row)
        val p = Offset(50 + side * (i % columns - (inRow - 1) / 2f), 53 + side * (row - (rows - 1) / 2f))
        drawCircle(Color(0xFFB83755), r, p)
        drawCircle(Color(0xFFEF5066), r * .93f, p - Offset(0f, r * .09f))
        drawCircle(Color.White.copy(alpha = .72f), r * .15f, p - Offset(r * .46f, r * .32f))
        drawOval(Color(0xFF278957), p - Offset(.08f * r, r * 1.28f), Size(.82f * r, .46f * r))
    }
}

private fun DrawScope.picnicBasket(id: Int, inside: Boolean) {
    val basketX = if (inside) 50f else if (id % 2 == 0) 72f else 28f
    val friendX = if (inside) 50f else 100f - basketX
    val radius = if (inside) 34f else 24f
    val lip = Offset(basketX, 56f)
    drawOval(Color(0x30492A21), lip - Offset(radius, -26f), Size(radius * 2, 8f))
    drawOval(Color(0xFF7D422C), lip - Offset(radius, 11f), Size(radius * 2, 22f))
    val scale = if (inside) .60f else .48f
    withTransform({
        translate(friendX - 50f * scale, if (inside) 7f else 38f)
        scale(scale, scale, Offset.Zero)
    }) { forestFriend(id, false) }
    val body = Path().apply {
        moveTo(basketX - radius, 56f)
        quadraticTo(basketX, 72f, basketX + radius, 56f)
        lineTo(basketX + radius * .79f, 82f)
        quadraticTo(basketX, 92f, basketX - radius * .79f, 82f)
        close()
    }
    drawPath(body, Brush.verticalGradient(listOf(Color(0xFFFFCF63), Color(0xFFBD602F)), 60f, 86f))
    drawPath(body, Color(0xFF904326), style = Stroke(1.5f))
    for (i in -2..2) {
        val dx = radius * i * .32f
        drawLine(Color(0xFFB35A2F), Offset(basketX + dx, 63f), Offset(basketX + dx * .85f, 84f), 1.6f)
    }
    for (y in listOf(56f, 65f, 73f)) {
        val r = radius * (1f - (y - 56f) * .008f)
        drawArc(Color(0xFFFFDA7A), 0f, 180f, false, Offset(basketX-r, y-8f), Size(r*2, 16f),
            style = Stroke(if (y == 56f) 4f else 2f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.forestFriend(id: Int, shadow: Boolean, asleep: Boolean = false) {
    val base = Color(fur[id])
    val cream = Color(0xFFFFF2DA)
    val ink = Color(0xFF392938)
    val outline = Color(0xFF304756)
    val shade = lerp(base, ink, .24f)
    fun oval(c: Color, x: Float, y: Float, rx: Float, ry: Float) {
        val origin = Offset(x-rx, y-ry)
        val bounds = Size(rx*2,ry*2)
        if (!shadow && rx >= 9f) {
            val sheen = Brush.radialGradient(
                listOf(lerp(c, Color.White, .24f), c, lerp(c, ink, .17f)),
                Offset(x - rx*.32f, y - ry*.42f), maxOf(rx,ry)*1.54f
            )
            drawOval(sheen, origin, bounds)
        } else drawOval(if (shadow) outline else c, origin, bounds)
    }
    val y = if (id == 2) 61f else 54f
    if (id == 5) {
        repeat(10) { n -> rotate(n * 36f, Offset(50f, y)) { oval(Color(0xFFD85F36),50f, y-33f,15f,12f) } }
    }
    for (x in listOf(23f,77f)) {
        when (id) {
            0 -> {
                val sign = if (x < 50) -1 else 1
                val p = Path().apply {
                    moveTo(x-17,48f)
                    quadraticTo(x-12,12f,x+sign*10,9f)
                    lineTo(x+17,42f)
                    close()
                }
                drawPath(p, if (shadow) outline else shade)
                oval(base,x,36f,10f,10f)
            }
            2 -> rotate(if (x < 50) -14f else 14f, Offset(x,38f)) {
                oval(base,x,29f,12f,27f)
                oval(Color(0xFFFFBDBF),x,29f,6f,19f)
            }
            1,4 -> {
                val radius = if (id == 4) 21f else 14f
                oval(shade,x,28f,radius,radius)
                oval(Color(0xFFFFAD98),x,28f,radius*.65f,radius*.65f)
            }
            3 -> oval(base,x+if(x<50) 6 else -6,29f,18f,18f)
        }
    }
    val rx = if (id == 5) 36f else 43f
    oval(shade,50f,y+3f,rx,34f)
    oval(base,50f,y,rx,34f)
    if (shadow) return
    oval(lerp(base, Color.White, .16f),46f,y-18f,19f,7f)
    oval(cream,50f,y+15f,if (id == 0) 33f else 21f,16f)
    for (x in listOf(30f,70f)) {
        val eye = if (id == 3) 28f else y-2f
        if (id == 3) oval(Color.White,x,eye,11f,12f)
        if (asleep) {
            drawArc(ink, 12f, 156f, false, Offset(x - 9f, eye - 6f), Size(18f, 12f),
                style = Stroke(3.8f, cap = StrokeCap.Round))
        } else {
            oval(ink,x,eye,5f,6.6f)
            oval(Color.White,x-1.4f,eye-2f,1.7f,2f)
        }
        oval(Color(0xFFFF998C),x+if(x<50) -5 else 5,y+8f,6f,3.5f)
    }
    if (id != 3) oval(ink,50f,y+9,5f,3.8f)
    drawArc(ink,16f,148f,false,Offset(42f,y+8f),Size(16f,12f),style=Stroke(2.6f,cap=StrokeCap.Round))
}

private val shapeNames = listOf("circle", "square", "triangle", "diamond", "star")
private val sockNames = listOf("Coral stripes", "Blue dots", "Green stars", "Coral dots", "Blue stars", "Green stripes")

private fun DrawScope.soapBubble() {
    val c = Offset(50f, 50f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFA9F8FF), Color(0xFF52CEF7), Color(0xFF3274C6)), Offset(40f, 33f), 65f), 46f, c)
    drawCircle(Color(0xFFE3FEFF), 43f, c, style = Stroke(1.6f))
    drawArc(Color(0xFFBBAEFF), 20f, 99f, false, Offset(11f, 11f), Size(78f, 78f), style = Stroke(5f, cap = StrokeCap.Round))
    drawOval(Color.White.copy(alpha = .9f), Offset(23f, 18f), Size(24f, 12f))
    drawCircle(Color.White, 3.6f, Offset(17f, 38f))
    drawCircle(Color(0xFFFFDF8B), 4f, Offset(73f, 78f))
}

private fun DrawScope.starlight(c: Offset, r: Float, colour: Color) {
    val outline = Path()
    repeat(10) { i ->
        val angle = (i - 2.5) * kotlin.math.PI / 5
        val length = if (i % 2 == 0) r else r * .53f
        val p = c + Offset(kotlin.math.cos(angle).toFloat(), kotlin.math.sin(angle).toFloat()) * length
        if (i == 0) outline.moveTo(p.x, p.y) else outline.lineTo(p.x, p.y)
    }
    outline.close()
    drawPath(outline, colour)
}

private fun DrawScope.shapePost(id: Int, slot: Boolean) {
    val c = Offset(50f, 48f)
    fun block(colour: Color) {
        when (id) {
            0 -> drawCircle(colour, 34f, c)
            1 -> drawRoundRect(colour, Offset(17f, 15f), Size(66f, 66f), androidx.compose.ui.geometry.CornerRadius(6f))
            2 -> drawPath(Path().apply { moveTo(50f, 8f); lineTo(91f, 80f); lineTo(9f, 80f); close() }, colour)
            3 -> rotate(45f, c) { drawRect(colour, Offset(21f, 19f), Size(58f, 58f)) }
            else -> starlight(c, 44f, colour)
        }
    }
    if (slot) {
        drawRoundRect(Color(0xFFCC7747), Offset(2f, 5f), Size(96f, 92f), androidx.compose.ui.geometry.CornerRadius(14f))
        drawRoundRect(Color(0xFFFFC66B), Offset(2f, 1f), Size(96f, 90f), androidx.compose.ui.geometry.CornerRadius(14f))
        scale(.89f, .89f, c) {
            translate(0f, 4f) { block(Color(0xFFFFE4A3)) }
            block(Color(0xFF453155))
        }
    } else {
        translate(0f, 7f) { block(Color(0xFF156B76)) }
        block(Color(0xFF31B7AE))
        scale(.87f, .87f, c) { block(Color(0xFF66DDD3)) }
    }
}

private fun DrawScope.sock(id: Int) {
    val ink = listOf(Color(0xFFDB5069), Color(0xFF377BC7), Color(0xFF218778))[id % 3]
    val shape = Path().apply {
        moveTo(39f, 12f); lineTo(80f, 12f); lineTo(80f, 64f)
        cubicTo(80f, 86f, 58f, 92f, 29f, 94f)
        cubicTo(5f, 95f, 3f, 64f, 28f, 58f)
        lineTo(39f, 55f); close()
    }
    drawPath(shape, ink)
    clipPath(shape) {
        drawCircle(Color(0xFFFFDA75), 19f, Offset(11f, 85f))
        drawCircle(Color(0xFFFFDA75), 17f, Offset(80f, 73f))
        when (if (id < 3) id else (id + 1) % 3) {
            0 -> repeat(3) { drawRect(Color.White, Offset(35f, 29f + it * 11), Size(48f, 4f)) }
            1 -> repeat(3) { y -> repeat(2) { x -> drawCircle(Color.White, 3.5f, Offset(49f + x * 18f + y % 2 * 4, 30f + y * 12f)) } }
            2 -> { starlight(Offset(59f, 39f), 15f, Color.White); starlight(Offset(45f, 66f), 9f, Color.White) }
        }
    }
    drawRoundRect(Color(0xFFFFD471), Offset(34f, 6f), Size(51f, 15f), androidx.compose.ui.geometry.CornerRadius(5f))
    repeat(5) { drawLine(Color(0xFFE6A349), Offset(42f + it * 9, 8f), Offset(42f + it * 9, 18f), 2f) }
}

private val fruitNames = listOf("Apple", "Orange", "Watermelon slice", "Grapes")

private fun DrawScope.lunchFruit(id: Int) {
    fun roundFruit(c: Offset, r: Float, light: Color, dark: Color) {
        drawCircle(Brush.radialGradient(listOf(light, dark), c - Offset(.33f, .45f) * r, 1.55f * r), r, c)
        drawCircle(Color.White.copy(alpha = .55f), r * .12f, c - Offset(.36f, .48f) * r)
    }
    drawOval(Color(0x202E303C), Offset(19f, 84f), Size(63f, 9f))
    if (id == 2) {
        val start = Offset(5f, -3f)
        drawArc(Color(0xFF137854), 0f, 180f, true, start, Size(90f, 90f))
        drawArc(Color(0xFFBEEF89), 0f, 180f, true, start + Offset(5f, 5f), Size(80f, 80f))
        drawArc(Color(0xFFF34C61), 0f, 180f, true, start + Offset(9f, 9f), Size(72f, 72f))
        for (x in 0..4) {
            val y = if (x % 2 == 0) 49f else 60f
            drawOval(Color(0xFF512940), Offset(24f + x * 12f, y), Size(4f, 7f))
        }
        return
    }
    drawLine(Color(0xFF784333), Offset(48f, 32f), Offset(53f, 10f), 5f, StrokeCap.Round)
    rotate(-23f, Offset(63f, 17f)) {
        drawOval(Color(0xFF27925B), Offset(50f, 10f), Size(29f, 14f))
        drawLine(Color(0xFF84CC55), Offset(51f, 17f), Offset(70f, 17f), 1.8f, StrokeCap.Round)
    }
    when (id) {
        0 -> {
            val shape = Path().apply {
                moveTo(50f, 30f)
                cubicTo(2f, 6f, 7f, 98f, 45f, 87f)
                quadraticTo(50f, 84f, 55f, 87f)
                cubicTo(93f, 98f, 98f, 6f, 50f, 30f)
            }
            drawPath(shape, Brush.radialGradient(listOf(Color(0xFFFF796A), Color(0xFFBF1643)), Offset(34f, 40f), 56f))
            drawOval(Color(0x99FFFFFF), Offset(26f, 35f), Size(10f, 15f))
        }
        1 -> {
            roundFruit(Offset(50f, 56f), 33f, Color(0xFFFFDA4C), Color(0xFFF67316))
            for (i in 0..6) drawCircle(Color(0xFFD16A23), 1.1f, Offset(52f + 7f * (i % 3), 58f + 7f * (i / 3)))
        }
        else -> for (row in 0..3) for (col in 0..3-row) {
            roundFruit(Offset(50f + (col - (3-row) * .5f) * 17f, 33f + row * 15f),
                11f, Color(0xFFC394F9), Color(0xFF662F98))
        }
    }
}

private val wingColours = listOf(0xFF76D8FA, 0xFFFFA98B, 0xFFAE9AF7, 0xFF78DFB7, 0xFFEE90C2)

private fun DrawScope.firefly(id: Int, lit: Boolean) {
    drawCircle(Brush.verticalGradient(listOf(Color(0xFF202657), Color(0xFF335F80)), 2f, 98f), 48f, Offset(50f, 50f))
    val tail = Offset(50f, 68f)
    if (lit) {
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF6A9), Color(0x00FFD047)), tail, 30f), 30f, tail)
        for (x in listOf(21f, 79f)) starlight(Offset(x, 70f), 6f, Color(0xFFFFEB92))
    }
    val ink = Color(0xFF1A243D)
    drawOval(ink, Offset(36f, 37f), Size(28f, 45f))
    drawCircle(if (lit) Color(0xFFFFED64) else Color(0xFF596D88), 13f, tail)
    if (lit) drawCircle(Color(0xFFFFFDE0), 7f, tail)
    for (sign in listOf(-1f, 1f)) {
        val tip = Offset(50f + sign * 14f, 17f)
        drawLine(Color.White, Offset(50f + sign * 5f, 34f), tip, 1.7f)
        drawCircle(Color(wingColours[id]), 3f, tip)
        val pivot = Offset(50f + sign * 21f, 50f)
        rotate(48f * sign, pivot) {
            drawOval(Color(wingColours[id]), pivot - Offset(9f, 18f), Size(18f, 36f))
            drawOval(Color.White.copy(alpha = .4f), pivot - Offset(5f, 13f), Size(5f, 19f))
        }
    }
    drawCircle(Color(0xFFFFD8A0), 15f, Offset(50f, 35f))
    for (x in listOf(44f, 56f)) drawCircle(ink, 2.4f, Offset(x, 33f))
    drawArc(ink, 10f, 160f, false, Offset(45f, 36f), Size(10f, 7f), style = Stroke(2f, cap = StrokeCap.Round))
}

private fun DrawScope.weatherDay(day: Int) {
    val sky = if (day == 1) Color(0xFF96DBFD) else Color(0xFF5184B1)
    val middle = Offset(50f, 50f)
    drawCircle(Brush.verticalGradient(listOf(sky, sky.copy(alpha = .72f)), 4f, 96f), 48f, middle)
    if (day == 1) {
        repeat(10) { i ->
            rotate(36f * i, middle) {
                drawLine(Color(0xFFFFED82), Offset(50f, 12f), Offset(50f, 19f), 5f, StrokeCap.Round)
            }
        }
        drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFEF80), Color(0xFFFFA62D)), 22f, 76f), 25f, middle)
        for (x in listOf(41f, 59f)) drawCircle(forestInk, 2.8f, Offset(x, 47f))
        drawArc(forestInk, 10f, 160f, false, Offset(43f, 49f), Size(14f, 11f), style = Stroke(2.5f, cap = StrokeCap.Round))
        return
    }
    drawCircle(Color.White, 13f, Offset(31f, 39f))
    drawCircle(Color.White, 18f, Offset(49f, 32f))
    drawCircle(Color.White, 14f, Offset(68f, 38f))
    drawLine(Color.White, Offset(32f, 45f), Offset(68f, 45f), 14f, StrokeCap.Round)
    for (i in 0..2) {
        val p = Offset(31f + i * 19f, if (i == 1) 76f else 66f)
        if (day == 0) {
            drawLine(Color(0xFF92F2FF), p + Offset(3f, -6f), p + Offset(-3f, 6f), 5f, StrokeCap.Round)
        } else repeat(3) { k ->
            rotate(k * 60f, p) { drawLine(Color.White, p - Offset(0f, 7f), p + Offset(0f, 7f), 3f, StrokeCap.Round) }
        }
    }
}

private fun DrawScope.weatherGear(id: Int) {
    when (id) {
        0 -> {
            drawLine(forestInk, Offset(50f, 14f), Offset(50f, 79f), 5f, StrokeCap.Round)
            drawArc(forestInk, 0f, 180f, false, Offset(32f, 69f), Size(18f, 18f), style = Stroke(5f, cap = StrokeCap.Round))
            drawArc(Color(0xFFCA315A), 180f, 180f, true, Offset(8f, 18f), Size(84f, 76f))
            drawArc(Color(0xFFFF7881), 180f, 180f, true, Offset(29f, 18f), Size(42f, 76f))
            for (x in listOf(18.5f, 39.5f, 60.5f, 81.5f)) drawArc(
                Color(0xFFCA315A), 0f, 180f, true, Offset(x - 10.5f, 49f), Size(21f, 14f)
            )
        }
        1 -> {
            drawLine(Color(0xFFE57923), Offset(8f, 39f), Offset(92f, 39f), 8f, StrokeCap.Round)
            for (x in listOf(29f, 71f)) {
                val p = Offset(x, 51f)
                drawCircle(Color(0xFFFFB431), 21f, p)
                drawCircle(Brush.verticalGradient(listOf(Color(0xFF455C93), forestInk), 34f, 68f), 16f, p)
                drawLine(Color(0xFFB7EAFF), p - Offset(9f, 1f), p - Offset(2f, 9f), 4f, StrokeCap.Round)
            }
        }
        else -> for (sign in listOf(-1f, 1f)) {
            val p = Offset(50f + sign * 23f, 50f)
            rotate(12f * sign, p) {
                val red = Color(0xFFDC3B61)
                drawLine(red, p - Offset(0f, 16f), p + Offset(0f, 14f), 33f, StrokeCap.Round)
                drawLine(red, p + Offset(-sign * 18f, -2f), p + Offset(-sign * 9f, 11f), 14f, StrokeCap.Round)
                drawLine(forestInk, p + Offset(-11f, 25f), p + Offset(11f, 25f), 12f, StrokeCap.Round)
                starlight(p - Offset(0f, 6f), 10f, Color.White)
            }
        }
    }
}

private fun DrawScope.gardenStage(value: Int) {
    val stage = value % 3
    val green = Color(0xFF218556)
    val soil = Color(0xFF865335)
    drawOval(soil, Offset(11f, 74f), Size(78f, 18f))
    drawOval(Color(0xFFA97642), Offset(16f, 73f), Size(68f, 13f))
    if (stage == 0) {
        rotate(32f, Offset(50f, 66f)) {
            drawOval(Color(0xFF985129), Offset(35f, 46f), Size(30f, 38f))
            drawOval(Color(0xFFF0BD6E), Offset(37f, 48f), Size(25f, 32f))
            drawOval(Color(0xFFFFEDB3), Offset(41f, 53f), Size(7f, 15f))
        }
        return
    }
    drawLine(green, Offset(50f, 79f), Offset(50f, if (stage == 1) 54f else 28f), 6f, StrokeCap.Round)
    for (sign in listOf(-1f, 1f)) {
        val p = Offset(50f + sign * 13f, if (stage == 1) 49f else 58f)
        rotate(44f * sign, p) {
            drawOval(green, p - Offset(10f, 20f), Size(20f, 40f))
            drawOval(Color(0xFF68C752), p - Offset(9f, 19f), Size(13f, 34f))
        }
    }
    if (stage == 2) {
        val petals = listOf(0xFFD83968, 0xFF9861D4, 0xFF397BCD, 0xFFFF793F)
        val pivot = Offset(50f, 28f)
        repeat(6) { i -> rotate(60f * i, pivot) { drawCircle(Color(petals[value / 3]), 10f, Offset(50f, 13f)) } }
        drawCircle(Color(0xFFFFD952), 11f, pivot)
        drawCircle(Color(0xFFFFF3A2), 4f, Offset(47f, 25f))
    }
}

private val playPaint = listOf(0xFFF87631, 0xFFE85675, 0xFF865BD5, 0xFF2388CB)

private fun DrawScope.swimDirection(tile: LearningTile) {
    val centre = Offset(50f, 50f)
    rotate(90f * (tile.value % 4), centre) {
        if (tile.picture == Picture.ARROW) {
            drawCircle(Color(0xFFD9F4EC), 44f, centre)
            val tip = Offset(75f, 50f)
            drawLine(forestInk, Offset(25f, 50f), tip, 10f, StrokeCap.Round)
            for (y in listOf(29f, 71f)) drawLine(forestInk, Offset(54f, y), tip, 10f, StrokeCap.Round)
        } else {
            drawCircle(Color(0xFFB4ECF6), 48f, centre)
            val colour = Color(playPaint[tile.value / 4])
            val fin = lerp(colour, forestInk, .22f)
            drawPath(Path().apply {
                moveTo(39f, 50f)
                quadraticTo(2f, 7f, 14f, 50f)
                quadraticTo(2f, 93f, 39f, 50f)
                close()
            }, fin)
            drawOval(fin, Offset(38f, 19f), Size(24f, 23f))
            drawOval(Brush.verticalGradient(listOf(lerp(colour, Color.White, .22f), colour), 24f, 64f),
                Offset(26f, 26f), Size(62f, 48f))
            drawOval(fin, Offset(36f, 48f), Size(19f, 12f))
            val eye = Offset(68f, 43f)
            drawCircle(Color.White, 10f, eye)
            drawCircle(forestInk, 6f, eye + Offset(2f, 0f))
            drawCircle(Color.White, 2f, eye + Offset(3f, -2f))
            drawArc(forestInk, 15f, 141f, false, Offset(70f, 54f), Size(13f, 9f),
                style = Stroke(2.5f, cap = StrokeCap.Round))
        }
    }
}

private fun DrawScope.rideParts(tile: LearningTile) {
    val part = tile.picture == Picture.PART
    val paint = Color(playPaint[tile.value / 3])
    val yellow = Color(0xFFFFC549)
    val glass = Color(0xFFB6EBF8)
    fun wheel(at: Offset, radius: Float) {
        drawCircle(forestInk, radius, at)
        drawCircle(Color.White, radius * .60f, at)
        drawCircle(yellow, radius * .32f, at)
    }
    when (tile.value % 3) {
        0 -> if (part) wheel(Offset(50f, 50f), 36f) else {
            drawRoundRect(paint, Offset(21f, 20f), Size(55f, 45f), androidx.compose.ui.geometry.CornerRadius(18f))
            drawRoundRect(glass, Offset(28f, 26f), Size(41f, 28f), androidx.compose.ui.geometry.CornerRadius(11f))
            drawLine(paint, Offset(47f, 23f), Offset(47f, 50f), 5f)
            drawRoundRect(paint, Offset(5f, 44f), Size(90f, 29f), androidx.compose.ui.geometry.CornerRadius(11f))
            drawCircle(yellow, 5f, Offset(88f, 56f))
            wheel(Offset(26f, 70f), 14f)
            val missing = Offset(73f, 70f)
            drawCircle(Color.White, 14f, missing)
            repeat(8) { i -> drawArc(forestInk, i * 45f, 27f, false, missing - Offset(14f, 14f), Size(28f, 28f),
                style = Stroke(2.6f, cap = StrokeCap.Round)) }
        }
        1 -> if (part) {
            drawPath(Path().apply {
                moveTo(22f, 11f)
                quadraticTo(63f, 33f, 82f, 82f)
                lineTo(22f, 82f)
                close()
            }, Color(0xFFEC575B))
            drawLine(Color.White, Offset(27f, 34f), Offset(27f, 72f), 4f, StrokeCap.Round)
            drawLine(forestInk, Offset(19f, 84f), Offset(84f, 84f), 4f, StrokeCap.Round)
        } else {
            drawLine(forestInk, Offset(43f, 12f), Offset(43f, 64f), 5f, StrokeCap.Round)
            drawPath(Path().apply {
                moveTo(39f, 10f); lineTo(14f, 18f); lineTo(39f, 26f); close()
            }, Color(0xFFEA464E))
            drawPath(Path().apply {
                moveTo(5f, 58f); lineTo(95f, 58f); lineTo(75f, 82f); lineTo(25f, 82f); close()
            }, paint)
            for (x in listOf(32f, 50f, 68f)) drawCircle(Color.White, 5f, Offset(x, 69f))
            for (i in 0..3) drawArc(Color(0xFF2A97CD), 0f, 180f, false,
                Offset(6f + 22f * i, 77f), Size(22f, 10f), style = Stroke(5f))
        }
        else -> if (part) {
            rotate(-25f, Offset(50f, 50f)) {
                drawLine(forestInk, Offset(11f, 50f), Offset(89f, 50f), 11f, StrokeCap.Round)
                drawLine(yellow, Offset(50f, 50f), Offset(50f, 66f), 7f, StrokeCap.Round)
                drawCircle(yellow, 10f, Offset(50f, 50f))
            }
        } else {
            drawLine(forestInk, Offset(62f, 24f), Offset(62f, 38f), 6f, StrokeCap.Round)
            drawLine(forestInk, Offset(62f, 65f), Offset(62f, 77f), 5f)
            drawLine(forestInk, Offset(40f, 78f), Offset(86f, 78f), 5f, StrokeCap.Round)
            drawLine(paint, Offset(13f, 38f), Offset(58f, 55f), 9f, StrokeCap.Round)
            drawLine(forestInk, Offset(13f, 27f), Offset(13f, 49f), 4f, StrokeCap.Round)
            drawCircle(yellow, 5f, Offset(13f, 38f))
            drawOval(paint, Offset(31f, 30f), Size(63f, 41f))
            drawArc(glass, 270f, 90f, true, Offset(38f, 34f), Size(51f, 34f))
            drawCircle(Color.White, 6f, Offset(51f, 47f))
        }
    }
}

private val rainbowNames = listOf("coral with dots", "gold with dashes", "blue with stars")
private val rainbowPaint = listOf(Color(0xFFE4495C), Color(0xFFEB9820), Color(0xFF187BC0))

private fun DrawScope.rainbowGap(tile: LearningTile) {
    // Each band has its own markings, including on the loose pieces.
    val arch = tile.picture == Picture.ARCH
    val c = Offset(50f, if (arch) 72f else 97f)
    fun band(k: Int) {
        val radius = if (arch) 42f - k * 11f else 58f
        val width = if (arch) 10f else 25f
        val start = if (arch) 180f else 232f
        val gap = arch && k == tile.value
        val paint = rainbowPaint[k]
        fun arc(from: Float, sweep: Float, colour: Color) =
            drawArc(colour, from, sweep, false, c - Offset(radius,radius), Size(radius*2, radius*2), style = Stroke(width))
        if (gap) {
            arc(180f, 180f, Color(0xFFE2E8E3))
            arc(180f, 63f, paint)
            arc(297f, 63f, paint)
        } else arc(start, if (arch) 180f else 76f, paint)
        for (n in -3..3) {
            if (gap && n in -1..1 || !arch && n !in -1..1) continue
            val angle = n * (if (arch) 23f else 26f)
            rotate(angle,c) {
                val at = c - Offset(0f,radius)
                when (k) {
                    0 -> drawCircle(Color.White,width*.19f,at)
                    1 -> drawLine(forestInk,at-Offset(0f,width*.22f),at+Offset(0f,width*.22f),width*.15f,StrokeCap.Round)
                    else -> starlight(at,width*.32f,Color.White)
                }
            }
        }
    }
    if (arch) {
        for (k in 0..2) band(k)
        for (x in listOf(17f,83f)) {
            drawOval(Color(0xFFB4E6EE),Offset(x-16f,68f),Size(32f,14f))
            drawCircle(Color(0xFFD5F4F9),10f,Offset(x,70f))
        }
    } else band(tile.value)
}

private fun DrawScope.juiceGlass(value: Int) {
    val colour = Color(playPaint[value / 5])
    val top = 85f - (value % 5)*15f
    val radius = androidx.compose.ui.geometry.CornerRadius(9f)
    drawRoundRect(Color(0xFFD4F5FA),Offset(21f,13f),Size(58f,77f),radius)
    drawRoundRect(Brush.verticalGradient(listOf(colour,lerp(colour,forestInk,.24f)),top,88f),
        Offset(25f,top),Size(50f,86f-top),androidx.compose.ui.geometry.CornerRadius(5f))
    drawOval(lerp(colour,Color.White,.3f), Offset(25f,top-3f),Size(50f,7f))
    drawRoundRect(forestInk,Offset(21f,13f),Size(58f,77f),radius,style=Stroke(3f))
    drawOval(Color(0xFFE8F7FF),Offset(21f,9f),Size(58f,9f))
    drawOval(forestInk,Offset(21f,9f),Size(58f,9f),style=Stroke(3f))
    drawLine(Color.White,Offset(31f,24f),Offset(31f,66f),4f,StrokeCap.Round,alpha=.75f)
    repeat(3) { drawLine(forestInk,Offset(70f,40f+15*it),Offset(78f,40f+15*it),2f) }
}

private fun DrawScope.beadString(value: Int) {
    val broken = value % 2 != 0
    val paint = Color(playPaint[value / 2])
    fun cord(a: Offset,b: Offset) = drawLine(forestInk,a,b,4.5f,StrokeCap.Round)
    for (side in listOf(-1,1)) {
        val end = Offset(50f + side*45f,31f)
        val inner = Offset(50f + side*18f,60f)
        cord(end,inner)
        cord(inner,if (broken) Offset(50f+side*13f,72f) else Offset(50f,65f))
        for (p in listOf(Offset(50f+side*34f,42f),inner)) {
            drawCircle(lerp(paint,forestInk,.35f),11f,p)
            drawCircle(paint,9.8f,p-Offset(0f,1f))
            drawCircle(Color.White,3f,p-Offset(3f,4f))
        }
    }
}

private fun DrawScope.animalHomes(tile: LearningTile) {
    val gold = Color(0xFFFFBE36)
    val centre = Offset(50f,50f)
    val home = tile.picture == Picture.HOME
    val brown = Color(0xFF99552E)
    fun eye(p: Offset) {
        drawCircle(Color.White,8f,p)
        drawCircle(forestInk,5.3f,p+Offset(1f,0f))
        drawCircle(Color.White,1.8f,p+Offset(2f,-2f))
    }
    fun wing(p: Offset) {
        drawOval(Color(0xFF8FD7EA),p,Size(29f,33f))
        drawOval(Color(0xFFCDEFF4),p+Offset(4f,3f),Size(19f,24f))
    }
    when (tile.value) {
        0 -> if (home) {
            drawOval(brown,Offset(9f,36f),Size(82f,42f))
            for (i in 0..2) drawOval(Color(0xFF8BDCEB),Offset(20f+20*i,26f-(i%2)*9f),Size(20f,30f))
            repeat(5) { j ->
                drawArc(if (j%2==0) Color(0xFFC67D33) else brown,4f,172f,false,Offset(8f+j*2,22f+5*j),Size(84f-j*4,41f),style=Stroke(6f,cap=StrokeCap.Round))
            }
        } else {
            drawLine(gold,Offset(44f,67f),Offset(40f,81f),5f,StrokeCap.Round)
            drawLine(gold,Offset(60f,67f),Offset(61f,81f),5f,StrokeCap.Round)
            drawOval(Color(0xFF237BC7),Offset(16f,32f),Size(60f,44f))
            drawCircle(Color(0xFF319FE6),22f,Offset(60f,36f))
            drawOval(Color(0xFF90E0FB),Offset(10f,43f),Size(40f,19f))
            eye(Offset(67f,33f))
            drawPath(Path().apply { moveTo(78f,39f);lineTo(95f,45f);lineTo(78f,51f);close() },gold)
        }
        1 -> if (home) {
            drawLine(brown,Offset(49f,13f),Offset(49f,31f),8f,StrokeCap.Round)
            for (j in 0..4) {
                val x=if(j==0) 27f else if(j==1 || j==4) 17f else 10f
                drawRoundRect(lerp(gold,brown,.25f),Offset(x,20f+12*j),Size(100f-2*x,18f),androidx.compose.ui.geometry.CornerRadius(10f))
                drawRoundRect(gold,Offset(x,20f+12*j),Size(100f-2*x,14f),androidx.compose.ui.geometry.CornerRadius(8f))
            }
            drawCircle(brown,12f,Offset(50f,63f));drawCircle(forestInk,8f,Offset(50f,63f))
        } else {
            wing(Offset(15f,14f));wing(Offset(42f,10f))
            drawOval(gold,Offset(10f,34f),Size(77f,46f))
            for (x in listOf(29f,45f)) drawLine(forestInk,Offset(x,39f),Offset(x,75f),8f,StrokeCap.Round)
            drawCircle(gold,22f,Offset(66f,55f));eye(Offset(61f,50f));eye(Offset(78f,50f))
            drawArc(forestInk,10f,160f,false,Offset(62f,56f),Size(14f,10f),style=Stroke(2.6f))
        }
        else -> if (home) {
            for (n in 0..7) rotate(n*45f,centre) {
                drawLine(forestInk,centre,Offset(50f,6f),2.6f,StrokeCap.Round)
                for (radius in listOf(13f,25f,38f)) {
                    val a=radius*.7071f
                    drawPath(Path().apply { moveTo(50f,50f-radius);quadraticTo(50f+.25f*radius,50f-.63f*radius,50f+a,50f-a) },
                        Color(0xFF407A99),style=Stroke(2.6f))
                }
            }
        } else {
            for(side in listOf(-1,1))for(n in 0..3) {
                val elbow = Offset(50f+32*side,22f+15*n)
                drawLine(forestInk,centre,elbow,5f,StrokeCap.Round)
                drawLine(forestInk,elbow,Offset(50f+42*side,31f+16*n),5f,StrokeCap.Round)
            }
            drawCircle(Color(0xFF7546A4),28f,centre)
            eye(Offset(39f,44f));eye(Offset(61f,44f))
            drawArc(Color.White,12f,156f,false,Offset(39f,51f),Size(22f,14f),style=Stroke(3f,cap=StrokeCap.Round))
        }
    }
}

private fun DrawScope.spottedWings(value: Int) {
    drawOval(Color(0x24153748), Offset(12f, 66f), Size(76f, 28f))
    for (side in listOf(-1f, 1f)) {
        val antenna = Offset(50f + side * 17f, 10f)
        drawLine(forestInk, Offset(50f, 27f), antenna, 3f)
        drawCircle(forestInk, 4f, antenna)
    }
    drawCircle(forestInk, 20f, Offset(50f, 33f))
    drawOval(forestInk, Offset(10f, 30f), Size(80f, 60f))
    for (side in listOf(-1f, 1f)) {
        val eye = Offset(50f + side * 8f, 25f)
        drawCircle(Color.White, 6f, eye)
        drawCircle(forestInk, 3.5f, eye + Offset(0f, 1f))
        val x = 50f + side * 21f
        val red = Brush.radialGradient(listOf(Color(0xFFFF845B), Color(0xFFDE1743)), Offset(x - 8f, 36f), 53f)
        drawOval(red, Offset(x - 19f, 32f), Size(38f, 56f))
        val count = if (side < 0f) value / 10 else value % 10
        if (count != 1) {
            drawCircle(forestInk, 6f, Offset(x - side * 4f, 45f))
            drawCircle(forestInk, 6f, Offset(x - side * 4f, 74f))
        }
        if (count != 2) drawCircle(forestInk, 6.5f, Offset(x + side * 6f, 59f))
    }
}

private fun DrawScope.littleTrain(value: Int) {
    val cars = value % 4
    val colour = Color(playPaint[value / 4])
    val start = 50f + (cars * 22f - 27f) / 2f
    drawLine(forestInk, Offset(3f, 71f), Offset(97f, 71f), 2.6f, StrokeCap.Round)
    drawLine(forestInk, Offset(start + 4f, 59f), Offset(start - cars * 22f + 4f, 59f), 4f)
    val radius = CornerRadius(3f)
    drawRoundRect(colour, Offset(start, 33f), Size(17f, 29f), radius)
    drawRoundRect(forestInk, Offset(start - 1f, 30f), Size(20f, 5f), radius)
    drawRoundRect(Color(0xFFFFF1BA), Offset(start + 4f, 37f), Size(9f, 10f), radius)
    drawLine(forestInk, Offset(start + 22f, 41f), Offset(start + 22f, 53f), 6f)
    drawRoundRect(colour, Offset(start + 9f, 48f), Size(19f, 15f), radius)
    for (i in 0..cars) {
        val x = start - i * 22f
        if (i != 0) {
            drawRoundRect(colour, Offset(x, 42f), Size(19f, 21f), radius)
            drawRoundRect(lerp(colour, Color.White, .6f), Offset(x + 2f, 45f), Size(15f, 8f), radius)
        }
        for (wheel in listOf(x + 4f, x + if (i == 0) 21f else 15f)) {
            drawCircle(forestInk, 5.5f, Offset(wheel, 65f))
            drawCircle(Color.White, 2f, Offset(wheel, 65f))
        }
    }
}

private fun DrawScope.fruitCut(id: Int) {
    val c = Offset(50f, 51f)
    drawOval(Color(0x24153748), Offset(17f, 83f), Size(66f, 10f))
    val peel = listOf(0xFFD92248, 0xFFF58514, 0xFF11744C)
    drawCircle(Color(peel[id]), 40f, c)
    drawCircle(Color(0xFFFFF4CB), 35f, c)
    when (id) {
        0 -> {
            drawLine(Color(0xFF844628), Offset(50f, 7f), Offset(50f, 23f), 5f, StrokeCap.Round)
            drawOval(Color(0xFF4FAB51), Offset(50f, 6f), Size(22f, 11f))
            drawOval(Color(0xFFE9D28F), Offset(34f, 31f), Size(32f, 40f))
            for (x in listOf(39f, 53f)) drawOval(Color(0xFF623829), Offset(x, 44f), Size(8f, 15f))
        }
        1 -> repeat(8) { i ->
            drawArc(Color(0xFFFFAD0B), i * 45f + 3f, 39f, true, Offset(18f, 19f), Size(64f, 64f))
            drawCircle(Color(0xFFFFF4CB), 5f, c)
        }
        else -> {
            drawCircle(Color(0xFFFC5360), 32f, c)
            repeat(8) { i ->
                rotate(i * 45f, c) { drawOval(forestInk, Offset(47f, 25f), Size(6f, 10f)) }
            }
        }
    }
}

private val balloonNames = listOf("striped purple balloon", "spotted blue balloon", "pink heart balloon")

private fun DrawScope.balloonTrail(tile: LearningTile) {
    fun balloon(which: Int, centre: Offset, radius: Float) {
        val colour = Color(playPaint[listOf(2, 3, 1)[which]])
        val fill = Brush.radialGradient(listOf(lerp(colour, Color.White, .35f), colour, lerp(colour, forestInk, .35f)),
            centre - Offset(.3f, .4f) * radius, radius * 1.5f)
        drawOval(fill, centre - Offset(1f, 1.2f) * radius, Size(2f * radius, 2.4f * radius))
        drawCircle(colour, .16f * radius, centre + Offset(0f, 1.2f) * radius)
        drawCircle(Color.White.copy(alpha = .65f), .15f * radius, centre - Offset(.45f, .66f) * radius)
        when (which) {
            0 -> for (y in listOf(-.16f, .32f)) drawLine(Color.White, centre + Offset(-.7f, y) * radius,
                centre + Offset(.7f, y) * radius, .22f * radius, StrokeCap.Round)
            1 -> for (p in listOf(Offset(-.4f, -.12f), Offset(.4f, -.12f), Offset(0f, .43f)))
                drawCircle(Color.White, .24f * radius, centre + p * radius)
            else -> {
                drawCircle(Color.White, .36f * radius, centre + Offset(-.27f, -.09f) * radius)
                drawCircle(Color.White, .36f * radius, centre + Offset(.27f, -.09f) * radius)
                drawPath(Path().apply {
                    moveTo(centre.x - .59f * radius, centre.y + .08f * radius)
                    lineTo(centre.x + .59f * radius, centre.y + .08f * radius)
                    lineTo(centre.x, centre.y + .72f * radius)
                    close()
                }, Color.White)
            }
        }
    }
    if (tile.picture == Picture.BALLOON) {
        drawLine(forestInk, Offset(50f, 74f), Offset(50f, 96f), 2f)
        balloon(tile.value, Offset(50f, 42f), 31f)
        return
    }
    val count = tile.value / 10
    val target = tile.value % 10 % 3
    val bend = if (tile.value % 10 >= 3) 22f else -22f
    for (i in 0 until count) {
        val x = 50f + (i - (count - 1) * .5f) * 32f
        val path = Path().apply {
            moveTo(x, 36f)
            cubicTo(x + bend, 50f, x - bend, 65f, x, 83f)
        }
        drawPath(path, forestInk, style = Stroke(2.8f))
        balloon(i, Offset(x, 20f), 14f)
        if (i == target) {
            val star = Path().apply {
                moveTo(x, 72f)
                for ((dx, y) in listOf(4f to 80f, 13f to 81f, 6f to 87f, 8f to 96f,
                    0f to 92f, -8f to 96f, -6f to 87f, -13f to 81f, -4f to 80f)) lineTo(x + dx, y)
                close()
            }
            drawPath(star, Color(0xFFFFC72D))
            drawPath(star, Color(0xFFA55912), style = Stroke(2f, join = StrokeJoin.Round))
        } else drawCircle(Color(0xFF839BA7), 6f, Offset(x, 86f))
    }
}

private fun DrawScope.toothTime(code: Int) {
    drawCircle(listOf(Color(0xFFFFCDD2), Color(0xFFAFDCF8), Color(0xFFADE7CC))[code % 3], 46f, Offset(50f,50f))
    val tooth = Path().apply {
        moveTo(50f, 23f)
        cubicTo(15f, 8f, 11f, 36f, 24f, 55f)
        cubicTo(29f, 64f, 26f, 84f, 37f, 85f)
        cubicTo(46f, 85f, 42f, 62f, 50f, 62f)
        cubicTo(58f, 62f, 54f, 85f, 63f, 85f)
        cubicTo(74f, 84f, 71f, 64f, 76f, 55f)
        cubicTo(89f, 36f, 85f, 8f, 50f, 23f)
        close()
    }
    drawPath(tooth, Brush.verticalGradient(listOf(Color.White, Color(0xFFD6F2FA)), 40f, 84f))
    drawPath(tooth, forestInk, style = Stroke(3f))
    for (x in listOf(37f,63f)) drawCircle(forestInk, 3f, Offset(x,44f))
    drawArc(forestInk, 10f, 160f, false, Offset(44f,44f), Size(12f,10f), style = Stroke(2.5f, cap = StrokeCap.Round))
    if (code >= 3) {
        val crumb = Color(0xFF8E4726)
        val x = 33f + (code - 3) * 16f
        drawCircle(crumb, 7f, Offset(x,32f))
        drawCircle(crumb, 4f, Offset(x + 8f,29f))
        drawCircle(crumb, 5f, Offset(100f - x,59f))
    }
}

private fun DrawScope.feelingFace(mood: Int, bear: Boolean) {
    val coat = if (bear) Color(0xFFC07144) else Color(0xFFFFC23D)
    for (x in listOf(20f,80f)) if (bear) {
        drawCircle(coat, 16f, Offset(x,24f))
        drawCircle(Color(0xFFFFBB91), 10f, Offset(x,24f))
    }
    drawCircle(Brush.verticalGradient(listOf(if (bear) Color(0xFFF5AD60) else Color(0xFFFFEB81), coat), 18f,86f), 42f, Offset(50f,53f))
    if (bear) drawOval(Color(0xFFFFE2AE), Offset(23f,49f), Size(54f,40f))
    for (x in listOf(32f,68f)) {
        drawCircle(forestInk, if (mood == 2) 7f else 5f, Offset(x,42f))
        drawCircle(Color.White, 1.8f, Offset(x - 1f,40f))
        drawOval(Color(0x99FF776E), Offset(x - 8f,51f), Size(16f,7f))
    }
    if (bear) drawOval(forestInk, Offset(44f,52f), Size(12f,7f))
    when (mood) {
        0 -> drawArc(forestInk, 10f,160f,false,Offset(31f,48f),Size(38f,27f),style=Stroke(5f, cap=StrokeCap.Round))
        1 -> {
            drawArc(forestInk, 195f,150f,false,Offset(34f,66f),Size(32f,23f),style=Stroke(5f, cap=StrokeCap.Round))
            drawOval(Color(0xFF338FE4), Offset(18f,50f), Size(9f,15f))
        }
        else -> drawOval(forestInk, Offset(41f,62f), Size(18f,21f))
    }
}

private fun DrawScope.mixPaint(tile: LearningTile) {
    val id = tile.value
    fun stamp(k: Int, x: Float, y: Float) {
        when (k) {
            0 -> drawCircle(forestInk, 8f, Offset(x,y))
            1 -> drawRect(forestInk, Offset(x-7f,y-7f),Size(14f,14f))
            else -> drawPath(Path().apply { moveTo(x,y-10f); lineTo(x+9f,y+7f); lineTo(x-9f,y+7f); close() },forestInk)
        }
    }
    if (tile.picture == Picture.PAINT_PAIR) {
        val paint = listOf(Color(0xFFEE4651),Color(0xFFFFD239),Color(0xFF4385EA))
        for (i in 0..1) {
            val x = 24f + i*52f
            val k = (id+i)%3
            drawCircle(paint[k],22f, Offset(x,50f))
            drawCircle(Color.White,13f,Offset(x,50f))
            stamp(k,x,50f)
        }
    } else {
        val colour = listOf(Color(0xFFFA832B),Color(0xFF36AC65),Color(0xFF9951D1))[id]
        drawRoundRect(colour,Offset(16f,24f),Size(68f,64f),CornerRadius(14f))
        drawOval(forestInk, Offset(11f,12f),Size(78f,26f))
        drawOval(colour, Offset(15f,16f),Size(70f,18f))
        drawRoundRect(Color.White,Offset(22f,43f),Size(56f,32f),CornerRadius(8f))
        stamp(id,37f,59f)
        stamp((id+1)%3,63f,59f)
    }
}

private fun DrawScope.seeSaw(tile: LearningTile) {
    fun rider(id: Int, c: Offset, r: Float) {
        val coat = if (id == 0) Color(0xFFAB71D4) else Color(0xFFC87D45)
        for (side in listOf(-1f,1f)) {
            if (id == 0) drawOval(coat, c+Offset(side*.42f-.23f,-1.85f)*r, Size(.46f*r,1.35f*r))
            else drawCircle(coat, .44f*r, c+Offset(side*.72f,-.72f)*r)
        }
        drawCircle(coat,r,c)
        drawOval(Color(0xFFFFF0D7), c + Offset(-.54f,.06f)*r,Size(1.08f*r,.75f*r))
        drawCircle(forestInk,.13f*r,c+Offset(0f,.23f)*r)
        for (side in listOf(-1f,1f)) drawCircle(forestInk,.13f*r,c+Offset(side*.43f,-.16f)*r)
    }
    if (tile.picture == Picture.RIDER) return rider(tile.value,Offset(50f,62f),31f)
    val dy = if (tile.value % 2 == 0) 17f else -17f
    drawOval(Color(0xFF86C65F),Offset(3f,85f),Size(94f,12f))
    drawPath(Path().apply { moveTo(50f,60f);lineTo(68f,90f);lineTo(32f,90f);close() },Color(0xFFFDAD34))
    drawLine(forestInk,Offset(6f,63f+dy),Offset(94f,63f-dy),6f, StrokeCap.Round)
    drawCircle(Color.White,3f,Offset(50f,63f))
    rider(tile.value/2,Offset(18f,47f+dy*.73f),14f)
    rider(1-tile.value/2,Offset(82f,47f-dy*.73f),14f)
}

private fun DrawScope.moonTile(phase: Int) {
    val sky = Color(0xFF263454)
    val c = Offset(50f, 50f)
    drawRoundRect(sky, Offset(3f, 3f), Size(94f, 94f), CornerRadius(26f))
    for (point in listOf(Offset(20f, 22f), Offset(79f, 80f), Offset(84f, 27f), Offset(16f, 69f))) {
        drawLine(Color.White, point - Offset(3f, 0f), point + Offset(3f, 0f), 1.7f)
        drawLine(Color.White, point - Offset(0f, 3f), point + Offset(0f, 3f), 1.7f)
    }
    val disc = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, 30f)) }
    clipPath(disc) {
        drawCircle(Color(0xFFFFE086), 30f, c)
        drawCircle(Color(0xFFFFF4BA), 27f, c + Offset(4f, -3f))
        for (point in listOf(Offset(64f, 38f), Offset(69f, 55f), Offset(40f, 67f)))
            drawCircle(Color(0xFFFFDF83), 4f, point)
        val shadow = Color(0xFF485785)
        when (phase) {
            0 -> drawCircle(shadow, 31f, c)
            1 -> drawCircle(shadow, 30f, c - Offset(14f, 0f))
            2 -> drawRect(shadow, Offset(20f, 20f), Size(30f, 60f))
        }
    }
    drawCircle(Color(0xFFA9C3EF), 30f, c, style = Stroke(1.5f))
}

private fun DrawScope.bloomTile(value: Int) {
    val petals = listOf(Color(0xFFEF5285), Color(0xFF9D5BD7), Color(0xFFFF7734), Color(0xFF428BE1))[value % 4]
    val leaf = Color(0xFF278356)
    drawOval(Color(0x552B9553), Offset(20f, 86f), Size(60f, 9f))
    drawLine(leaf, Offset(50f, 48f), Offset(50f, 88f), 6f, StrokeCap.Round)
    for (side in listOf(-1, 1)) {
        val base = Offset(50f, if (side < 0) 77f else 84f)
        rotate(side * 55f, base) { drawOval(Color(0xFF44B565), base - Offset(9f, 34f), Size(18f, 34f)) }
    }
    val c = Offset(50f, 34f)
    if (value >= 4) {
        repeat(8) { rotate(it * 45f, c) { drawOval(petals, Offset(39f, 3f), Size(22f, 34f)) } }
        drawCircle(Color(0xFFBA4D24), 16f, c)
        drawCircle(Color(0xFFFFD83C), 13f, c)
        drawCircle(Color(0xFFFFF3A6), 4f, c - Offset(4f, 5f))
    } else {
        drawOval(petals, Offset(32f, 11f), Size(36f, 46f))
        drawOval(Color.White.copy(alpha = .3f), Offset(39f, 17f), Size(9f, 19f))
        for (angle in listOf(-45f, 45f)) rotate(angle, Offset(50f, 58f)) {
            drawOval(leaf, Offset(42f, 25f), Size(16f, 35f))
        }
    }
}

private fun DrawScope.travelTile(tile: LearningTile) {
    val coral = Color(0xFFE65449)
    val honey = Color(0xFFFFC342)
    val blue = Color(0xFF3083C6)
    if (tile.picture == Picture.ROUTE) {
        drawRoundRect(listOf(blue, Color(0xFF65C5E8), Color(0xFF68B55A))[tile.value],
            Offset(2f, 10f), Size(96f, 80f), CornerRadius(20f))
        when (tile.value) {
            0 -> for (y in listOf(30f, 49f, 68f)) drawPath(Path().apply {
                moveTo(12f, y)
                repeat(3) { val x = 12f + it * 25f; cubicTo(x + 9f, y - 16f, x + 15f, y + 16f, x + 25f, y) }
            }, Color.White, style = Stroke(4f, cap = StrokeCap.Round))
            1 -> for (c in listOf(Offset(36f, 38f), Offset(65f, 67f))) {
                drawRoundRect(Color.White, c - Offset(24f, 8f), Size(48f, 16f), CornerRadius(9f))
                drawCircle(Color.White, 13f, c - Offset(3f, 5f))
            }
            else -> {
                drawRect(Color(0xFF475069), Offset(28f, 10f), Size(44f, 80f))
                repeat(4) { drawRect(Color.White, Offset(48f, 14f + it * 20f), Size(4f, 12f)) }
            }
        }
        return
    }
    when (tile.value) {
        0 -> {
            drawLine(forestInk, Offset(46f, 9f), Offset(46f, 67f), 4f)
            drawPath(Path().apply { moveTo(50f, 10f); lineTo(86f, 55f); lineTo(50f, 55f); close() }, coral)
            drawPath(Path().apply { moveTo(42f, 21f); lineTo(13f, 55f); lineTo(42f, 55f); close() }, honey)
            drawPath(Path().apply { moveTo(5f, 62f); lineTo(95f, 62f); lineTo(76f, 82f); lineTo(24f, 82f); close() }, blue)
            repeat(3) { drawCircle(Color.White, 4f, Offset(32f + 18f * it, 71f)) }
        }
        1 -> {
            for (x in listOf(37f, 63f)) drawLine(forestInk, Offset(x, 55f), Offset(x, 80f), 3f)
            drawOval(coral, Offset(14f, 4f), Size(72f, 64f))
            drawOval(honey, Offset(31f, 4f), Size(38f, 64f))
            drawRoundRect(Color(0xFF925535), Offset(32f, 76f), Size(36f, 19f), CornerRadius(6f))
        }
        else -> {
            drawRoundRect(blue, Offset(23f, 21f), Size(54f, 38f), CornerRadius(15f))
            drawRoundRect(Color(0xFFC8F4FF), Offset(30f, 27f), Size(40f, 25f), CornerRadius(9f))
            drawRoundRect(coral, Offset(5f, 44f), Size(90f, 29f), CornerRadius(12f))
            drawCircle(honey, 5f, Offset(87f, 55f))
            for (x in listOf(26f, 74f)) {
                drawCircle(forestInk, 12f, Offset(x, 72f))
                drawCircle(Color.White, 5f, Offset(x, 72f))
            }
        }
    }
}

private fun DrawScope.footprintTile(tile: LearningTile) {
    val gold = Color(0xFFFFBD35)
    fun print(c: Offset, ink: Color) {
        when (tile.value) {
            0 -> {
                drawOval(ink, c + Offset(-12f, -2f), Size(24f, 18f))
                for (x in -1..1) drawCircle(ink, 4.5f, c + Offset(11f * x, if (x == 0) -12f else -8f))
            }
            1 -> for (x in -1..1) drawLine(ink, c + Offset(0f, 13f),
                c + Offset(x * 13f, if (x == 0) -15f else -6f), 5f, StrokeCap.Round)
            else -> {
                drawRoundRect(ink, c - Offset(12f, 19f), Size(24f, 23f), CornerRadius(9f))
                drawRect(ink, c + Offset(-10f, 7f), Size(20f, 11f))
            }
        }
    }
    if (tile.picture == Picture.PRINT) {
        drawRoundRect(Color(0xFFFFD59D), Offset(6f, 3f), Size(88f, 94f), CornerRadius(25f))
        for (c in listOf(Offset(31f, 27f), Offset(69f, 50f), Offset(31f, 73f))) print(c, Color(0xFF955331))
    } else {
        if (tile.value == 2) {
            drawRoundRect(Color(0xFF387AB9), Offset(13f, 13f), Size(36f, 59f), CornerRadius(7f))
            drawRoundRect(Color(0xFF387AB9), Offset(13f, 47f), Size(62f, 29f), CornerRadius(14f))
            drawRect(gold, Offset(10f, 12f), Size(42f, 9f))
            drawLine(forestInk, Offset(16f, 76f), Offset(66f, 76f), 6f, StrokeCap.Round)
        } else {
            val cat = tile.value == 0
            val fur = if (cat) Color(0xFFDC8142) else gold
            if (cat) for (x in listOf(24f, 58f)) drawPath(Path().apply {
                moveTo(x - 11f, 36f); lineTo(x - 9f, 5f); lineTo(x + 15f, 25f); close()
            }, fur)
            drawCircle(fur, 32f, Offset(41f, 45f))
            drawOval(if (cat) forestInk else Color(0xFFE66124), Offset(33f, 49f), Size(16f, 10f))
            for (x in listOf(27f, 55f)) drawCircle(forestInk, 4f, Offset(x, 40f))
        }
        drawCircle(Color.White, 23f, Offset(74f, 74f))
        drawCircle(forestInk, 23f, Offset(74f, 74f), style = Stroke(2f))
        print(Offset(74f, 74f), forestInk)
    }
}

private val townColours = listOf(Color(0xFFE1507E), Color(0xFF337CCB), Color(0xFF894DC3), Color(0xFF21885B))

private fun DrawScope.duckTile(value: Int) {
    val x = if (value % 3 == 1) 24f else if (value % 3 == 2) 76f else 50f
    val roof = 100f - x
    val fabric = townColours[value / 3]
    drawRoundRect(Color(0xFFD3EDFF), Offset(1f, 4f), Size(98f, 92f), CornerRadius(19f))
    for (i in 1..7) for (j in 0..3) {
        val p = Offset(12f * i, 13f + j * 20f + i % 2 * 5f)
        if (kotlin.math.abs(p.x - roof) > 21f || j == 0)
            drawLine(Color(0xFF539CCC), p, p + Offset(0f, 7f), 2.6f, StrokeCap.Round)
    }
    drawLine(forestInk, Offset(roof, 13f), Offset(roof, 65f), 3f, StrokeCap.Round)
    drawArc(fabric, 180f, 180f, true, Offset(roof - 23f, 15f), Size(46f, 48f))
    drawArc(Color.White.copy(alpha = .3f), 180f, 180f, true, Offset(roof - 10f, 15f), Size(20f, 48f))
    drawLine(forestInk, Offset(roof - 22f, 39f), Offset(roof + 22f, 39f), 2f)
    drawOval(Color(0xFF64ADC1), Offset(x - 21f, 80f), Size(42f, 10f))
    drawOval(Color(0xFFFFBC30), Offset(x - 19f, 60f), Size(37f, 24f))
    drawCircle(Color(0xFFFFD858), 13f, Offset(x + 5f, 58f))
    drawCircle(forestInk, 2.6f, Offset(x + 8f, 55f))
    drawOval(Color(0xFFEF7028), Offset(x + 12f, 59f), Size(11f, 6f))
    drawOval(Color(0xFFFFE074), Offset(x - 14f, 65f), Size(19f, 11f))
}

private fun DrawScope.trafficTile(value: Int) {
    val lamp = value % 3
    drawLine(forestInk, Offset(74f, 66f), Offset(74f, 87f), 6f)
    drawRoundRect(forestInk, Offset(54f, 2f), Size(40f, 74f), CornerRadius(12f))
    for (i in 0..2) {
        val c = Offset(74f, 16f + i * 23f)
        drawCircle(if (lamp != (i + 1) % 3) Color(0xFF425464)
            else listOf(Color(0xFFE04042), Color(0xFFFFC438), Color(0xFF00B576))[i], 10f, c)
        if (lamp == 1 && i == 0) drawLine(Color.White, c - Offset(6f, 0f), c + Offset(6f, 0f), 4f)
        if (lamp == 0 && i == 2) {
            drawLine(Color.White, c - Offset(7f, 0f), c + Offset(6f, 0f), 3f)
            for (dy in listOf(-5f, 5f)) drawLine(Color.White, c + Offset(1f, dy), c + Offset(6f, 0f), 3f)
        }
    }
    drawLine(forestInk, Offset(7f, 88f), Offset(90f, 88f), 3f, StrokeCap.Round)
    val paint = townColours[value / 3]
    drawRoundRect(paint, Offset(9f, 47f), Size(30f, 24f), CornerRadius(10f))
    drawRoundRect(Color(0xFFB4E5F3), Offset(14f, 51f), Size(20f, 15f), CornerRadius(5f))
    drawRoundRect(paint, Offset(2f, 61f), Size(49f, 19f), CornerRadius(7f))
    for (x in listOf(13f, 39f)) {
        drawCircle(forestInk, 8f, Offset(x, 79f))
        drawCircle(Color.White, 3f, Offset(x, 79f))
    }
}

private fun DrawScope.hatchTile(value: Int) {
    val stage = value % 3
    val shell = listOf(Color(0xFF57BDB4), Color(0xFFA984D1), Color(0xFF6CADDE))[value / 3]
    drawOval(Color(0x55798643), Offset(11f, 80f), Size(78f, 15f))
    val crack = Path().apply {
        moveTo(20f, 54f)
        for (i in 1..6) lineTo(20f + 10f * i, if (i % 2 == 0) 54f else 41f)
    }
    if (stage == 2) {
        drawCircle(Color(0xFFFFCC42), 28f, Offset(50f, 37f))
        for (x in listOf(39f, 61f)) drawCircle(forestInk, 3.4f, Offset(x, 32f))
        drawOval(Color(0xFFF7732A), Offset(42f, 38f), Size(16f, 10f))
    }
    val egg = Path().apply {
        moveTo(20f, 54f)
        cubicTo(23f, -11f, 77f, -11f, 80f, 54f)
        cubicTo(83f, 103f, 17f, 103f, 20f, 54f)
    }
    clipPath(egg) {
        if (stage == 2) {
            crack.lineTo(80f, 96f); crack.lineTo(20f, 96f); crack.close()
            drawPath(crack, shell)
        } else drawPath(egg, shell)
        for (x in listOf(31f, 50f, 69f)) drawCircle(Color.White.copy(alpha = .56f), 5f, Offset(x, 68f))
        if (stage == 1) drawPath(crack, forestInk, style = Stroke(5f))
    }
}

private fun DrawScope.shareTile(value: Int) {
    val rabbits = value / 5
    val carrots = value % 5
    val coat = Color(0xFFC18267)
    for (i in 0 until rabbits) {
        val c = Offset(50f + (i - (rabbits - 1) / 2f) * 29f, 35f)
        for (x in listOf(-6f, 6f)) {
            drawOval(coat, c + Offset(x - 4f, -29f), Size(8f, 25f))
            drawOval(Color(0xFFFFBEC5), c + Offset(x - 2f, -25f), Size(4f, 15f))
        }
        drawCircle(coat, 13f, c)
        drawCircle(Color(0xFFFFDFCD), 6f, c + Offset(0f, 5f))
        for (x in listOf(-5f, 5f)) drawCircle(forestInk, 1.8f, c + Offset(x, -2f))
        drawCircle(forestInk, 1.8f, c + Offset(0f, 3f))
    }
    val step = if (carrots == 4) 23f else 29f
    for (i in 0 until carrots) {
        val x = 50f + (i - (carrots - 1) / 2f) * step
        for (k in -1..1) drawLine(Color(0xFF359858), Offset(x, 67f), Offset(x + 6f * k, 56f), 4f, StrokeCap.Round)
        drawPath(Path().apply {
            moveTo(x - 9f, 70f); cubicTo(x - 9f, 61f, x + 9f, 61f, x + 9f, 70f)
            lineTo(x, 95f); close()
        }, Color(0xFFF57B24))
        drawLine(Color(0xFFC44D1A), Offset(x - 6f, 76f), Offset(x, 76f), 2f)
    }
}

private fun DrawScope.keyTile(teeth: Int, lock: Boolean) {
    val brass = Color(0xFFFFBE38)
    if (lock) {
        drawRoundRect(forestInk, Offset(27f, 6f), Size(46f, 54f), CornerRadius(23f), style = Stroke(9f))
        drawRoundRect(Color(0xFF287F87), Offset(6f, 32f), Size(88f, 62f), CornerRadius(15f))
        drawRoundRect(Color(0xFF48C9B7), Offset(6f, 30f), Size(88f, 57f), CornerRadius(15f))
        drawLine(forestInk, Offset(21f, 50f), Offset(79f, 50f), 10f, StrokeCap.Round)
    } else {
        drawCircle(Color(0xFFCD7019), 18f, Offset(22f, 48f))
        drawCircle(brass, 18f, Offset(22f, 44f))
        drawCircle(Color(0xFFFFF8EA), 8f, Offset(20f, 44f))
        drawLine(Color(0xFFCD7019), Offset(37f, 48f), Offset(90f, 48f), 11f, StrokeCap.Round)
        drawLine(brass, Offset(37f, 44f), Offset(90f, 44f), 11f, StrokeCap.Round)
        drawLine(Color.White.copy(.6f), Offset(39f, 41f), Offset(88f, 41f), 3f, StrokeCap.Round)
    }
    repeat(teeth) {
        val x = (if (lock) 50f else 66f) + (it - (teeth - 1) * .5f) * 18f
        val y = if (lock) 50f else 44f
        drawRoundRect(if (lock) forestInk else brass, Offset(x - 5f, y), Size(10f, 22f), CornerRadius(3f))
    }
}

private fun DrawScope.plankTile(value: Int) {
    val width = 10f + 28f * (value % 4)
    val colour = townColours[value / 4]
    val x = (100f - width) / 2
    drawOval(forestInk.copy(.12f), Offset(x, 70f), Size(width, 9f))
    drawRoundRect(forestInk, Offset(x, 35f), Size(width, 39f), CornerRadius(7f))
    drawRoundRect(colour, Offset(x, 30f), Size(width, 39f), CornerRadius(7f))
    drawLine(Color.White.copy(.5f), Offset(x + 6f, 35f), Offset(94f - x, 35f), 3f, StrokeCap.Round)
    for (i in listOf(-1, 1)) drawCircle(Color.White, 2.7f, Offset(50f + i * 7, 49f))
    drawArc(Color.White, 10f, 160f, false, Offset(45f, 52f), Size(10f, 8f), style = Stroke(2.5f))
}

private fun DrawScope.snailTile(value: Int) {
    drawRoundRect(Color(0xFFD7F3BE), Offset(0f, 9f), Size(100f, 82f), CornerRadius(16f))
    drawRoundRect(Color(0xFFFFDA91), Offset(0f, 47f), Size(100f, 28f), CornerRadius(10f))
    drawOval(Color(0xFF208554), Offset(81f, 36f), Size(15f, 31f))
    drawLine(Color(0xFFABF46F), Offset(83f, 67f), Offset(90f, 45f), 2f)
    if (value % 3 != 0) {
        val x = if (value % 3 == 1) 50f else 68f
        drawRoundRect(Color(0xFF595368), Offset(x - 10f, 38f), Size(21f, 34f), CornerRadius(8f))
        drawOval(Color(0xFF9793AD), Offset(x - 7f, 41f), Size(14f, 10f))
    }
    drawLine(forestInk, Offset(8f, 62f), Offset(33f, 62f), 9f, StrokeCap.Round)
    drawCircle(townColours[value / 3], 13f, Offset(17f, 48f))
    drawArc(Color.White.copy(.8f), 18f, 295f, false, Offset(10f, 41f), Size(14f, 14f), style = Stroke(2.5f))
    drawLine(forestInk, Offset(33f, 60f), Offset(33f, 40f), 5f, StrokeCap.Round)
    drawCircle(forestInk, 6f, Offset(33f, 37f))
    drawCircle(Color.White, 2f, Offset(35f, 36f))
}

private fun DrawScope.parcelTile(value: Int) {
    val colour = townColours[value / 3]
    val ribbon = Color(0xFFFFCE42)
    val open = value % 3 == 2
    drawRoundRect(colour, Offset(17f, 45f), Size(66f, 45f), CornerRadius(6f))
    drawRect(ribbon, Offset(44f, 45f), Size(12f, 45f))
    drawRoundRect(forestInk.copy(if (open) .8f else .25f), Offset(17f, 42f), Size(66f, 12f), CornerRadius(4f))
    val x = if (open) 61f else 50f
    val y = if (open) 19f else 34f
    drawRoundRect(colour, Offset(x - 38f, y), Size(76f, 16f), CornerRadius(4f))
    drawRect(ribbon, Offset(x - 6f, y), Size(12f, 16f))
    if (value % 3 != 1) {
        for (i in listOf(-1, 1)) drawOval(ribbon, Offset(x + i * 10f - 10f, y - 15f), Size(20f, 14f), style = Stroke(5f))
        drawCircle(Color(0xFFFF9D28), 6f, Offset(x, y - 2f))
    }
}

private fun DrawScope.iceTray(value: Int) {
    val stage = value % 3
    drawOval(townColours[value / 3], Offset(2f, 53f), Size(96f, 37f))
    drawOval(Color(0xFFFFF5DD), Offset(6f, 55f), Size(88f, 29f))
    if (stage > 0) {
        drawOval(Color(0xFF39AAD4), Offset(11f, 58f), Size(78f, 23f))
        drawOval(Color.White.copy(.75f), Offset(20f, 64f), Size(15f, 4f))
    }
    if (stage < 2) {
        val side = if (stage == 0) 61f else 29f
        val pos = Offset(50f - side / 2, 71f - side)
        drawRoundRect(Color(0xFF257AAE), pos, Size(side, side), CornerRadius(8f))
        drawRoundRect(Color(0xFF8FE8FA), pos + Offset(3f, 3f), Size(side - 6f, side - 9f), CornerRadius(6f))
        drawLine(Color.White, pos + Offset(.2f, .46f) * side, pos + Offset(.46f, .2f) * side, 4f, StrokeCap.Round)
    }
}

private fun DrawScope.kittenGrove(value: Int) {
    drawRoundRect(Color(0xFFCDEFA6), Offset(0f, 65f), Size(100f, 22f), CornerRadius(11f))
    val cat = listOf(1, 0, 2)[value % 3]
    for (i in 0..2) {
        val x = 18f + 32f * i
        if (i == cat) {
            val fur = townColours[value / 3]
            drawPath(Path().apply {
                moveTo(x - 15f, 60f); lineTo(x - 15f, 38f); lineTo(x, 52f)
                lineTo(x + 15f, 38f); lineTo(x + 15f, 60f); close()
            }, fur)
            drawCircle(fur, 16f, Offset(x, 61f))
            drawOval(Color.White, Offset(x - 9f, 63f), Size(18f, 12f))
            for (d in listOf(-6f, 6f)) drawCircle(forestInk, 2.5f, Offset(x + d, 59f))
            drawCircle(forestInk, 2.5f, Offset(x, 66f))
        } else {
            drawLine(Color(0xFF924E33), Offset(x, 34f), Offset(x, 73f), 7f, StrokeCap.Round)
            drawRoundRect(Color(0xFF22775A), Offset(x - 14f, 9f), Size(28f, 48f), CornerRadius(14f))
            drawOval(Color(0xFF64C76B), Offset(x - 10f, 12f), Size(17f, 28f))
        }
    }
}

private fun DrawScope.mirrorWings(value: Int) {
    for (side in listOf(-1, 1)) {
        val x = 50f + side * 24f
        drawLine(forestInk, Offset(50f, 38f), Offset(50f + side * 10, 10f), 3f, StrokeCap.Round)
        drawCircle(forestInk, 4f, Offset(50f + side * 10, 10f))
        drawOval(Color(0xFFE56951), Offset(x - 17f, 52f), Size(34f, 40f))
        drawOval(Color(0xFF823A9E), Offset(x - 22f, 18f), Size(44f, 49f))
        val dots = if (side < 0) value / 10 else value % 10
        drawCircle(Color.White, 6f, Offset(x, 32f))
        if (dots >= 2) drawCircle(Color.White, 6f, Offset(x, 52f))
        if (dots == 3) drawCircle(Color.White, 6f, Offset(x, 75f))
    }
    drawOval(forestInk, Offset(43f, 36f), Size(14f, 50f))
    drawCircle(forestInk, 10f, Offset(50f, 32f))
    for (x in listOf(46f, 54f)) drawCircle(Color.White, 2f, Offset(x, 31f))
}

private fun DrawScope.wishCake(value: Int) {
    drawRoundRect(townColours[value / 3], Offset(11f, 53f), Size(78f, 37f), CornerRadius(8f))
    drawRect(Color(0xFFFFECB7), Offset(11f, 72f), Size(78f, 6f))
    for (i in 0..5) drawCircle(Color(0xFFFFC9DE), 8f, Offset(17.5f + i * 13, 55f))
    for (i in 0..1) {
        val x = 33f + 34f * i
        drawLine(forestInk, Offset(x, 27f), Offset(x, 40f), 3f)
        drawRoundRect(Color(0xFF3963BA), Offset(x - 6f, 34f), Size(12f, 21f), CornerRadius(2f))
        if (i < value % 3) {
            drawOval(Color(0xFFF14D21), Offset(x - 9f, 3f), Size(18f, 25f))
            drawOval(Color(0xFFFFDC43), Offset(x - 5f, 12f), Size(10f, 14f))
        }
    }
}

private fun DrawScope.coatZip(value: Int) {
    val fabric = townColours[value / 3]
    val state = value % 3
    val top = 19f + state * 30f
    val spread = state * 9f
    for (sign in listOf(-1f, 1f)) {
        drawLine(fabric, Offset(50f + 20f * sign, 26f), Offset(50f + 39f * sign, 66f), 19f, StrokeCap.Round)
        drawLine(forestInk, Offset(50f + 31f * sign, 50f), Offset(50f + 35f * sign, 68f), 3f, StrokeCap.Round)
    }
    drawRoundRect(fabric, Offset(21f, 13f), Size(58f, 75f), CornerRadius(9f))
    drawPath(Path().apply {
        moveTo(50f - spread, 12f)
        lineTo(50f + spread, 12f)
        lineTo(50f, top)
        close()
    }, Color(0xFFFFE4AA))
    for (sign in listOf(-1, 1)) {
        drawLine(forestInk, Offset(50f + sign * spread, 13f), Offset(50f, top), 4f, StrokeCap.Round)
        drawLine(Color.White.copy(.7f), Offset(50f + 20f * sign, 62f), Offset(50f + 13f * sign, 68f), 3f, StrokeCap.Round)
    }
    drawLine(forestInk, Offset(50f, top), Offset(50f, 87f), 7f)
    for (i in 0 until 11) if (84 - i * 6 > top) drawRect(Color.White, Offset(47f, 82f - 6f * i), Size(6f, 2f))
    drawRoundRect(Color(0xFFFFD04B), Offset(44f, top - 4f), Size(12f, 15f), CornerRadius(3f))
    drawCircle(forestInk, 2.5f, Offset(50f, top + 6f))
}

private fun DrawScope.pondDiver(value: Int) {
    val y = 74f - 24f * (value % 3)
    drawRoundRect(Color(0xFFB8F0FA), Offset(0f, 5f), Size(100f, 90f), CornerRadius(13f))
    drawCircle(Color(0xFFFFD551), 8f, Offset(12f, 16f))
    drawRoundRect(Color(0xFF358CE3), Offset(0f, 49f), Size(100f, 46f), CornerRadius(10f))
    val fish = townColours[value / 3]
    drawPath(Path().apply {
        moveTo(12f, y - 14f)
        lineTo(36f, y)
        lineTo(12f, y + 14f)
        close()
    }, Color(0xFFFFAD32))
    drawOval(fish, Offset(26f, y - 15f), Size(51f, 30f))
    drawOval(Color.White, Offset(26f, y - 15f), Size(51f, 30f), style = Stroke(2f))
    drawOval(Color(0xFFFFD66C), Offset(33f, y), Size(19f, 9f))
    drawCircle(Color.White, 6f, Offset(62f, y - 3f))
    drawCircle(forestInk, 3.5f, Offset(64f, y - 3f))
    for (i in 0..4) drawArc(Color.White, 0f, 180f, false, Offset(1f + 19.6f * i, 42f), Size(19.6f, 13f), style = Stroke(3f))
    if (value % 3 == 0) for (i in 0..1) drawCircle(Color.White, 3f + i, Offset(84f + 7f * i, 69f - 10f * i), style = Stroke(1.8f))
}

private fun DrawScope.harbourLight(value: Int) {
    val state = value % 3
    drawRoundRect(Color(0xFF242657), Offset(0f, 4f), Size(100f, 92f), CornerRadius(14f))
    drawRoundRect(Color(0xFF326EB5), Offset(0f, 73f), Size(100f, 23f), CornerRadius(10f))
    for (i in 0..3) drawCircle(Color.White, 1.4f, Offset(35f + i * 17, 11f + i % 2 * 7))
    if (state != 2) {
        val end = if (state == 0) 70f else 23f
        drawPath(Path().apply {
            moveTo(19f, 30f)
            lineTo(98f, end - 18f)
            lineTo(98f, end + 18f)
            close()
        }, Color(0xFFFFDF66))
    }
    drawRoundRect(Color.White, Offset(8f, 34f), Size(21f, 45f), CornerRadius(4f))
    for (i in 0..1) drawRect(Color(0xFFEC5456), Offset(8f, 40f + 19f * i), Size(21f, 9f))
    drawCircle(if (state == 2) Color(0xFF777F94) else Color(0xFFFFCF32), 9f, Offset(18f, 29f))
    drawLine(Color(0xFFEF5A60), Offset(7f, 20f), Offset(29f, 20f), 6f, StrokeCap.Round)
    drawRect(Color.White, Offset(63f, 53f), Size(20f, 16f))
    drawRect(forestInk, Offset(69f, 57f), Size(10f, 7f))
    drawRoundRect(townColours[value / 3], Offset(51f, 67f), Size(42f, 12f), CornerRadius(6f))
    drawLine(Color.White, Offset(51f, 67f), Offset(93f, 67f), 3f)
}

private fun DrawScope.tunnelTrip(value: Int) {
    val x = 4f + 26f * (value % 3)
    drawRoundRect(Color(0xFFACE6FE), Offset(0f, 10f), Size(100f, 81f), CornerRadius(12f))
    drawCircle(Color(0xFFFFC445), 10f, Offset(17f, 27f))
    drawRoundRect(Color(0xFF697084), Offset(41f, 13f), Size(59f, 73f), CornerRadius(22f))
    drawRoundRect(forestInk, Offset(50f, 25f), Size(49f, 63f), CornerRadius(17f))
    drawRoundRect(Color(0xFF77758A), Offset(0f, 74f), Size(100f, 17f), CornerRadius(8f))
    drawRoundRect(townColours[value / 3], Offset(x + 3f, 46f), Size(24f, 20f), CornerRadius(6f))
    drawRect(Color.White, Offset(x + 12f, 49f), Size(11f, 10f))
    drawRoundRect(townColours[value / 3], Offset(x, 60f), Size(38f, 14f), CornerRadius(5f))
    drawCircle(Color(0xFFFFE54B), 3f, Offset(x + 35f, 66f))
    for (dx in listOf(8f, 29f)) {
        drawCircle(Color(0xFF202133), 6f, Offset(x + dx, 74f))
        drawCircle(Color.White, 2.6f, Offset(x + dx, 74f))
    }
}

private fun DrawScope.kitchenPot(value: Int, lid: Boolean) {
    val n = value % 3
    val w = 41f + 19f * n
    val x = 50f - w / 2
    val paint = townColours[value / 3]
    val y = if (lid) 61f else 28f
    if (lid) {
        drawRoundRect(forestInk, Offset(39f, 19f), Size(22f, 18f), CornerRadius(7f))
        drawArc(paint, 180f, 180f, true, Offset(x, 32f), Size(w, 58f))
        drawArc(Color.White.copy(alpha = .45f), 200f, 60f, false, Offset(x + 7f, 38f), Size(w - 14f, 44f), style = Stroke(4f))
    } else {
        drawLine(forestInk, Offset(x - 7f, 43f), Offset(100f - x + 7f, 43f), 10f, StrokeCap.Round)
        drawRoundRect(paint, Offset(x, y), Size(w, 54f), CornerRadius(12f))
        drawLine(Color.White.copy(alpha = .48f), Offset(x + 9f, 43f), Offset(x + 9f, 62f), 5f, StrokeCap.Round)
    }
    drawRoundRect(forestInk, Offset(x - 2f, y - 5f), Size(w + 4f, 10f), CornerRadius(5f))
    for (i in 0..n) drawCircle(Color.White, 3f, Offset(50f + (i - n / 2f) * 12f, y))
}

private fun DrawScope.teddyLine(value: Int) {
    val state = value % 3
    val rope = townColours[value / 3]
    drawCircle(forestInk, 9f, Offset(50f, 13f), style = Stroke(6f))
    drawLine(rope, Offset(50f, 20f), Offset(50f, if (state == 2) 25f else 35f), 8f, StrokeCap.Round)
    drawLine(rope, Offset(50f, if (state == 2) 44f else 35f), Offset(50f, if (state == 1) 40f else 59f), 8f, StrokeCap.Round)
    if (state == 1) drawLine(rope, Offset(50f, 59f), Offset(50f, 65f), 8f, StrokeCap.Round)
    val caramel = Color(0xFFBA693B)
    for (x in listOf(30f, 70f)) {
        drawCircle(caramel, 10f, Offset(x, 60f))
        drawCircle(Color(0xFFFFC18E), 6f, Offset(x, 60f))
    }
    drawOval(caramel, Offset(25f, 54f), Size(50f, 42f))
    for (x in listOf(39f, 61f)) drawCircle(forestInk, 3.1f, Offset(x, 71f))
    drawOval(Color(0xFFFFDFBE), Offset(38f, 75f), Size(24f, 16f))
    drawCircle(forestInk, 4f, Offset(50f, 80f))
}

private fun DrawScope.cornPop(value: Int) {
    val stage = value % 3
    drawRoundRect(townColours[value / 3], Offset(3f, 3f), Size(94f, 94f), CornerRadius(24f))
    val puff = listOf(Offset(34f, 44f), Offset(54f, 32f), Offset(68f, 52f), Offset(49f, 64f), Offset(31f, 61f))
    if (stage > 0) {
        for (p in puff.take(if (stage == 1) 2 else 5)) {
            drawCircle(Color(0xFFF4D19B), 18f, p + Offset(0f, 5f))
            drawCircle(Color(0xFFFFFEEC), 18f, p)
        }
    }
    if (stage < 2) {
        drawOval(Color(0xFFC36718), Offset(26f, 41f), Size(48f, 43f))
        drawOval(Color(0xFFFFC434), Offset(26f, 36f), Size(48f, 42f))
        drawCircle(Color(0xFFFFF4A3), 6f, Offset(40f, 48f))
        if (stage == 1) drawPath(Path().apply {
            moveTo(45f, 36f); lineTo(55f, 49f); lineTo(47f, 56f); lineTo(58f, 65f)
        }, forestInk, style = Stroke(5f))
    } else drawOval(Color(0xFFDE913A), Offset(42f, 47f), Size(15f, 10f))
}

private fun DrawScope.pencilTip(value: Int) {
    val stage = value % 3
    val paint = townColours[value / 3]
    drawRoundRect(Color(0xFFF2858D), Offset(31f, 64f), Size(38f, 31f), CornerRadius(9f))
    drawRect(forestInk, Offset(31f, 68f), Size(38f, 14f))
    if (stage != 1) {
        drawPath(Path().apply {
            moveTo(31f, 43f)
            if (stage == 0) lineTo(50f, 5f) else {
                lineTo(38f, 19f); lineTo(50f, 34f); lineTo(62f, 19f)
            }
            lineTo(69f, 43f); close()
        }, Color(0xFFE9AD6E))
        if (stage == 0) drawPath(Path().apply {
            moveTo(41f, 23f); lineTo(50f, 5f); lineTo(59f, 23f); close()
        }, forestInk)
    }
    val top = if (stage == 1) 20f else 42f
    drawRect(paint, Offset(31f, top), Size(38f, 70f - top))
    drawRect(Color.White.copy(alpha = .38f), Offset(37f, top), Size(7f, 70f - top))
}

private fun DrawScope.waterCup(value: Int) {
    val x = when (value % 3) { 1 -> 21f; 2 -> 79f; else -> 50f }
    drawLine(forestInk, Offset(14f, 15f), Offset(50f, 15f), 13f, StrokeCap.Round)
    drawLine(forestInk, Offset(50f, 15f), Offset(50f, 24f), 13f, StrokeCap.Round)
    drawLine(Color(0xFFFD9654), Offset(20f, 6f), Offset(35f, 6f), 6f, StrokeCap.Round)
    for (y in listOf(39f, 54f)) {
        drawCircle(Color(0xFF1886D6), 5.5f, Offset(50f, y))
        drawCircle(Color.White, 1.6f, Offset(48f, y - 1f))
    }
    drawRoundRect(townColours[value / 3], Offset(x - 16f, 65f), Size(32f, 28f), CornerRadius(7f))
    drawLine(Color.White.copy(.6f), Offset(x - 9f, 74f), Offset(x - 9f, 83f), 4f, StrokeCap.Round)
    drawLine(forestInk, Offset(x - 17f, 65f), Offset(x + 17f, 65f), 5f, StrokeCap.Round)
}

private fun DrawScope.rollingToy(value: Int) {
    val paint = townColours[value / 3]
    rotate(17f, Offset(50f, 50f)) {
        drawLine(forestInk, Offset(15f, 78f), Offset(88f, 78f), 7f, StrokeCap.Round)
        when (value % 3) {
            0 -> {
                drawCircle(paint, 29f, Offset(46f, 46f))
                drawArc(Color.White.copy(.7f), 195f, 63f, false, Offset(26f, 26f), Size(40f, 40f), style = Stroke(6f, cap = StrokeCap.Round))
            }
            1 -> drawRoundRect(paint, Offset(20f, 23f), Size(52f, 52f), CornerRadius(3f))
            else -> drawPath(Path().apply { moveTo(14f, 75f); lineTo(46f, 18f); lineTo(78f, 75f); close() }, paint)
        }
    }
}

private fun DrawScope.playgroundSlide(value: Int) {
    val t = value % 3
    val x = 22f + 29f * t
    val y = 28f + 21f * t
    drawRoundRect(Color(0xFF63B873), Offset(5f, 83f), Size(90f, 11f), CornerRadius(6f))
    drawLine(forestInk, Offset(15f, 46f), Offset(15f, 83f), 6f, StrokeCap.Round)
    drawLine(townColours[value / 3], Offset(15f, 39f), Offset(79f, 81f), 10f, StrokeCap.Round)
    drawLine(townColours[value / 3], Offset(78f, 81f), Offset(90f, 81f), 10f, StrokeCap.Round)
    val fur = Color(0xFF9651AF)
    for (dx in listOf(-7f, 7f)) {
        drawLine(fur, Offset(x + dx, y - 20f), Offset(x + dx, y - 7f), 9f, StrokeCap.Round)
        drawCircle(Color(0xFFFFB4CF), 2.6f, Offset(x + dx, y - 18f))
    }
    drawCircle(fur, 14f, Offset(x, y))
    drawOval(Color.White, Offset(x - 10f, y - 6f), Size(20f, 16f))
    for (dx in listOf(-5f, 5f)) drawCircle(forestInk, 2f, Offset(x + dx, y))
    drawCircle(Color(0xFFDA4372), 2f, Offset(x, y + 4f))
}

private fun DrawScope.patternedFlag(value: Int) {
    drawLine(forestInk, Offset(14f, 11f), Offset(14f, 91f), 7f, StrokeCap.Round)
    drawCircle(Color(0xFFF6B321), 7f, Offset(14f, 10f))
    drawRoundRect(townColours[value / 3], Offset(18f, 17f), Size(76f, 57f), CornerRadius(6f))
    when (value % 3) {
        0 -> drawCircle(forestInk, 16f, Offset(56f, 45f))
        1 -> for (x in listOf(42f, 68f)) drawLine(forestInk, Offset(x, 17f), Offset(x, 74f), 10f)
        else -> {
            drawLine(forestInk, Offset(56f, 17f), Offset(56f, 74f), 10f)
            drawLine(forestInk, Offset(18f, 45f), Offset(94f, 45f), 10f)
        }
    }
}

private fun DrawScope.launchRocket(value: Int) {
    val stage = value % 3
    val y = 61f - 16f * stage
    val flame = Color(0xFFFF9225)
    if (stage == 0) drawLine(forestInk, Offset(14f, 89f), Offset(86f, 89f), 8f, StrokeCap.Round)
    if (stage == 1) for (x in listOf(18f, 82f)) {
        drawCircle(Color(0xFF95D2F5), 11f, Offset(x, 62f))
        drawRoundRect(Color(0xFF95D2F5), Offset(x - 15f, 61f), Size(30f, 11f), CornerRadius(5f))
    }
    if (stage == 2) for (p in listOf(Offset(15f, 39f), Offset(80f, 18f), Offset(76f, 75f))) {
        drawLine(flame, p - Offset(8f, 0f), p + Offset(8f, 0f), 5f, StrokeCap.Round)
        drawLine(flame, p - Offset(0f, 8f), p + Offset(0f, 8f), 5f, StrokeCap.Round)
    }
    if (stage > 0) drawOval(flame, Offset(43f, y + 17f), Size(14f, 24f))
    for (x in listOf(31f, 69f)) drawLine(forestInk, Offset(50f, y), Offset(x, y + 20f), 10f, StrokeCap.Round)
    drawRoundRect(townColours[value / 3], Offset(36f, y - 24f), Size(28f, 46f), CornerRadius(14f))
    drawCircle(forestInk, 10f, Offset(50f, y - 6f))
    drawCircle(Color.White, 6f, Offset(50f, y - 6f))
}

private fun DrawScope.fruitScales(value: Int) {
    val tilt = when (value % 3) { 1 -> 16f; 2 -> -16f; else -> 0f }
    drawLine(forestInk, Offset(50f, 56f), Offset(50f, 89f), 8f)
    drawLine(forestInk, Offset(28f, 89f), Offset(72f, 89f), 8f, StrokeCap.Round)
    drawLine(forestInk, Offset(19f, 56f + tilt), Offset(81f, 56f - tilt), 6f)
    drawCircle(Color(0xFFFFBA39), 8f, Offset(50f, 56f))
    for (side in listOf(-1, 1)) {
        val p = Offset(50f + side * 31f, 56f - side * tilt)
        drawRoundRect(townColours[value / 3], p - Offset(17f, 8f), Size(34f, 11f), CornerRadius(5f))
        drawCircle(Color(0xFFDB3849), 11f, p - Offset(0f, 19f))
        drawLine(Color(0xFF258558), p - Offset(0f, 29f), p - Offset(-6f, 33f), 5f, StrokeCap.Round)
        if (side * tilt < 0f) drawCircle(Color(0xFFDB3849), 10f, p - Offset(0f, 40f))
    }
}

private fun DrawScope.letterSlot(value: Int) {
    val half = when (value % 3) { 0 -> 37f; 1 -> 14f; else -> 0f }
    drawRoundRect(townColours[value / 3], Offset(6f, 6f), Size(88f, 43f), CornerRadius(11f))
    if (half > 0f) drawRoundRect(forestInk, Offset(50f - half, 23f), Size(half * 2, 12f), CornerRadius(4f))
    drawRoundRect(forestInk, Offset(22f, 58f), Size(56f, 36f), CornerRadius(5f))
    drawRect(Color.White, Offset(26f, 62f), Size(48f, 28f))
    for (x in listOf(25f, 75f)) drawLine(forestInk, Offset(x, 62f), Offset(50f, 80f), 4f)
}

private fun DrawScope.beatDots(value: Int) {
    for (i in 0..value) drawCircle(forestInk, 12f, Offset(50f + (2 * i - value) * 15f, 50f))
}

private fun DrawScope.tinyDrum(value: Int) {
    val count = value % 3
    for (i in 0..count) {
        val x = 50f + (2 * i - count) * 14f
        drawLine(forestInk, Offset(x, 12f), Offset(x, 40f), 6f, StrokeCap.Round)
        drawCircle(Color(0xFFD3523D), 9f, Offset(x, 13f))
    }
    drawRoundRect(townColours[value / 3], Offset(10f, 51f), Size(80f, 40f), CornerRadius(8f))
    for (x in 20..80 step 20) drawLine(Color.White, Offset(x.toFloat(), 59f), Offset(x.toFloat(), 89f), 4f)
    drawOval(forestInk, Offset(10f, 46f), Size(80f, 20f))
    drawOval(Color.White, Offset(15f, 50f), Size(70f, 12f))
}

private fun DrawScope.owlHotel(room: Int, showOwl: Boolean) {
    drawRoundRect(Color(0xFF5B5686), Offset(9f, 15f), Size(82f, 82f), CornerRadius(10f))
    drawRoundRect(Color(0xFFD75B56), Offset(4f, 6f), Size(92f, 13f), CornerRadius(6f))
    for (i in 0..3) {
        val c = Offset(31f + i % 2 * 38f, 38f + i / 2 * 38f)
        val glass = if (i == room && !showOwl) Color(0xFFFFD954) else forestInk
        drawRoundRect(glass, c - Offset(16f, 16f), Size(32f, 32f), CornerRadius(5f))
        if (i == room && showOwl) {
            drawOval(Color(0xFFF99542), c - Offset(13f, 13f), Size(26f, 28f))
            for (x in listOf(-6f, 6f)) {
                val eye = c + Offset(x, -3f)
                drawCircle(Color.White, 6f, eye)
                drawCircle(forestInk, 3.2f, eye)
            }
            drawCircle(forestInk, 2.4f, c + Offset(0f, 4f))
        } else {
            val frame = Color(0xFF8CA4CA)
            drawLine(frame, c - Offset(0f, 15f), c + Offset(0f, 15f), 3f)
            drawLine(frame, c - Offset(15f, 0f), c + Offset(15f, 0f), 3f)
        }
    }
}

private fun DrawScope.ringToss(value: Int) {
    val shift = when (value % 3) { 1 -> -23f; 2 -> 23f; else -> 0f }
    val peg = 50f - shift
    val ring = Offset(50f + shift - 20f, 47f)
    val size = Size(40f, 28f)
    val colour = townColours[value / 3]
    drawOval(forestInk, Offset(peg - 22f, 72f), Size(44f, 19f))
    drawArc(colour, 180f, 180f, false, ring, size, style = Stroke(9f))
    drawLine(Color(0xFFB76427), Offset(peg, 23f), Offset(peg, 80f), 13f, StrokeCap.Round)
    drawCircle(Color(0xFFF4A238), 10f, Offset(peg, 21f))
    drawCircle(Color(0xFFFFEDB3), 3f, Offset(peg - 3f, 18f))
    drawArc(colour, 0f, 180f, false, ring, size, style = Stroke(9f))
}

private fun DrawScope.snowFriend(value: Int) {
    val colour = townColours[value / 3]
    drawRoundRect(Color(0xFFB6E3F6), Offset(7f, 3f), Size(86f, 94f), CornerRadius(16f))
    drawOval(Color(0xFF75B3D4), Offset(17f, 83f), Size(66f, 12f))
    drawCircle(Color.White, 25f, Offset(50f, 65f))
    if (value % 3 == 0) return
    drawCircle(Color.White, 18f, Offset(50f, 33f))
    for (x in listOf(43f, 57f)) drawCircle(forestInk, 3f, Offset(x, 32f))
    drawLine(Color(0xFFFF7B22), Offset(50f, 39f), Offset(57f, 39f), 5f, StrokeCap.Round)
    if (value % 3 == 2) {
        drawRoundRect(colour, Offset(35f, 5f), Size(30f, 20f), CornerRadius(7f))
        drawLine(forestInk, Offset(30f, 23f), Offset(70f, 23f), 6f, StrokeCap.Round)
        drawLine(colour, Offset(35f, 48f), Offset(65f, 48f), 9f, StrokeCap.Round)
        drawLine(colour, Offset(61f, 50f), Offset(69f, 67f), 9f, StrokeCap.Round)
        for (y in listOf(62f, 76f)) drawCircle(forestInk, 3.6f, Offset(50f, y))
    }
}

private fun DrawScope.windSock(value: Int) {
    val dir = when (value) { 0 -> Offset(-1f, 0f); 1 -> Offset(1f, 0f); else -> Offset(0f, 1f) }
    val base = Offset(50f - dir.x * 35f, if (value == 2) 16f else 34f)
    val pole = if (value == 2) 18f else base.x
    drawLine(forestInk, Offset(pole, base.y), Offset(pole, 92f), 6f, StrokeCap.Round)
    drawLine(forestInk, Offset(pole, base.y), base, 6f, StrokeCap.Round)
    val normal = Offset(-dir.y, dir.x)
    for (i in 0..4) {
        val a = base + dir * (14f * i)
        val b = a + dir * 14f
        val near = normal * (18f - i * 2f)
        val far = normal * (16f - i * 2f)
        val stripe = Path().apply {
            moveTo((a - near).x, (a - near).y)
            for (p in listOf(a + near, b + far, b - far)) lineTo(p.x, p.y)
            close()
        }
        drawPath(stripe, if (i % 2 == 0) Color(0xFFE75246) else Color(0xFFFFCE6A))
    }
}

private fun DrawScope.windDirection(value: Int) {
    if (value == 2) {
        drawCircle(forestInk, 25f, Offset(50f, 50f), style = Stroke(8f))
        drawCircle(forestInk, 6f, Offset(50f, 50f))
        return
    }
    val dir = if (value == 0) -1f else 1f
    val tip = Offset(50f + 33f * dir, 50f)
    drawLine(forestInk, Offset(50f - 33f * dir, 50f), tip, 12f, StrokeCap.Round)
    for (y in listOf(25f, 75f)) drawLine(forestInk, tip, Offset(50f + dir * 9f, y), 12f, StrokeCap.Round)
}

private fun DrawScope.cupcake(value: Int) {
    val wrapper = townColours[value / 3]
    drawOval(Color(0x231B2948), Offset(16f, 84f), Size(68f, 10f))
    val cake = Path().apply { moveTo(15f, 52f); lineTo(85f, 52f); lineTo(74f, 89f); lineTo(26f, 89f); close() }
    drawOval(Color(0xFFD7853D), Offset(15f, 33f), Size(70f, 38f))
    drawPath(cake, Brush.horizontalGradient(listOf(wrapper, lerp(wrapper, Color.White, .42f), wrapper), 16f, 84f))
    for (i in -2..2) drawLine(wrapper, Offset(50f + i * 12, 56f), Offset(50f + i * 8, 86f), 3f)
    if (value % 3 == 0) return
    for (i in 0..2) {
        val y = 46f - i * 11
        val r = 35f - i * 10
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFE1EC), Color(0xFFEE8EB4)), y - 10f, y + 10f),
            Offset(50f - r, y - 10f), Size(r * 2f, 20f), CornerRadius(10f))
    }
    if (value % 3 == 2) {
        drawLine(Color(0xFF308650), Offset(51f, 15f), Offset(61f, 3f), 4f, StrokeCap.Round)
        drawCircle(Color(0xFFCF2340), 10f, Offset(50f, 15f))
        drawCircle(Color.White, 2.5f, Offset(47f, 12f))
    }
}

private fun DrawScope.lakeMirror(value: Int) {
    val hull = townColours[value / 3]
    drawRoundRect(Color(0xFFFFE4AE), Offset(1f, 2f), Size(98f, 96f), CornerRadius(13f))
    drawRoundRect(Color(0xFFAFE3EF), Offset(1f, 48f), Size(98f, 50f), CornerRadius(10f))
    fun boat(sail: Int) {
        drawLine(forestInk, Offset(50f, 9f), Offset(50f, 39f), 4f, StrokeCap.Round)
        if (sail != 0) drawPath(Path().apply {
            moveTo(50f + sail * 4, 6f); lineTo(50f + sail * 4, 32f); lineTo(50f + sail * 33, 32f); close()
        }, Color(0xFFE14D2F))
        drawPath(Path().apply { moveTo(13f, 36f); lineTo(87f, 36f); lineTo(73f, 47f); lineTo(27f, 47f); close() }, hull)
    }
    val side = if (value / 3 % 2 == 0) 1 else -1
    boat(side)
    scale(1f, -1f, Offset(50f, 50f)) { boat(when (value % 3) { 0 -> side; 1 -> -side; else -> 0 }) }
    drawLine(Color.White, Offset(7f, 50f), Offset(93f, 50f), 3f, StrokeCap.Round)
}

private fun DrawScope.kittenLadder(value: Int) {
    val side = if (value / 3 % 2 == 0) 33f else 67f
    val x = if (value % 3 == 2) 100f - side else side
    val top = if (value % 3 == 1) 67f else 34f
    drawRoundRect(Color(0xFF92DDAA), Offset(3f, 87f), Size(94f, 10f), CornerRadius(6f))
    for (dx in listOf(-13f, 13f)) drawLine(forestInk, Offset(x + dx, top), Offset(x + dx, 90f), 5f, StrokeCap.Round)
    for (y in 82 downTo top.toInt() step 12) drawLine(forestInk, Offset(x - 13f, y.toFloat()), Offset(x + 13f, y.toFloat()), 4f)
    drawRoundRect(townColours[value / 3], Offset(side - 24f, 30f), Size(48f, 7f), CornerRadius(3f))
    translate(side - 17f, -2f) { scale(.34f, .34f, Offset.Zero) { forestFriend(0, false) } }
}

private fun DrawScope.littleHelper(id: Int, tool: Boolean) {
    val teal = Color(0xFF118572)
    val orange = Color(0xFFFF9C38)
    val blue = Color(0xFF387AC1)
    val steel = Color(0xFF607CA4)
    when {
        tool && id == 0 -> rotate(35f, Offset(50f, 50f)) {
            drawLine(orange, Offset(50f, 33f), Offset(50f, 92f), 14f, StrokeCap.Round)
            drawRoundRect(forestInk, Offset(33f, 5f), Size(34f, 36f), CornerRadius(5f))
            drawRect(steel, Offset(33f, 31f), Size(34f, 14f))
            for (i in 0..2) drawRoundRect(blue, Offset(33f + i * 11, 4f), Size(12f, 13f + 6f * i), CornerRadius(5f))
        }
        tool && id == 1 -> rotate(28f, Offset(50f, 50f)) {
            drawLine(steel, Offset(50f, 37f), Offset(50f, 93f), 12f, StrokeCap.Round)
            drawOval(steel, Offset(30f, 2f), Size(40f, 50f))
            drawOval(Color(0xFFB6D8F1), Offset(36f, 9f), Size(25f, 35f))
        }
        tool -> {
            drawCircle(teal, 17f, Offset(22f, 57f), style = Stroke(8f))
            drawLine(teal, Offset(61f, 67f), Offset(87f, 35f), 12f, StrokeCap.Round)
            drawLine(orange, Offset(79f, 27f), Offset(95f, 40f), 9f, StrokeCap.Round)
            drawRoundRect(teal, Offset(19f, 31f), Size(50f, 54f), CornerRadius(10f))
            drawCircle(orange, 12f, Offset(44f, 57f))
        }
        id == 0 -> {
            drawRoundRect(forestInk, Offset(8f, 9f), Size(84f, 80f), CornerRadius(6f))
            drawRect(Color.White, Offset(14f, 15f), Size(72f, 68f))
            drawCircle(orange, 10f, Offset(65f, 31f))
            drawPath(Path().apply { moveTo(15f, 82f); lineTo(42f, 36f); lineTo(72f, 82f); close() }, teal)
            drawRect(blue, Offset(14f, 71f), Size(72f, 12f))
        }
        id == 1 -> {
            drawArc(blue, 0f, 180f, true, Offset(7f, 4f), Size(86f, 86f))
            drawOval(orange, Offset(7f, 32f), Size(86f, 28f))
            for (i in 0..2) {
                val x = 29f + i * 21
                drawCircle(teal, 4f, Offset(x, 44f + i % 2 * 6))
                drawLine(steel, Offset(x, 23f), Offset(x + 4f, 7f), 4f, StrokeCap.Round)
            }
        }
        else -> {
            drawLine(teal, Offset(50f, 32f), Offset(50f, 73f), 6f)
            drawOval(teal, Offset(50f, 47f), Size(25f, 13f))
            for (i in 0..5) rotate(i * 60f, Offset(50f, 28f)) { drawCircle(Color(0xFFE1507E), 11f, Offset(50f, 12f)) }
            drawCircle(orange, 12f, Offset(50f, 28f))
            drawRoundRect(Color(0xFFB45430), Offset(29f, 67f), Size(42f, 29f), CornerRadius(6f))
            drawRoundRect(orange, Offset(23f, 64f), Size(54f, 9f), CornerRadius(4f))
        }
    }
}

private fun DrawScope.washPaw(value: Int) {
    val pad = if (value % 3 == 0) Color(0xFF8A4E32) else Color(0xFFF38095)
    val fur = townColours[value / 3]
    drawOval(fur, Offset(14f, 32f), Size(72f, 61f))
    drawOval(Color(0xFFFFECDC), Offset(19f, 37f), Size(62f, 51f))
    drawOval(pad, Offset(30f, 48f), Size(40f, 33f))
    for (i in 0..3) {
        val at = Offset(17f + 22f * i, if (i == 0 || i == 3) 35f else 20f)
        drawCircle(fur, 13f, at)
        drawCircle(pad, 9f, at)
    }
    when (value % 3) {
        0 -> for (p in listOf(Offset(22f, 61f), Offset(76f, 51f), Offset(54f, 36f))) {
            drawCircle(pad, 8f, p)
            drawCircle(pad, 4f, p + Offset(9f, 10f))
        }
        1 -> for (i in 0..8) {
            val at = Offset(21f + (i * 31 % 59), 36f + (i * 23 % 46))
            drawCircle(Color(0xFFD8F7FF), 14f, at)
            drawCircle(Color(0xFF5BAEDD), 14f, at, style = Stroke(2f))
            drawCircle(Color.White, 4f, at - Offset(5f, 5f))
        }
        else -> for (p in listOf(Offset(12f, 74f), Offset(88f, 65f))) {
            drawLine(Color(0xFFE39012), p - Offset(0f, 10f), p + Offset(0f, 10f), 4f, StrokeCap.Round)
            drawLine(Color(0xFFE39012), p - Offset(7f, 0f), p + Offset(7f, 0f), 4f, StrokeCap.Round)
        }
    }
}

private val starPaths = listOf(
    listOf(Offset(14f, 78f), Offset(50f, 19f), Offset(86f, 78f)),
    listOf(Offset(14f, 21f), Offset(50f, 80f), Offset(86f, 21f)),
    listOf(Offset(17f, 80f), Offset(17f, 49f), Offset(55f, 49f), Offset(55f, 19f), Offset(84f, 19f)),
    listOf(Offset(16f, 19f), Offset(84f, 19f), Offset(16f, 81f), Offset(84f, 81f)),
    listOf(Offset(20f, 20f), Offset(80f, 20f), Offset(80f, 80f), Offset(20f, 80f), Offset(20f, 20f))
)

private fun DrawScope.starTrail(value: Int) {
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF1C275F), Color(0xFF593C91)), 0f, 100f),
        Offset(1f, 1f), Size(98f, 98f), CornerRadius(16f))
    val points = starPaths[value]
    for (i in 1..points.lastIndex) drawLine(Color(0xFFD2EDFF), points[i - 1], points[i], 4f)
    for (at in points) {
        drawCircle(Color(0x48FFC236), 12f, at)
        drawCircle(Color(0xFFFFD653), 8f, at)
        drawCircle(Color.White, 4f, at - Offset(1f, 1f))
    }
}

private fun DrawScope.pipeLink(value: Int) {
    val rim = townColours[value / 3]
    fun pipe(x: Float, w: Float) {
        drawRoundRect(forestInk, Offset(x, 35f), Size(w, 30f), CornerRadius(3f))
        drawRect(rim, Offset(x + 2f, 37f), Size(w - 4f, 26f))
        drawRect(Color(0xFF137BCE), Offset(x, 43f), Size(w, 14f))
        drawRect(Color(0xFFABEBFF), Offset(x, 44f), Size(w, 5f))
    }
    pipe(3f, 25f)
    pipe(72f, 25f)
    when (value % 3) {
        0 -> pipe(28f, 44f)
        1 -> { pipe(28f, 10f); pipe(62f, 10f) }
        else -> rotate(90f, Offset(50f, 50f)) { pipe(27f, 46f) }
    }
}

private fun DrawScope.lostToy(value: Int) {
    val red = Color(0xFFE34C4B)
    val sun = Color(0xFFFFC435)
    val blue = Color(0xFF238AC9)
    when (value) {
        0 -> {
            drawCircle(red, 38f, Offset(50f, 51f))
            rotate(-28f, Offset(50f, 51f)) {
                drawOval(sun, Offset(12f, 40f), Size(76f, 22f))
                drawOval(blue, Offset(12f, 46f), Size(76f, 10f))
            }
            drawCircle(Color.White, 7f, Offset(32f, 32f))
        }
        1 -> {
            drawPath(Path().apply { moveTo(51f, 66f); cubicTo(91f, 78f, 18f, 77f, 51f, 96f) },
                forestInk, style = Stroke(3f))
            drawPath(Path().apply { moveTo(50f, 4f); lineTo(86f, 30f); lineTo(50f, 68f); lineTo(14f, 30f); close() }, blue)
            drawPath(Path().apply { moveTo(50f, 4f); lineTo(50f, 68f); lineTo(14f, 30f); close() }, sun)
            drawLine(red, Offset(14f, 30f), Offset(86f, 30f), 4f)
        }
        2 -> {
            drawRoundRect(red, Offset(19f, 25f), Size(49f, 39f), CornerRadius(15f))
            drawRoundRect(Color(0xFFB2E9FF), Offset(26f, 31f), Size(35f, 20f), CornerRadius(7f))
            drawRoundRect(red, Offset(5f, 47f), Size(89f, 25f), CornerRadius(8f))
            for (x in listOf(25f, 73f)) {
                drawCircle(forestInk, 13f, Offset(x, 70f))
                drawCircle(sun, 6f, Offset(x, 70f))
            }
        }
        else -> {
            drawLine(forestInk, Offset(50f, 12f), Offset(50f, 88f), 9f, StrokeCap.Round)
            drawPath(Path().apply { moveTo(10f, 43f); lineTo(90f, 43f); lineTo(50f, 85f); close() }, blue)
            drawOval(sun, Offset(10f, 29f), Size(80f, 28f))
            drawOval(red, Offset(28f, 35f), Size(44f, 16f))
        }
    }
}

private fun DrawScope.bathBoat(value: Int) {
    drawRoundRect(Color(0xFFCBF1FC), Offset(2f, 2f), Size(96f, 96f), CornerRadius(12f))
    drawRoundRect(Color(0xFF318AC9), Offset(2f, 54f), Size(96f, 44f), CornerRadius(9f))
    val y = when (value % 3) { 0 -> 55f; 1 -> 92f; else -> 35f }
    drawLine(forestInk, Offset(50f, y - 32f), Offset(50f, y - 6f), 3f)
    drawPath(Path().apply { moveTo(53f, y - 31f); lineTo(75f, y - 13f); lineTo(53f, y - 13f); close() }, Color.White)
    drawPath(Path().apply { moveTo(19f, y - 10f); lineTo(81f, y - 10f); lineTo(70f, y + 2f); lineTo(30f, y + 2f); close() }, townColours[value / 3])
    drawLine(forestInk, Offset(19f, y - 10f), Offset(81f, y - 10f), 3f, StrokeCap.Round)
    drawLine(Color.White, Offset(5f, 55f), Offset(95f, 55f), 3f)
}

private fun DrawScope.appleBites(value: Int) {
    val skin = listOf(Color(0xFFE33A52), Color(0xFF8CBF32), Color(0xFFF58D24), Color(0xFFCE2E60))[value / 3]
    drawLine(forestInk, Offset(49f, 30f), Offset(54f, 9f), 5f, StrokeCap.Round)
    drawOval(Color(0xFF22884A), Offset(28f, 6f), Size(23f, 13f))
    drawRoundRect(skin, Offset(29f, 23f), Size(42f, 68f), CornerRadius(13f))
    drawRoundRect(Color(0xFFFFE5A1), Offset(29f, 33f), Size(42f, 48f), CornerRadius(10f))
    for (side in listOf(-1f, 1f)) {
        drawOval(forestInk, Offset(47f + side * 6f, 49f), Size(6f, 12f))
        if (value % 3 == 0 || (side < 0 && value % 3 == 1)) {
            drawOval(skin, Offset(24f + side * 14f, 21f), Size(52f, 70f))
        }
    }
    if (value % 3 != 2) drawOval(Color.White.copy(.65f), Offset(21f, 33f), Size(9f, 15f))
}

private fun DrawScope.stoolBall(value: Int) {
    drawLine(Color(0xFFD5C6AD), Offset(5f, 90f), Offset(95f, 90f), 4f, StrokeCap.Round)
    for (x in listOf(14f, 61f)) drawLine(forestInk, Offset(x, 46f), Offset(x, 87f), 8f, StrokeCap.Round)
    drawRoundRect(Color(0xFFB46D37), Offset(4f, 36f), Size(67f, 14f), CornerRadius(5f))
    val centre = when (value % 3) { 0 -> Offset(37f, 75f); 1 -> Offset(37f, 22f); else -> Offset(84f, 75f) }
    drawCircle(townColours[value / 3], 14f, centre)
    drawCircle(Color.White.copy(.8f), 4f, centre - Offset(5f, 5f))
}

private fun DrawScope.wheelWorkshop(value: Int) {
    val gap = value % 3
    val spoke = townColours[value / 3]
    for (x in listOf(26f, 74f)) drawLine(spoke, Offset(x, 26f), Offset(100f - x, 74f), 6f)
    drawCircle(spoke, 13f, Offset(50f, 50f))
    drawCircle(Color.White, 5f, Offset(50f, 50f))
    drawArc(forestInk, if (gap == 1) 300f else 120f, if (gap == 0) 360f else 300f,
        false, Offset(13f, 13f), Size(74f, 74f), style = Stroke(16f))
}

private fun DrawScope.tinyAbacus(value: Int) {
    fun position(t: Float) = if (value > 3) Offset(t, 50f) else Offset(50f, t)
    drawLine(forestInk, position(6f), position(94f), 5f, StrokeCap.Round)
    val count = (value - 1) % 3 + 1
    repeat(count) {
        val centre = position(50f + (it - (count - 1) / 2f) * 30f)
        drawCircle(townColours[it], 14f, centre)
        drawCircle(Color.White.copy(.85f), 4f, centre - Offset(4f, 5f))
    }
}

private fun DrawScope.flutePipe(value: Int) {
    val y = 62f - (value % 3) * 25f
    drawRoundRect(townColours[value / 3], Offset(30f, y), Size(40f, 92f - y), CornerRadius(8f))
    drawLine(Color.White.copy(.5f), Offset(39f, y + 6f), Offset(39f, 85f), 5f, StrokeCap.Round)
    drawOval(Color(0xFFFFB234), Offset(26f, y - 7f), Size(48f, 16f))
    drawOval(forestInk, Offset(34f, y - 4f), Size(32f, 9f))
}

private fun DrawScope.helmetCheck(value: Int) {
    val cap = townColours[value / 3]
    val skin = listOf(Color(0xFFFFC696), Color(0xFFAD6645), Color(0xFFF4AF74), Color(0xFF87492E))[value / 3]
    val x = if (value % 3 == 1) 29f else 50f
    drawRoundRect(cap, Offset(x - 21f, 76f), Size(42f, 20f), CornerRadius(10f))
    for (side in listOf(-1, 1)) drawCircle(skin, 6f, Offset(x + side * 21f, 59f))
    drawCircle(skin, 23f, Offset(x, 58f))
    drawArc(forestInk, 180f, 180f, true, Offset(x - 23f, 34f), Size(46f, 30f))
    for (side in listOf(-1, 1)) {
        val eye = Offset(x + side * 9f, 58f)
        drawCircle(Color.White, 6f, eye)
        drawCircle(forestInk, 3.8f, eye)
    }
    drawArc(forestInk, 12f, 156f, false, Offset(x - 6f, 64f), Size(12f, 7f), style = Stroke(2.4f))
    val brim = when (value % 3) { 0 -> Offset(x, 49f); 1 -> Offset(74f, 39f); else -> Offset(x, 25f) }
    drawArc(cap, 180f, 180f, true, brim - Offset(25f, 23f), Size(50f, 46f))
    drawLine(Color.White.copy(.7f), brim - Offset(7f, 17f), brim - Offset(13f, 10f), 4f, StrokeCap.Round)
    drawLine(forestInk, brim - Offset(25f, 0f), brim + Offset(25f, 0f), 5f, StrokeCap.Round)
}

private fun DrawScope.sandcastle(value: Int) {
    val sand = Color(0xFFEAAC50)
    val shade = Color(0xFF9E561E)
    val stage = value % 3
    drawOval(Color(0xFFFFDA80), Offset(3f, 74f), Size(94f, 22f))
    if (stage == 0) {
        drawArc(sand, 180f, 180f, true, Offset(11f, 46f), Size(78f, 68f))
        for (x in listOf(31f, 51f, 66f)) drawCircle(shade, 2f, Offset(x, 66f + x % 9))
        return
    }
    if (stage == 2) {
        drawLine(forestInk, Offset(49f, 4f), Offset(49f, 44f), 4f, StrokeCap.Round)
        drawPath(Path().apply { moveTo(51f, 4f); lineTo(84f, 14f); lineTo(51f, 24f); close() }, townColours[value / 3])
        for (x in listOf(10f, 68f)) drawRoundRect(Color(0xFFD78934), Offset(x, 52f), Size(22f, 32f), CornerRadius(4f))
    }
    drawRect(sand, Offset(28f, 40f), Size(44f, 44f))
    for (x in listOf(28f, 45f, 62f)) drawRect(sand, Offset(x, 30f), Size(10f, 12f))
    drawRoundRect(shade, Offset(41f, 58f), Size(18f, 26f), CornerRadius(8f, 8f))
    drawRect(shade, Offset(41f, 70f), Size(18f, 14f))
}

private fun DrawScope.puppyPaths(value: Int) {
    val target = value % 3
    val order = value / 3
    fun y(i: Int) = 17f + ((i + order) % 3) * 33f
    val path = Path().apply {
        moveTo(26f, 50f)
        cubicTo(45f, 50f, 47f, y(target), 68f, y(target))
    }
    drawPath(path, forestInk, style = Stroke(7f, cap = StrokeCap.Round))
    drawPath(path, Color(0xFFFFCB48), style = Stroke(3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 3f))))
    drawCircle(Color(0xFFDB9245), 15f, Offset(18f, 50f))
    for (side in listOf(-1f, 1f)) {
        drawOval(Color(0xFF693C27), Offset(13f + 12f * side, 33f), Size(10f, 16f))
        drawCircle(forestInk, 2.2f, Offset(18f + 5f * side, 48f))
    }
    drawCircle(Color.White, 7f, Offset(18f, 56f))
    drawCircle(forestInk, 3.4f, Offset(18f, 54f))
    val bone = Color(0xFF995322)
    drawLine(bone, Offset(76f, y(0)), Offset(92f, y(0)), 7f)
    for (x in listOf(76f, 92f)) for (dy in listOf(-4f, 4f)) drawCircle(bone, 4.7f, Offset(x, y(0) + dy))
    drawCircle(Color(0xFF277ECB), 11f, Offset(84f, y(1)))
    drawCircle(Color.White, 3f, Offset(81f, y(1) - 4f))
    for (i in 0..3) rotate(i * 90f, Offset(84f, y(2))) {
        drawCircle(Color(0xFFE13A79), 5f, Offset(84f, y(2) - 7f))
    }
    drawCircle(Color(0xFFFFCE3D), 5f, Offset(84f, y(2)))
}

private fun DrawScope.toyLens(value: Int) {
    val lens = Offset(43f, 43f)
    drawLine(forestInk, lens, Offset(89f, 89f), 15f, StrokeCap.Round)
    drawCircle(Color(0xFFCBF3FA), 37f, lens)
    clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(lens, 37f)) }) {
        val sample = listOf(Offset(32f, 47f), Offset(42f, 28f), Offset(33f, 57f), Offset(49f, 31f))[value]
        scale(1.59f, lens) { translate(lens.x - sample.x, lens.y - sample.y) { lostToy(value) } }
    }
    drawCircle(forestInk, 37f, lens, style = Stroke(7f))
}

private fun DrawScope.laundryDay(value: Int) {
    val top = if (value % 3 == 2) 47f else 24f
    drawLine(forestInk, Offset(2f, 24f), Offset(98f, 24f), 4f)
    drawRoundRect(townColours[value / 3], Offset(19f, top), Size(59f, 50f), CornerRadius(4f))
    for (dy in listOf(37f, 43f)) drawLine(Color.White, Offset(20f, top + dy), Offset(77f, top + dy), 3f)
    val x = if (value % 3 == 1) 90f else 49f
    drawRoundRect(Color(0xFF93491F), Offset(x - 7f, 6f), Size(14f, 32f), CornerRadius(4f))
    drawCircle(Color(0xFFFFDA60), 4.3f, Offset(x, 20f))
}

private fun DrawScope.robotCharge(value: Int) {
    val colour = townColours[value / 3]
    val bars = listOf(0, 1, 3)[value % 3]
    drawLine(forestInk, Offset(50f, 8f), Offset(50f, 23f), 4f)
    drawCircle(colour, 6f, Offset(50f, 8f))
    drawRoundRect(colour, Offset(18f, 17f), Size(64f, 36f), CornerRadius(12f))
    for (x in listOf(36f, 64f)) {
        drawCircle(Color.White, 9f, Offset(x, 35f))
        if (bars == 0) drawLine(forestInk, Offset(x - 5f, 35f), Offset(x + 5f, 35f), 3f)
        else drawCircle(forestInk, 5f, Offset(x, 35f))
    }
    drawRoundRect(forestInk, Offset(9f, 58f), Size(78f, 35f), CornerRadius(5f))
    drawRect(forestInk, Offset(86f, 68f), Size(7f, 15f))
    for (i in 0..2) drawRoundRect(if (i < bars) Color(0xFF62EA9D) else Color.White,
        Offset(14f + i * 23f, 63f), Size(21f, 25f), CornerRadius(3f))
}

private fun DrawScope.mendTeddy(value: Int) {
    val fur = Color(0xFFBA693F)
    val honey = Color(0xFFFFCE8A)
    val patch = townColours[value / 3]
    val at = when (value % 3) { 1 -> 29f; 2 -> 71f; else -> 50f }
    for (x in listOf(25f, 75f)) {
        drawCircle(fur, 12f, Offset(x, 18f))
        drawCircle(honey, 7f, Offset(x, 18f))
        drawCircle(fur, 15f, Offset(x, 79f))
    }
    drawOval(fur, Offset(16f, 38f), Size(68f, 58f))
    drawOval(honey, Offset(24f, 49f), Size(52f, 42f))
    drawOval(fur, Offset(18f, 9f), Size(64f, 45f))
    for (x in listOf(38f, 62f)) drawCircle(forestInk, 3.8f, Offset(x, 29f))
    drawOval(honey, Offset(38f, 34f), Size(24f, 16f))
    drawOval(forestInk, Offset(45f, 35f), Size(10f, 7f))
    drawLine(forestInk, Offset(50f, 60f), Offset(50f, 80f), 3.5f)
    for (y in listOf(63f, 70f, 77f)) drawLine(forestInk, Offset(44f, y), Offset(56f, y), 3f)
    drawRoundRect(patch, Offset(at - 13f, 57f), Size(26f, 26f), CornerRadius(6f))
    for (dx in listOf(-8f, 8f)) for (dy in listOf(-8f, 8f)) drawCircle(Color.White, 1.9f, Offset(at + dx, 70f + dy))
}

private fun DrawScope.clayStudio(value: Int) {
    val step = value % 3
    val clay = Color(0xFFCB683C)
    val paint = if (step == 2) townColours[value / 3] else clay
    drawOval(Color(0xFFBEDCDC), Offset(5f, 69f), Size(90f, 25f))
    if (step == 0) {
        drawCircle(clay, 25f, Offset(50f, 56f))
        drawOval(Color(0xFFFFBA81), Offset(34f, 38f), Size(16f, 9f))
        return
    }
    drawRoundRect(paint, Offset(24f, 18f), Size(52f, 47f), CornerRadius(6f))
    drawRoundRect(paint, Offset(14f, 30f), Size(72f, 52f), CornerRadius(21f))
    drawOval(paint, Offset(17f, 9f), Size(66f, 19f))
    drawOval(Color(0xFF572E36), Offset(24f, 13f), Size(52f, 10f))
    drawOval(Color.White.copy(alpha = .28f), Offset(22f, 36f), Size(11f, 22f))
    if (step == 2) {
        drawRect(Color(0xFFFFCC55), Offset(14f, 47f), Size(72f, 14f))
        for (x in 23..77 step 18) drawCircle(forestInk, 4f, Offset(x.toFloat(), 54f))
    }
}

private fun DrawScope.bagTicket(mask: Int, bag: Boolean) {
    val y = if (bag) 54f else 50f
    if (bag) {
        drawRoundRect(forestInk, Offset(34f, 10f), Size(32f, 25f), CornerRadius(6f), style = Stroke(6f))
        for (x in listOf(22f, 78f)) drawCircle(forestInk, 7f, Offset(x, 85f))
        drawRoundRect(Color(0xFF2672B1), Offset(3f, 24f), Size(94f, 60f), CornerRadius(12f))
        for (x in listOf(22f, 72f)) drawRect(Color(0xFF91DEEE), Offset(x, 24f), Size(6f, 60f))
    }
    drawRoundRect(Color(0xFFFFCB5C), Offset(5f, y - 18f), Size(90f, 36f), CornerRadius(6f))
    for (i in 0..3) {
        val c = Offset(20f + i * 20f, y)
        drawCircle(if (mask and (1 shl i) != 0) forestInk else Color.White, 7.6f, c)
    }
}

private fun DrawScope.tiedKite(value: Int) {
    val state = value % 3
    val kite = Path().apply {
        moveTo(50f, 3f); lineTo(79f, 23f); lineTo(50f, 47f); lineTo(21f, 23f); close()
    }
    drawPath(kite, townColours[value / 3])
    drawPath(Path().apply { moveTo(21f, 23f); lineTo(50f, 23f); lineTo(50f, 47f); close() }, Color(0xFFFFBC3E))
    val end = if (state == 2) 83f else 50f
    drawLine(forestInk, Offset(50f, 46f), Offset(50f, if (state == 1) 51f else 65f), 4f)
    drawLine(forestInk, Offset(50f, 65f), Offset(end, 81f), 4f)
    drawRoundRect(Color(0xFFCF6138), Offset(27f, 76f), Size(46f, 17f), CornerRadius(4f))
    for (x in listOf(27f, 66f)) drawRoundRect(forestInk, Offset(x, 71f), Size(7f, 27f), CornerRadius(3f))
}

private fun DrawScope.peaPod(amount: Int, pod: Boolean) {
    val green = Color(0xFF247356)
    if (pod) {
        drawLine(green, Offset(82f, 50f), Offset(94f, 28f), 6f, StrokeCap.Round)
        drawRoundRect(green, Offset(2f, 32f), Size(96f, 36f), CornerRadius(18f))
    }
    val count = if (pod) 3 else amount
    repeat(count) { i ->
        val p = Offset(50f + (i - (count - 1) * .5f) * 30f, 50f)
        if (pod && i >= 3 - amount) {
            drawCircle(Color.White, 11f, p, style = Stroke(3f))
        } else {
            drawCircle(green, 14f, p)
            drawCircle(Color(0xFFB3E458), 11f, p)
            drawCircle(Color.White, 3f, p + Offset(-3f, -4f))
        }
    }
}

private fun DrawScope.storyRibbon(value: Int) {
    val cover = townColours[value / 3]
    drawRoundRect(cover, Offset(17f, 20f), Size(66f, 62f), CornerRadius(6f))
    for (x in listOf(20f, 51f)) {
        drawRoundRect(Color(0xFFFFF4C9), Offset(x, 16f), Size(29f, 58f), CornerRadius(4f))
        repeat(4) { i ->
            val y = 28f + 10f * i
            drawLine(Color(0xFFA68E75), Offset(x + 4, y), Offset(x + 25, y), 2f)
        }
    }
    val x = listOf(50f, 8f, 92f)[value % 3]
    drawPath(Path().apply {
        moveTo(x - 6, 11f); lineTo(x + 6, 11f); lineTo(x + 6, 89f)
        lineTo(x, 81f); lineTo(x - 6, 89f); close()
    }, Color(0xFFCA2146))
}

private fun DrawScope.woolBall(value: Int) {
    val yarn = townColours[value / 3]
    val stage = value % 3
    val tail = Path().apply {
        moveTo(7f, 82f)
        cubicTo(5f, 46f, 35f, 105f, 54f, 65f)
        if (stage == 0) {
            cubicTo(82f, 12f, 4f, 62f, 16f, 30f)
            cubicTo(30f, 1f, 71f, 7f, 92f, 48f)
        }
    }
    drawPath(tail, yarn, style = Stroke(6f, cap = StrokeCap.Round))
    if (stage == 0) return
    val r = if (stage == 1) 19f else 38f
    val p = Offset(56f, 82f - r)
    drawCircle(yarn, r, p)
    repeat(3) { i ->
        rotate(i * 60f, p) {
            drawOval(Color.White.copy(alpha = .62f), p - Offset(.44f * r, .92f * r),
                Size(.88f * r, 1.84f * r), style = Stroke(2.2f))
        }
    }
}

private fun DrawScope.campTent(value: Int) {
    val step = value % 3
    val wood = Color(0xFF84411D)
    drawOval(Color(0xFFA5D779), Offset(2f, 69f), Size(96f, 22f))
    if (step == 2) {
        drawPath(Path().apply {
            moveTo(9f, 80f); lineTo(50f, 21f); lineTo(91f, 80f); close()
        }, townColours[value / 3])
        drawPath(Path().apply {
            moveTo(33f, 80f); lineTo(50f, 45f); lineTo(67f, 80f); close()
        }, Color(0xFF213852))
    }
    for (sign in listOf(-1, 1)) {
        val y = 59f + sign * 12f
        val a = if (step == 0) Offset(10f, y) else Offset(50f + sign * 41f, 80f)
        val b = if (step == 0) Offset(90f, y) else Offset(50f - sign * 8f, 9f)
        drawLine(wood, a, b, 6f, StrokeCap.Round)
    }
}

private fun DrawScope.lanternRow(value: Int, lanterns: Boolean) {
    val dusk = Color(0xFF224062)
    if (lanterns) drawLine(dusk, Offset(3f, 20f), Offset(97f, 20f), 3f)
    repeat(3) { i ->
        val x = 18f + i * 32f
        val on = (value and (1 shl i)) != 0
        if (lanterns) {
            drawLine(dusk, Offset(x, 20f), Offset(x, 39f), 3f)
            drawLine(Color(0xFFB43448), Offset(x, 65f), Offset(x, 80f), 5f)
        }
        drawRoundRect(if (on) Color(0xFFFFC43E) else dusk, Offset(x - 14, 32f), Size(28f, 38f), CornerRadius(if (lanterns) 12f else 4f))
        if (on) drawPath(Path().apply {
            moveTo(x, 38f); lineTo(x + 4, 47f); lineTo(x + 12, 47f)
            lineTo(x + 6, 54f); lineTo(x + 8, 63f); lineTo(x, 58f)
            lineTo(x - 8, 63f); lineTo(x - 6, 54f); lineTo(x - 12, 47f); lineTo(x - 4, 47f); close()
        }, Color(0xFF713124))
    }
}

private fun DrawScope.jellyRace(length: Int) {
    val pink = Color(0xFFBD397C)
    for (x in listOf(26f, 42f, 58f, 74f)) {
        val end = 49f + length * 15f
        drawPath(Path().apply {
            moveTo(x, 36f); cubicTo(x - 11f, 42f, x + 11f, end - 8f, x, end)
        }, pink, style = Stroke(6f, cap = StrokeCap.Round))
    }
    drawRoundRect(Color(0xFFF896B4), Offset(16f, 4f), Size(68f, 37f), CornerRadius(18f))
    val ink = Color(0xFF382842)
    for (x in listOf(35f, 65f)) drawCircle(ink, 4f, Offset(x, 19f))
    drawArc(ink, 0f, 180f, false, Offset(42f, 21f), Size(16f, 12f), style = Stroke(3f))
}

private fun DrawScope.wellyWalk(value: Int) {
    val rubber = townColours[value / 3]
    drawOval(Color(0xFFA0DFEB), Offset(3f, 68f), Size(94f, 20f))
    for (i in 0..1) {
        val left = when (value % 3) { 0 -> i == 0; 1 -> true; else -> false }
        val x = 4f + i * 50f
        val shaft = if (left) x + 17f else x
        drawRoundRect(rubber, Offset(shaft, 19f), Size(25f, 51f), CornerRadius(5f))
        drawRoundRect(rubber, Offset(x, 54f), Size(42f, 24f), CornerRadius(11f))
        drawRoundRect(Color(0xFF273455), Offset(x, 72f), Size(42f, 7f), CornerRadius(3f))
        drawRoundRect(Color(0xFFFFBF31), Offset(shaft - 2, 16f), Size(29f, 9f), CornerRadius(3f))
        starlight(Offset(shaft + 12f, 39f), 9f, Color.White)
    }
}

private fun DrawScope.paperWings(value: Int) {
    val ink = townColours[value / 3]
    val paper = Color(0xFFD0EDF3)
    fun fold(shape: Path, fill: Color) {
        drawPath(shape, fill)
        drawPath(shape, Color(0xFF243B59), style = Stroke(2.5f, join = StrokeJoin.Round))
    }
    when (value % 3) {
        0 -> {
            drawRect(paper, Offset(19f, 8f), Size(62f, 84f))
            drawRect(ink, Offset(19f, 8f), Size(62f, 84f), style = Stroke(3f))
            repeat(6) { i -> drawLine(ink, Offset(50f, 12f + i * 13), Offset(50f, 19f + i * 13), 2f) }
        }
        1 -> {
            fold(Path().apply { moveTo(19f, 40f); lineTo(50f, 9f); lineTo(81f, 40f); lineTo(81f, 91f); lineTo(19f, 91f); close() }, paper)
            for (x in listOf(19f, 81f)) {
                fold(Path().apply { moveTo(50f, 9f); lineTo(x, 40f); lineTo(50f, 40f); close() }, ink)
            }
        }
        else -> {
            fold(Path().apply { moveTo(5f, 40f); lineTo(95f, 10f); lineTo(34f, 88f); lineTo(30f, 54f); close() }, ink)
            fold(Path().apply { moveTo(95f, 10f); lineTo(63f, 80f); lineTo(36f, 60f); close() }, paper)
            drawLine(Color.White, Offset(32f, 53f), Offset(83f, 19f), 2f)
        }
    }
}

private fun DrawScope.picnicSymbol(kind: Int, p: Offset, r: Float) {
    val ink = Color(0xFF39264F)
    when (kind) {
        0 -> starlight(p, r, ink)
        1 -> drawCircle(ink, r * .8f, p)
        else -> drawRect(ink, p - Offset(.72f * r, .72f * r), Size(1.44f * r, 1.44f * r))
    }
}

private fun DrawScope.scoopOrder(order: Int, card: Boolean) {
    if (card) {
        drawRoundRect(Color(0xFF16736A), Offset(19f, 3f), Size(62f, 94f), CornerRadius(10f))
        drawRoundRect(Color.White, Offset(23f, 7f), Size(54f, 86f), CornerRadius(7f))
    } else {
        drawPath(Path().apply { moveTo(27f, 58f); lineTo(73f, 58f); lineTo(50f, 98f); close() }, Color(0xFFD17B36))
        drawLine(Color(0xFFFFCC74), Offset(42f, 68f), Offset(52f, 86f), 3f)
    }
    for (i in 1 downTo 0) {
        val k = if (i == 0) order / 3 else order % 3
        val p = Offset(50f, if (card) 30f + 40f * i else 20f + 30f * i)
        if (!card) {
            drawCircle(listOf(Color(0xFFFFD057), Color(0xFFED96B6), Color(0xFF69D8BB))[k], 19f, p)
            drawCircle(Color(0xFF913E46), 19f, p, style = Stroke(1.5f))
        }
        picnicSymbol(k, p, if (card) 17f else 13f)
    }
}

private fun DrawScope.perchPals(level: Int) {
    drawRoundRect(Color(0xFF619A48), Offset(4f, 90f), Size(92f, 7f), CornerRadius(3f))
    drawLine(Color(0xFF90532C), Offset(79f, 10f), Offset(79f, 91f), 8f, StrokeCap.Round)
    repeat(4) { i ->
        val y = 29f + 18f * i
        drawLine(Color(0xFF90532C), Offset(26f, y), Offset(79f, y), 5f, StrokeCap.Round)
    }
    val y = 15f + 18f * level
    drawPath(Path().apply { moveTo(32f, y - 5); lineTo(17f, y); lineTo(32f, y + 5); close() }, Color(0xFFF5801B))
    drawCircle(Color(0xFF2671BE), 13f, Offset(42f, y))
    drawOval(Color(0xFF87DCEF), Offset(41f, y), Size(18f, 10f))
    drawCircle(Color.White, 4f, Offset(36f, y - 4))
    drawCircle(Color(0xFF20243E), 2.5f, Offset(35f, y - 4))
}

private fun DrawScope.picnicRug(value: Int) {
    val border = townColours[value / 3]
    drawRoundRect(border, Offset(5f, 20f), Size(90f, 60f), CornerRadius(6f))
    for (x in listOf(25f, 75f)) {
        drawRoundRect(Color(0xFFFFF1BF), Offset(x - 17f, 29f), Size(34f, 42f), CornerRadius(4f))
    }
    picnicSymbol(value / 3 % 3, Offset(25f, 50f), 16f)
    picnicSymbol((value / 3 + value % 3) % 3, Offset(75f, 50f), 16f)
}

private fun DrawScope.marbleTrack(value: Int) {
    val colour = townColours[value / 3]
    val a = if (value % 3 == 1) 19f else 44f
    val b = if (value % 3 == 2) 78f else 50f
    val rail = Path().apply {
        moveTo(6f, 33f); lineTo(a, 33f)
        moveTo(44f, 33f); lineTo(50f, 33f); lineTo(50f, 65f)
        moveTo(b, 65f); lineTo(90f, 65f)
    }
    drawPath(rail, forestInk, style = Stroke(11f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(rail, Color(0xFF6DD5E3), style = Stroke(5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawCircle(colour, 12f, Offset(13f, 15f))
    drawCircle(Color.White, 3f, Offset(9f, 11f))
    drawRoundRect(colour, Offset(75f, 76f), Size(21f, 20f), CornerRadius(6f))
    drawLine(forestInk, Offset(73f, 75f), Offset(97f, 75f), 5f, StrokeCap.Round)
}

private fun DrawScope.butterflyDay(value: Int) {
    val wings = townColours[value / 3]
    val green = Color(0xFF67A73B)
    when (value % 3) {
        0 -> {
            drawOval(green, Offset(4f, 58f), Size(92f, 22f))
            repeat(5) { i ->
                drawCircle(if (i % 2 == 0) wings else Color(0xFFFFBD31), 12f, Offset(16f + i * 15, if (i == 4) 42f else 52f))
            }
            drawCircle(Color.White, 5f, Offset(80f, 39f))
            drawCircle(forestInk, 3f, Offset(81f, 39f))
        }
        1 -> {
            drawLine(Color(0xFF804525), Offset(14f, 11f), Offset(86f, 11f), 8f, StrokeCap.Round)
            drawLine(green, Offset(50f, 13f), Offset(50f, 28f), 5f)
            drawOval(green, Offset(29f, 21f), Size(42f, 68f))
            repeat(3) { i ->
                drawLine(Color(0xFFCAF370), Offset(36f, 38f + i * 13), Offset(64f, 46f + i * 13), 5f, StrokeCap.Round)
            }
        }
        else -> {
            for (sign in listOf(-1, 1)) {
                val x = 50f + 22 * sign
                drawCircle(wings, 23f, Offset(x, 36f))
                drawCircle(wings, 16f, Offset(50f + 16 * sign, 69f))
                drawCircle(Color(0xFFFFE680), 10f, Offset(x, 36f))
                drawLine(forestInk, Offset(50f, 36f), Offset(50f + 10 * sign, 9f), 3f, StrokeCap.Round)
            }
            drawRoundRect(forestInk, Offset(44f, 27f), Size(12f, 52f), CornerRadius(6f))
        }
    }
}

private fun DrawScope.biscuitTin(shape: Int, tray: Boolean) {
    if (tray) {
        drawRoundRect(Color(0xFF327581), Offset(4f, 6f), Size(92f, 90f), CornerRadius(18f))
        drawRoundRect(Color(0xFF83DCD5), Offset(8f, 8f), Size(84f, 82f), CornerRadius(14f))
        picnicSymbol(shape, Offset(50f, 50f), 39f)
        return
    }
    fun biscuit(fill: Color, r: Float) {
        when (shape) {
            0 -> starlight(Offset(50f, 50f), r, fill)
            1 -> drawCircle(fill, r * .8f, Offset(50f, 50f))
            else -> drawRect(fill, Offset(50f - r * .72f, 50f - r * .72f), Size(r * 1.44f, r * 1.44f))
        }
    }
    biscuit(Color(0xFFB36326), 45f)
    biscuit(Color(0xFFFFC455), 39f)
    for (p in listOf(Offset(50f, 39f), Offset(41f, 53f), Offset(58f, 57f))) {
        drawCircle(Color(0xFF773522), 4f, p)
    }
}

private fun DrawScope.bellParade(count: Int, ribbons: Boolean) {
    repeat(count) { i ->
        val x = 50f + (i - (count - 1) / 2f) * 33f
        if (ribbons) {
            drawPath(Path().apply {
                moveTo(x - 10, 19f); lineTo(x + 10, 19f); lineTo(x + 10, 79f)
                lineTo(x, 67f); lineTo(x - 10, 79f); close()
            }, Color(0xFFD54775))
            drawRoundRect(forestInk, Offset(x - 12, 14f), Size(24f, 9f), CornerRadius(4f))
        } else {
            drawCircle(forestInk, 5f, Offset(x, 32f))
            drawCircle(forestInk, 6f, Offset(x, 68f))
            drawRoundRect(Color(0xFFE58921), Offset(x - 12, 35f), Size(24f, 32f), CornerRadius(12f))
            drawLine(Color(0xFFFFF2B0), Offset(x - 5, 45f), Offset(x - 5, 53f), 4f, StrokeCap.Round)
            drawLine(Color(0xFFFFC727), Offset(x - 12, 62f), Offset(x + 12, 62f), 6f, StrokeCap.Round)
        }
    }
}

private fun DrawScope.sunnyPatch(count: Int) {
    drawLine(forestInk, Offset(50f, 32f), Offset(50f, 96f), 5f, StrokeCap.Round)
    repeat(count) { i ->
        val x = if (i % 2 == 0) 31f else 69f
        val y = 49f + i * 13
        rotate(if (i % 2 == 0) 22f else -22f, Offset(x, y)) {
            drawOval(Color(0xFF368947), Offset(x - 20, y - 8), Size(40f, 16f))
        }
    }
    repeat(8) { i ->
        rotate(i * 45f, Offset(50f, 21f)) {
            drawCircle(Color(0xFFFFBA20), 7f, Offset(50f, 8f))
        }
    }
    drawCircle(Color(0xFF743B28), 11f, Offset(50f, 21f))
}
