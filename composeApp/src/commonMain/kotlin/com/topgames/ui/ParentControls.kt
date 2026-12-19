package com.topgames.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*

/**
 * Parent controls: kids mode on or off, and a switch for every game a child could play, grouped by kind.
 * Reached through the family gate. Turned-off games never show in kids mode.
 */
@Composable
internal fun ParentScreen(state: TopGamesUiState, store: TopGamesStore) {
    val sky = Sky.now()
    val cfg = state.config
    val off = remember(cfg.kidsOffGameIds) { cfg.kidsOffGameIds.toSet() }
    val safe = remember { kidsGames(emptyList()) }
    val kinds = remember(safe) { Section.kinds(true).filter { it != Section.TOP }.associateWith { s -> safe.filter { s.has(it) } }.filterValues { it.isNotEmpty() } }
    var open by remember { mutableStateOf(setOf(kinds.keys.first())) }
    val back = { if (cfg.kidsSafeModeEnabled) store.openHome() else store.openSettings() }
    Box(Modifier.fillMaxSize().drawBehind { drawSky(sky) }, contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 680.dp).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp + WindowInsets.statusBars.asPaddingValues().calculateTopPadding(), bottom = 40.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "top") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LookIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = back)
                    Column(Modifier.padding(start = 14.dp)) {
                        Text("Parent controls", fontSize = 26.sp, lineHeight = 31.sp, fontWeight = FontWeight.Black, color = sky.onSky)
                        Text("Choose what your child can play", fontSize = 15.sp, lineHeight = 20.sp, color = sky.onSky.copy(alpha = .86f))
                    }
                }
            }
            item(key = "pin") { PinSettings(store, cfg.parentPinHash != null) }
            item(key = "mode") {
                val allowed = safe.count { it.id !in off }
                LookCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).toggleable(cfg.kidsSafeModeEnabled, role = Role.Switch) { store.setKidsSafeMode(it, goHome = false) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Badge(Icons.Rounded.ChildCare, Section.KIDS.tint, 40.dp)
                            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                                Text("Kids mode", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Text("Only the games you allow below. A grown-up must unlock the full collection.", fontSize = 14.sp, lineHeight = 19.sp, color = Look.InkSoft)
                            }
                            Switch(cfg.kidsSafeModeEnabled, null)
                        }
                        HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Look.CreamDeep)
                        Text("$allowed of ${safe.size} games allowed", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Box(Modifier.padding(top = 8.dp).fillMaxWidth().height(10.dp).clip(CircleShape).background(Look.CreamDeep)) {
                            Box(Modifier.fillMaxWidth(if (safe.isEmpty()) 0f else allowed / safe.size.toFloat()).fillMaxHeight().clip(CircleShape).background(Look.Leaf))
                        }
                        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Rounded.Block, null, tint = Look.InkSoft, modifier = Modifier.padding(top = 1.dp).size(18.dp))
                            Text("Betting games, like casino, slots, poker, bingo and scratch cards, are never shown in kids mode.", Modifier.padding(start = 8.dp), fontSize = 14.sp, lineHeight = 19.sp, color = Look.InkSoft)
                        }
                    }
                }
            }
            item(key = "learners") {
                LookCard(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().toggleable(cfg.learnerActivitiesEnabled, role = Role.Switch) {
                            store.setLearnerActivities(it)
                        }.padding(18.dp), verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text("Little Learners activities", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Text("Practise pictures, letters and numbers. Individual games use the switches below.", color = Look.InkSoft, fontSize = 14.sp)
                        }
                        Switch(cfg.learnerActivitiesEnabled, null)
                    }
                }
            }
            items(kinds.entries.toList(), key = { it.key.name }) { (s, list) ->
                KindSwitches(s, list, off, s in open, { open = if (s in open) open - s else open + s }) { ids, on -> store.setKidsGamesAllowed(ids, on) }
            }
        }
    }
}

/** One kind of game: how many are allowed, both "all" buttons, and (opened) a switch per game. */
@Composable
private fun KindSwitches(section: Section, games: List<VaultGame>, off: Set<String>, open: Boolean, onOpen: () -> Unit, onSet: (List<String>, Boolean) -> Unit) {
    val allowed = games.count { it.id !in off }
    val turn by animateFloatAsState(if (open) 180f else 0f)
    LookCard(Modifier.fillMaxWidth().animateContentSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onOpen).padding(vertical = 6.dp, horizontal = 4.dp)
                    .semantics { contentDescription = "${section.title}, $allowed of ${games.size} allowed, ${if (open) "close" else "open"} the list" },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Badge(section.icon, section.tint, 38.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(section.title, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        when (allowed) { games.size -> "All ${games.size} allowed"; 0 -> "All turned off"; else -> "$allowed of ${games.size} allowed" },
                        fontSize = 14.sp, lineHeight = 18.sp, color = if (allowed == 0) Look.Berry else Look.InkSoft
                    )
                }
                Icon(Icons.Rounded.KeyboardArrowDown, null, tint = Look.Accent, modifier = Modifier.size(28.dp).rotate(turn))
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SmallChoice("Allow all", Icons.Rounded.DoneAll, allowed < games.size, Modifier.weight(1f)) { onSet(games.map { it.id }, true) }
                SmallChoice("Turn all off", Icons.Rounded.Block, allowed > 0, Modifier.weight(1f)) { onSet(games.map { it.id }, false) }
            }
            if (open) Column(Modifier.padding(top = 8.dp)) {
                games.forEachIndexed { i, g ->
                    if (i > 0) HorizontalDivider(color = Look.CreamDeep)
                    GameSwitch(g, g.id !in off) { onSet(listOf(g.id), it) }
                }
            }
        }
    }
}

@Composable
private fun SmallChoice(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) =
    Surface(
        onClick = onClick, enabled = enabled, modifier = modifier.height(42.dp), shape = RoundedCornerShape(14.dp),
        color = Look.CreamDeep, contentColor = if (enabled) Look.Ink else Look.InkSoft.copy(alpha = .55f)
    ) {
        Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }
    }

@Composable
private fun GameSwitch(game: VaultGame, on: Boolean, onChange: (Boolean) -> Unit) =
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).toggleable(on, role = Role.Switch, onValueChange = onChange).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(64.dp, 46.dp).clip(RoundedCornerShape(12.dp))) {
            KeptCover(game, Modifier.fillMaxSize())
            if (!on) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .42f)))
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(game.title, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (on) Look.Ink else Look.InkSoft)
            Text(if (on) playersLabel(game) else "Hidden in kids mode", fontSize = 13.sp, lineHeight = 17.sp, color = if (on) Look.InkSoft else Look.Berry, maxLines = 1)
        }
        Switch(on, null)
    }
