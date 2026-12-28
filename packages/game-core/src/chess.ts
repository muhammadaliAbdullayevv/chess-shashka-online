import { Chess, Move, PieceSymbol } from 'chess.js';
import { BotDifficulty, GameEndReason, GameStatus, MoveRecord, PlayerColor } from './types.js';

export interface ChessState {
  fen: string;
  turn: PlayerColor;
  moves: MoveRecord[];
  inCheck: boolean;
  status: GameStatus;
  endReason?: GameEndReason;
  historyCounts?: Record<string, number>;
}

function fenPositionKey(fen: string): string {
  return fen.split(' ').slice(0, 4).join(' ');
}

export function createChessState(): ChessState {
  const chess = new Chess();
  const fen = chess.fen();
  return {
    fen,
    turn: 'w',
    moves: [],
    inCheck: false,
    status: 'active',
    historyCounts: { [fenPositionKey(fen)]: 1 }
  };
}

function resolveChessStatus(chess: Chess): { status: GameStatus; endReason?: GameEndReason } {
  if (chess.isCheckmate()) {
    return {
      status: chess.turn() === 'w' ? 'black_wins' : 'white_wins',
      endReason: 'checkmate'
    };
  }
  if (chess.isStalemate()) {
    return { status: 'draw', endReason: 'stalemate' };
  }
  if (chess.isInsufficientMaterial()) {
    return { status: 'draw', endReason: 'insufficient_material' };
  }
  if (chess.isThreefoldRepetition()) {
    return { status: 'draw', endReason: 'threefold_repetition' };
  }
  if (chess.isDraw()) {
    return { status: 'draw', endReason: 'fifty_move_rule' };
  }
  return { status: 'active' };
}

export function getLegalChessMoves(fen: string, from?: string): Array<{ from: string; to: string; promotion?: string; san: string; isCapture: boolean }> {
  const chess = new Chess(fen);
  const moves = chess.moves({ square: from as never, verbose: true }) as Move[];
  return moves.map((m) => ({
    from: m.from,
    to: m.to,
    promotion: m.promotion,
    san: m.san,
    isCapture: m.captured !== undefined
  }));
}

export function applyChessMove(
  state: ChessState,
  from: string,
  to: string,
  promotion?: 'q' | 'r' | 'b' | 'n'
): { state: ChessState; captured: boolean } | null {
  if (state.status !== 'active') return null;
  const chess = new Chess(state.fen);
  let move: Move;
  try {
    move = chess.move({ from, to, promotion: promotion ?? 'q' });
  } catch {
    return null;
  }

  const nextFen = chess.fen();
  const key = fenPositionKey(nextFen);
  const nextCounts: Record<string, number> = {
    ...(state.historyCounts ?? { [fenPositionKey(state.fen)]: 1 }),
    [key]: ((state.historyCounts ?? {})[key] ?? 0) + 1
  };

  let { status, endReason } = resolveChessStatus(chess);
  if (status === 'active' && nextCounts[key] >= 3) {
    status = 'draw';
    endReason = 'threefold_repetition';
  }
  const moves: MoveRecord[] = [
    ...state.moves,
    {
      ply: state.moves.length + 1,
      color: move.color as PlayerColor,
      notation: move.san,
      from: move.from,
      to: move.to,
      captured: move.captured !== undefined
    }
  ];

  return {
    state: {
      fen: nextFen,
      turn: chess.turn() as PlayerColor,
      moves,
      inCheck: chess.inCheck(),
      status,
      endReason,
      historyCounts: nextCounts
    },
    captured: move.captured !== undefined
  };
}

const PIECE_VALUES: Record<PieceSymbol, number> = {
  p: 100,
  n: 320,
  b: 330,
  r: 500,
  q: 900,
  k: 20_000
};

const PAWN_TABLE = [
  0,  0,  0,  0,  0,  0,  0,  0,
  50, 50, 50, 50, 50, 50, 50, 50,
  10, 10, 20, 30, 30, 20, 10, 10,
  5,  5, 10, 27, 27, 10,  5,  5,
  0,  0,  0, 24, 24,  0,  0,  0,
  5, -5,-10,  0,  0,-10, -5,  5,
  5, 10, 10,-22,-22, 10, 10,  5,
  0,  0,  0,  0,  0,  0,  0,  0
];

const KNIGHT_TABLE = [
  -50,-40,-30,-30,-30,-30,-40,-50,
  -40,-20,  0,  0,  0,  0,-20,-40,
  -30,  0, 10, 15, 15, 10,  0,-30,
  -30,  5, 15, 20, 20, 15,  5,-30,
  -30,  0, 15, 20, 20, 15,  0,-30,
  -30,  5, 10, 15, 15, 10,  5,-30,
  -40,-20,  0,  5,  5,  0,-20,-40,
  -50,-40,-30,-30,-30,-30,-40,-50
];

function evaluateChess(chess: Chess, perspective: PlayerColor): number {
  if (chess.isCheckmate()) {
    return chess.turn() === perspective ? -100_000 : 100_000;
  }
  if (chess.isDraw()) return 0;

  const board = chess.board();
  let score = 0;

  for (let r = 0; r < 8; r++) {
    for (let c = 0; c < 8; c++) {
      const piece = board[r][c];
      if (!piece) continue;
      const idx = piece.color === 'w' ? r * 8 + c : (7 - r) * 8 + c;
      let val = PIECE_VALUES[piece.type];
      if (piece.type === 'p') val += PAWN_TABLE[idx];
      else if (piece.type === 'n') val += KNIGHT_TABLE[idx];
      else if (piece.type === 'b' || piece.type === 'q') {
        val += (3.5 - Math.abs(3.5 - r)) * 3 + (3.5 - Math.abs(3.5 - c)) * 3;
      }
      score += piece.color === perspective ? val : -val;
    }
  }
  return score;
}

function orderMoves(moves: Move[]): Move[] {
  return moves.sort((a, b) => {
    const scoreA = (a.captured ? PIECE_VALUES[a.captured] * 10 : 0) + (a.promotion ? 800 : 0);
    const scoreB = (b.captured ? PIECE_VALUES[b.captured] * 10 : 0) + (b.promotion ? 800 : 0);
    return scoreB - scoreA;
  });
}

function chessAlphaBeta(
  chess: Chess,
  depth: number,
  alpha: number,
  beta: number,
  maximizing: boolean,
  perspective: PlayerColor
): number {
  if (depth === 0 || chess.isGameOver()) {
    return evaluateChess(chess, perspective);
  }

  const moves = orderMoves(chess.moves({ verbose: true }) as Move[]);
  if (maximizing) {
    let best = -Infinity;
    for (const m of moves) {
      chess.move(m);
      const val = chessAlphaBeta(chess, depth - 1, alpha, beta, false, perspective);
      chess.undo();
      best = Math.max(best, val);
      alpha = Math.max(alpha, val);
      if (beta <= alpha) break;
    }
    return best;
  } else {
    let best = Infinity;
    for (const m of moves) {
      chess.move(m);
      const val = chessAlphaBeta(chess, depth - 1, alpha, beta, true, perspective);
      chess.undo();
      best = Math.min(best, val);
      beta = Math.min(beta, val);
      if (beta <= alpha) break;
    }
    return best;
  }
}

export function evaluateChessPosition(fen: string): number {
  const chess = new Chess(fen);
  return evaluateChess(chess, 'w');
}

export function chooseChessBotMove(
  fen: string,
  difficulty: BotDifficulty
): { from: string; to: string; promotion?: 'q' | 'r' | 'b' | 'n' } | null {
  const chess = new Chess(fen);
  const moves = orderMoves(chess.moves({ verbose: true }) as Move[]);
  if (moves.length === 0) return null;

  if (difficulty === 'beginner' && Math.random() < 0.65) {
    const pick = moves[Math.floor(Math.random() * moves.length)];
    return {
      from: pick.from,
      to: pick.to,
      promotion: (pick.promotion as 'q' | 'r' | 'b' | 'n' | undefined) ?? undefined
    };
  }

  if (difficulty === 'easy' && Math.random() < 0.35) {
    const pick = moves[Math.floor(Math.random() * moves.length)];
    return {
      from: pick.from,
      to: pick.to,
      promotion: (pick.promotion as 'q' | 'r' | 'b' | 'n' | undefined) ?? undefined
    };
  }

  const depth =
    difficulty === 'beginner'
      ? 1
      : difficulty === 'easy'
        ? 1
        : difficulty === 'medium'
          ? 2
          : difficulty === 'hard'
            ? 3
            : 4;
  const perspective = chess.turn() as PlayerColor;
  let bestScore = -Infinity;
  let bestMoves: Move[] = [];

  for (const m of moves) {
    chess.move(m);
    const val = chessAlphaBeta(chess, depth - 1, -Infinity, Infinity, false, perspective);
    chess.undo();
    if (val > bestScore) {
      bestScore = val;
      bestMoves = [m];
    } else if (val === bestScore) {
      bestMoves.push(m);
    }
  }

  const chosen = bestMoves[Math.floor(Math.random() * bestMoves.length)] ?? moves[0];
  return {
    from: chosen.from,
    to: chosen.to,
    promotion: (chosen.promotion as 'q' | 'r' | 'b' | 'n' | undefined) ?? undefined
  };
}
