package com.cso.chessshashka.engine

import kotlin.math.abs
import kotlin.random.Random

data class ChessMove(
    val from: String,
    val to: String,
    val promotion: Char? = null,
    val isCapture: Boolean = false
)

data class ChessState(
    val board: Array<Array<Char?>>, // Uppercase = White (P,N,B,R,Q,K), Lowercase = Black
    val turn: PlayerColor = PlayerColor.W,
    val castling: String = "KQkq",
    val enPassant: String? = null,
    val status: String = "active",
    val inCheck: Boolean = false,
    val halfMoveClock: Int = 0,
    val positionCounts: Map<String, Int> = emptyMap(),
    val moves: List<String> = emptyList()
)

object ChessEngine {
    private const val FILES = "abcdefgh"

    private fun positionKey(board: Array<Array<Char?>>, turn: PlayerColor, castling: String, ep: String?): String {
        val sb = StringBuilder(80)
        for (r in 0..7) {
            for (c in 0..7) {
                sb.append(board[r][c] ?: '.')
            }
            sb.append('/')
        }
        sb.append(turn.name).append('|').append(castling).append('|').append(ep ?: "-")
        return sb.toString()
    }

    private fun isInsufficientMaterial(board: Array<Array<Char?>>): Boolean {
        val minors = mutableListOf<Pair<Char, Boolean>>()
        for (r in 0..7) for (c in 0..7) {
            val p = board[r][c] ?: continue
            val lc = p.lowercaseChar()
            if (lc == 'k') continue
            if (lc == 'p' || lc == 'r' || lc == 'q') return false
            minors += lc to ((r + c) % 2 == 1)
        }
        return when (minors.size) {
            0 -> true
            1 -> true // K+N vs K or K+B vs K
            2 -> minors[0].first == 'b' && minors[1].first == 'b' && minors[0].second == minors[1].second
            else -> false
        }
    }

    fun initialState(): ChessState = fromFen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")

    fun fromFen(fen: String): ChessState {
        val parts = fen.trim().split(" ")
        val board = Array(8) { arrayOfNulls<Char>(8) }
        val rows = parts[0].split("/")
        for (r in 0..7) {
            var c = 0
            for (ch in rows[r]) {
                if (ch.isDigit()) {
                    c += ch.digitToInt()
                } else {
                    board[r][c] = ch
                    c++
                }
            }
        }
        val turn = if (parts.getOrNull(1) == "b") PlayerColor.B else PlayerColor.W
        val castling = parts.getOrNull(2) ?: "-"
        val ep = parts.getOrNull(3)?.takeIf { it != "-" }
        val halfMove = parts.getOrNull(4)?.toIntOrNull() ?: 0
        val inCheck = isKingInCheck(board, turn)
        val key = positionKey(board, turn, castling, ep)
        return ChessState(
            board = board,
            turn = turn,
            castling = castling,
            enPassant = ep,
            inCheck = inCheck,
            halfMoveClock = halfMove,
            positionCounts = mapOf(key to 1)
        )
    }

    private fun coordToSq(r: Int, c: Int): String = "${FILES[c]}${8 - r}"
    private fun sqToCoord(sq: String): Pair<Int, Int>? {
        if (sq.length != 2) return null
        val c = FILES.indexOf(sq[0])
        val r = 8 - (sq[1] - '0')
        return if (r in 0..7 && c in 0..7) r to c else null
    }

    private fun colorOf(p: Char?): PlayerColor? = when {
        p == null -> null
        p.isUpperCase() -> PlayerColor.W
        else -> PlayerColor.B
    }

    private fun cloneBoard(b: Array<Array<Char?>>) = Array(8) { r -> b[r].clone() }

    private fun isSquareAttacked(board: Array<Array<Char?>>, tr: Int, tc: Int, by: PlayerColor): Boolean {
        val pawnDir = if (by == PlayerColor.W) 1 else -1
        val pawnChar = if (by == PlayerColor.W) 'P' else 'p'
        for (dc in listOf(-1, 1)) {
            val pr = tr + pawnDir
            val pc = tc + dc
            if (pr in 0..7 && pc in 0..7 && board[pr][pc] == pawnChar) return true
        }
        val knightChar = if (by == PlayerColor.W) 'N' else 'n'
        val knightOffsets = listOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
        for ((dr, dc) in knightOffsets) {
            val nr = tr + dr
            val nc = tc + dc
            if (nr in 0..7 && nc in 0..7 && board[nr][nc] == knightChar) return true
        }
        val kingChar = if (by == PlayerColor.W) 'K' else 'k'
        for (dr in -1..1) for (dc in -1..1) {
            if (dr == 0 && dc == 0) continue
            val kr = tr + dr
            val kc = tc + dc
            if (kr in 0..7 && kc in 0..7 && board[kr][kc] == kingChar) return true
        }
        val diagPieces = if (by == PlayerColor.W) setOf('B', 'Q') else setOf('b', 'q')
        for ((dr, dc) in listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)) {
            var r = tr + dr
            var c = tc + dc
            while (r in 0..7 && c in 0..7) {
                val cell = board[r][c]
                if (cell != null) {
                    if (cell in diagPieces) return true
                    break
                }
                r += dr
                c += dc
            }
        }
        val orthoPieces = if (by == PlayerColor.W) setOf('R', 'Q') else setOf('r', 'q')
        for ((dr, dc) in listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)) {
            var r = tr + dr
            var c = tc + dc
            while (r in 0..7 && c in 0..7) {
                val cell = board[r][c]
                if (cell != null) {
                    if (cell in orthoPieces) return true
                    break
                }
                r += dr
                c += dc
            }
        }
        return false
    }

    fun isKingInCheck(board: Array<Array<Char?>>, color: PlayerColor): Boolean {
        val target = if (color == PlayerColor.W) 'K' else 'k'
        for (r in 0..7) for (c in 0..7) {
            if (board[r][c] == target) return isSquareAttacked(board, r, c, color.opposite())
        }
        return false
    }

    private fun pseudoMoves(state: ChessState): List<ChessMove> {
        val out = mutableListOf<ChessMove>()
        val us = state.turn
        val b = state.board
        for (r in 0..7) for (c in 0..7) {
            val p = b[r][c] ?: continue
            if (colorOf(p) != us) continue
            val from = coordToSq(r, c)
            when (p.lowercaseChar()) {
                'p' -> {
                    val dir = if (us == PlayerColor.W) -1 else 1
                    val startRow = if (us == PlayerColor.W) 6 else 1
                    val promoRow = if (us == PlayerColor.W) 0 else 7
                    val nr = r + dir
                    if (nr in 0..7 && b[nr][c] == null) {
                        if (nr == promoRow) {
                            for (pr in listOf('q', 'r', 'b', 'n')) {
                                out += ChessMove(from, coordToSq(nr, c), pr, false)
                            }
                        } else {
                            out += ChessMove(from, coordToSq(nr, c), null, false)
                            if (r == startRow && b[r + dir * 2][c] == null) {
                                out += ChessMove(from, coordToSq(r + dir * 2, c), null, false)
                            }
                        }
                    }
                    for (dc in listOf(-1, 1)) {
                        val nc = c + dc
                        if (nr !in 0..7 || nc !in 0..7) continue
                        val targetSq = coordToSq(nr, nc)
                        val target = b[nr][nc]
                        if ((target != null && colorOf(target) != us) || state.enPassant == targetSq) {
                            if (nr == promoRow) {
                                for (pr in listOf('q', 'r', 'b', 'n')) {
                                    out += ChessMove(from, targetSq, pr, true)
                                }
                            } else {
                                out += ChessMove(from, targetSq, null, true)
                            }
                        }
                    }
                }
                'n' -> {
                    for ((dr, dc) in listOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)) {
                        val nr = r + dr; val nc = c + dc
                        if (nr !in 0..7 || nc !in 0..7) continue
                        val t = b[nr][nc]
                        if (colorOf(t) != us) out += ChessMove(from, coordToSq(nr, nc), null, t != null)
                    }
                }
                'b', 'r', 'q' -> {
                    val dirs = when (p.lowercaseChar()) {
                        'b' -> listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)
                        'r' -> listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)
                        else -> listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1, -1 to 0, 1 to 0, 0 to -1, 0 to 1)
                    }
                    for ((dr, dc) in dirs) {
                        var nr = r + dr; var nc = c + dc
                        while (nr in 0..7 && nc in 0..7) {
                            val t = b[nr][nc]
                            if (t == null) {
                                out += ChessMove(from, coordToSq(nr, nc), null, false)
                            } else {
                                if (colorOf(t) != us) out += ChessMove(from, coordToSq(nr, nc), null, true)
                                break
                            }
                            nr += dr; nc += dc
                        }
                    }
                }
                'k' -> {
                    for (dr in -1..1) for (dc in -1..1) {
                        if (dr == 0 && dc == 0) continue
                        val nr = r + dr; val nc = c + dc
                        if (nr !in 0..7 || nc !in 0..7) continue
                        val t = b[nr][nc]
                        if (colorOf(t) != us) out += ChessMove(from, coordToSq(nr, nc), null, t != null)
                    }
                    if (!isKingInCheck(b, us)) {
                        if (us == PlayerColor.W && r == 7 && c == 4) {
                            if ('K' in state.castling && b[7][5] == null && b[7][6] == null && b[7][7] == 'R' &&
                                !isSquareAttacked(b, 7, 5, PlayerColor.B) && !isSquareAttacked(b, 7, 6, PlayerColor.B)
                            ) out += ChessMove("e1", "g1", null, false)
                            if ('Q' in state.castling && b[7][3] == null && b[7][2] == null && b[7][1] == null && b[7][0] == 'R' &&
                                !isSquareAttacked(b, 7, 3, PlayerColor.B) && !isSquareAttacked(b, 7, 2, PlayerColor.B)
                            ) out += ChessMove("e1", "c1", null, false)
                        } else if (us == PlayerColor.B && r == 0 && c == 4) {
                            if ('k' in state.castling && b[0][5] == null && b[0][6] == null && b[0][7] == 'r' &&
                                !isSquareAttacked(b, 0, 5, PlayerColor.W) && !isSquareAttacked(b, 0, 6, PlayerColor.W)
                            ) out += ChessMove("e8", "g8", null, false)
                            if ('q' in state.castling && b[0][3] == null && b[0][2] == null && b[0][1] == null && b[0][0] == 'r' &&
                                !isSquareAttacked(b, 0, 3, PlayerColor.W) && !isSquareAttacked(b, 0, 2, PlayerColor.W)
                            ) out += ChessMove("e8", "c8", null, false)
                        }
                    }
                }
            }
        }
        return out
    }

    private fun applyRaw(state: ChessState, move: ChessMove): ChessState {
        val (fr, fc) = sqToCoord(move.from)!!
        val (tr, tc) = sqToCoord(move.to)!!
        val nb = cloneBoard(state.board)
        val piece = nb[fr][fc]!!
        nb[fr][fc] = null

        if (piece.lowercaseChar() == 'p' && state.enPassant == move.to) {
            nb[fr][tc] = null
        }

        if (piece.lowercaseChar() == 'k' && abs(tc - fc) == 2) {
            if (tc == 6) { nb[tr][5] = nb[tr][7]; nb[tr][7] = null }
            else if (tc == 2) { nb[tr][3] = nb[tr][0]; nb[tr][0] = null }
        }

        val placed = if (move.promotion != null) {
            if (state.turn == PlayerColor.W) move.promotion.uppercaseChar() else move.promotion.lowercaseChar()
        } else piece
        nb[tr][tc] = placed

        var castling = state.castling
        if (piece == 'K') castling = castling.replace("K", "").replace("Q", "")
        if (piece == 'k') castling = castling.replace("k", "").replace("q", "")
        if (move.from == "h1" || move.to == "h1") castling = castling.replace("K", "")
        if (move.from == "a1" || move.to == "a1") castling = castling.replace("Q", "")
        if (move.from == "h8" || move.to == "h8") castling = castling.replace("k", "")
        if (move.from == "a8" || move.to == "a8") castling = castling.replace("q", "")

        val nextEp = if (piece.lowercaseChar() == 'p' && abs(tr - fr) == 2) {
            coordToSq((fr + tr) / 2, fc)
        } else null

        val nextTurn = state.turn.opposite()
        val finalCastling = castling.ifEmpty { "-" }
        val nextHalfMove = if (piece.lowercaseChar() == 'p' || move.isCapture) 0 else state.halfMoveClock + 1
        val promoSuffix = move.promotion?.toString() ?: ""
        return ChessState(
            board = nb,
            turn = nextTurn,
            castling = finalCastling,
            enPassant = nextEp,
            inCheck = isKingInCheck(nb, nextTurn),
            halfMoveClock = nextHalfMove,
            positionCounts = state.positionCounts,
            moves = state.moves + "${move.from}${move.to}$promoSuffix"
        )
    }

    fun getLegalMoves(state: ChessState, fromSq: String? = null): List<ChessMove> {
        if (state.status != "active") return emptyList()
        return pseudoMoves(state).filter { m ->
            if (fromSq != null && m.from != fromSq) return@filter false
            val after = applyRaw(state, m)
            !isKingInCheck(after.board, state.turn)
        }
    }

    fun applyMove(state: ChessState, from: String, to: String, promotion: Char? = 'q'): ChessState? {
        val candidates = getLegalMoves(state, from).filter { it.to == to }
        if (candidates.isEmpty()) return null
        val chosen = if (candidates.size > 1) {
            candidates.firstOrNull { it.promotion == promotion } ?: candidates.first()
        } else candidates.first()

        val nextRaw = applyRaw(state, chosen)
        val key = positionKey(nextRaw.board, nextRaw.turn, nextRaw.castling, nextRaw.enPassant)
        val nextCounts = state.positionCounts.toMutableMap()
        val repCount = (nextCounts[key] ?: 0) + 1
        nextCounts[key] = repCount
        val next = nextRaw.copy(positionCounts = nextCounts)

        val oppMoves = getLegalMoves(next)
        val status = when {
            oppMoves.isEmpty() -> {
                if (next.inCheck) {
                    if (state.turn == PlayerColor.W) "white_wins" else "black_wins"
                } else "draw"
            }
            isInsufficientMaterial(next.board) -> "draw"
            next.halfMoveClock >= 100 -> "draw"
            repCount >= 3 -> "draw"
            else -> "active"
        }
        return next.copy(status = status)
    }

    private fun pieceVal(p: Char): Int = when (p.lowercaseChar()) {
        'p' -> 100
        'n' -> 320
        'b' -> 330
        'r' -> 500
        'q' -> 900
        'k' -> 20_000
        else -> 0
    }

    private fun eval(state: ChessState, perspective: PlayerColor): Int {
        if (state.status == "white_wins") return if (perspective == PlayerColor.W) 100_000 else -100_000
        if (state.status == "black_wins") return if (perspective == PlayerColor.B) 100_000 else -100_000
        if (state.status == "draw") return 0
        var sc = 0
        for (r in 0..7) for (c in 0..7) {
            val p = state.board[r][c] ?: continue
            val col = colorOf(p)!!
            val center = (4 - abs(3.5 - r)).toInt() * 3 + (4 - abs(3.5 - c)).toInt() * 3
            val v = pieceVal(p) + center
            sc += if (col == perspective) v else -v
        }
        return sc
    }

    private fun alphaBeta(
        state: ChessState,
        depth: Int,
        alphaIn: Int,
        betaIn: Int,
        maximizing: Boolean,
        perspective: PlayerColor
    ): Int {
        if (state.status != "active") return eval(state, perspective)
        val moves = getLegalMoves(state).sortedByDescending { if (it.isCapture) 1 else 0 }
        if (moves.isEmpty()) {
            return if (isKingInCheck(state.board, state.turn)) {
                if (state.turn == perspective) -100_000 - depth else 100_000 + depth
            } else 0
        }
        if (depth == 0) return eval(state, perspective)
        var alpha = alphaIn
        var beta = betaIn
        return if (maximizing) {
            var best = Int.MIN_VALUE
            for (m in moves) {
                val ns = applyRaw(state, m)
                best = maxOf(best, alphaBeta(ns, depth - 1, alpha, beta, false, perspective))
                alpha = maxOf(alpha, best)
                if (beta <= alpha) break
            }
            best
        } else {
            var best = Int.MAX_VALUE
            for (m in moves) {
                val ns = applyRaw(state, m)
                best = minOf(best, alphaBeta(ns, depth - 1, alpha, beta, true, perspective))
                beta = minOf(beta, best)
                if (beta <= alpha) break
            }
            best
        }
    }

    fun evaluateWhite(state: ChessState): Int = eval(state, PlayerColor.W)

    fun chooseBotMove(state: ChessState, difficulty: BotDifficulty): ChessMove? {
        val moves = getLegalMoves(state).sortedByDescending { if (it.isCapture) 1 else 0 }
        if (moves.isEmpty()) return null
        if (difficulty == BotDifficulty.BEGINNER && Random.nextFloat() < 0.65f) return moves.random()
        if (difficulty == BotDifficulty.EASY && Random.nextFloat() < 0.35f) return moves.random()
        val depth = when (difficulty) {
            BotDifficulty.BEGINNER -> 1
            BotDifficulty.EASY -> 1
            BotDifficulty.MEDIUM -> 2
            BotDifficulty.HARD -> 3
            BotDifficulty.EXPERT -> 3
        }
        var bestScore = Int.MIN_VALUE
        val bestMoves = mutableListOf<ChessMove>()
        for (m in moves) {
            val ns = applyRaw(state, m)
            val sc = alphaBeta(ns, depth - 1, Int.MIN_VALUE, Int.MAX_VALUE, false, state.turn)
            if (sc > bestScore) {
                bestScore = sc
                bestMoves.clear()
                bestMoves += m
            } else if (sc == bestScore) {
                bestMoves += m
            }
        }
        return bestMoves.randomOrNull() ?: moves.first()
    }
}
