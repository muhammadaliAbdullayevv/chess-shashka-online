import {
  GameStatus,
  MoveRecord,
  PlayerColor,
  ShashkaCoord,
  ShashkaLegalStep,
  ShashkaPiece,
  ShashkaState,
  ShashkaVariant
} from './types.js';

const FILES = 'abcdefgh';
const ALL_DIRS: ReadonlyArray<[number, number]> = [
  [-1, -1],
  [-1, 1],
  [1, -1],
  [1, 1]
];

export function coordToSquare({ r, c }: ShashkaCoord): string {
  return `${FILES[c]}${8 - r}`;
}

export function squareToCoord(sq: string): ShashkaCoord | null {
  if (!/^[a-h][1-8]$/.test(sq)) return null;
  const c = FILES.indexOf(sq[0]);
  const r = 8 - Number(sq[1]);
  return { r, c };
}

export function isInside(r: number, c: number): boolean {
  return r >= 0 && r < 8 && c >= 0 && c < 8;
}

export function pieceColor(piece: ShashkaPiece): PlayerColor | null {
  if (!piece) return null;
  return piece === 'w' || piece === 'W' ? 'w' : 'b';
}

export function isDamka(piece: ShashkaPiece): boolean {
  return piece === 'W' || piece === 'B';
}

function promotionRow(color: PlayerColor): number {
  return color === 'w' ? 0 : 7;
}

function promotePiece(piece: ShashkaPiece, r: number): ShashkaPiece {
  if (piece === 'w' && r === 0) return 'W';
  if (piece === 'b' && r === 7) return 'B';
  return piece;
}

function cloneBoard(board: ShashkaPiece[][]): ShashkaPiece[][] {
  return board.map((row) => [...row]);
}

function isPending(pending: ShashkaCoord[], r: number, c: number): boolean {
  return pending.some((p) => p.r === r && p.c === c);
}

export function boardSignature(board: ShashkaPiece[][], turn: PlayerColor): string {
  const rows = board.map((row) => row.map((cell) => cell ?? '.').join('')).join('/');
  return `${turn}:${rows}`;
}

export function createShashkaState(variant: ShashkaVariant = 'uzbekistan_ru'): ShashkaState {
  const board: ShashkaPiece[][] = Array.from({ length: 8 }, () => Array<ShashkaPiece>(8).fill(null));
  for (let r = 0; r < 8; r++) {
    for (let c = 0; c < 8; c++) {
      if ((r + c) % 2 === 1) {
        if (r <= 2) board[r][c] = 'b';
        else if (r >= 5) board[r][c] = 'w';
      }
    }
  }
  const sig = boardSignature(board, 'w');
  return {
    variant,
    board,
    turn: 'w',
    chainSquare: null,
    pendingCaptures: [],
    damkaQuietPlies: 0,
    historyCounts: { [sig]: 1 },
    moves: [],
    status: 'active'
  };
}

interface InternalCaptureStep {
  from: ShashkaCoord;
  to: ShashkaCoord;
  captured: ShashkaCoord;
  resultingPiece: ShashkaPiece;
  continues: boolean;
}

function getRawCaptureStepsForPiece(
  board: ShashkaPiece[][],
  from: ShashkaCoord,
  piece: ShashkaPiece,
  pending: ShashkaCoord[]
): Array<{ to: ShashkaCoord; captured: ShashkaCoord; resultingPiece: ShashkaPiece }> {
  const color = pieceColor(piece);
  if (!color) return [];
  const results: Array<{ to: ShashkaCoord; captured: ShashkaCoord; resultingPiece: ShashkaPiece }> = [];

  if (!isDamka(piece)) {
    for (const [dr, dc] of ALL_DIRS) {
      const mr = from.r + dr;
      const mc = from.c + dc;
      const lr = from.r + dr * 2;
      const lc = from.c + dc * 2;
      if (!isInside(lr, lc)) continue;
      const midPiece = board[mr][mc];
      if (!midPiece || pieceColor(midPiece) === color) continue;
      if (isPending(pending, mr, mc)) continue;
      if (board[lr][lc] !== null) continue;
      results.push({
        to: { r: lr, c: lc },
        captured: { r: mr, c: mc },
        resultingPiece: promotePiece(piece, lr)
      });
    }
    return results;
  }

  // Damka: flying capture along all 4 diagonals
  for (const [dr, dc] of ALL_DIRS) {
    let r = from.r + dr;
    let c = from.c + dc;
    let enemy: ShashkaCoord | null = null;

    while (isInside(r, c)) {
      const cell = board[r][c];
      if (cell !== null) {
        if (pieceColor(cell) === color || isPending(pending, r, c)) {
          break;
        }
        enemy = { r, c };
        break;
      }
      r += dr;
      c += dc;
    }

    if (!enemy) continue;

    // Collect empty landing squares beyond the captured enemy
    let lr = enemy.r + dr;
    let lc = enemy.c + dc;
    while (isInside(lr, lc)) {
      if (board[lr][lc] !== null) break;
      results.push({
        to: { r: lr, c: lc },
        captured: enemy,
        resultingPiece: piece
      });
      lr += dr;
      lc += dc;
    }
  }

  return results;
}

function getFilteredCaptureStepsForPiece(
  board: ShashkaPiece[][],
  from: ShashkaCoord,
  piece: ShashkaPiece,
  pending: ShashkaCoord[]
): InternalCaptureStep[] {
  const raw = getRawCaptureStepsForPiece(board, from, piece, pending);
  if (raw.length === 0) return [];

  // Group by direction/captured piece: for a Damka landing on multiple squares after one capture,
  // Russian Shashka requires choosing a landing square that continues capturing if any such square exists.
  const byEnemy = new Map<string, typeof raw>();
  for (const step of raw) {
    const key = `${step.captured.r},${step.captured.c}`;
    const list = byEnemy.get(key) ?? [];
    list.push(step);
    byEnemy.set(key, list);
  }

  const finalSteps: InternalCaptureStep[] = [];
  for (const group of byEnemy.values()) {
    const evaluated = group.map((step) => {
      const nextBoard = cloneBoard(board);
      nextBoard[from.r][from.c] = null;
      nextBoard[step.to.r][step.to.c] = step.resultingPiece;
      const nextPending = [...pending, step.captured];
      const followUps = getRawCaptureStepsForPiece(nextBoard, step.to, step.resultingPiece, nextPending);
      return {
        from,
        to: step.to,
        captured: step.captured,
        resultingPiece: step.resultingPiece,
        continues: followUps.length > 0
      };
    });

    const anyContinues = evaluated.some((e) => e.continues);
    for (const item of evaluated) {
      if (!anyContinues || item.continues) {
        finalSteps.push(item);
      }
    }
  }

  return finalSteps;
}

function getQuietStepsForPiece(board: ShashkaPiece[][], from: ShashkaCoord, piece: ShashkaPiece): ShashkaCoord[] {
  const color = pieceColor(piece);
  if (!color) return [];
  const targets: ShashkaCoord[] = [];

  if (!isDamka(piece)) {
    const dr = color === 'w' ? -1 : 1;
    for (const dc of [-1, 1]) {
      const nr = from.r + dr;
      const nc = from.c + dc;
      if (isInside(nr, nc) && board[nr][nc] === null) {
        targets.push({ r: nr, c: nc });
      }
    }
    return targets;
  }

  for (const [dr, dc] of ALL_DIRS) {
    let nr = from.r + dr;
    let nc = from.c + dc;
    while (isInside(nr, nc) && board[nr][nc] === null) {
      targets.push({ r: nr, c: nc });
      nr += dr;
      nc += dc;
    }
  }

  return targets;
}

export function getLegalShashkaSteps(state: ShashkaState): ShashkaLegalStep[] {
  if (state.status !== 'active') return [];

  if (state.chainSquare) {
    const piece = state.board[state.chainSquare.r][state.chainSquare.c];
    if (!piece || pieceColor(piece) !== state.turn) return [];
    return getFilteredCaptureStepsForPiece(
      state.board,
      state.chainSquare,
      piece,
      state.pendingCaptures
    ).map((step) => ({
      from: coordToSquare(step.from),
      to: coordToSquare(step.to),
      isCapture: true,
      capturedSquare: coordToSquare(step.captured)
    }));
  }

  const captures: ShashkaLegalStep[] = [];
  for (let r = 0; r < 8; r++) {
    for (let c = 0; c < 8; c++) {
      const piece = state.board[r][c];
      if (pieceColor(piece) !== state.turn) continue;
      const steps = getFilteredCaptureStepsForPiece(state.board, { r, c }, piece, []);
      for (const s of steps) {
        captures.push({
          from: coordToSquare(s.from),
          to: coordToSquare(s.to),
          isCapture: true,
          capturedSquare: coordToSquare(s.captured)
        });
      }
    }
  }

  if (captures.length > 0) return captures;

  const quiet: ShashkaLegalStep[] = [];
  for (let r = 0; r < 8; r++) {
    for (let c = 0; c < 8; c++) {
      const piece = state.board[r][c];
      if (pieceColor(piece) !== state.turn) continue;
      const targets = getQuietStepsForPiece(state.board, { r, c }, piece);
      for (const to of targets) {
        quiet.push({
          from: coordToSquare({ r, c }),
          to: coordToSquare(to),
          isCapture: false
        });
      }
    }
  }
  return quiet;
}

export function applyShashkaStep(
  state: ShashkaState,
  fromSq: string,
  toSq: string
): { state: ShashkaState; turnEnded: boolean; captured: boolean } | null {
  if (state.status !== 'active') return null;
  const from = squareToCoord(fromSq);
  const to = squareToCoord(toSq);
  if (!from || !to) return null;

  const legal = getLegalShashkaSteps(state);
  const match = legal.find((m) => m.from === fromSq && m.to === toSq);
  if (!match) return null;

  const nextBoard = cloneBoard(state.board);
  const movingPiece = nextBoard[from.r][from.c];
  if (!movingPiece) return null;

  nextBoard[from.r][from.c] = null;
  const newPiece = promotePiece(movingPiece, to.r);
  nextBoard[to.r][to.c] = newPiece;

  const moves: MoveRecord[] = [...state.moves];
  const sep = match.isCapture ? ':' : '-';
  const notation = `${fromSq}${sep}${toSq}`;

  if (match.isCapture && match.capturedSquare) {
    const capCoord = squareToCoord(match.capturedSquare)!;
    const pending = [...state.pendingCaptures, capCoord];
    const followUps = getFilteredCaptureStepsForPiece(nextBoard, to, newPiece, pending);

    moves.push({
      ply: moves.length + 1,
      color: state.turn,
      notation,
      from: fromSq,
      to: toSq,
      captured: true
    });

    if (followUps.length > 0) {
      return {
        state: {
          ...state,
          board: nextBoard,
          chainSquare: to,
          pendingCaptures: pending,
          damkaQuietPlies: 0,
          moves
        },
        turnEnded: false,
        captured: true
      };
    }

    // Turn finished after capture: remove all captured pieces
    for (const p of pending) {
      nextBoard[p.r][p.c] = null;
    }

    return {
      state: finalizeTurn(state, nextBoard, moves, true, false),
      turnEnded: true,
      captured: true
    };
  }

  // Quiet move
  moves.push({
    ply: moves.length + 1,
    color: state.turn,
    notation,
    from: fromSq,
    to: toSq,
    captured: false
  });

  const isQuietDamkaMove = isDamka(movingPiece);
  return {
    state: finalizeTurn(state, nextBoard, moves, false, isQuietDamkaMove),
    turnEnded: true,
    captured: false
  };
}

function finalizeTurn(
  prevState: ShashkaState,
  board: ShashkaPiece[][],
  moves: MoveRecord[],
  hadCapture: boolean,
  isQuietDamkaMove: boolean
): ShashkaState {
  const nextTurn: PlayerColor = prevState.turn === 'w' ? 'b' : 'w';
  const damkaQuietPlies = !hadCapture && isQuietDamkaMove ? prevState.damkaQuietPlies + 1 : 0;
  const sig = boardSignature(board, nextTurn);
  const historyCounts = {
    ...prevState.historyCounts,
    [sig]: (prevState.historyCounts[sig] ?? 0) + 1
  };

  let nextState: ShashkaState = {
    ...prevState,
    board,
    turn: nextTurn,
    chainSquare: null,
    pendingCaptures: [],
    damkaQuietPlies,
    historyCounts,
    moves,
    status: 'active',
    endReason: undefined
  };

  // Count pieces for nextTurn
  let oppPieces = 0;
  for (let r = 0; r < 8; r++) {
    for (let c = 0; c < 8; c++) {
      if (pieceColor(board[r][c]) === nextTurn) oppPieces++;
    }
  }

  const winnerStatus: GameStatus = prevState.turn === 'w' ? 'white_wins' : 'black_wins';

  if (oppPieces === 0) {
    return { ...nextState, status: winnerStatus, endReason: 'no_pieces' };
  }

  if (getLegalShashkaSteps(nextState).length === 0) {
    return { ...nextState, status: winnerStatus, endReason: 'no_moves' };
  }

  if (historyCounts[sig] >= 3) {
    return { ...nextState, status: 'draw', endReason: 'threefold_repetition' };
  }

  if (damkaQuietPlies >= 30) {
    return { ...nextState, status: 'draw', endReason: 'shashka_draw_rule' };
  }

  return nextState;
}

export interface ShashkaFullTurn {
  steps: Array<{ from: string; to: string }>;
  resultState: ShashkaState;
}

/** Enumerates all complete legal turns (expanding multi-jumps) for AI search. */
export function getLegalShashkaFullTurns(state: ShashkaState): ShashkaFullTurn[] {
  if (state.status !== 'active') return [];
  const firstSteps = getLegalShashkaSteps(state);
  const turns: ShashkaFullTurn[] = [];

  function expand(current: ShashkaState, acc: Array<{ from: string; to: string }>) {
    const steps = getLegalShashkaSteps(current);
    for (const step of steps) {
      const applied = applyShashkaStep(current, step.from, step.to);
      if (!applied) continue;
      const nextAcc = [...acc, { from: step.from, to: step.to }];
      if (applied.turnEnded || applied.state.status !== 'active') {
        turns.push({ steps: nextAcc, resultState: applied.state });
      } else {
        expand(applied.state, nextAcc);
      }
    }
  }

  for (const step of firstSteps) {
    const applied = applyShashkaStep(state, step.from, step.to);
    if (!applied) continue;
    const acc = [{ from: step.from, to: step.to }];
    if (applied.turnEnded || applied.state.status !== 'active') {
      turns.push({ steps: acc, resultState: applied.state });
    } else {
      expand(applied.state, acc);
    }
  }

  return turns;
}

export function isPromotionRow(color: PlayerColor, square: string): boolean {
  const c = squareToCoord(square);
  return c ? c.r === promotionRow(color) : false;
}
