package com.topgames.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.Lesson
import com.topgames.core.practiceKey
import com.topgames.core.TopGamesStore

internal fun Lesson.instructions() = when (this) {
    Lesson.FRIENDS -> "Look at the animal above. Tap its twin below."
    Lesson.SHAPES -> "Look at the hole in the parcel. Tap the block with the same edges."
    Lesson.SOCKS -> "Look at the dots, stripes or stars. Find the other sock in the pair."
    Lesson.BUBBLES -> "Tap the biggest bubble first. Then pop the biggest one left."
    Lesson.FIREFLY -> "Look for a bright tail with little stars around it. Tap that firefly."
    Lesson.WEATHER -> "An umbrella keeps rain off. Sunglasses shade your eyes. Mittens keep hands warm in snow."
    Lesson.GARDEN -> "First the seed, then the green sprout, then the flower. Tap the pictures in that order."
    Lesson.SHOAL -> "Look for the fish’s nose. Tap the arrow that points the way its nose faces."
    Lesson.HOMES -> "Birds build nests. Bees live in hives. This little spider spins a web."
    Lesson.JUICE -> "Look at the top of the juice. Tap the glass with the highest juice line."
    Lesson.BRIDGE -> "Follow the two ends of the broken stripe. Match its colour and pattern."
    Lesson.THREAD -> "Look between the beads. Tap the string with a gap in the middle."
    Lesson.KEY -> "Count the little squares in the lock. Find a key with that many teeth."
    Lesson.STACK -> "Start with the block that stretches furthest across. Save the narrow one for the top."
    Lesson.SNAIL -> "Follow the snail to the leaf. Which path has no stones?"
    Lesson.PARCEL -> "Find a closed box with a bow on top. Check that the lid is on too."
    Lesson.POUR -> "Follow the drops straight down. Pick the cup under the tap."
    Lesson.ROLL -> "A ball has no corners. Look for the toy that can roll down the hill."
    Lesson.SLIDE -> "Start with the bunny at the top. Follow it down to the grass."
    Lesson.FLAG -> "Look at the marks on the flags. Which one comes next?"
    Lesson.WELLIES -> "Look at the toes. Find one pointing left and the other pointing right."
    Lesson.MARBLE_RUN -> "Trace the path from the ball to the cup. Look for a track with no gaps."
    Lesson.CHRYSALIS -> "First the caterpillar, then the chrysalis, then the butterfly."
    Lesson.BISCUIT -> "Look at the empty space in the tin. Tap the biscuit with the same shape."
    Lesson.BELLS -> "Count the ribbons above. Tap the bells with the same number."
    Lesson.SUNFLOWERS -> "Count the green leaves on each stem. Tap the flower with the most."
    Lesson.GLIDER -> "Start with flat paper. Fold the corners in, then make the wings."
    Lesson.SCOOPS -> "Match both pictures on the order card. Look at the top scoop first."
    Lesson.PERCH -> "Look at the grass below the birds. Tap the bird closest to the grass."
    Lesson.PICNIC_RUG -> "Look at the two shapes on each rug. Find a pair that look the same."
    Lesson.BOOKMARK -> "Find the red ribbon lying between the pages of the book."
    Lesson.YARN -> "Start with the loose thread. Make a small ball, then a big ball."
    Lesson.TENT -> "Start with the two poles. Stand them up together, then add the cover."
    Lesson.LANTERN -> "Look for the stars. Tap the lanterns with stars in the same places."
    Lesson.JELLY -> "Look below each smile. Which jellyfish has arms that reach down the farthest?"
    Lesson.PATCH -> "Look at the teddy’s tummy. Find the patch hiding all the loose stitches."
    Lesson.POTTERY -> "Begin with a ball of clay. Shape a pot, then paint it."
    Lesson.LUGGAGE -> "Look at the two dark holes on the ticket. Find the same two on the bag."
    Lesson.KITE -> "Follow the string down to the reel. Look for a line with no gaps."
    Lesson.PEAS -> "Count the empty rings in the pod. Choose just enough peas to fill them."
    Lesson.HELMET -> "Look above the ears. Find the helmet sitting on a head."
    Lesson.CASTLE -> "Start with a pile of sand. Finish with a flag on the tower."
    Lesson.PUPPY -> "Trace the dotted path from the puppy. Where does it end?"
    Lesson.ZOOM -> "Look at the tiny details inside the lens. Find them on a toy below."
    Lesson.PEG -> "Find the clip holding both the towel and the washing line."
    Lesson.ROBOT -> "Look at the battery on the robot. Start with no bars and finish with three."
    Lesson.APPLE -> "Start with the whole apple. Finish with the little core."
    Lesson.STOOL -> "Look between the legs of the stool. Tap the ball on the floor."
    Lesson.WHEEL -> "Follow the tyre all the way around. Find one with no gaps."
    Lesson.BEADS -> "Count the beads across. Find that many going up."
    Lesson.FLUTE -> "Start with the short pipe. Find the taller ones next."
    Lesson.WASH -> "Tap the muddy paw first. Finish with the clean pink pads."
    Lesson.STARS -> "Follow the line between the stars. Look for the same bends."
    Lesson.PIPE -> "Trace the blue water from left to right. Look for a pipe with no gaps."
    Lesson.MISSING -> "Look at the toys above. Pick the toy you can only see below."
    Lesson.FLOAT -> "Look at the blue water. The boat should sit right on top."
    Lesson.CUPCAKE -> "Start with the little cake. Swirl on icing, then add a cherry."
    Lesson.MIRROR -> "Look under the boat. Its sail should point down and stay on the same side."
    Lesson.LADDER -> "Trace the ladder up from the ground. Which one reaches the kitten?"
    Lesson.TOOL -> "A brush paints, a spoon scoops soup and a watering can helps flowers grow."
    Lesson.WINDOW -> "Find the owl upstairs or downstairs. Pick the house with that window lit."
    Lesson.TOSS -> "Look for the peg that goes through the middle of the ring."
    Lesson.SNOW -> "Start with the big snowball. Add a head, then a hat and scarf."
    Lesson.BREEZE -> "Follow the narrow end of the sock. If it hangs down, the wind is still."
    Lesson.ORBIT -> "Start on the launch pad. Fly up past the clouds to the stars."
    Lesson.BALANCE -> "Look for the two trays at the same height."
    Lesson.POST -> "Look for a slot wider than the letter. Both corners need to fit."
    Lesson.DRUM -> "Count the dots. Find the drum with that many sticks."
    Lesson.LID -> "Compare the little marks. Find a lid as wide as the top of the pot."
    Lesson.ROPE -> "Trace the rope from the ring to the bear. Look for a rope with no gap."
    Lesson.CORN -> "Start with the golden seed. It cracks open and turns into a fluffy puff."
    Lesson.PENCIL -> "Look at the top of each pencil. Find the sharp dark tip."
    Lesson.ZIP -> "Find the coat with its zip pulled all the way to the top."
    Lesson.DIVE -> "Look below the wavy line. Find the fish with its whole body in the pond."
    Lesson.BEAM -> "Follow the yellow light from the tower. Which boat is in the light?"
    Lesson.TUNNEL -> "Start with the car in the sunshine. Watch it drive into the dark tunnel."
    Lesson.MELT -> "Start with the big ice cube. Watch it shrink until only water is left."
    Lesson.HIDE -> "Look for a kitten with a tree on each side."
    Lesson.WINGS -> "Look at the white dots. Find the same pattern on both wings."
    Lesson.WISH -> "Blow out the candles! Find the cake with no flames left."
    Lesson.RAIN -> "Look up from each duck. Which one has an umbrella overhead?"
    Lesson.HATCH -> "Start with the whole egg. The shell cracks and a chick pops out."
    Lesson.SIGNAL -> "Look for a lit green arrow at the bottom of the lights."
    Lesson.SHARE -> "Give each bunny one carrot. Check for extras or empty spaces."
    Lesson.TRIPS -> "Look for waves, clouds or a road. Pick a way to travel there."
    Lesson.MOONS -> "Start with the least light. Tap the brightest moon last."
    Lesson.TRACKS -> "Look at the marks. Match the toes, paws or boot to the prints."
    Lesson.BLOOM -> "A bee needs nectar. Find petals spread around a golden centre."
    Lesson.BRUSH -> "Look for little brown crumbs on a tooth. Tap to help clean it."
    Lesson.MOOD -> "Check the eyes and mouth. Find the bear making the same face."
    Lesson.PAINT -> "Mix the two paints. The new pot has both little shapes on it."
    Lesson.TILT -> "Look along the plank. Pick the friend closest to the grass."
    Lesson.SPOTS -> "Look at both wings on each bug. Pick the one with the same spots on both sides."
    Lesson.RAIL -> "Start with the shortest train. Then tap the next shortest."
    Lesson.CUT -> "Look at the peel and seeds inside the cut fruit. Find the same fruit below."
    Lesson.STRING -> "Start at the gold star. Follow its string up and match the balloon’s markings."
    Lesson.MEND -> "A car needs wheels, a boat needs a sail and a helicopter needs a rotor. Find what is missing."
    Lesson.SNACK -> "Which one grows on a plant and belongs in your lunch box?"
    Lesson.WAKE -> "Look for closed eyes. Give that friend a gentle tap to wake up."
    Lesson.INSIDE -> "Look for ears peeking over a basket. Tap the friend sitting inside."
    Lesson.TRAIL -> "Follow the friends above from left to right. Tap each one below."
    Lesson.SHADOW -> "Look at the ears and the outline. Pick the animal that fits the shadow."
    Lesson.BIG -> "Compare the animals from ears to feet. Tap the tallest one."
    Lesson.SMALL -> "Compare the animals from ears to feet. Tap the smallest one."
    Lesson.MORE -> "Count each bunch. Tap the bunch with the most berries."
    Lesson.BASKETS -> "Count the berries above. Tap the bunch with the same number."
    Lesson.ODD -> "Two animals match. Tap the one that came alone."
    Lesson.PATTERN -> "Follow the row from left to right. Find the animal that belongs at the question mark."
    Lesson.COUNT -> "Count each berry once, then tap its number."
    Lesson.DOTS -> "Read the number and tap the bunch with that many berries."
    Lesson.INITIAL -> "Say the animal’s name. Tap its first letter."
    Lesson.LETTERS -> "Find the small letter that matches the capital, like A and a."
    Lesson.NEXT -> "Say the alphabet. Pick the letter after the last one shown."
    Lesson.MEMORY -> "Remember the animal. When it hides, tap its picture below."
    Lesson.SUM -> "Add both numbers. Tap the total."
    Lesson.TAKE -> "Start at the first number. Count back by the second number."
    Lesson.STEPS -> "Look for the jump between numbers. Add the same jump once more."
    Lesson.ORDER -> "Tap every number once. Start with the smallest."
    Lesson.WORDS -> "Say the animal’s name. Tap the word that matches."
    Lesson.SPELL -> "Read the name and choose the letter that fits the gap."
    Lesson.TIMES -> "Count equal groups. For 3 × 4, add three groups of four."
    Lesson.CLOCK -> "The short red hand shows the hour. The long hand points to twelve."
    Lesson.DIVIDE -> "Split the first number into equal groups. How many are in each group?"
    Lesson.GAP -> "Subtract the first number from the total to find the missing part."
    Lesson.PERCENT -> "Find the fraction of the total. For 25%, divide by four."
    Lesson.REVERSE -> "Find the difference between neighbours. Subtract it again."
    Lesson.MIX -> "Multiply first, then add the final number."
    Lesson.SCRAMBLE -> "Find the word made from all the letters above. Use each letter once."
}

/** Uses the regular game chrome. The play space alone scrolls on short displays. */
@Composable
internal fun ActivityFrame(
    id: String, title: String, place: String, store: TopGamesStore, help: String,
    hint: (() -> Unit)?, onRestart: () -> Unit, exit: () -> Unit,
    guidance: String = help, undo: (() -> Unit)? = null, undoLabel: String = "Undo",
    practice: Boolean? = null, content: @Composable () -> Unit
) {
    val audioId = "learner_$id"
    val state by store.state.collectAsState()
    val config = state.config
    DisposableEffect(store, audioId) {
        store.learningAudio(audioId)
        onDispose { store.learningAudio(null) }
    }
    var guide by remember(id) { mutableStateOf(false) }
    var restart by remember(id) { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val wide = maxWidth >= 740.dp
        val short = maxHeight < 540.dp
        Column(Modifier.widthIn(max = 720.dp).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            GameToolbar(
                title, place, null,
                config.musicByGame[audioId] ?: config.musicEnabled,
                config.soundByGame[audioId] ?: config.soundEnabled,
                wide, exit, {}, { store.toggleLearningAudio(audioId, true) },
                { store.toggleLearningAudio(audioId, false) }, { guide = true }, { restart = true }
            )
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp).clip(RoundedCornerShape(28.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFFABE8FC), Color(0xFFEEF9DD), Color(0xFFFFF1C6))))
                .drawBehind {
                    for (side in listOf(0f, 1f)) {
                        val x = side * size.width
                        drawCircle(Color.White.copy(alpha = .46f), 42.dp.toPx(), Offset(x, 51.dp.toPx()))
                        drawCircle(Color.White.copy(alpha = .46f), 23.dp.toPx(), Offset(x + (1f-2f*side)*43.dp.toPx(), 61.dp.toPx()))
                        drawCircle(Color(0x8046C897), size.width * .58f, Offset(x, size.height + size.width * .43f))
                        drawCircle(Color(0x8053BC79), size.width * .45f, Offset(x, size.height + size.width * .34f))
                    }
                }) { content() }
            LookCard(Modifier.padding(horizontal = 10.dp, vertical = 5.dp).fillMaxWidth()) {
                Text(guidance, Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)
                    .heightIn(max = if (short) 36.dp else 76.dp).verticalScroll(rememberScrollState()),
                    color = Look.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp)
            }
            Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                ToolTile(Modifier.weight(1f), if (undoLabel == "Undo") Icons.AutoMirrored.Rounded.Undo else Icons.Rounded.Replay,
                    undoLabel, ready = undo != null) { undo?.invoke() }
                ToolTile(Modifier.weight(1f), Icons.Rounded.Lightbulb, "Hint", ready = hint != null || practice == null) {
                    if (hint != null) hint() else guide = true
                }
                ToolTile(Modifier.weight(1f), Icons.Rounded.Refresh, "New game") { restart = true }
                if (practice != null) {
                    EndlessTool(Modifier.weight(1f), store, practiceKey(id), practice)
                }
            }
        }
    }
    if (guide || restart) {
        val reset = restart
        val dismiss = { restart = false; guide = false }
        AlertDialog(onDismissRequest = dismiss, containerColor = Look.Cream,
            titleContentColor = Look.Ink, textContentColor = Look.Ink,
            title = { Text(if (reset) "Start again?" else "How to play", fontWeight = FontWeight.Black) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(title, fontWeight = FontWeight.Bold, color = Look.Accent)
                    Text(if (reset) when (id) {
                        "DRAW" -> "Clear this drawing and start with a blank page?"
                        "CALL" -> "Clear the numbers and start again?"
                        else -> if (practice == true) "Start a new endless run? Your saved levels stay safe."
                        else "Restart this round? You keep the levels you have unlocked."
                    } else help)
                    if (!reset && practice != null) {
                        Text("Endless keeps playing without a level break. Switch to Levels to resume your saved questions.")
                    }
                    if (!reset && practice == false && id != "ECHO") {
                        Text("Earn five stars to finish a level. A wrong answer lets you try again. Tap Hint for a helping hand.")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { if (reset) onRestart(); dismiss() }) {
                Text(if (reset) "Start again" else "Got it", color = Look.Accent)
            } },
            dismissButton = { if (reset) TextButton(onClick = dismiss) { Text("Keep playing", color = Look.Ink) } }
        )
    }
}
