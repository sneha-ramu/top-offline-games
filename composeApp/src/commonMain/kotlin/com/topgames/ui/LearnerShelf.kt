package com.topgames.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlinx.coroutines.delay
import kotlin.random.Random
import androidx.compose.ui.draw.drawBehind

private val moss = Color(0xFF166656)
private val paper = Color(0xFFFFFCF1)
private val cardColours = listOf(0xFFFFD073, 0xFF86E4C6, 0xFFCCBEFF, 0xFFFFACA1, 0xFF91DDFB)

internal fun shelfGames(band: LearnerBand, excluded: List<String>): List<VaultGame> {
    val available = kidsGames(excluded).associateBy { it.id }
    val little = listOf("kids_travel_coloring", "kids_animal_piano", "kids_shape_sorter", "kids_balloon_pop",
        "kids_bear_dressup", "kids_car_wash", "bubble_wrap_zen", "silicone_pop_it_3d")
    val middle = listOf("kids_abc_123_trace", "kids_memory_zoo", "kids_count_feed", "kids_dino_dig", "kids_pizza_chef",
        "kids_dollhouse_play", "kids_sticker_scenes", "kids_bug_hunt")
    val older = listOf("kids_magnetic_jigsaw", "kids_train_track", "kids_spot_difference", "pocket_pet_buddy",
        "piano_tiles_rhythm", "liquid_sort", "tangram_shapes", "snakes_ladders")
    val family = listOf("math_tug_2p", "word_search", "mental_math_sprint", "word_chain_link",
        "block_clear", "maze_muncher", "bubble_cannon_pop", "archery_wind_master")
    return when (band) {
        LearnerBand.ALL -> little + middle + older + family
        LearnerBand.FAMILY -> family
        LearnerBand.TODDLER -> little
        LearnerBand.PRESCHOOL -> middle + "kids_travel_coloring"
        LearnerBand.JUNIOR -> older + listOf("kids_travel_coloring", "kids_abc_123_trace")
    }.mapNotNull { available[it] }
}

@Composable
internal fun LearnerShelf(state: TopGamesUiState, store: TopGamesStore, place: HomePlace, bottom: androidx.compose.ui.unit.Dp = 26.dp) {
    val cfg = state.config
    val band = LearnerBand.from(cfg.learnerBand)
    val games = remember(band, cfg.kidsOffGameIds) { shelfGames(band, cfg.kidsOffGameIds) }
    val activities = remember(band, cfg.learnerActivitiesEnabled) {
        Lesson.entries.filter { cfg.learnerActivitiesEnabled && (band == LearnerBand.ALL || it.band == band) }
    }
    val lesson = place.lesson
    val sky = Sky.now()
    Box(Modifier.fillMaxSize().drawBehind { drawSky(sky) }.safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        val table = place.playTable
        if (table != null && cfg.learnerActivitiesEnabled && (band == LearnerBand.ALL || table.band == band)) {
            PlayRoom(table, store, cfg.reduceMotion) { place.playTable = null }
            return@Box
        }
        if (lesson != null && lesson in activities) {
            val slot = practiceKey(lesson.name)
            val practice = slot in cfg.endlessGames
            val saved = if (practice) cfg.learnerSteps[slot]?.coerceAtLeast(0L) ?: 0L else cfg.learnerProgress(lesson)
            key(lesson, practice) { LearningPlay(lesson, cfg.reduceMotion, store, saved, practice) { place.lesson = null } }
            return@Box
        }

        Column(Modifier.widthIn(max = 970.dp).fillMaxSize().padding(horizontal = 14.dp)) {
            Spacer(Modifier.height(10.dp))
            LookCard(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    LookIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", plain = true) {
                        place.tab = HomeTab.HOME
                        place.lesson = null
                        place.playTable = null
                    }
                    Text("Little Learners", Modifier.weight(1f), fontSize = 21.sp, fontWeight = FontWeight.Black, color = Look.Ink)
                    LearnerArt(LearningTile(Picture.FACE, 0), Modifier.size(44.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                for (option in LearnerBand.entries) {
                    val active = option == band
                    Surface(onClick = {
                        if (!active) {
                            place.learningGrid.requestScrollToItem(0)
                            store.selectLearnerBand(option)
                        }
                    }, color = if (active) moss else paper, shape = CircleShape,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                            selected = active
                            contentDescription = if (option == LearnerBand.ALL) "All ages" else "Ages ${option.label}"
                        }) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(option.label, color = if (active) paper else forestInk, fontWeight = FontWeight.Black, fontSize = 16.sp)
                        }
                    }
                }
            }
            LazyVerticalGrid(GridCells.Adaptive(138.dp), state = place.learningGrid, modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 2.dp, bottom = bottom), verticalArrangement = Arrangement.spacedBy(13.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (activities.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(when (band) {
                            LearnerBand.TODDLER -> "Toddler play"
                            LearnerBand.PRESCHOOL -> "Preschool play"
                            LearnerBand.JUNIOR -> "Letters & numbers"
                            LearnerBand.FAMILY -> "Family challenges"
                            LearnerBand.ALL -> "Choose an age or play together"
                        }, color = sky.onSky, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    }
                    val tables = PlayTable.entries.filter { band == LearnerBand.ALL || it.band == band }
                    items(tables, key = { it.name }) { toy ->
                        PlayRoomCard(toy) { CoverPainter.stop(); place.playTable = toy }
                    }
                    items(activities, key = { it.name }) { activity ->
                        Surface(onClick = { CoverPainter.stop(); place.lesson = activity }, color = paper,
                            shape = RoundedCornerShape(22.dp), shadowElevation = 2.dp) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                val cover = remember(activity) {
                                    val preview = activity.round(1, Random(10 + activity.ordinal))
                                    preview.clue.ifEmpty { preview.choices }
                                }
                                Row(Modifier.fillMaxWidth().height(94.dp).background(Color(cardColours[activity.ordinal % 5])).padding(9.dp)
                                    .clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically) {
                                    cover.forEach { LearnerArt(it, Modifier.weight(1f).fillMaxHeight()) }
                                }
                                Text(activity.label, Modifier.padding(6.dp), fontWeight = FontWeight.Black,
                                    fontSize = 16.sp, lineHeight = 19.sp, textAlign = TextAlign.Center, color = forestInk)
                                val age = if (band == LearnerBand.ALL) "Ages ${activity.band.label} · " else ""
                                Text("${age}Level ${1L + cfg.learnerProgress(activity) / 5}", Modifier.padding(bottom = 8.dp),
                                    color = moss, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                if (games.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text("More games to explore", color = sky.onSky, fontWeight = FontWeight.Black, fontSize = 20.sp)
                    }
                    items(games, key = { it.id }) { g ->
                        GameTile(g, store.statsFor(g), g.id in cfg.favoriteGameIds, state.isWaiting(g.id), Modifier.fillMaxWidth(),
                            { store.toggleFavoriteGame(g) }) { CoverPainter.stop(); store.openVaultGame(g) }
                    }
                } else if (activities.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    Text("No games are on for this age. Choose another age or ask a grown-up.", color = sky.onSky)
                }
            }
        }
    }
}

@Composable
private fun LearningPlay(lesson: Lesson, reduce: Boolean, store: TopGamesStore, saved: Long, practice: Boolean, exit: () -> Unit) {
    var step by remember { mutableIntStateOf((saved % 5).toInt()) }
    var level by remember { mutableLongStateOf(saved / 5 + 1) }
    val completed = (level - 1L) * 5L + step
    val round = remember(completed) { lesson.question(completed, practice) }
    var progress by remember(round, step, level) { mutableIntStateOf(0) }
    var miss by remember(round, step, level) { mutableIntStateOf(-1) }
    var peek by remember(round, step, level) { mutableStateOf(lesson == Lesson.MEMORY) }
    val won = progress == round.answers.size
    LaunchedEffect(won, step, level) {
        if (won) {
            store.rewardLearner(step)
            delay(950)
            if (practice && step == 4) { step = 0; level++ } else step++
        }
    }
    var showHand by remember(completed, level) { mutableStateOf(false) }
    LaunchedEffect(completed, miss, step) {
        if (step < 5 && lesson.band == LearnerBand.TODDLER) {
            delay(if (miss == -1) 4500 else 900)
            showHand = true
        }
    }
    LaunchedEffect(step, peek) { if (peek) { delay(2800L - minOf(1500L, level * 90)); peek = false } }
    ActivityFrame(
        id = lesson.name, title = lesson.label, place = if (practice) "Endless" else "Level $level", store = store,
        help = lesson.instructions(),
        guidance = if (step == 5) "Tap Next level to keep playing or choose another game." else lesson.instructions(),
        hint = if (step < 5 && !won) ({
            if (lesson == Lesson.MEMORY) peek = true
            showHand = true
        }) else null,
        practice = practice,
        undoLabel = if (round.answers.size > 1) "Undo" else "Try again",
        undo = if (step < 5 && !won && (miss != -1 || progress > 0 || showHand || lesson == Lesson.MEMORY && !peek)) ({
            if (miss < 0 && progress > 0) progress--
            miss = -1
            showHand = false
            peek = lesson == Lesson.MEMORY
        }) else null,
        onRestart = {
            if (practice) { level = 1; store.restartPractice(lesson.name) }
            step = 0; progress = 0; miss = -1; showHand = false; peek = lesson == Lesson.MEMORY
        },
        exit = exit
    ) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val gap = (maxHeight * .026f).coerceIn(6.dp, 16.dp)
    val artHeight = (maxHeight * .30f).coerceIn(94.dp, 194.dp)
    val answerHeight = if (round.clue.isEmpty()) (maxHeight * .4f).coerceIn(128.dp, 235.dp)
        else (maxHeight * .26f).coerceIn(90.dp, 168.dp)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = gap),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(gap)) {
        Text(if (practice) "Question ${completed+1}" else if (step < 5) "Question ${step+1} of 5" else "Level $level complete",
            color = moss, fontSize = 16.sp, fontWeight = FontWeight.Black)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.clearAndSetSemantics {
            contentDescription = "${step + if (won) 1 else 0} of 5"
        }) {
            repeat(5) { i ->
                val bright = i < step || (won && i == step)
                val scale by animateFloatAsState(if (won && i == step) 1.22f else 1f, tween(if (reduce) 0 else 200))
                Icon(Icons.Rounded.Star, null, Modifier.size(35.dp).scale(if (reduce) 1f else scale),
                    tint = if (bright) Color(0xFFE48C0E) else Color(0xFFA0C6B9))
            }
        }
        if (step == 5) {
            LearnerArt(LearningTile(Picture.FACE, 5), Modifier.size(170.dp))
            Text("Five stars!", color = forestInk, fontWeight = FontWeight.Black, fontSize = 28.sp)
            Button(onClick = { step = 0; level++ }, colors = ButtonDefaults.buttonColors(containerColor = moss), modifier = Modifier.heightIn(min = 56.dp)) {
                Text("Next level", fontSize = 20.sp, color = paper)
            }
            OutlinedButton(onClick = exit, modifier = Modifier.heightIn(min = 54.dp)) { Text("Choose a game", color = moss, fontSize = 18.sp) }
            return@Column
        }
        val instruction = when {
            won -> listOf("Well done!", "You got it!", "Great work!", "Lovely!", "High five!")[step]
            peek -> "Remember this friend"
            else -> lesson.prompt
        }
        Text(instruction, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = if (won) moss else forestInk,
            textAlign = TextAlign.Center, fontWeight = FontWeight.Black, fontSize = 25.sp, lineHeight = 30.sp)
        if (round.clue.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().height(artHeight).background(paper, RoundedCornerShape(34.dp)).padding(14.dp)) {
                if (lesson == Lesson.MEMORY && !peek && !won) {
                    LearnerArt(LearningTile(Picture.TYPE, label = "?"), Modifier.fillMaxSize())
                } else round.clue.forEach { LearnerArt(it, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            round.choices.forEachIndexed { i, tile ->
                val correct = i in round.answers.take(progress)
                val lift by animateFloatAsState(if (correct) 1.05f else if (i == miss) .93f else 1f, tween(if (reduce) 0 else 180))
                Surface(
                    onClick = {
                        if (!won && !peek && i !in round.answers.take(progress)) {
                            if (round.answers[progress] == i) {
                                progress++
                                miss = -1
                                if (progress == round.answers.size) store.advanceLesson(lesson, completed, practice)
                                else store.rewardLearner(progress)
                            } else miss = i
                        }
                    },
                    enabled = !peek && !won && !correct, color = when {
                        correct -> Color(0xFFB3EECD)
                        miss == i -> Color(0xFFFFE1B5)
                        else -> paper
                    },
                    modifier = Modifier.weight(1f).height(answerHeight).scale(if (reduce) 1f else lift),
                    shape = RoundedCornerShape(25.dp), shadowElevation = 4.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (tile.picture == Picture.BUBBLE) {
                            val pop by animateFloatAsState(if (correct) 1f else 0f, tween(if (reduce) 0 else 240))
                            if (pop < 1f) LearnerArt(tile, Modifier.fillMaxSize().padding(7.dp).scale(1f - pop))
                            if (pop > 0f && pop < 1f && !reduce) Canvas(Modifier.fillMaxSize()) {
                                repeat(9) { point ->
                                    val angle = point * 2.0 * kotlin.math.PI / 9
                                    val direction = androidx.compose.ui.geometry.Offset(kotlin.math.cos(angle).toFloat(), kotlin.math.sin(angle).toFloat())
                                    drawCircle(Color(0xFF3386C2).copy(alpha = 1f - pop), 5.dp.toPx() * (1f - pop),
                                        center + direction * size.minDimension * (.23f + .24f * pop))
                                }
                            }
                        } else if (tile.picture == Picture.LIT_FIREFLY && !reduce) {
                            // Move the artwork, leaving the whole card as a steady touch target.
                            val hover = rememberInfiniteTransition(label = "firefly")
                            val height = hover.animateFloat(-.025f, .025f,
                                infiniteRepeatable(tween(1450), RepeatMode.Reverse), label = "hover")
                            val rise = animateFloatAsState(if (correct) 1f else 0f, tween(340), label = "fly")
                            LearnerArt(tile, Modifier.fillMaxSize().padding(7.dp).graphicsLayer {
                                translationY = size.height * (height.value - .13f * rise.value)
                                rotationZ = height.value * 90f
                            })
                        } else if (!peek) {
                            val shown = if (correct && tile.picture == Picture.ASLEEP) tile.copy(picture = Picture.FACE) else tile
                            LearnerArt(shown, Modifier.fillMaxSize().padding(7.dp))
                        }
                        if (showHand && !won && i == round.answers[progress]) Icon(Icons.Rounded.TouchApp,
                            "Try here", Modifier.align(Alignment.BottomCenter).size(36.dp).background(paper, CircleShape), tint = moss)
                        if (correct) Icon(Icons.Rounded.CheckCircle, "Correct", Modifier.align(Alignment.TopEnd).padding(5.dp), tint = moss)
                    }
                }
            }
        }
        if (miss >= 0) Text("Try another one", Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            fontWeight = FontWeight.Bold, color = forestInk, fontSize = 18.sp)
        if (lesson == Lesson.MEMORY && !won && !peek) OutlinedButton({ peek = true }) {
            Text("Show me again", color = forestInk)
        }
    }
    }
    }
}
