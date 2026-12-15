package com.topgames.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.random.Random

// =====================================================================================
// BATCH #6B POLISHED GAMES (Play-Store Studio Standard):
//   #17 Tic-Tac-Toe & 9x9     (Classic 3x3 Minimax + Ultimate 9x9, AI Tiers / 2P, Hint)
//   #24 Nonogram (Picross)    (5x5 -> 8x8 -> 10x10 Pixel Art, Fill/X, 3 Lives, Hint)
//   #5  Crown Queens          (LinkedIn Queens, Auto-X, Conflict Glow, Undo, Hint)
//   #20 Naval Fleet Grid      (8x8 Sonar Radar, Hunt/Target AI, Fleet Health, Sonar Hint)
//   #21 Backgammon Classic    (Walnut Board, Full Rules, AI/2P, Bottom-Center 3D Dice)
// =====================================================================================

// =====================================================================================
// #17 TIC-TAC-TOE & ULTIMATE 9x9 — MINIMAX 3x3 + TACTICAL ULTIMATE 9x9 + 2P + HINT
// =====================================================================================

private val B6B_TTT_LINES = arrayOf(
    intArrayOf(0, 1, 2), intArrayOf(3, 4, 5), intArrayOf(6, 7, 8),
    intArrayOf(0, 3, 6), intArrayOf(1, 4, 7), intArrayOf(2, 5, 8),
    intArrayOf(0, 4, 8), intArrayOf(2, 4, 6)
)

internal fun b6bTttWinner(b: IntArray): Int {
    for (l in B6B_TTT_LINES) {
        val v = b[l[0]]
        if (v != 0 && v == b[l[1]] && v == b[l[2]]) return v
    }
    return 0
}

private fun b6bTttMinimax(b: IntArray, aiTurn: Boolean, depth: Int): Int {
    val w = b6bTttWinner(b)
    if (w == 2) return 10 - depth
    if (w == 1) return depth - 10
    if (b.none { it == 0 }) return 0
    var best = if (aiTurn) -100 else 100
    for (i in 0 until 9) {
        if (b[i] == 0) {
            b[i] = if (aiTurn) 2 else 1
            val s = b6bTttMinimax(b, !aiTurn, depth + 1)
            b[i] = 0
            best = if (aiTurn) maxOf(best, s) else minOf(best, s)
        }
    }
    return best
}

internal fun b6bTttBestMove(b: IntArray, forPlayer: Int, tier: Int, rnd: Random): Int {
    val empties = (0 until 9).filter { b[it] == 0 }
    if (empties.isEmpty()) return -1
    if (tier == 0 && rnd.nextFloat() < 0.38f) return empties[rnd.nextInt(empties.size)]
    var bestIdx = empties.first()
    var bestScore = if (forPlayer == 2) -100 else 100
    val copy = b.copyOf()
    for (i in empties) {
        copy[i] = forPlayer
        val s = b6bTttMinimax(copy, aiTurn = forPlayer == 1, depth = 0)
        copy[i] = 0
        if ((forPlayer == 2 && s > bestScore) || (forPlayer == 1 && s < bestScore)) {
            bestScore = s
            bestIdx = i
        }
    }
    return bestIdx
}

private fun b6bUltBestMove(boards: List<IntArray>, macro: IntArray, activeBoard: Int, player: Int, tier: Int, rnd: Random): Pair<Int, Int>? {
    val opp = if (player == 1) 2 else 1
    val legalBoards = if (activeBoard in 0..8 && macro[activeBoard] == 0 && boards[activeBoard].any { it == 0 }) {
        listOf(activeBoard)
    } else {
        (0..8).filter { macro[it] == 0 && boards[it].any { c -> c == 0 } }
    }
    if (legalBoards.isEmpty()) return null
    val candidates = ArrayList<Pair<Int, Int>>()
    for (bi in legalBoards) for (ci in 0..8) if (boards[bi][ci] == 0) candidates += bi to ci
    if (tier == 0 && rnd.nextFloat() < 0.35f) return candidates[rnd.nextInt(candidates.size)]

    var bestMove = candidates.first()
    var bestScore = Int.MIN_VALUE
    for ((bi, ci) in candidates) {
        var sc = 0
        val copy = boards[bi].copyOf()
        copy[ci] = player
        if (b6bTttWinner(copy) == player) sc += 100
        copy[ci] = opp
        if (b6bTttWinner(copy) == opp) sc += 75
        if (ci == 4) sc += 14 else if (ci in listOf(0, 2, 6, 8)) sc += 8
        if (bi == 4) sc += 10
        // Avoid sending opponent to an already-won board (free choice)
        if (macro[ci] != 0) sc -= 22
        sc += rnd.nextInt(5)
        if (sc > bestScore) {
            bestScore = sc
            bestMove = bi to ci
        }
    }
    return bestMove
}

@Composable
fun UltimateTttGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 17) }
    val tier = b5TierIndex(activeLevel)
    var ultimateMode by remember(state.gameSessionKey, activeLevel) { mutableStateOf(activeLevel >= 3) }
    var vsBot by remember(state.gameSessionKey) { mutableStateOf(true) }
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx-$ultimateMode-$vsBot"

    // Classic 3x3 state
    var classicBoard by remember(matchKey) { mutableStateOf(IntArray(9)) }
    // Ultimate 9x9 state
    var ultBoards by remember(matchKey) { mutableStateOf(List(9) { IntArray(9) }) }
    var ultMacro by remember(matchKey) { mutableStateOf(IntArray(9)) }
    var activeSub by remember(matchKey) { mutableStateOf(-1) } // -1 = any open board

    var turn by remember(matchKey) { mutableStateOf(1) } // 1 = X (Player 1), 2 = O (AI or P2)
    var winner by remember(matchKey) { mutableStateOf(0) } // 0 playing, 1 X, 2 O, 3 draw
    var hintCell by remember(matchKey) { mutableStateOf<Pair<Int, Int>?>(null) }
    var hintsLeft by remember(matchKey) { mutableStateOf(3) }

    fun finishMatch(w: Int) {
        if (winner != 0) return
        winner = w
        when (w) {
            1 -> store.recordVaultWin(
                state.activeVaultGame,
                score = if (ultimateMode) 360 + activeLevel * 30 else 220 + activeLevel * 20,
                message = if (vsBot) "Outplayed ${diff.tier.label} AI!" else "Player X wins the match!"
            )
            2 -> if (vsBot) {
                store.recordVaultLoss(state.activeVaultGame, "AI Wins", "The ${diff.tier.label} bot connected 3 in a row.")
            } else {
                store.recordVaultWin(state.activeVaultGame, 240, "Player O wins the match!")
            }
            3 -> store.recordVaultDraw(state.activeVaultGame, "Draw Game", "Deadlocked board — rematch!")
        }
    }

    fun playClassic(idx: Int) {
        if (winner != 0 || classicBoard[idx] != 0) return
        val next = classicBoard.copyOf().also { it[idx] = turn }
        classicBoard = next
        hintCell = null
        store.playWoodPieceThud()
        val w = b6bTttWinner(next)
        if (w != 0) { finishMatch(w); return }
        if (next.none { it == 0 }) { finishMatch(3); return }
        turn = if (turn == 1) 2 else 1
    }

    fun playUltimate(bi: Int, ci: Int) {
        if (winner != 0) return
        if (activeSub != -1 && bi != activeSub) { store.playError(); return }
        if (ultMacro[bi] != 0 || ultBoards[bi][ci] != 0) { store.playError(); return }
        val nextBoards = ultBoards.mapIndexed { i, arr ->
            if (i == bi) arr.copyOf().also { it[ci] = turn } else arr
        }
        val nextMacro = ultMacro.copyOf()
        val subW = b6bTttWinner(nextBoards[bi])
        if (subW != 0) {
            nextMacro[bi] = subW
            store.playGood()
        } else if (nextBoards[bi].none { it == 0 }) {
            nextMacro[bi] = 3
            store.playClack()
        } else {
            store.playWoodPieceThud()
        }
        ultBoards = nextBoards
        ultMacro = nextMacro
        hintCell = null
        val macroW = b6bTttWinner(IntArray(9) { if (nextMacro[it] == 3) 0 else nextMacro[it] })
        if (macroW != 0) { finishMatch(macroW); return }
        val anyOpen = (0..8).any { nextMacro[it] == 0 && nextBoards[it].any { c -> c == 0 } }
        if (!anyOpen) { finishMatch(3); return }
        activeSub = if (nextMacro[ci] == 0 && nextBoards[ci].any { it == 0 }) ci else -1
        turn = if (turn == 1) 2 else 1
    }

    // Visible AI Turn
    LaunchedEffect(matchKey, turn, winner) {
        if (vsBot && turn == 2 && winner == 0) {
            delay(360)
            val rnd = Random(activeLevel * 101 + roundIdx * 17 + classicBoard.count { it != 0 } + ultBoards.sumOf { a -> a.count { it != 0 } })
            if (!ultimateMode) {
                val mv = b6bTttBestMove(classicBoard, forPlayer = 2, tier = tier, rnd = rnd)
                if (mv >= 0) playClassic(mv)
            } else {
                val mv = b6bUltBestMove(ultBoards, ultMacro, activeSub, player = 2, tier = tier, rnd = rnd)
                if (mv != null) playUltimate(mv.first, mv.second)
            }
        }
    }

    val xColor = Color(0xFF38BDF8)
    val oColor = Color(0xFFF43F5E)

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        B5ModePills(listOf("Classic 3×3", "Ultimate 9×9"), if (ultimateMode) 1 else 0) {
            store.playTap(); ultimateMode = (it == 1)
        }
        B5ModePills(listOf("vs AI (${diff.tier.label})", "2P Pass & Play"), if (vsBot) 0 else 1) {
            store.playTap(); vsBot = (it == 0)
        }
        B5TurnPill(
            text = when {
                winner == 1 -> "X Wins!"
                winner == 2 -> if (vsBot) "AI (O) Wins" else "O Wins!"
                winner == 3 -> "Draw!"
                turn == 1 -> if (ultimateMode && activeSub >= 0) "Your Turn (X) • Play Highlighted Box" else "Your Turn (X)"
                vsBot -> "AI (${diff.tier.label}) is thinking…"
                else -> "Player 2 Turn (O)"
            },
            accent = if (turn == 1) xColor else oColor
        )

        Surface(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF141B29),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            if (!ultimateMode) {
                Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (r in 0..2) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            for (c in 0..2) {
                                val i = r * 3 + c
                                val v = classicBoard[i]
                                val isHint = hintCell == (0 to i)
                                Surface(
                                    onClick = { if (!vsBot || turn == 1) playClassic(i) },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isHint) VaultPalette.Emerald.copy(alpha = 0.22f) else Color(0xFF1E293B),
                                    border = BorderStroke(if (isHint) 2.2.dp else 1.2.dp, if (isHint) VaultPalette.Emerald else Color.White.copy(alpha = 0.14f)),
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (v == 1) Text("✕", fontSize = 48.sp, fontWeight = FontWeight.Black, color = xColor)
                                        else if (v == 2) Text("◯", fontSize = 44.sp, fontWeight = FontWeight.Black, color = oColor)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Ultimate 9x9: 3x3 macro grid of 3x3 mini-boards
                Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (mr in 0..2) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (mc in 0..2) {
                                val bi = mr * 3 + mc
                                val mState = ultMacro[bi]
                                val isActive = winner == 0 && mState == 0 && (activeSub == -1 || activeSub == bi)
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = when (mState) {
                                        1 -> xColor.copy(alpha = 0.18f)
                                        2 -> oColor.copy(alpha = 0.18f)
                                        else -> Color(0xFF1B2436)
                                    },
                                    border = BorderStroke(
                                        if (isActive) 2.dp else 1.dp,
                                        if (isActive) VaultPalette.Gold else Color.White.copy(alpha = 0.14f)
                                    ),
                                    modifier = Modifier.weight(1f).fillMaxHeight()
                                ) {
                                    if (mState == 1 || mState == 2) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                if (mState == 1) "✕" else "◯",
                                                fontSize = 44.sp,
                                                fontWeight = FontWeight.Black,
                                                color = if (mState == 1) xColor else oColor
                                            )
                                        }
                                    } else {
                                        Column(Modifier.fillMaxSize().padding(3.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            for (sr in 0..2) {
                                                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    for (sc in 0..2) {
                                                        val ci = sr * 3 + sc
                                                        val v = ultBoards[bi][ci]
                                                        val isHint = hintCell == (bi to ci)
                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .fillMaxHeight()
                                                                .clip(RoundedCornerShape(4.dp))
                                                                .background(if (isHint) VaultPalette.Emerald.copy(alpha = 0.35f) else Color(0xFF0F172A))
                                                                .clickable(enabled = isActive && (!vsBot || turn == 1) && v == 0) {
                                                                    playUltimate(bi, ci)
                                                                },
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            if (v == 1) Text("✕", fontSize = 14.sp, fontWeight = FontWeight.Black, color = xColor)
                                                            else if (v == 2) Text("◯", fontSize = 13.sp, fontWeight = FontWeight.Black, color = oColor)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("Hint ($hintsLeft)", Icons.Rounded.Lightbulb, Modifier.weight(1f), enabled = hintsLeft > 0 && winner == 0 && (!vsBot || turn == 1)) {
                val rnd = Random(activeLevel * 7 + roundIdx)
                val h = if (!ultimateMode) {
                    val mv = b6bTttBestMove(classicBoard, forPlayer = turn, tier = 2, rnd = rnd)
                    if (mv >= 0) 0 to mv else null
                } else {
                    b6bUltBestMove(ultBoards, ultMacro, activeSub, player = turn, tier = 2, rnd = rnd)
                }
                if (h != null) { hintCell = h; hintsLeft--; store.playTap() }
            }
            B5PrimaryButton("New Match", Icons.Rounded.Refresh, Modifier.weight(1.1f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}

// =====================================================================================
// #24 NONOGRAM (PICROSS) — PIXEL-ART PUZZLES (5x5 -> 8x8 -> 10x10), 3 LIVES & HINT
// =====================================================================================

private data class B6BNonogramPuzzle(val title: String, val rows: List<String>)

private val B6B_NONOGRAM_PUZZLES = listOf(
    // 5x5 Easy (Lv 1-3)
    B6BNonogramPuzzle("Heart", listOf(".#.#.", "#####", "#####", ".###.", "..#..")),
    B6BNonogramPuzzle("Crown", listOf("#.#.#", "#####", "#####", ".###.", "#####")),
    B6BNonogramPuzzle("Sailboat", listOf("..#..", "..##.", "..###", "#####", ".###.")),
    B6BNonogramPuzzle("Smile", listOf(".#.#.", ".#.#.", ".....", "#...#", ".###.")),
    // 8x8 Medium (Lv 4-7)
    B6BNonogramPuzzle("Rocket", listOf("...##...", "..####..", "..####..", ".##..##.", ".######.", ".######.", "##.##.##", "#..##..#")),
    B6BNonogramPuzzle("Trophy", listOf(".######.", "########", "#.####.#", "..####..", "...##...", "...##...", "..####..", ".######.")),
    B6BNonogramPuzzle("Anchor", listOf("...##...", "..#..#..", "...##...", ".######.", "...##...", "#..##..#", ".#.##.#.", "..####..")),
    // 10x10 Hard/Master (Lv 8+)
    B6BNonogramPuzzle("Diamond", listOf("....##....", "...####...", "..##..##..", ".##.##.##.", "##.####.##", "##.####.##", ".##.##.##.", "..##..##..", "...####...", "....##....")),
    B6BNonogramPuzzle("Castle", listOf("##..##..##", "##..##..##", "##########", "##########", ".########.", ".###..###.", ".###..###.", ".###..###.", "##########", "##########"))
)

internal fun b6bNonogramRuns(bits: List<Boolean>): List<Int> {
    val out = ArrayList<Int>()
    var run = 0
    for (b in bits) {
        if (b) run++ else if (run > 0) { out += run; run = 0 }
    }
    if (run > 0) out += run
    return if (out.isEmpty()) listOf(0) else out
}

@Composable
fun NonogramPicrossGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 24) }
    val puzzle = remember(activeLevel) { B6B_NONOGRAM_PUZZLES[(activeLevel - 1) % B6B_NONOGRAM_PUZZLES.size] }
    val n = puzzle.rows.size
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    val solution = remember(puzzle) {
        List(n) { r -> List(n) { c -> puzzle.rows[r][c] == '#' } }
    }
    val rowClues = remember(solution) { List(n) { r -> b6bNonogramRuns(solution[r]) } }
    val colClues = remember(solution) { List(n) { c -> b6bNonogramRuns(List(n) { r -> solution[r][c] }) } }
    val totalFilledTarget = remember(solution) { solution.sumOf { row -> row.count { it } } }

    // 0 = empty, 1 = filled, 2 = crossed (X)
    var board by remember(matchKey) { mutableStateOf(IntArray(n * n)) }
    var fillMode by remember(matchKey) { mutableStateOf(true) }
    var lives by remember(matchKey) { mutableStateOf(3) }
    var hintsLeft by remember(matchKey) { mutableStateOf(3) }
    var finished by remember(matchKey) { mutableStateOf(false) }

    val filledNow = board.count { it == 1 }

    fun tapCell(r: Int, c: Int) {
        if (finished) return
        val idx = r * n + c
        val cur = board[idx]
        if (fillMode) {
            if (cur == 1) return
            if (solution[r][c]) {
                val next = board.copyOf().also { it[idx] = 1 }
                board = next
                store.playWoodPieceThud()
                if (next.count { it == 1 } >= totalFilledTarget && !finished) {
                    finished = true
                    store.recordVaultWin(state.activeVaultGame, 280 + n * 25 + lives * 40, "Revealed \"${puzzle.title}\" (${n}×$n)!")
                }
            } else {
                // Mistake: mark X and lose 1 life
                board = board.copyOf().also { it[idx] = 2 }
                lives--
                store.playError()
                if (lives <= 0 && !finished) {
                    finished = true
                    store.recordVaultLoss(state.activeVaultGame, "Out of Hearts", "Try using ✕ mode to mark empty cells first.")
                }
            }
        } else {
            if (cur == 1) return
            board = board.copyOf().also { it[idx] = if (cur == 2) 0 else 2 }
            store.playTap()
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Grid" to "${n}×$n",
            "Hearts" to "♥".repeat(lives.coerceAtLeast(0)) + "♡".repeat((3 - lives).coerceAtLeast(0)),
            "Filled" to "$filledNow/$totalFilledTarget"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Picross",
            right = "${(filledNow * 100) / totalFilledTarget.coerceAtLeast(1)}% Revealed",
            progress = filledNow.toFloat() / totalFilledTarget.coerceAtLeast(1)
        )

        // Cream Paper Nonogram Card
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFFFAF6EE),
            shadowElevation = 14.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            BoxWithConstraints(Modifier.fillMaxSize().padding(8.dp), contentAlignment = Alignment.Center) {
                val clueW = if (n <= 5) 46.dp else 56.dp
                val clueH = if (n <= 5) 46.dp else 56.dp
                val cellDp = minOf((maxWidth - clueW) / n, (maxHeight - clueH) / n).coerceIn(22.dp, 46.dp)

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    // Column clues header
                    Row(verticalAlignment = Alignment.Bottom) {
                        Spacer(Modifier.size(clueW, clueH))
                        for (c in 0 until n) {
                            val colDone = (0 until n).all { r -> !solution[r][c] || board[r * n + c] == 1 }
                            Column(
                                modifier = Modifier.size(cellDp, clueH).padding(bottom = 3.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom
                            ) {
                                colClues[c].forEach { num ->
                                    Text(
                                        "$num",
                                        fontSize = if (n <= 5) 11.sp else 9.5.sp,
                                        fontWeight = FontWeight.Black,
                                        color = if (colDone) Color(0xFF94A3B8) else Color(0xFF0F172A),
                                        lineHeight = 11.sp,
                                        maxLines = 1, softWrap = false
                                    )
                                }
                            }
                        }
                    }
                    // Grid rows with left row clues
                    for (r in 0 until n) {
                        val rowDone = (0 until n).all { c -> !solution[r][c] || board[r * n + c] == 1 }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                modifier = Modifier.size(clueW, cellDp).padding(end = 5.dp),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    rowClues[r].joinToString(" "),
                                    fontSize = if (n <= 5) 11.sp else 9.5.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (rowDone) Color(0xFF94A3B8) else Color(0xFF0F172A),
                                    maxLines = 1, softWrap = false
                                )
                            }
                            for (c in 0 until n) {
                                val v = board[r * n + c]
                                Box(
                                    modifier = Modifier
                                        .size(cellDp)
                                        .padding(1.dp)
                                        .clip(RoundedCornerShape(if (n <= 5) 6.dp else 4.dp))
                                        .background(
                                            when (v) {
                                                1 -> Color(0xFF1E3A8A)
                                                2 -> Color(0xFFE2E8F0)
                                                else -> Color.White
                                            }
                                        )
                                        .border(
                                            0.8.dp,
                                            Color(0xFFCBD5E1),
                                            RoundedCornerShape(if (n <= 5) 6.dp else 4.dp)
                                        )
                                        .clickable(enabled = !finished) { tapCell(r, c) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (v == 2) {
                                        Text("✕", fontSize = if (n <= 5) 15.sp else 11.sp, fontWeight = FontWeight.Black, color = Color(0xFFEF4444))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        B5ModePills(listOf("■ Fill Block", "✕ Mark Empty"), if (fillMode) 0 else 1) {
            store.playTap(); fillMode = (it == 0)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("Hint ($hintsLeft)", Icons.Rounded.Lightbulb, Modifier.weight(1f), enabled = hintsLeft > 0 && !finished) {
                val missing = (0 until n * n).firstOrNull { i -> solution[i / n][i % n] && board[i] != 1 }
                if (missing != null) {
                    val prevFill = fillMode
                    fillMode = true
                    tapCell(missing / n, missing % n)
                    fillMode = prevFill
                    hintsLeft--
                }
            }
            B5PrimaryButton("Reset", Icons.Rounded.Refresh, Modifier.weight(1f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}

// =====================================================================================
// #5 CROWN QUEENS — LINKEDIN QUEENS STYLE, COLORED REGIONS, AUTO-X & HINT
// =====================================================================================

internal data class B6BQueensPuzzle(val n: Int, val regions: List<IntArray>, val solutionCols: IntArray)

private val B6B_QUEEN_PALETTE = listOf(
    Color(0xFFFCA5A5), Color(0xFF93C5FD), Color(0xFF86EFAC), Color(0xFFFDE047),
    Color(0xFFD8B4FE), Color(0xFFFDBA74), Color(0xFF67E8F9), Color(0xFFF9A8D4)
)

/** Generates a valid non-adjacent N-Queens solution + contiguous colored regions (BFS flood from queens). */
internal fun b6bGenerateQueensPuzzle(n: Int, seed: Int): B6BQueensPuzzle {
    val rnd = Random(seed * 89 + n * 17)
    val cols = IntArray(n) { -1 }

    fun solve(row: Int): Boolean {
        if (row == n) return true
        val order = (0 until n).shuffled(rnd)
        for (c in order) {
            var ok = true
            for (pr in 0 until row) {
                val pc = cols[pr]
                if (pc == c || (abs(pr - row) <= 1 && abs(pc - c) <= 1)) {
                    ok = false; break
                }
            }
            if (ok) {
                cols[row] = c
                if (solve(row + 1)) return true
                cols[row] = -1
            }
        }
        return false
    }
    solve(0)

    // Grow contiguous colored regions from each queen via randomized multi-source BFS
    val reg = List(n) { IntArray(n) { -1 } }
    val frontier = ArrayList<Triple<Int, Int, Int>>()
    for (r in 0 until n) {
        reg[r][cols[r]] = r
        frontier += Triple(r, cols[r], r)
    }
    val dirs = arrayOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
    while (frontier.isNotEmpty()) {
        val pickIdx = rnd.nextInt(frontier.size)
        val (r, c, id) = frontier[pickIdx]
        val openNeighbors = dirs.map { (dr, dc) -> (r + dr) to (c + dc) }
            .filter { (nr, nc) -> nr in 0 until n && nc in 0 until n && reg[nr][nc] == -1 }
        if (openNeighbors.isEmpty()) {
            frontier.removeAt(pickIdx)
        } else {
            val (nr, nc) = openNeighbors[rnd.nextInt(openNeighbors.size)]
            reg[nr][nc] = id
            frontier += Triple(nr, nc, id)
        }
    }
    return B6BQueensPuzzle(n, reg, cols)
}

@Composable
fun CrownQueensGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 5) }
    val n = when {
        activeLevel <= 2 -> 5
        activeLevel <= 5 -> 6
        activeLevel <= 8 -> 7
        else -> 8
    }
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    val puzzle = remember(matchKey) { b6bGenerateQueensPuzzle(n, activeLevel * 53 + roundIdx * 31 + 5) }
    // 0 = empty, 1 = X, 2 = Crown
    var board by remember(matchKey) { mutableStateOf(IntArray(n * n)) }
    var history by remember(matchKey) { mutableStateOf<List<IntArray>>(emptyList()) }
    var autoX by remember(matchKey) { mutableStateOf(true) }
    var hintsLeft by remember(matchKey) { mutableStateOf(3) }
    var won by remember(matchKey) { mutableStateOf(false) }

    val crowns = (0 until n * n).filter { board[it] == 2 }
    val conflicts = remember(board) {
        val bad = HashSet<Int>()
        for (i in crowns.indices) {
            val a = crowns[i]
            val ar = a / n; val ac = a % n; val areg = puzzle.regions[ar][ac]
            for (j in i + 1 until crowns.size) {
                val b = crowns[j]
                val br = b / n; val bc = b % n; val breg = puzzle.regions[br][bc]
                if (ar == br || ac == bc || areg == breg || (abs(ar - br) <= 1 && abs(ac - bc) <= 1)) {
                    bad += a; bad += b
                }
            }
        }
        bad
    }

    fun applyBoard(next: IntArray) {
        history = (history + listOf(board)).takeLast(30)
        board = next
        val placed = (0 until n * n).filter { next[it] == 2 }
        if (placed.size == n) {
            var ok = true
            for (i in placed.indices) for (j in i + 1 until placed.size) {
                val ar = placed[i] / n; val ac = placed[i] % n
                val br = placed[j] / n; val bc = placed[j] % n
                if (ar == br || ac == bc || puzzle.regions[ar][ac] == puzzle.regions[br][bc] || (abs(ar - br) <= 1 && abs(ac - bc) <= 1)) {
                    ok = false
                }
            }
            if (ok && !won) {
                won = true
                store.recordVaultWin(state.activeVaultGame, 260 + n * 35, "All $n Crowns placed with zero conflicts!")
            }
        }
    }

    fun tapCell(r: Int, c: Int) {
        if (won) return
        val idx = r * n + c
        val next = board.copyOf()
        when (next[idx]) {
            0 -> { next[idx] = 1; store.playTap() }
            1 -> {
                next[idx] = 2
                if (autoX) {
                    val regId = puzzle.regions[r][c]
                    for (rr in 0 until n) for (cc in 0 until n) {
                        val oi = rr * n + cc
                        if (oi != idx && next[oi] == 0) {
                            if (rr == r || cc == c || puzzle.regions[rr][cc] == regId || (abs(rr - r) <= 1 && abs(cc - c) <= 1)) {
                                next[oi] = 1
                            }
                        }
                    }
                }
                store.playWoodPieceThud()
            }
            else -> { next[idx] = 0; store.playTap() }
        }
        applyBoard(next)
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Board" to "${n}×$n",
            "Crowns" to "${crowns.size}/$n",
            "Conflicts" to "${conflicts.size}"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Queens",
            right = "Tap: ✕ → ♛ (No Touching)",
            progress = crowns.size.toFloat() / n
        )

        Surface(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0F172A),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            Column(Modifier.fillMaxSize().padding(8.dp)) {
                for (r in 0 until n) {
                    Row(Modifier.fillMaxWidth().weight(1f)) {
                        for (c in 0 until n) {
                            val idx = r * n + c
                            val regId = puzzle.regions[r][c]
                            val v = board[idx]
                            val isBad = idx in conflicts
                            val baseCol = B6B_QUEEN_PALETTE[regId % B6B_QUEEN_PALETTE.size]
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .padding(1.5.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (isBad) Color(0xFFEF4444) else baseCol)
                                    .border(
                                        if (isBad) 2.dp else 1.dp,
                                        if (isBad) Color.White else Color(0xFF0F172A).copy(alpha = 0.35f),
                                        RoundedCornerShape(7.dp)
                                    )
                                    .clickable(enabled = !won) { tapCell(r, c) },
                                contentAlignment = Alignment.Center
                            ) {
                                when (v) {
                                    1 -> Text("✕", fontSize = 14.sp, fontWeight = FontWeight.Black, color = Color(0xFF0F172A).copy(alpha = 0.45f))
                                    2 -> Text("♛", fontSize = if (n <= 6) 28.sp else 22.sp, fontWeight = FontWeight.Black, color = if (isBad) Color.White else Color(0xFF0F172A))
                                }
                            }
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            B5ToolButton("Auto-✕", Icons.Rounded.AutoFixHigh, Modifier.weight(1f), active = autoX) {
                store.playTap(); autoX = !autoX
            }
            B5ToolButton("Undo", Icons.AutoMirrored.Rounded.Undo, Modifier.weight(0.9f), enabled = history.isNotEmpty() && !won) {
                board = history.last()
                history = history.dropLast(1)
                store.playTap()
            }
            B5ToolButton("Hint ($hintsLeft)", Icons.Rounded.Lightbulb, Modifier.weight(1f), enabled = hintsLeft > 0 && !won) {
                val targetRow = (0 until n).firstOrNull { r -> board[r * n + puzzle.solutionCols[r]] != 2 }
                if (targetRow != null) {
                    val tc = puzzle.solutionCols[targetRow]
                    val next = board.copyOf()
                    // Clear any wrong crown in same row/col/region
                    val regId = puzzle.regions[targetRow][tc]
                    for (i in 0 until n * n) {
                        if (next[i] == 2 && (i / n == targetRow || i % n == tc || puzzle.regions[i / n][i % n] == regId)) next[i] = 0
                    }
                    next[targetRow * n + tc] = 2
                    applyBoard(next)
                    hintsLeft--
                    store.playGood()
                }
            }
            B5PrimaryButton("New", Icons.Rounded.Refresh, Modifier.weight(0.85f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}

// =====================================================================================
// #20 NAVAL FLEET GRID — 8x8 SONAR RADAR, HUNT/TARGET AI, FLEET TRACKER & SONAR HINT
// =====================================================================================

private data class B6BShip(val name: String, val size: Int, val cells: List<Int>)

private fun b6bPlaceFleet(seed: Int): List<B6BShip> {
    val rnd = Random(seed)
    val specs = listOf("Carrier" to 4, "Cruiser" to 3, "Destroyer" to 3, "Submarine" to 2, "Patrol" to 2)
    val used = HashSet<Int>()
    val ships = ArrayList<B6BShip>()
    for ((name, sz) in specs) {
        var placed = false
        for (attempt in 0 until 200) {
            val horiz = rnd.nextBoolean()
            val r = rnd.nextInt(if (horiz) 8 else 9 - sz)
            val c = rnd.nextInt(if (horiz) 9 - sz else 8)
            val cells = List(sz) { k -> if (horiz) r * 8 + (c + k) else (r + k) * 8 + c }
            if (cells.none { it in used }) {
                used.addAll(cells)
                ships += B6BShip(name, sz, cells)
                placed = true
                break
            }
        }
        if (!placed) break
    }
    return ships
}

@Composable
fun NavalGridGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 20) }
    val tier = b5TierIndex(activeLevel)
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx"

    var playerFleet by remember(matchKey) { mutableStateOf(b6bPlaceFleet(activeLevel * 37 + roundIdx * 11 + 201)) }
    val enemyFleet = remember(matchKey) { b6bPlaceFleet(activeLevel * 71 + roundIdx * 19 + 509) }
    val enemyShipCells = remember(enemyFleet) { enemyFleet.flatMap { it.cells }.toSet() }
    val playerShipCells = remember(playerFleet) { playerFleet.flatMap { it.cells }.toSet() }

    var playerShots by remember(matchKey) { mutableStateOf<Set<Int>>(emptySet()) }
    var enemyShots by remember(matchKey) { mutableStateOf<Set<Int>>(emptySet()) }
    var aiTurn by remember(matchKey) { mutableStateOf(false) }
    var sonarPing by remember(matchKey) { mutableStateOf<Int?>(null) }
    var pingsLeft by remember(matchKey) { mutableStateOf(3) }
    var finished by remember(matchKey) { mutableStateOf(false) }

    val enemySunkCount = enemyFleet.count { s -> s.cells.all { it in playerShots } }
    val playerSunkCount = playerFleet.count { s -> s.cells.all { it in enemyShots } }
    val enemyHits = playerShots.count { it in enemyShipCells }

    fun fireAt(cell: Int) {
        if (finished || aiTurn || cell in playerShots) return
        val nextShots = playerShots + cell
        playerShots = nextShots
        sonarPing = null
        val isHit = cell in enemyShipCells
        if (isHit) store.playGood() else store.playClack()
        if (enemyShipCells.all { it in nextShots }) {
            finished = true
            val accuracy = ((enemyShipCells.size * 100) / nextShots.size.coerceAtLeast(1))
            store.recordVaultWin(state.activeVaultGame, 320 + accuracy * 3, "Enemy fleet sunk! $accuracy% shot accuracy.")
            return
        }
        aiTurn = true
    }

    // Hunt + Target Naval AI
    LaunchedEffect(matchKey, aiTurn, finished) {
        if (aiTurn && !finished) {
            delay(360)
            val rnd = Random(activeLevel * 43 + enemyShots.size * 17)
            val available = (0 until 64).filter { it !in enemyShots }
            // Target mode: neighbors of unsunk player hits
            val unsunkHits = playerFleet.filter { s -> s.cells.any { it in enemyShots } && !s.cells.all { it in enemyShots } }
                .flatMap { s -> s.cells.filter { it in enemyShots } }
            val targets = if (tier >= 1 && unsunkHits.isNotEmpty()) {
                unsunkHits.flatMap { h ->
                    val r = h / 8; val c = h % 8
                    listOf((r - 1) to c, (r + 1) to c, r to (c - 1), r to (c + 1))
                        .filter { (nr, nc) -> nr in 0..7 && nc in 0..7 }
                        .map { (nr, nc) -> nr * 8 + nc }
                }.filter { it !in enemyShots }.distinct()
            } else emptyList()

            val pick = when {
                targets.isNotEmpty() -> targets[rnd.nextInt(targets.size)]
                tier >= 2 -> {
                    val parity = available.filter { ((it / 8) + (it % 8)) % 2 == 0 }
                    if (parity.isNotEmpty()) parity[rnd.nextInt(parity.size)] else available[rnd.nextInt(available.size)]
                }
                else -> available[rnd.nextInt(available.size)]
            }
            val nextEnemy = enemyShots + pick
            enemyShots = nextEnemy
            if (pick in playerShipCells) store.playError() else store.playTap()
            if (playerShipCells.all { it in nextEnemy }) {
                finished = true
                store.recordVaultLoss(state.activeVaultGame, "Fleet Lost", "Enemy sank all 5 of your ships. Regroup!")
            }
            aiTurn = false
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        VaultStatBar(listOf(
            "Enemy Sunk" to "$enemySunkCount/5",
            "Your Fleet" to "${5 - playerSunkCount}/5",
            "Shots" to "${playerShots.size}"
        ))
        B5TierProgress(
            left = "Lv.$activeLevel • ${diff.tier.label} Naval Radar",
            right = "$enemyHits/${enemyShipCells.size} Hits",
            progress = enemyHits.toFloat() / enemyShipCells.size.coerceAtLeast(1)
        )
        B5TurnPill(
            text = if (aiTurn) "Enemy Salvo Incoming…" else "Tap Enemy Radar to Fire!",
            accent = if (aiTurn) VaultPalette.Coral else VaultPalette.Sky
        )

        // 8x8 Enemy Sonar Radar Grid
        Surface(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF071A2E),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            Column(Modifier.fillMaxSize().padding(7.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                for (r in 0 until 8) {
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        for (c in 0 until 8) {
                            val idx = r * 8 + c
                            val shot = idx in playerShots
                            val isShip = idx in enemyShipCells
                            val isSunk = shot && isShip && enemyFleet.any { s -> idx in s.cells && s.cells.all { it in playerShots } }
                            val isPing = sonarPing == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        when {
                                            isSunk -> Color(0xFF991B1B)
                                            shot && isShip -> Color(0xFFDC2626)
                                            shot -> Color(0xFF1E3A5F)
                                            isPing -> VaultPalette.Emerald.copy(alpha = 0.35f)
                                            else -> Color(0xFF0C2B4B)
                                        }
                                    )
                                    .border(
                                        if (isPing) 1.8.dp else 0.8.dp,
                                        if (isPing) VaultPalette.Emerald else Color(0xFF38BDF8).copy(alpha = 0.28f),
                                        RoundedCornerShape(6.dp)
                                    )
                                    .clickable(enabled = !finished && !aiTurn && !shot) { fireAt(idx) },
                                contentAlignment = Alignment.Center
                            ) {
                                when {
                                    shot && isShip -> Icon(Icons.Rounded.LocalFireDepartment, null, tint = Color(0xFFFDE047), modifier = Modifier.size(18.dp))
                                    shot -> Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF94A3B8)))
                                    isPing -> Icon(Icons.Rounded.GpsFixed, null, tint = VaultPalette.Emerald, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Compact Player Fleet Health Strip
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF0E1B2A),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                playerFleet.forEach { ship ->
                    val sunk = ship.cells.all { it in enemyShots }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            ship.cells.forEach { cell ->
                                val hit = cell in enemyShots
                                Box(
                                    Modifier.size(9.dp).clip(RoundedCornerShape(2.dp))
                                        .background(if (hit) Color(0xFFEF4444) else Color(0xFF38BDF8))
                                )
                            }
                        }
                        Text(
                            ship.name.take(4),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (sunk) Color(0xFFEF4444) else Color(0xFF94A3B8),
                            maxLines = 1, softWrap = false
                        )
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("Sonar ($pingsLeft)", Icons.Rounded.Radar, Modifier.weight(1f), enabled = pingsLeft > 0 && !finished && !aiTurn) {
                val target = enemyShipCells.firstOrNull { it !in playerShots }
                if (target != null) {
                    sonarPing = target
                    pingsLeft--
                    store.playTap()
                }
            }
            B5ToolButton("Shuffle", Icons.Rounded.Shuffle, Modifier.weight(0.95f), enabled = playerShots.isEmpty() && !finished) {
                playerFleet = b6bPlaceFleet(activeLevel * 91 + roundIdx * 23 + Random.nextInt(999))
                store.playTap()
            }
            B5PrimaryButton("New", Icons.Rounded.Refresh, Modifier.weight(0.9f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}

// =====================================================================================
// #21 BACKGAMMON CLASSIC — WALNUT BOARD, FULL LEGAL MOVES, AI/2P & BOTTOM-CENTER 3D DICE
// =====================================================================================

internal data class B6BBgState(
    val points: IntArray,   // 0..23: >0 = White (Player 1, moves 0 -> 23 -> bear off 24), <0 = Red (AI/P2, moves 23 -> 0 -> bear off -1)
    val whiteBar: Int = 0,
    val redBar: Int = 0,
    val whiteOff: Int = 0,
    val redOff: Int = 0
)

private fun b6bBgInitial(): B6BBgState {
    val p = IntArray(24)
    // Standard Backgammon setup
    p[0] = 2; p[11] = 5; p[16] = 3; p[18] = 5   // White (15 checkers, heading to 18..23 home)
    p[23] = -2; p[12] = -5; p[7] = -3; p[5] = -5 // Red (15 checkers, heading to 0..5 home)
    return B6BBgState(p)
}

private fun b6bBgCanBearOff(s: B6BBgState, isWhite: Boolean): Boolean {
    return if (isWhite) {
        s.whiteBar == 0 && (0..17).all { s.points[it] <= 0 }
    } else {
        s.redBar == 0 && (6..23).all { s.points[it] >= 0 }
    }
}

/** Returns legal destination indices (0..23, or 24 for white bear-off, -1 for red bear-off) for a given source (-2 = bar) and die value. */
internal fun b6bBgLegalTargets(s: B6BBgState, from: Int, die: Int, isWhite: Boolean): List<Int> {
    if (isWhite) {
        if (s.whiteBar > 0 && from != -2) return emptyList()
        if (from == -2) {
            if (s.whiteBar <= 0) return emptyList()
            val dst = die - 1
            return if (s.points[dst] >= -1) listOf(dst) else emptyList()
        }
        if (from !in 0..23 || s.points[from] <= 0) return emptyList()
        val dst = from + die
        if (dst in 0..23) return if (s.points[dst] >= -1) listOf(dst) else emptyList()
        if (!b6bBgCanBearOff(s, true)) return emptyList()
        val furthest = (18..23).firstOrNull { s.points[it] > 0 } ?: 23
        return if (dst == 24 || from == furthest) listOf(24) else emptyList()
    } else {
        if (s.redBar > 0 && from != -2) return emptyList()
        if (from == -2) {
            if (s.redBar <= 0) return emptyList()
            val dst = 24 - die
            return if (s.points[dst] <= 1) listOf(dst) else emptyList()
        }
        if (from !in 0..23 || s.points[from] >= 0) return emptyList()
        val dst = from - die
        if (dst in 0..23) return if (s.points[dst] <= 1) listOf(dst) else emptyList()
        if (!b6bBgCanBearOff(s, false)) return emptyList()
        val furthest = (5 downTo 0).firstOrNull { s.points[it] < 0 } ?: 0
        return if (dst == -1 || from == furthest) listOf(-1) else emptyList()
    }
}

private fun b6bBgApplyMove(s: B6BBgState, from: Int, to: Int, isWhite: Boolean): B6BBgState {
    val p = s.points.copyOf()
    var wb = s.whiteBar; var rb = s.redBar
    var wo = s.whiteOff; var ro = s.redOff
    if (isWhite) {
        if (from == -2) wb-- else p[from]--
        if (to == 24) {
            wo++
        } else {
            if (p[to] == -1) { p[to] = 0; rb++ }
            p[to]++
        }
    } else {
        if (from == -2) rb-- else p[from]++
        if (to == -1) {
            ro++
        } else {
            if (p[to] == 1) { p[to] = 0; wb++ }
            p[to]--
        }
    }
    return B6BBgState(p, wb, rb, wo, ro)
}

private fun b6bBgAllLegalMoves(s: B6BBgState, dice: List<Int>, isWhite: Boolean): List<Triple<Int, Int, Int>> {
    val out = ArrayList<Triple<Int, Int, Int>>() // (from, to, dieIndex)
    val sources = if ((isWhite && s.whiteBar > 0) || (!isWhite && s.redBar > 0)) listOf(-2) else (0..23).toList()
    val seenDice = HashSet<Int>()
    dice.forEachIndexed { dIdx, die ->
        if (seenDice.add(die)) {
            for (src in sources) {
                for (dst in b6bBgLegalTargets(s, src, die, isWhite)) {
                    out += Triple(src, dst, dIdx)
                }
            }
        }
    }
    return out
}

@Composable
fun BackgammonClassicGame(state: TopGamesUiState, store: TopGamesStore) {
    val activeLevel = remember(state.activeVaultGame.id, state.gameSessionKey) {
        store.statsFor(state.activeVaultGame).currentLevel.coerceAtLeast(1)
    }
    val diff = remember(activeLevel) { InfiniteLevelDifficulty.forLevel(activeLevel, gameNumber = 21) }
    val tier = b5TierIndex(activeLevel)
    var vsBot by remember(state.gameSessionKey) { mutableStateOf(true) }
    var roundIdx by remember(state.gameSessionKey, activeLevel) { mutableStateOf(0) }
    val matchKey = "${state.gameSessionKey}-$activeLevel-$roundIdx-$vsBot"

    var bg by remember(matchKey) { mutableStateOf(b6bBgInitial()) }
    var whiteTurn by remember(matchKey) { mutableStateOf(true) }
    var die1 by remember(matchKey) { mutableStateOf(3) }
    var die2 by remember(matchKey) { mutableStateOf(5) }
    var rollId by remember(matchKey) { mutableStateOf(0) }
    var remainingDice by remember(matchKey) { mutableStateOf<List<Int>>(emptyList()) }
    var selectedSrc by remember(matchKey) { mutableStateOf<Int?>(null) }
    var hintMove by remember(matchKey) { mutableStateOf<Pair<Int, Int>?>(null) }
    var hintsLeft by remember(matchKey) { mutableStateOf(5) }
    var finished by remember(matchKey) { mutableStateOf(false) }

    val legalMoves = remember(bg, remainingDice, whiteTurn) {
        if (remainingDice.isEmpty()) emptyList() else b6bBgAllLegalMoves(bg, remainingDice, whiteTurn)
    }

    fun endTurn() {
        remainingDice = emptyList()
        selectedSrc = null
        hintMove = null
        whiteTurn = !whiteTurn
    }

    fun rollDice() {
        if (finished || remainingDice.isNotEmpty()) return
        val rnd = Random(activeLevel * 73 + rollId * 29 + bg.whiteOff * 7 + bg.redOff * 13 + 17)
        val a = rnd.nextInt(1, 7)
        val b = rnd.nextInt(1, 7)
        die1 = a; die2 = b; rollId++
        remainingDice = if (a == b) listOf(a, a, a, a) else listOf(a, b)
        selectedSrc = if (whiteTurn && bg.whiteBar > 0) -2 else if (!whiteTurn && bg.redBar > 0) -2 else null
        hintMove = null
        store.playDiceRattle()
    }

    fun executeMove(src: Int, dst: Int, dIdx: Int) {
        val next = b6bBgApplyMove(bg, src, dst, whiteTurn)
        bg = next
        val nextDice = remainingDice.toMutableList().also { it.removeAt(dIdx) }
        remainingDice = nextDice
        selectedSrc = if (whiteTurn && next.whiteBar > 0) -2 else if (!whiteTurn && next.redBar > 0) -2 else null
        hintMove = null
        store.playWoodPieceThud()
        if (next.whiteOff >= 15 && !finished) {
            finished = true
            store.recordVaultWin(state.activeVaultGame, 380 + activeLevel * 35, "All 15 ivory checkers borne off!")
            return
        }
        if (next.redOff >= 15 && !finished) {
            finished = true
            if (vsBot) store.recordVaultLoss(state.activeVaultGame, "AI Wins", "The ${diff.tier.label} bot bore off all 15 checkers.")
            else store.recordVaultWin(state.activeVaultGame, 340, "Ruby Player wins Backgammon!")
            return
        }
        if (nextDice.isEmpty() || b6bBgAllLegalMoves(next, nextDice, whiteTurn).isEmpty()) {
            endTurn()
        }
    }

    // Auto-skip turn if player rolled and has zero legal moves
    LaunchedEffect(matchKey, remainingDice, whiteTurn, finished) {
        if (!finished && remainingDice.isNotEmpty() && legalMoves.isEmpty()) {
            delay(550)
            store.showToast("No legal moves — turn passes")
            endTurn()
        }
    }

    // Visible AI Turn (rolls & plays each die step-by-step)
    LaunchedEffect(matchKey, whiteTurn, remainingDice, finished) {
        if (vsBot && !whiteTurn && !finished) {
            if (remainingDice.isEmpty()) {
                delay(420)
                rollDice()
            } else {
                val moves = b6bBgAllLegalMoves(bg, remainingDice, isWhite = false)
                if (moves.isNotEmpty()) {
                    delay(420)
                    val scored = moves.maxByOrNull { (src, dst, _) ->
                        var sc = 0
                        if (dst == -1) sc += 90
                        if (src == -2) sc += 70
                        if (dst in 0..23 && bg.points[dst] == 1) sc += if (tier >= 1) 60 else 20 // hit blot
                        if (dst in 0..23 && bg.points[dst] == -1) sc += 45 // make safe point
                        if (tier >= 2 && src in 0..23 && bg.points[src] == -2) sc -= 18 // avoid breaking point
                        sc + (24 - dst)
                    } ?: moves.first()
                    executeMove(scored.first, scored.second, scored.third)
                }
            }
        }
    }

    val targetsForSelected = remember(selectedSrc, legalMoves) {
        val s = selectedSrc ?: return@remember emptyMap<Int, Int>()
        legalMoves.filter { it.first == s }.associate { it.second to it.third }
    }

    Column(
        modifier = Modifier.widthIn(max = 390.dp).fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        B5ModePills(listOf("vs AI (${diff.tier.label})", "2P Pass & Play"), if (vsBot) 0 else 1) {
            store.playTap(); vsBot = (it == 0)
        }
        VaultStatBar(listOf(
            "Ivory Off" to "${bg.whiteOff}/15",
            "Ruby Off" to "${bg.redOff}/15",
            "Bar" to "W:${bg.whiteBar} R:${bg.redBar}"
        ))
        B5TurnPill(
            text = when {
                finished -> "Match Complete"
                !whiteTurn && vsBot -> "AI (${diff.tier.label}) Rolling & Moving…"
                remainingDice.isEmpty() -> "${if (whiteTurn) "Your" else "Ruby"} Turn — Tap Dice to Roll!"
                else -> "${if (whiteTurn) "Ivory" else "Ruby"} Move • Dice: ${remainingDice.joinToString(" • ")}"
            },
            accent = if (whiteTurn) VaultPalette.Gold else VaultPalette.Coral
        )

        // Walnut Backgammon Board (top points 12..23, bottom points 11..0)
        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF2B1810),
            shadowElevation = 15.dp,
            border = BorderStroke(2.2.dp, VaultPalette.Gold.copy(alpha = 0.8f))
        ) {
            Column(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color(0xFF3A2116), Color(0xFF24130C)))
                ).padding(8.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top row: points 12..17 | BAR | 18..23 (White Home)
                @Composable
                fun PointCol(ptIdx: Int, topRow: Boolean, mod: Modifier) {
                    val count = bg.points[ptIdx]
                    val isSel = selectedSrc == ptIdx
                    val targetDieIdx = targetsForSelected[ptIdx]
                    val isHint = hintMove?.first == ptIdx || hintMove?.second == ptIdx
                    val isEven = ptIdx % 2 == 0

                    Box(
                        modifier = mod
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(enabled = !finished && remainingDice.isNotEmpty() && (!vsBot || whiteTurn)) {
                                if (targetDieIdx != null && selectedSrc != null) {
                                    executeMove(selectedSrc!!, ptIdx, targetDieIdx)
                                } else if ((whiteTurn && count > 0) || (!whiteTurn && count < 0)) {
                                    if (legalMoves.any { it.first == ptIdx }) {
                                        selectedSrc = ptIdx
                                        store.playTap()
                                    } else {
                                        store.playError()
                                    }
                                }
                            }
                    ) {
                        Canvas(Modifier.fillMaxSize()) {
                            val tri = Path().apply {
                                if (topRow) {
                                    moveTo(2f, 0f); lineTo(size.width - 2f, 0f); lineTo(size.width / 2f, size.height * 0.88f); close()
                                } else {
                                    moveTo(2f, size.height); lineTo(size.width - 2f, size.height); lineTo(size.width / 2f, size.height * 0.12f); close()
                                }
                            }
                            drawPath(
                                tri,
                                color = when {
                                    targetDieIdx != null -> Color(0xFF10B981).copy(alpha = 0.55f)
                                    isHint -> VaultPalette.Gold.copy(alpha = 0.5f)
                                    isEven -> Color(0xFF8B3A2B)
                                    else -> Color(0xFFD6C3A5)
                                }
                            )
                        }
                        val absC = abs(count)
                        if (absC > 0) {
                            val shown = absC.coerceAtMost(5)
                            Column(
                                modifier = Modifier.fillMaxSize().padding(vertical = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = if (topRow) Arrangement.Top else Arrangement.Bottom
                            ) {
                                repeat(shown) { i ->
                                    val isOuter = (topRow && i == shown - 1) || (!topRow && i == 0)
                                    Box(
                                        modifier = Modifier
                                            .size(19.dp)
                                            .clip(CircleShape)
                                            .background(if (count > 0) Color(0xFFFFF8E7) else Color(0xFFDC2626))
                                            .border(
                                                if (isSel && isOuter) 2.dp else 1.dp,
                                                if (isSel && isOuter) VaultPalette.Gold else Color(0xFF0F172A),
                                                CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (absC > 5 && isOuter) {
                                            Text("$absC", fontSize = 8.sp, fontWeight = FontWeight.Black, color = if (count > 0) Color.Black else Color.White)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Top 12 points (12..23)
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (pt in 12..17) PointCol(pt, topRow = true, Modifier.weight(1f))
                    Box(Modifier.width(10.dp).fillMaxHeight().background(Color(0xFF1A0D08)), contentAlignment = Alignment.Center) {
                        if (bg.whiteBar > 0) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(Color(0xFFFFF8E7)))
                        }
                    }
                    for (pt in 18..23) PointCol(pt, topRow = true, Modifier.weight(1f))
                }

                // Center Bear-Off strip (appears interactive whenever bear-off is a legal target!)
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val canWhiteOff = targetsForSelected[24] != null
                    val canRedOff = targetsForSelected[-1] != null
                    Text("HOME ▲ 18–23", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = VaultPalette.Gold.copy(alpha = 0.7f), maxLines = 1, softWrap = false)
                    if (canWhiteOff || canRedOff) {
                        Surface(
                            onClick = {
                                val dst = if (canWhiteOff) 24 else -1
                                val dIdx = targetsForSelected[dst] ?: return@Surface
                                executeMove(selectedSrc!!, dst, dIdx)
                            },
                            shape = CircleShape,
                            color = VaultPalette.Emerald,
                            modifier = Modifier.height(26.dp)
                        ) {
                            Box(Modifier.padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                                Text("BEAR OFF ✓", fontSize = 10.5.sp, fontWeight = FontWeight.Black, color = Color(0xFF0B0E14), maxLines = 1, softWrap = false)
                            }
                        }
                    } else {
                        Text("▼ 0–5 RUBY HOME", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFCBD5E1).copy(alpha = 0.6f), maxLines = 1, softWrap = false)
                    }
                }

                // Bottom 12 points (11 downTo 0)
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    for (pt in 11 downTo 6) PointCol(pt, topRow = false, Modifier.weight(1f))
                    Box(Modifier.width(10.dp).fillMaxHeight().background(Color(0xFF1A0D08)), contentAlignment = Alignment.Center) {
                        if (bg.redBar > 0) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(Color(0xFFDC2626)))
                        }
                    }
                    for (pt in 5 downTo 0) PointCol(pt, topRow = false, Modifier.weight(1f))
                }
            }
        }

        // Bottom-Center 3D Ivory Dice Pod (user preference: bottom-center thumb zone)
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val canRoll = !finished && remainingDice.isEmpty() && (!vsBot || whiteTurn)
            PhysicsLockedPremiumDie3D(
                targetValue = die1,
                rollTriggerId = rollId,
                onRollRequest = { rollDice() },
                onImpactSound = { store.playWoodPieceThud() },
                enabled = canRoll,
                dieSize = 54.dp
            )
            Spacer(Modifier.width(14.dp))
            PhysicsLockedPremiumDie3D(
                targetValue = die2,
                rollTriggerId = rollId,
                onRollRequest = { rollDice() },
                onImpactSound = { store.playWoodPieceThud() },
                enabled = canRoll,
                dieSize = 54.dp
            )
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            B5ToolButton("Hint ($hintsLeft)", Icons.Rounded.Lightbulb, Modifier.weight(1f), enabled = hintsLeft > 0 && legalMoves.isNotEmpty() && (!vsBot || whiteTurn)) {
                val best = legalMoves.first()
                selectedSrc = best.first
                hintMove = best.first to best.second
                hintsLeft--
                store.playTap()
            }
            B5PrimaryButton("New Match", Icons.Rounded.Refresh, Modifier.weight(1.1f)) {
                store.playTap(); roundIdx++
            }
        }
    }
}
