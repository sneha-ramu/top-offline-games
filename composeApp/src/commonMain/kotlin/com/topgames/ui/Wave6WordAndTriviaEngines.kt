package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.TopGamesStore
import com.topgames.core.VaultGame
import kotlin.math.abs
import kotlin.random.Random

// ==================== WAVE 6 ENGINE 16: BOGGLE 4×4 CONTINUOUS WORD SWIPE ====================
@Composable
fun BoggleSwipeEngine(game: VaultGame, store: TopGamesStore) {
    val accent = Color(game.accentHex)
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }

    val themeWords = remember(game.variantTag) {
        when (game.variantTag) {
            "TRAVEL" -> listOf("WING", "GATE", "TRIP", "RAIL", "PORT", "SHIP", "MAPS", "VISA", "TAXI", "CREW", "TICK", "SEAT")
            "ANIMALS" -> listOf("LION", "BEAR", "WOLF", "FROG", "DUCK", "DEER", "SEAL", "HAWK", "CRAB", "GOAT", "SWAN", "LYNX")
            "FOOD" -> listOf("CAKE", "TACO", "PEAR", "PLUM", "SOUP", "RICE", "MILK", "CORN", "LIME", "MINT", "BEAN", "FIGS")
            "SPACE" -> listOf("STAR", "MOON", "MARS", "VOID", "DUST", "RING", "CORE", "NOVA", "WARP", "BEAM", "HALO", "ZERO")
            "OCEAN" -> listOf("WAVE", "TIDE", "REEF", "KELP", "SAND", "SAIL", "FISH", "BOAT", "COVE", "PIER", "FOAM", "GULL")
            "MUSIC" -> listOf("DRUM", "HARP", "JAZZ", "TUNE", "BASS", "SONG", "NOTE", "BEAT", "BELL", "HORN", "ALTO", "SOLO")
            "SPORTS" -> listOf("GOAL", "BALL", "RACE", "SWIM", "GOLF", "KICK", "PASS", "DUNK", "JUMP", "TEAM", "RING", "SURF")
            else -> listOf("PLAY", "MIND", "GOLD", "FIRE", "WIND", "TREE", "BOOK", "GAME", "TIME", "GLOW", "PATH", "HOME")
        }
    }

    // Build a 4×4 board embedding 4 clean 4-letter rows from themeWords so every word is 100% swipeable!
    val stage = remember(game.id, level) {
        val rng = Random(game.variantIndex * 89 + level * 41 + 7)
        val picked = themeWords.shuffled(rng).take(4)
        val board = List(4) { r ->
            val w = picked[r]
            if (r % 2 == 0) w.toList() else w.reversed().toList()
        }
        picked to board
    }

    val targets = stage.first
    val board = stage.second
    var found by remember(game.id, level) { mutableStateOf<Set<String>>(emptySet()) }
    var trail by remember(game.id, level) { mutableStateOf<List<Pair<Int, Int>>>(emptyList()) }
    val currentWord = trail.joinToString("") { (r, c) -> board[r][c].toString() }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Stage" to "Lv.$level", "Found" to "${found.size} / ${targets.size}", "Word" to currentWord.ifEmpty { "Swipe!" }))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            targets.forEach { w ->
                val done = w in found
                Surface(shape = CircleShape, color = if (done) VaultPalette.Emerald.copy(alpha = 0.22f) else Color(0xFF151B26), border = BorderStroke(1.2.dp, if (done) VaultPalette.Emerald else VaultPalette.Gold.copy(alpha = 0.35f))) {
                    Text(if (done) "✓ $w" else w, fontSize = 11.5.sp, fontWeight = FontWeight.Black, color = if (done) VaultPalette.Emerald else Color(0xFFFDE68A), modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp))
                }
            }
        }

        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight, 376.dp)
            // Carved Walnut & Brass Boggle Tray
            Surface(
                modifier = Modifier.size(side),
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF3E2311),
                border = BorderStroke(2.5.dp, VaultPalette.Gold.copy(alpha = 0.72f)),
                shadowElevation = 14.dp
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Brush.radialGradient(listOf(Color(0xFF533018), Color(0xFF2B170A))))
                        .padding(12.dp)
                ) {
                    // Interactive 4×4 3D Ivory Scrabble-Style Letter Cubes
                    Column(
                        modifier = Modifier.fillMaxSize().pointerInput(game.id, level, found) {
                            detectDragGestures(
                                onDragStart = { off ->
                                    val cw = size.width / 4f
                                    val r = (off.y / cw).toInt().coerceIn(0, 3)
                                    val c = (off.x / cw).toInt().coerceIn(0, 3)
                                    trail = listOf(r to c); store.playTap()
                                },
                                onDrag = { ch, _ ->
                                    ch.consume()
                                    val cw = size.width / 4f
                                    val r = (ch.position.y / cw).toInt().coerceIn(0, 3)
                                    val c = (ch.position.x / cw).toInt().coerceIn(0, 3)
                                    val cell = r to c
                                    val last = trail.lastOrNull()
                                    if (last != null && cell !in trail && abs(last.first - r) <= 1 && abs(last.second - c) <= 1) {
                                        trail = trail + cell; store.playTap()
                                    }
                                },
                                onDragEnd = {
                                    val word = trail.joinToString("") { (r, c) -> board[r][c].toString() }
                                    if (word in targets && word !in found) {
                                        val next = found + word
                                        found = next; store.playGood()
                                        if (next.size == targets.size) {
                                            store.recordVaultWin(game, 200, "${game.title} Lv.$level Cleared!")
                                            level += 1
                                        }
                                    } else if (trail.size > 1) store.playError()
                                    trail = emptyList()
                                },
                                onDragCancel = { trail = emptyList() }
                            )
                        },
                        verticalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        for (r in 0..3) {
                            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                for (c in 0..3) {
                                    val inTrail = (r to c) in trail
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (inTrail) VaultPalette.Gold else Color(0xFFFAF3E0),
                                        border = BorderStroke(if (inTrail) 3.dp else 2.dp, if (inTrail) Color.White else Color(0xFFD4B98C)),
                                        shadowElevation = if (inTrail) 10.dp else 6.dp,
                                        modifier = Modifier.weight(1f).fillMaxHeight()
                                    ) {
                                        Box(
                                            Modifier.fillMaxSize().background(
                                                if (inTrail) Brush.verticalGradient(listOf(Color(0xFFFDE68A), VaultPalette.Gold))
                                                else Brush.verticalGradient(listOf(Color(0xFFFFFBF0), Color(0xFFEDE0C8)))
                                            ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                "${board[r][c]}",
                                                fontSize = 28.sp,
                                                fontWeight = FontWeight.Black,
                                                color = if (inTrail) Color(0xFF0B0E14) else Color(0xFF291708)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    // Glowing golden ribbon connecting swiped letters
                    if (trail.size >= 2) {
                        Canvas(Modifier.fillMaxSize()) {
                            val step = size.width / 4f
                            for (i in 0 until trail.lastIndex) {
                                val a = trail[i]; val b = trail[i + 1]
                                val p1 = Offset((a.second + 0.5f) * step, (a.first + 0.5f) * step)
                                val p2 = Offset((b.second + 0.5f) * step, (b.first + 0.5f) * step)
                                drawLine(VaultPalette.Gold.copy(alpha = 0.45f), p1, p2, strokeWidth = 18f, cap = StrokeCap.Round)
                                drawLine(Color.White.copy(alpha = 0.9f), p1, p2, strokeWidth = 6f, cap = StrokeCap.Round)
                            }
                        }
                    }
                }
            }
        }
        Text("Drag smoothly across adjacent ivory tiles to connect each target word!", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

// ==================== WAVE 6 ENGINE 17: ANAGRAM & WOODEN TILE SCRAMBLE ====================
private data class WordClue(val word: String, val clue: String)

@Composable
fun AnagramScrambleEngine(game: VaultGame, store: TopGamesStore) {
    val accent = Color(game.accentHex)
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }

    val bank = remember(game.variantTag) {
        when (game.variantTag) {
            "ANIMALS" -> listOf(
                WordClue("PANDA", "Black-and-white bamboo eater"), WordClue("TIGER", "Striped jungle big cat"),
                WordClue("WHALE", "Largest mammal in the ocean"), WordClue("EAGLE", "Soaring bird of prey"),
                WordClue("ZEBRA", "Striped African savannah horse"), WordClue("KOALA", "Sleepy Australian eucalyptus bear"),
                WordClue("OTTER", "Playful river swimmer"), WordClue("SHARK", "Fin-backed ocean apex predator")
            )
            "FOOD" -> listOf(
                WordClue("PIZZA", "Baked flatbread with cheese & sauce"), WordClue("MANGO", "Sweet golden tropical stone fruit"),
                WordClue("PASTA", "Classic Italian wheat noodles"), WordClue("CURRY", "Fragrant spiced stew"),
                WordClue("SUSHI", "Japanese vinegared rice rolls"), WordClue("HONEY", "Golden nectar crafted by bees"),
                WordClue("BREAD", "Warm oven-baked daily loaf"), WordClue("PEACH", "Fuzzy sweet summer orchard fruit")
            )
            "CITIES" -> listOf(
                WordClue("PARIS", "City of Light on the Seine"), WordClue("TOKYO", "Japan's neon megacity capital"),
                WordClue("CAIRO", "Nile capital near the Pyramids"), WordClue("DUBAI", "Home of the Burj Khalifa"),
                WordClue("SEOUL", "South Korea's vibrant capital"), WordClue("DELHI", "Historic Indian metropolis"),
                WordClue("MILAN", "Italy's fashion & design capital"), WordClue("MIAMI", "Sunny Florida beach city")
            )
            "SPACE" -> listOf(
                WordClue("COMET", "Icy space traveler with a glowing tail"), WordClue("ORBIT", "Curved gravity path around a star"),
                WordClue("VENUS", "Brightest planet in Earth's sky"), WordClue("EARTH", "Our blue ocean home world"),
                WordClue("SOLAR", "Powered by rays from our Sun"), WordClue("LUNAR", "Relating to Earth's Moon"),
                WordClue("PLUTO", "Dwarf planet in the Kuiper Belt"), WordClue("TITAN", "Saturn's largest misty moon")
            )
            else -> listOf(
                WordClue("SPARK", "Tiny glowing burst of fire or idea"), WordClue("BRAVE", "Showing courage in tough times"),
                WordClue("CLOUD", "Floating mist high in the sky"), WordClue("CRAFT", "Skillful handmade creation"),
                WordClue("DREAM", "Nighttime story or bold ambition"), WordClue("FLAME", "Dancing tongue of warm light"),
                WordClue("GLIDE", "Move smoothly without friction"), WordClue("PEARL", "Lustrous gem formed in shells"),
                WordClue("QUEST", "Exciting journey for discovery"), WordClue("SWIFT", "Moving with effortless speed")
            )
        }
    }

    val item = bank[(level - 1 + game.variantIndex * 3) % bank.size]
    val scrambled = remember(game.id, level) {
        val rng = Random(game.variantIndex * 61 + level * 29)
        var chars = item.word.toList().shuffled(rng)
        if (chars.joinToString("") == item.word) chars = chars.reversed()
        chars
    }
    var pickedIndices by remember(game.id, level) { mutableStateOf<List<Int>>(emptyList()) }
    val built = pickedIndices.joinToString("") { scrambled[it].toString() }

    Column(
        modifier = Modifier.widthIn(max = 520.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Stage" to "Lv.$level", "Letters" to "${item.word.length}", "Status" to "${built.length}/${item.word.length}"))

        // Centered Mahogany Word Desk Stage (eliminates dead empty space!)
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = Color(0xFF2E1A0D),
            border = BorderStroke(2.5.dp, VaultPalette.Gold.copy(alpha = 0.65f)),
            shadowElevation = 14.dp,
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.radialGradient(listOf(Color(0xFF472814), Color(0xFF1F1108))))
                    .padding(18.dp),
                verticalArrangement = Arrangement.SpaceEvenly,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Brass-trimmed Clue Plaque
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF151B26),
                    border = BorderStroke(1.5.dp, VaultPalette.Gold.copy(alpha = 0.55f)),
                    shadowElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(shape = CircleShape, color = VaultPalette.Gold) {
                            Text("WORD CLUE", fontSize = 9.5.sp, fontWeight = FontWeight.Black, color = Color(0xFF0B0E14), modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp))
                        }
                        Text(item.clue, fontSize = 16.sp, fontWeight = FontWeight.Black, color = Color.White, textAlign = TextAlign.Center)
                    }
                }

                // Sculpted Magnetic Answer Slots
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    for (i in item.word.indices) {
                        val ch = built.getOrNull(i)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (ch != null) VaultPalette.Gold.copy(alpha = 0.25f) else Color(0xFF120A05),
                            border = BorderStroke(2.dp, if (ch != null) VaultPalette.Gold else Color(0xFF785130)),
                            shadowElevation = if (ch != null) 6.dp else 0.dp,
                            modifier = Modifier.size(56.dp)
                        ) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(ch?.toString() ?: "", fontSize = 26.sp, fontWeight = FontWeight.Black, color = Color.White)
                            }
                        }
                    }
                }

                // 3D Carved Ivory-and-Oak Scrabble Letter Rack
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF1D1007),
                    border = BorderStroke(1.5.dp, Color(0xFF785130)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        scrambled.forEachIndexed { idx, ch ->
                            val used = idx in pickedIndices
                            Surface(
                                onClick = {
                                    if (used) return@Surface
                                    val next = pickedIndices + idx
                                    pickedIndices = next; store.playClack()
                                    val guess = next.joinToString("") { scrambled[it].toString() }
                                    if (guess.length == item.word.length) {
                                        if (guess == item.word) {
                                            store.recordVaultWin(game, 150, "${item.word} — Brilliant!")
                                            level += 1
                                        } else {
                                            store.playError()
                                            pickedIndices = emptyList()
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                color = if (used) Color(0xFF2B180B) else Color(0xFFFEF3C7),
                                border = BorderStroke(2.dp, if (used) Color(0xFF452814) else Color(0xFFB45309)),
                                shadowElevation = if (used) 0.dp else 8.dp,
                                modifier = Modifier.size(54.dp)
                            ) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(if (used) "" else "$ch", fontSize = 26.sp, fontWeight = FontWeight.Black, color = Color(0xFF3E1E08))
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { pickedIndices = emptyList(); store.playTap() }, modifier = Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(14.dp)) {
                Text("Clear", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = {
                    val nextChar = item.word[pickedIndices.size.coerceAtMost(item.word.lastIndex)]
                    val freeIdx = scrambled.indices.firstOrNull { it !in pickedIndices && scrambled[it] == nextChar }
                    if (freeIdx != null) {
                        pickedIndices = pickedIndices + freeIdx; store.playGood()
                        val guess = pickedIndices.joinToString("") { scrambled[it].toString() }
                        if (guess == item.word) { store.recordVaultWin(game, 120, "${item.word} Solved!"); level += 1 }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = VaultPalette.Gold, contentColor = Color(0xFF0B0E14)),
                modifier = Modifier.weight(1.3f).height(46.dp),
                shape = RoundedCornerShape(14.dp)
            ) { Text("Reveal Next Letter", fontSize = 13.sp, fontWeight = FontWeight.Black) }
        }
    }
}

// ==================== WAVE 6 ENGINE 18: OFFLINE TRIVIA & RIDDLES (30 CURATED PACKS) ====================
private data class TriviaQ(val prompt: String, val options: List<String>, val answerIdx: Int)

@Composable
fun OfflineTriviaEngine(game: VaultGame, store: TopGamesStore) {
    val accent = Color(game.accentHex)
    var level by remember(game.id) { mutableStateOf(store.statsFor(game).currentLevel) }

    val questions = remember(game.variantTag) {
        when (game.variantTag) {
            "CAPITALS" -> listOf(
                TriviaQ("What is the capital city of Japan?", listOf("Kyoto", "Tokyo", "Osaka", "Sapporo"), 1),
                TriviaQ("What is the capital of Australia?", listOf("Sydney", "Melbourne", "Canberra", "Perth"), 2),
                TriviaQ("What is the capital city of Canada?", listOf("Toronto", "Vancouver", "Ottawa", "Montreal"), 2),
                TriviaQ("Which city is the capital of Iceland?", listOf("Oslo", "Reykjavik", "Helsinki", "Bergen"), 1),
                TriviaQ("What is the capital of Brazil?", listOf("Rio de Janeiro", "São Paulo", "Brasília", "Salvador"), 2),
                TriviaQ("What is the capital of Switzerland?", listOf("Zurich", "Geneva", "Bern", "Basel"), 2)
            )
            "FLAGS" -> listOf(
                TriviaQ("Which country's flag features a single red maple leaf?", listOf("Austria", "Canada", "Peru", "Switzerland"), 1),
                TriviaQ("Which country has the only non-rectangular national flag?", listOf("Bhutan", "Nepal", "Vatican", "Sri Lanka"), 1),
                TriviaQ("A red circle centered on white represents which country?", listOf("South Korea", "Japan", "Bangladesh", "Palau"), 1),
                TriviaQ("Which nation's flag has a golden sun with 16 rays on blue/red?", listOf("Argentina", "Uruguay", "North Macedonia", "Kazakhstan"), 0),
                TriviaQ("The Union Jack combines England, Scotland, and…", listOf("Wales", "Northern Ireland", "Cornwall", "Isle of Man"), 1)
            )
            "SPACE" -> listOf(
                TriviaQ("Which planet has the most prominent icy ring system?", listOf("Jupiter", "Saturn", "Neptune", "Mars"), 1),
                TriviaQ("Which planet is known as the Red Planet?", listOf("Venus", "Mercury", "Mars", "Jupiter"), 2),
                TriviaQ("What is the closest star to Earth?", listOf("Proxima Centauri", "The Sun", "Sirius", "Vega"), 1),
                TriviaQ("Which moon is Earth's only natural satellite?", listOf("Europa", "Titan", "The Moon", "Phobos"), 2),
                TriviaQ("Which planet spins on its side at nearly 98 degrees?", listOf("Uranus", "Saturn", "Venus", "Mercury"), 0)
            )
            "SCIENCE" -> listOf(
                TriviaQ("What is the chemical symbol for Gold?", listOf("Ag", "Gd", "Au", "Go"), 2),
                TriviaQ("Water boils at what temperature at standard sea level?", listOf("90°C", "100°C", "112°C", "80°C"), 1),
                TriviaQ("Which gas makes up ~78% of Earth's atmosphere?", listOf("Oxygen", "Carbon Dioxide", "Nitrogen", "Argon"), 2),
                TriviaQ("What force keeps planets orbiting around the Sun?", listOf("Magnetism", "Gravity", "Friction", "Inertia"), 1),
                TriviaQ("Which element has atomic number 1?", listOf("Helium", "Lithium", "Hydrogen", "Carbon"), 2)
            )
            "ANIMALS" -> listOf(
                TriviaQ("Which is the fastest land animal on Earth?", listOf("Lion", "Cheetah", "Greyhound", "Pronghorn"), 1),
                TriviaQ("How many hearts does an octopus have?", listOf("1", "2", "3", "4"), 2),
                TriviaQ("Which mammal is capable of true sustained flight?", listOf("Flying Squirrel", "Bat", "Sugar Glider", "Lemur"), 1),
                TriviaQ("What is a group of lions called?", listOf("Pack", "Herd", "Pride", "Pod"), 2),
                TriviaQ("Which bird lays the largest egg in the world?", listOf("Eagle", "Penguin", "Ostrich", "Albatross"), 2)
            )
            "RIDDLES" -> listOf(
                TriviaQ("What has keys that open no locks?", listOf("A Map", "A Piano", "A Clock", "A Mirror"), 1),
                TriviaQ("The more you take away from me, the bigger I grow. What am I?", listOf("A Shadow", "A Hole", "A Cloud", "A Secret"), 1),
                TriviaQ("What gets wetter the more it dries?", listOf("A Sponge", "A Towel", "Ice", "A Leaf"), 1),
                TriviaQ("What has cities, rivers, and mountains, but no people or water?", listOf("A Globe", "A Map", "A Dream", "A Compass"), 1),
                TriviaQ("I speak without a mouth and hear without ears. What am I?", listOf("An Echo", "The Wind", "A Radio", "A Ghost"), 0)
            )
            "EMOJI" -> listOf(
                TriviaQ("🦁👑🌅 — Decode this classic animated movie!", listOf("Jungle Book", "The Lion King", "Madagascar", "Tarzan"), 1),
                TriviaQ("🚢❄️🎻 — Decode this legendary ocean film!", listOf("Jaws", "Titanic", "Life of Pi", "Poseidon"), 1),
                TriviaQ("🕷️🧑🏙️ — Which iconic superhero movie is this?", listOf("Batman", "Spider-Man", "Ant-Man", "Iron Man"), 1),
                TriviaQ("🦖🏝️🚙 — Decode this dinosaur adventure!", listOf("King Kong", "Jurassic Park", "Godzilla", "Ice Age"), 1),
                TriviaQ("❄️👸⛄ — Which Disney musical hit is this?", listOf("Tangled", "Moana", "Frozen", "Brave"), 2)
            )
            else -> listOf(
                TriviaQ("Which continent is the Sahara Desert located in?", listOf("Asia", "Africa", "Australia", "South America"), 1),
                TriviaQ("How many players are on a standard football (soccer) team on the pitch?", listOf("9", "10", "11", "12"), 2),
                TriviaQ("Which instrument has 88 keys on a standard full-size concert model?", listOf("Harpsichord", "Accordion", "Piano", "Organ"), 2),
                TriviaQ("Which ocean is the largest and deepest on Earth?", listOf("Atlantic", "Indian", "Pacific", "Arctic"), 2),
                TriviaQ("In which country was the ancient city of Petra carved into rose rock?", listOf("Egypt", "Jordan", "Greece", "Morocco"), 1)
            )
        }
    }

    var qIdx by remember(game.id, level) { mutableStateOf(0) }
    var streak by remember(game.id, level) { mutableStateOf(0) }
    var score by remember(game.id, level) { mutableStateOf(0) }
    var hiddenWrong by remember(game.id, level, qIdx) { mutableStateOf<Set<Int>>(emptySet()) }
    var feedback by remember(game.id, level, qIdx) { mutableStateOf<String?>(null) }

    val q = questions[(qIdx + level + game.variantIndex) % questions.size]

    Column(
        modifier = Modifier.widthIn(max = 540.dp).fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf("Stage" to "Lv.$level", "Round" to "${qIdx + 1} / 4", "Score" to "$score"))

        // Glowing Studio Game-Show Question Podium
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF151B26),
            border = BorderStroke(2.dp, VaultPalette.Gold.copy(alpha = 0.65f)),
            shadowElevation = 12.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.radialGradient(listOf(accent.copy(alpha = 0.22f), Color(0xFF151B26))))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(shape = CircleShape, color = VaultPalette.Gold) {
                    Text(game.title.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Black, color = Color(0xFF0B0E14), modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                }
                Text(q.prompt, fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Black, color = Color.White, textAlign = TextAlign.Center)
                if (feedback != null) {
                    Text(feedback!!, fontSize = 13.sp, fontWeight = FontWeight.Black, color = if (feedback!!.startsWith("✓")) VaultPalette.Emerald else VaultPalette.Coral)
                }
            }
        }

        Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            q.options.forEachIndexed { idx, opt ->
                val disabled = idx in hiddenWrong
                Surface(
                    onClick = {
                        if (disabled) return@Surface
                        if (idx == q.answerIdx) {
                            streak++; score += 50 + streak * 10
                            feedback = "✓ Spot on! Streak ×$streak"
                            store.playGood()
                            if (qIdx >= 3) {
                                store.recordVaultWin(game, score, "${game.title} Lv.$level Mastered!")
                                level += 1
                            } else qIdx += 1
                        } else {
                            streak = 0; feedback = "✗ Try again or tap 50/50!"
                            hiddenWrong = hiddenWrong + idx
                            store.playError()
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    color = if (disabled) Color(0xFF10141E) else Color(0xFF182235),
                    border = BorderStroke(1.5.dp, if (disabled) Color.Transparent else VaultPalette.Gold.copy(alpha = 0.40f)),
                    shadowElevation = if (disabled) 0.dp else 5.dp,
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                ) {
                    Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Surface(
                            shape = CircleShape,
                            color = if (disabled) Color(0xFF1E293B) else VaultPalette.Gold,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("${'A' + idx}", fontSize = 14.sp, fontWeight = FontWeight.Black, color = if (disabled) Color(0xFF64748B) else Color(0xFF0B0E14))
                            }
                        }
                        Text(if (disabled) "Eliminated" else opt, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (disabled) Color(0xFF475569) else Color.White)
                    }
                }
            }
        }

        OutlinedButton(
            onClick = {
                val wrongs = q.options.indices.filter { it != q.answerIdx && it !in hiddenWrong }.take(2)
                hiddenWrong = hiddenWrong + wrongs; store.playTap()
            },
            enabled = hiddenWrong.size < 2,
            border = BorderStroke(1.5.dp, VaultPalette.Gold.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth().height(46.dp),
            shape = RoundedCornerShape(14.dp)
        ) { Text("50 / 50 Lifeline", fontSize = 13.sp, fontWeight = FontWeight.Black, color = VaultPalette.Gold) }
    }
}
