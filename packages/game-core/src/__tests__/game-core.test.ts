import test from 'node:test';
import assert from 'node:assert/strict';
import {
  applyChessMove,
  applyShashkaStep,
  chooseChessBotMove,
  chooseShashkaBotTurn,
  createChessState,
  createShashkaState,
  getLegalShashkaSteps
} from '../index.js';
import { ShashkaPiece, ShashkaState } from '../types.js';

function emptyShashkaState(turn: 'w' | 'b' = 'w'): ShashkaState {
  return {
    variant: 'uzbekistan_ru',
    board: Array.from({ length: 8 }, () => Array<ShashkaPiece>(8).fill(null)),
    turn,
    chainSquare: null,
    pendingCaptures: [],
    damkaQuietPlies: 0,
    historyCounts: {},
    moves: [],
    status: 'active'
  };
}

test('Shashka initial board has 12 white and 12 black pieces on dark squares', () => {
  const s = createShashkaState();
  let white = 0;
  let black = 0;
  for (let r = 0; r < 8; r++) {
    for (let c = 0; c < 8; c++) {
      const p = s.board[r][c];
      if (p === 'w') {
        assert.equal((r + c) % 2, 1);
        white++;
      } else if (p === 'b') {
        assert.equal((r + c) % 2, 1);
        black++;
      }
    }
  }
  assert.equal(white, 12);
  assert.equal(black, 12);
  assert.equal(getLegalShashkaSteps(s).length, 7); // 7 opening moves for white
});

test('Uzbekistan Shashka enforces mandatory capture including backward captures', () => {
  const s = emptyShashkaState('w');
  // White man at d4 (r=4, c=3), black man behind it at c3 (r=5, c=2), empty b2 (r=6, c=1)
  s.board[4][3] = 'w';
  s.board[5][2] = 'b';
  s.board[7][0] = 'b'; // keep black alive after capture
  const legal = getLegalShashkaSteps(s);
  assert.deepEqual(
    legal.map((m) => `${m.from}->${m.to}`),
    ['d4->b2']
  );
  const res = applyShashkaStep(s, 'd4', 'b2');
  if (!res) assert.fail('Expected legal capture');
  assert.equal(res.turnEnded, true);
  assert.equal(res.state.board[5][2], null);
  assert.equal(res.state.board[6][1], 'w');
});

test('Uzbekistan Shashka mid-capture promotion continues as flying Damka', () => {
  const s = emptyShashkaState('w');
  // White man at b6 (r=2, c=1), black man at c7 (r=1, c=2) -> jumps to d8 (r=0, c=3), promotes to Damka,
  // then must fly diagonally to capture black man at f6 (r=2, c=5) landing at g5 (r=3, c=6) or h4 (r=4, c=7)
  s.board[2][1] = 'w';
  s.board[1][2] = 'b';
  s.board[2][5] = 'b';
  s.board[7][0] = 'b';

  const step1 = applyShashkaStep(s, 'b6', 'd8');
  if (!step1) assert.fail('Expected step1');
  assert.equal(step1.turnEnded, false);
  assert.equal(step1.state.board[0][3], 'W'); // promoted immediately!

  const nextSteps = getLegalShashkaSteps(step1.state).map((m) => `${m.from}->${m.to}`);
  assert.ok(nextSteps.includes('d8->g5'));
  assert.ok(nextSteps.includes('d8->h4'));

  const step2 = applyShashkaStep(step1.state, 'd8', 'h4');
  if (!step2) assert.fail('Expected step2');
  assert.equal(step2.turnEnded, true);
  assert.equal(step2.state.board[1][2], null);
  assert.equal(step2.state.board[2][5], null);
  assert.equal(step2.state.board[4][7], 'W');
});

test('Shashka bot selects a legal turn', () => {
  const s = createShashkaState();
  const steps = chooseShashkaBotTurn(s, 'medium');
  if (!steps || steps.length === 0) assert.fail('Expected bot steps');
  const res = applyShashkaStep(s, steps[0].from, steps[0].to);
  assert.ok(res);
});

test('Chess state detects threefold repetition via historyCounts', () => {
  let st = createChessState();
  const cycle: Array<[string, string]> = [
    ['g1', 'f3'], ['g8', 'f6'],
    ['f3', 'g1'], ['f6', 'g8'],
    ['g1', 'f3'], ['g8', 'f6'],
    ['f3', 'g1'], ['f6', 'g8']
  ];
  for (const [f, t] of cycle) {
    const r = applyChessMove(st, f, t);
    if (!r) assert.fail(`Expected move ${f}->${t}`);
    st = r.state;
  }
  assert.equal(st.status, 'draw');
  assert.equal(st.endReason, 'threefold_repetition');
});

test('Shashka expert bot returns within time budget', () => {
  const s = createShashkaState();
  const t0 = Date.now();
  const steps = chooseShashkaBotTurn(s, 'expert');
  const elapsed = Date.now() - t0;
  assert.ok(steps && steps.length > 0);
  assert.ok(elapsed < 1000);
});

test('Chess state validates Fool\'s Mate and bot chooses legal move', () => {
  let c = createChessState();
  c = applyChessMove(c, 'f2', 'f3')!.state;
  c = applyChessMove(c, 'e7', 'e5')!.state;
  c = applyChessMove(c, 'g2', 'g4')!.state;
  c = applyChessMove(c, 'd8', 'h4')!.state;
  assert.equal(c.status, 'black_wins');
  assert.equal(c.endReason, 'checkmate');

  const fresh = createChessState();
  const botMove = chooseChessBotMove(fresh.fen, 'easy');
  if (!botMove) assert.fail('Expected chess bot move');
  assert.ok(applyChessMove(fresh, botMove.from, botMove.to, botMove.promotion));
});
