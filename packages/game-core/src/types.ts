export type GameType = 'chess' | 'shashka';
export type ShashkaVariant = 'uzbekistan_ru';
export type PlayerColor = 'w' | 'b';
export type BotDifficulty = 'beginner' | 'easy' | 'medium' | 'hard' | 'expert';

export interface TimeControl {
  id: string;
  initialMs: number;
  incrementMs: number;
  label: string;
}

export const TIME_CONTROLS: TimeControl[] = [
  { id: '1+0', initialMs: 60_000, incrementMs: 0, label: '1+0' },
  { id: '3+2', initialMs: 180_000, incrementMs: 2_000, label: '3+2' },
  { id: '5+0', initialMs: 300_000, incrementMs: 0, label: '5+0' },
  { id: '10+0', initialMs: 600_000, incrementMs: 0, label: '10+0' }
];

export type GameStatus =
  | 'waiting'
  | 'active'
  | 'white_wins'
  | 'black_wins'
  | 'draw';

export type GameEndReason =
  | 'checkmate'
  | 'no_moves'
  | 'no_pieces'
  | 'timeout'
  | 'abandonment'
  | 'resignation'
  | 'agreement'
  | 'stalemate'
  | 'insufficient_material'
  | 'threefold_repetition'
  | 'fifty_move_rule'
  | 'shashka_draw_rule';

export interface MoveRecord {
  ply: number;
  color: PlayerColor;
  notation: string;
  from: string;
  to: string;
  captured?: boolean;
}

export interface ShashkaCoord {
  r: number;
  c: number;
}

export type ShashkaPiece = 'w' | 'W' | 'b' | 'B' | null;

export interface ShashkaState {
  variant: ShashkaVariant;
  board: ShashkaPiece[][];
  turn: PlayerColor;
  /** Non-null when the active player is mid-multi-jump and must continue from this square */
  chainSquare: ShashkaCoord | null;
  /** Squares captured during the current multi-jump turn (cannot be jumped again, removed on turn end) */
  pendingCaptures: ShashkaCoord[];
  /** Number of consecutive damka-only non-capture moves (15-move draw rule) */
  damkaQuietPlies: number;
  /** Position repetition counts */
  historyCounts: Record<string, number>;
  moves: MoveRecord[];
  status: GameStatus;
  endReason?: GameEndReason;
}

export interface ShashkaLegalStep {
  from: string;
  to: string;
  isCapture: boolean;
  capturedSquare?: string;
}
