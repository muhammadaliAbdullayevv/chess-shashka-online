package com.cso.chessshashka.engine

import kotlin.math.abs
import kotlin.random.Random

enum class PlayerColor { W, B;
    fun opposite() = if (this == W) B else W
}

enum class BotDifficulty(val label: String, val elo: Int, val desc: String, val bars: Int) {
    BEGINNER("Beginner", 750, "Casual openings & occasional slips", 1),
    EASY("Easy", 1050, "Friendly club play with basic tactics", 2),
    MEDIUM("Medium", 1400, "Solid positional & multi-move play", 3),
    HARD("Hard", 1750, "Deep search & sharp tactics", 4),
    EXPERT("Expert", 2100, "Maximum engine depth", 5)
}

data class Coord(val r: Int, val c: Int)

data class ShashkaStep(
    val from: String,
    val to: String,
    val isCapture: Boolean,
    val captured: Coord? = null
)

data class ShashkaState(
    val board: Array<Array<Char?>>,
    val turn: PlayerColor = PlayerColor.W,
    val chainSquare: Coord? = null,
    val pendingCaptures: List<Coord> = emptyList(),
    val damkaQuietPlies: Int = 0,
    val historyCounts: Map<String, Int> = emptyMap(),
    val status: String = "active", // active, white_wins, black_wins, draw
    val moves: List<String> = emptyList()
)

object ShashkaEngine {
    private const val FILES = "abcdefgh"
    private val DIRS = listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)

    private fun boardKey(board: Array<Array<Char?>>, turn: PlayerColor): String {
        val sb = StringBuilder(70)
        for (r in 0..7) for (c in 0..7) sb.append(board[r][c] ?: '.')
        sb.append('|').append(turn.name)
        return sb.toString()
    }

    fun coordToSq(c: Coord): String = "${FILES[c.c]}${8 - c.r}"

    fun sqToCoord(sq: String): Coord? {
        if (sq.length != 2) return null
        val col = FILES.indexOf(sq[0])
        val row = 8 - (sq[1] - '0')
        if (col !in 0..7 || row !in 0..7) return null
        return Coord(row, col)
    }

    fun initialState(): ShashkaState {
        val board = Array(8) { arrayOfNulls<Char>(8) }
        for (r in 0..7) {
            for (c in 0..7) {
                if ((r + c) % 2 == 1) {
                    if (r <= 2) board[r][c] = 'b'
                    else if (r >= 5) board[r][c] = 'w'
                }
            }
        }
        return ShashkaState(board = board)
    }

    fun pieceColor(p: Char?): PlayerColor? = when (p) {
        'w', 'W' -> PlayerColor.W
        'b', 'B' -> PlayerColor.B
        else -> null
    }

    fun isDamka(p: Char?): Boolean = p == 'W' || p == 'B'

    private fun promote(p: Char, r: Int): Char = when {
        p == 'w' && r == 0 -> 'W'
        p == 'b' && r == 7 -> 'B'
        else -> p
    }

    private fun cloneBoard(board: Array<Array<Char?>>): Array<Array<Char?>> =
        Array(8) { r -> board[r].clone() }

    private fun rawCaptures(
        board: Array<Array<Char?>>,
        from: Coord,
        piece: Char,
        pending: List<Coord>
    ): List<Triple<Coord, Coord, Char>> {
        val color = pieceColor(piece) ?: return emptyList()
        val out = mutableListOf<Triple<Coord, Coord, Char>>()

        if (!isDamka(piece)) {
            for ((dr, dc) in DIRS) {
                val mr = from.r + dr
                val mc = from.c + dc
                val lr = from.r + dr * 2
                val lc = from.c + dc * 2
                if (lr !in 0..7 || lc !in 0..7) continue
                val mid = board[mr][mc]
                if (mid == null || pieceColor(mid) == color) continue
                if (pending.any { it.r == mr && it.c == mc }) continue
                if (board[lr][lc] != null) continue
                out += Triple(Coord(lr, lc), Coord(mr, mc), promote(piece, lr))
            }
            return out
        }

        for ((dr, dc) in DIRS) {
            var r = from.r + dr
            var c = from.c + dc
            var enemy: Coord? = null
            while (r in 0..7 && c in 0..7) {
                val cell = board[r][c]
                if (cell != null) {
                    if (pieceColor(cell) == color || pending.any { it.r == r && it.c == c }) break
                    enemy = Coord(r, c)
                    break
                }
                r += dr
                c += dc
            }
            if (enemy == null) continue
            var lr = enemy.r + dr
            var lc = enemy.c + dc
            while (lr in 0..7 && lc in 0..7) {
                if (board[lr][lc] != null) break
                out += Triple(Coord(lr, lc), enemy, piece)
                lr += dr
                lc += dc
            }
        }
        return out
    }

    private fun filteredCaptures(
        board: Array<Array<Char?>>,
        from: Coord,
        piece: Char,
        pending: List<Coord>
    ): List<ShashkaStep> {
        val raw = rawCaptures(board, from, piece, pending)
        if (raw.isEmpty()) return emptyList()

        val grouped = raw.groupBy { it.second }
        val result = mutableListOf<ShashkaStep>()
        for ((_, group) in grouped) {
            val evals = group.map { (to, enemy, resPiece) ->
                val nb = cloneBoard(board)
                nb[from.r][from.c] = null
                nb[to.r][to.c] = resPiece
                val np = pending + enemy
                val continues = rawCaptures(nb, to, resPiece, np).isNotEmpty()
                Triple(to, enemy, continues)
            }
            val anyCont = evals.any { it.third }
            for ((to, enemy, cont) in evals) {
                if (!anyCont || cont) {
                    result += ShashkaStep(coordToSq(from), coordToSq(to), true, enemy)
                }
            }
        }
        return result
    }

    fun getLegalSteps(state: ShashkaState): List<ShashkaStep> {
        if (state.status != "active") return emptyList()
        if (state.chainSquare != null) {
            val p = state.board[state.chainSquare.r][state.chainSquare.c] ?: return emptyList()
            if (pieceColor(p) != state.turn) return emptyList()
            return filteredCaptures(state.board, state.chainSquare, p, state.pendingCaptures)
        }

        val captures = mutableListOf<ShashkaStep>()
        for (r in 0..7) {
            for (c in 0..7) {
                val p = state.board[r][c] ?: continue
                if (pieceColor(p) != state.turn) continue
                captures += filteredCaptures(state.board, Coord(r, c), p, emptyList())
            }
        }
        if (captures.isNotEmpty()) return captures

        val quiet = mutableListOf<ShashkaStep>()
        for (r in 0..7) {
            for (c in 0..7) {
                val p = state.board[r][c] ?: continue
                if (pieceColor(p) != state.turn) continue
                if (!isDamka(p)) {
                    val dr = if (state.turn == PlayerColor.W) -1 else 1
                    for (dc in listOf(-1, 1)) {
                        val nr = r + dr
                        val nc = c + dc
                        if (nr in 0..7 && nc in 0..7 && state.board[nr][nc] == null) {
                            quiet += ShashkaStep(coordToSq(Coord(r, c)), coordToSq(Coord(nr, nc)), false)
                        }
                    }
                } else {
                    for ((dr, dc) in DIRS) {
                        var nr = r + dr
                        var nc = c + dc
                        while (nr in 0..7 && nc in 0..7 && state.board[nr][nc] == null) {
                            quiet += ShashkaStep(coordToSq(Coord(r, c)), coordToSq(Coord(nr, nc)), false)
                            nr += dr
                            nc += dc
                        }
                    }
                }
            }
        }
        return quiet
    }

    fun applyStep(state: ShashkaState, fromSq: String, toSq: String): Pair<ShashkaState, Boolean>? {
        val legal = getLegalSteps(state)
        val match = legal.firstOrNull { it.from == fromSq && it.to == toSq } ?: return null
        val from = sqToCoord(fromSq) ?: return null
        val to = sqToCoord(toSq) ?: return null
        val moving = state.board[from.r][from.c] ?: return null

        val nb = cloneBoard(state.board)
        nb[from.r][from.c] = null
        val newPiece = promote(moving, to.r)
        nb[to.r][to.c] = newPiece

        val note = if (match.isCapture) "$fromSq:$toSq" else "$fromSq-$toSq"
        val nextMoves = state.moves + note

        if (match.isCapture && match.captured != null) {
            val np = state.pendingCaptures + match.captured
            if (filteredCaptures(nb, to, newPiece, np).isNotEmpty()) {
                return state.copy(
                    board = nb,
                    chainSquare = to,
                    pendingCaptures = np,
                    moves = nextMoves
                ) to false
            }
            for (p in np) nb[p.r][p.c] = null
        }

        val nextTurn = state.turn.opposite()
        var oppCount = 0
        for (r in 0..7) for (c in 0..7) {
            if (pieceColor(nb[r][c]) == nextTurn) oppCount++
        }
        val wasDamkaQuiet = !match.isCapture && isDamka(moving)
        val nextDamkaQuiet = if (wasDamkaQuiet) state.damkaQuietPlies + 1 else 0
        val key = boardKey(nb, nextTurn)
        val nextCounts = state.historyCounts.toMutableMap()
        val repCount = (nextCounts[key] ?: 0) + 1
        nextCounts[key] = repCount

        val winStatus = if (state.turn == PlayerColor.W) "white_wins" else "black_wins"
        val draft = state.copy(
            board = nb,
            turn = nextTurn,
            chainSquare = null,
            pendingCaptures = emptyList(),
            damkaQuietPlies = nextDamkaQuiet,
            historyCounts = nextCounts,
            moves = nextMoves
        )
        val finalStatus = when {
            oppCount == 0 -> winStatus
            getLegalSteps(draft).isEmpty() -> winStatus
            nextDamkaQuiet >= 30 -> "draw"
            repCount >= 3 -> "draw"
            else -> "active"
        }
        return draft.copy(status = finalStatus) to true
    }

    private fun fullTurns(state: ShashkaState): List<Pair<List<Pair<String, String>>, ShashkaState>> {
        val out = mutableListOf<Pair<List<Pair<String, String>>, ShashkaState>>()
        fun expand(curr: ShashkaState, acc: List<Pair<String, String>>) {
            for (step in getLegalSteps(curr)) {
                val (ns, ended) = applyStep(curr, step.from, step.to) ?: continue
                val nAcc = acc + (step.from to step.to)
                if (ended || ns.status != "active") out += nAcc to ns
                else expand(ns, nAcc)
            }
        }
        expand(state, emptyList())
        return out
    }

    private fun evaluate(state: ShashkaState, perspective: PlayerColor): Int {
        if (state.status == "white_wins") return if (perspective == PlayerColor.W) 100_000 else -100_000
        if (state.status == "black_wins") return if (perspective == PlayerColor.B) 100_000 else -100_000
        var score = 0
        for (r in 0..7) for (c in 0..7) {
            val p = state.board[r][c] ?: continue
            val col = pieceColor(p)!!
            val sign = if (col == perspective) 1 else -1
            val center = (4 - abs(3.5 - c)).toInt() * 4
            score += if (isDamka(p)) sign * (330 + center)
            else sign * (100 + (if (col == PlayerColor.W) 7 - r else r) * 7 + center)
        }
        return score
    }

    private fun alphaBeta(
        state: ShashkaState,
        depth: Int,
        alphaIn: Int,
        betaIn: Int,
        maximizing: Boolean,
        perspective: PlayerColor
    ): Int {
        if (depth == 0 || state.status != "active") return evaluate(state, perspective)
        val turns = fullTurns(state)
        if (turns.isEmpty()) return evaluate(state, perspective)
        var alpha = alphaIn
        var beta = betaIn
        return if (maximizing) {
            var best = Int.MIN_VALUE
            for ((_, ns) in turns) {
                best = maxOf(best, alphaBeta(ns, depth - 1, alpha, beta, false, perspective))
                alpha = maxOf(alpha, best)
                if (beta <= alpha) break
            }
            best
        } else {
            var best = Int.MAX_VALUE
            for ((_, ns) in turns) {
                best = minOf(best, alphaBeta(ns, depth - 1, alpha, beta, true, perspective))
                beta = minOf(beta, best)
                if (beta <= alpha) break
            }
            best
        }
    }

    fun evaluateWhite(state: ShashkaState): Int = evaluate(state, PlayerColor.W)

    fun chooseBotTurn(state: ShashkaState, difficulty: BotDifficulty): List<Pair<String, String>>? {
        val turns = fullTurns(state)
        if (turns.isEmpty()) return null
        if (difficulty == BotDifficulty.BEGINNER && Random.nextFloat() < 0.6f) {
            return turns.random().first
        }
        if (difficulty == BotDifficulty.EASY && Random.nextFloat() < 0.3f) {
            return turns.random().first
        }
        val depth = when (difficulty) {
            BotDifficulty.BEGINNER -> 1
            BotDifficulty.EASY -> 2
            BotDifficulty.MEDIUM -> 3
            BotDifficulty.HARD -> 4
            BotDifficulty.EXPERT -> 5
        }
        var bestScore = Int.MIN_VALUE
        val bestList = mutableListOf<List<Pair<String, String>>>()
        for ((steps, ns) in turns) {
            val sc = alphaBeta(ns, depth - 1, Int.MIN_VALUE, Int.MAX_VALUE, false, state.turn)
            if (sc > bestScore) {
                bestScore = sc
                bestList.clear()
                bestList += steps
            } else if (sc == bestScore) {
                bestList += steps
            }
        }
        return bestList.randomOrNull() ?: turns.first().first
    }
}
