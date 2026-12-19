package com.topgames.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.QuestionMark
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.BotSkillLevel
import com.topgames.core.VaultGame

/** The same bar above every game: back, name, a new game, this game's music and sound, and help. */
@Composable
internal fun GameHeader(
    game: VaultGame, place: String, bot: BotSkillLevel, musicOn: Boolean, soundOn: Boolean, wide: Boolean,
    onBack: () -> Unit, onBot: () -> Unit, onMusic: () -> Unit, onSound: () -> Unit, onHelp: () -> Unit,
    onNewGame: (() -> Unit)? = null
) {
    GameToolbar(game.title, place, bot.takeIf { game.supportsThinkingBot }, musicOn, soundOn, wide,
        onBack, onBot, onMusic, onSound, onHelp, onNewGame)
}

@Composable
internal fun GameToolbar(
    title: String, place: String, bot: BotSkillLevel?, musicOn: Boolean, soundOn: Boolean, wide: Boolean,
    onBack: () -> Unit, onBot: () -> Unit, onMusic: () -> Unit, onSound: () -> Unit, onHelp: () -> Unit,
    onNewGame: (() -> Unit)? = null
) {
    Box(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = if (wide) 20.dp else 10.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        Surface(Modifier.widthIn(max = 1100.dp).fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 5.dp) {
            Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                LookIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to all games", plain = true, onClick = onBack)
                Column(Modifier.weight(1f).padding(start = 4.dp)) {
                    val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
                    val large = !wide && scale > 1.15f
                    var titleSize by remember(title, scale, wide) { mutableStateOf(if (large) 14f else 16f) }
                    // A long title shrinks a little (down to 12) before it is ever cut short.
                    Text(title, fontSize = titleSize.sp, lineHeight = (titleSize + 2f).sp, fontWeight = FontWeight.Black, maxLines = if (large || bot == null && !wide && title.length > 12) 2 else 1, softWrap = true, overflow = TextOverflow.Ellipsis,
                        onTextLayout = { if (it.hasVisualOverflow && titleSize > 12f) titleSize -= 1f })
                    if (bot != null) Text(
                        if (large) bot.label else "Computer: ${bot.label}", fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, color = Look.Accent, maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                            .semantics { contentDescription = "Computer difficulty, ${bot.label}" }
                            .clickable(onClickLabel = "Change how well the computer plays", onClick = onBot)
                    ) else Text(place, fontSize = 13.sp, lineHeight = 16.sp, color = Look.InkSoft, maxLines = 1)
                }
                if (onNewGame != null) LookIcon(Icons.Rounded.RestartAlt, "Start a new game", size = 40.dp, plain = true, onClick = onNewGame)
                LookIcon(if (musicOn) Icons.Rounded.MusicNote else Icons.Rounded.MusicOff, if (musicOn) "Turn music off for this game" else "Turn music on for this game", on = musicOn, size = 40.dp, plain = true, onClick = onMusic)
                LookIcon(if (soundOn) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff, if (soundOn) "Turn sounds off for this game" else "Turn sounds on for this game", on = soundOn, size = 40.dp, plain = true, onClick = onSound)
                LookIcon(Icons.Rounded.QuestionMark, "How to play", size = 40.dp, plain = true, onClick = onHelp)
            }
        }
    }
}

/** The score strip every game shares: plain words, one cream card. */
@Composable
fun VaultStatBar(items: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = Look.Cream, contentColor = Look.Ink, shadowElevation = 3.dp) {
        Row(Modifier.padding(horizontal = 6.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            items.forEach { (label, value) ->
                Column(Modifier.weight(1f).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(value, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(label, fontSize = 12.sp, lineHeight = 14.sp, color = Look.InkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
