package com.topgames.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import com.topgames.core.TopGamesStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.serializer

/**
 * Save & resume for every game.
 *
 * ```
 * val saved = rememberSavedGame<MySave>(store, gameId, sessionKey) { it.level == level }
 * var board by remember(sessionKey) { mutableStateOf(saved?.board ?: newBoard()) }
 * AutoSaveGame(store, gameId, sessionKey, inProgress = !won && !lost) { MySave(level, board) }
 * ```
 * A finished game (`inProgress = false`) deletes its save, so reopening it starts fresh.
 */
val GameSaveJson: Json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

fun <T> decodeSavedGame(json: String?, serializer: KSerializer<T>): T? =
    json?.let { runCatching { GameSaveJson.decodeFromString(serializer, it) }.getOrNull() }

@Composable
inline fun <reified T : Any> rememberSavedGame(
    store: TopGamesStore,
    gameId: String,
    sessionKey: Long,
    crossinline isUsable: (T) -> Boolean = { true }
): T? = remember(gameId, sessionKey) {
    decodeSavedGame(store.loadGameJson(store.saveSlotFor(gameId)), serializer<T>())?.takeIf { isUsable(it) }
}

@Composable
inline fun <reified T : Any> AutoSaveGame(
    store: TopGamesStore,
    gameId: String,
    sessionKey: Long,
    inProgress: Boolean,
    noinline snapshot: () -> T
) {
    AutoSaveGameImpl(store, gameId, sessionKey, inProgress, snapshot, remember { serializer<T>() })
}

@Composable
fun <T : Any> AutoSaveGameImpl(
    store: TopGamesStore,
    gameId: String,
    sessionKey: Long,
    inProgress: Boolean,
    snapshot: () -> T,
    serializer: KSerializer<T>
) {
    val latestSnapshot by rememberUpdatedState(snapshot)
    val latestInProgress by rememberUpdatedState(inProgress)

    // Fixed when the game opens: leaving the screen can change daily mode before the last save runs.
    val slot = remember(gameId, sessionKey) { store.saveSlotFor(gameId) }

    val flush: () -> Unit = remember(gameId, sessionKey) {
        {
            if (latestInProgress) {
                runCatching { GameSaveJson.encodeToString(serializer, latestSnapshot()) }
                    .onSuccess { store.saveGameJson(slot, sessionKey, it) }
            } else {
                store.clearSavedGame(slot, sessionKey)
            }
        }
    }

    // Save shortly after every change, then once more when the player leaves or the app is minimised.
    LaunchedEffect(gameId, sessionKey) {
        snapshotFlow { latestInProgress to latestSnapshot() }.collectLatest {
            delay(250L)
            flush()
        }
    }
    DisposableEffect(gameId, sessionKey) {
        store.attachGameSaver(flush)
        onDispose {
            flush()
            store.detachGameSaver(flush)
        }
    }
}
