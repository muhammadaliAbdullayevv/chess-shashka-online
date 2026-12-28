import { getLegalShashkaFullTurns, pieceColor } from './shashka.js';
import { BotDifficulty, PlayerColor, ShashkaState } from './types.js';

const DEPTH_BY_DIFFICULTY: Record<BotDifficulty, number> = {
  beginner: 1,
  easy: 2,
  medium: 4,
  hard: 6,
  expert: 7
};

export function evaluateShashkaPosition(state: ShashkaState): number {
  return evaluateShashka(state, 'w');
}

function evaluateShashka(state: ShashkaState, perspective: PlayerColor): number {
  if (state.status === 'white_wins') return perspective === 'w' ? 100_000 : -100_000;
  if (state.status === 'black_wins') return perspective === 'b' ? 100_000 : -100_000;
  if (state.status === 'draw') return 0;

  let score = 0;
  for (let r = 0; r < 8; r++) {
    for (let c = 0; c < 8; c++) {
      const p = state.board[r][c];
      if (!p) continue;
      const color = pieceColor(p)!;
      const sign = color === perspective ? 1 : -1;
      const centerBonus = (3.5 - Math.abs(3.5 - c)) * 4 + (3.5 - Math.abs(3.5 - r)) * 2;

      if (p === 'W' || p === 'B') {
        score += sign * (330 + centerBonus * 1.5);
      } else {
        const advancement = color === 'w' ? 7 - r : r;
        const backRankBonus = (color === 'w' && r === 7) || (color === 'b' && r === 0) ? 14 : 0;
        score += sign * (100 + advancement * 7 + centerBonus + backRankBonus);
      }
    }
  }
  return score;
}

function alphaBeta(
  state: ShashkaState,
  depth: number,
  alpha: number,
  beta: number,
  maximizing: boolean,
  perspective: PlayerColor,
  deadlineMs: number
): number {
  if (depth === 0 || state.status !== 'active' || Date.now() >= deadlineMs) {
    return evaluateShashka(state, perspective);
  }

  const turns = getLegalShashkaFullTurns(state);
  if (turns.length === 0) {
    return evaluateShashka(state, perspective);
  }

  // Order capture turns first
  turns.sort((a, b) => b.steps.length - a.steps.length);

  if (maximizing) {
    let best = -Infinity;
    for (const t of turns) {
      const val = alphaBeta(t.resultState, depth - 1, alpha, beta, false, perspective, deadlineMs);
      best = Math.max(best, val);
      alpha = Math.max(alpha, val);
      if (beta <= alpha || Date.now() >= deadlineMs) break;
    }
    return best;
  } else {
    let best = Infinity;
    for (const t of turns) {
      const val = alphaBeta(t.resultState, depth - 1, alpha, beta, true, perspective, deadlineMs);
      best = Math.min(best, val);
      beta = Math.min(beta, val);
      if (beta <= alpha || Date.now() >= deadlineMs) break;
    }
    return best;
  }
}

export function chooseShashkaBotTurn(
  state: ShashkaState,
  difficulty: BotDifficulty
): Array<{ from: string; to: string }> | null {
  const turns = getLegalShashkaFullTurns(state);
  if (turns.length === 0) return null;

  if (difficulty === 'beginner' && Math.random() < 0.6) {
    const pick = turns[Math.floor(Math.random() * turns.length)];
    return pick.steps;
  }

  if (difficulty === 'easy' && Math.random() < 0.3) {
    const pick = turns[Math.floor(Math.random() * turns.length)];
    return pick.steps;
  }

  const perspective = state.turn;
  const depth = DEPTH_BY_DIFFICULTY[difficulty];
  const deadlineMs = Date.now() + 450;
  let bestScore = -Infinity;
  let bestTurns: Array<Array<{ from: string; to: string }>> = [];

  for (const t of turns) {
    const score = alphaBeta(t.resultState, depth - 1, -Infinity, Infinity, false, perspective, deadlineMs);
    if (score > bestScore) {
      bestScore = score;
      bestTurns = [t.steps];
    } else if (score === bestScore) {
      bestTurns.push(t.steps);
    }
    if (Date.now() >= deadlineMs) break;
  }

  return bestTurns[Math.floor(Math.random() * bestTurns.length)] ?? turns[0].steps;
}
