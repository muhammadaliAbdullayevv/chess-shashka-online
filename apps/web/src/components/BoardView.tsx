'use client';

import React, { useMemo, useState } from 'react';
import { Chess } from 'chess.js';
import {
  coordToSquare,
  GameType,
  getLegalChessMoves,
  getLegalShashkaSteps,
  PlayerColor,
  ShashkaPiece,
  ShashkaState
} from '@cso/game-core';
import { ChessPieceSvg, ShashkaPieceSvg } from './Pieces';

interface BoardViewProps {
  gameType: GameType;
  orientation: PlayerColor;
  turn: PlayerColor;
  canInteract: boolean;
  lastMove?: { from: string; to: string } | null;
  chessFen?: string;
  chessInCheck?: boolean;
  shashkaState?: {
    board: ShashkaPiece[][];
    chainSquare: { r: number; c: number } | null;
    pendingCaptures: Array<{ r: number; c: number }>;
  };
  onMove: (from: string, to: string, promotion?: 'q' | 'r' | 'b' | 'n') => void;
}

const FILES = ['a', 'b', 'c', 'd', 'e', 'f', 'g', 'h'];

export function BoardView({
  gameType,
  orientation,
  turn,
  canInteract,
  lastMove,
  chessFen,
  chessInCheck,
  shashkaState,
  onMove
}: BoardViewProps) {
  const [selected, setSelected] = useState<string | null>(null);
  const [promoPending, setPromoPending] = useState<{ from: string; to: string } | null>(null);

  const chessBoard = useMemo(() => {
    if (gameType !== 'chess' || !chessFen) return null;
    const c = new Chess(chessFen);
    return c.board();
  }, [gameType, chessFen]);

  const legalTargets = useMemo(() => {
    const map = new Map<string, { isCapture: boolean; needsPromo?: boolean }>();
    if (!canInteract) return map;

    if (gameType === 'chess' && chessFen && selected) {
      const moves = getLegalChessMoves(chessFen, selected);
      for (const m of moves) {
        const existing = map.get(m.to);
        map.set(m.to, {
          isCapture: m.isCapture || Boolean(existing?.isCapture),
          needsPromo: Boolean(m.promotion) || Boolean(existing?.needsPromo)
        });
      }
      return map;
    }

    if (gameType === 'shashka' && shashkaState) {
      const fullState: ShashkaState = {
        variant: 'uzbekistan_ru',
        board: shashkaState.board,
        turn,
        chainSquare: shashkaState.chainSquare,
        pendingCaptures: shashkaState.pendingCaptures,
        damkaQuietPlies: 0,
        historyCounts: {},
        moves: [],
        status: 'active'
      };
      const activeFrom = shashkaState.chainSquare
        ? coordToSquare(shashkaState.chainSquare)
        : selected;
      if (!activeFrom) return map;
      const steps = getLegalShashkaSteps(fullState).filter((s) => s.from === activeFrom);
      for (const s of steps) {
        map.set(s.to, { isCapture: s.isCapture });
      }
    }

    return map;
  }, [canInteract, gameType, chessFen, shashkaState, selected, turn]);

  const mandatorySources = useMemo(() => {
    const set = new Set<string>();
    if (!canInteract || gameType !== 'shashka' || !shashkaState) return set;
    const fullState: ShashkaState = {
      variant: 'uzbekistan_ru',
      board: shashkaState.board,
      turn,
      chainSquare: shashkaState.chainSquare,
      pendingCaptures: shashkaState.pendingCaptures,
      damkaQuietPlies: 0,
      historyCounts: {},
      moves: [],
      status: 'active'
    };
    const steps = getLegalShashkaSteps(fullState);
    for (const s of steps) {
      if (s.isCapture) set.add(s.from);
    }
    return set;
  }, [canInteract, gameType, shashkaState, turn]);

  const effectiveSelected =
    gameType === 'shashka' && shashkaState?.chainSquare
      ? coordToSquare(shashkaState.chainSquare)
      : selected;

  function handleSquareClick(sq: string, pieceColor: PlayerColor | null) {
    if (!canInteract) return;

    if (effectiveSelected && legalTargets.has(sq)) {
      const info = legalTargets.get(sq)!;
      if (gameType === 'chess' && info.needsPromo) {
        setPromoPending({ from: effectiveSelected, to: sq });
        return;
      }
      onMove(effectiveSelected, sq);
      setSelected(null);
      return;
    }

    if (gameType === 'shashka' && shashkaState?.chainSquare) {
      return; // Must finish chain capture from chainSquare
    }

    if (pieceColor === turn) {
      setSelected(sq === selected ? null : sq);
    } else {
      setSelected(null);
    }
  }

  const rows = orientation === 'w' ? [0, 1, 2, 3, 4, 5, 6, 7] : [7, 6, 5, 4, 3, 2, 1, 0];
  const cols = orientation === 'w' ? [0, 1, 2, 3, 4, 5, 6, 7] : [7, 6, 5, 4, 3, 2, 1, 0];

  return (
    <div className="relative board-frame rounded-xl p-3 sm:p-4 select-none">
      {/* Top coordinates */}
      <div className="grid grid-cols-8 px-4 pb-1 text-[11px] font-medium tracking-wider text-[#b7a98a]/75 text-center">
        {cols.map((c) => (
          <span key={`top-${c}`}>{FILES[c]}</span>
        ))}
      </div>

      <div className="flex items-stretch">
        {/* Left rank coordinates */}
        <div className="grid grid-rows-8 pr-1.5 text-[11px] font-medium text-[#b7a98a]/75 items-center">
          {rows.map((r) => (
            <span key={`left-${r}`}>{8 - r}</span>
          ))}
        </div>

        {/* 8x8 Natural Maple & Walnut Board */}
        <div className="relative w-full aspect-square grid grid-cols-8 grid-rows-8 rounded-sm overflow-hidden ring-1 ring-[#362012]/70 shadow-inner">
          {rows.map((r) =>
            cols.map((c) => {
              const sq = `${FILES[c]}${8 - r}`;
              const isDark = (r + c) % 2 === 1;
              const isSelected = effectiveSelected === sq;
              const isLast = lastMove?.from === sq || lastMove?.to === sq;
              const target = legalTargets.get(sq);
              const isMandatorySource = mandatorySources.has(sq);

              let pieceNode: React.ReactNode = null;
              let sqPieceColor: PlayerColor | null = null;
              let isKingInCheck = false;

              if (gameType === 'chess' && chessBoard) {
                const cp = chessBoard[r][c];
                if (cp) {
                  sqPieceColor = cp.color;
                  pieceNode = <ChessPieceSvg type={cp.type} color={cp.color} />;
                  if (chessInCheck && cp.type === 'k' && cp.color === turn) {
                    isKingInCheck = true;
                  }
                }
              } else if (gameType === 'shashka' && shashkaState) {
                const sp = shashkaState.board[r][c];
                const isCapturedGhost = shashkaState.pendingCaptures.some((p) => p.r === r && p.c === c);
                if (sp) {
                  sqPieceColor = sp === 'w' || sp === 'W' ? 'w' : 'b';
                  pieceNode = (
                    <div className={`w-full h-full flex items-center justify-center ${isCapturedGhost ? 'opacity-35 scale-90' : ''}`}>
                      <ShashkaPieceSvg piece={sp} />
                    </div>
                  );
                }
              }

              return (
                <button
                  key={sq}
                  type="button"
                  onClick={() => handleSquareClick(sq, sqPieceColor)}
                  onDragOver={(e) => {
                    if (target) e.preventDefault();
                  }}
                  onDrop={(e) => {
                    e.preventDefault();
                    const fromSq = e.dataTransfer.getData('text/plain');
                    if (fromSq && legalTargets.has(sq)) {
                      const info = legalTargets.get(sq)!;
                      if (gameType === 'chess' && info.needsPromo) {
                        setPromoPending({ from: fromSq, to: sq });
                      } else {
                        onMove(fromSq, sq);
                        setSelected(null);
                      }
                    }
                  }}
                  className={`relative flex items-center justify-center transition-all ${
                    isDark ? 'wood-dark' : 'wood-light'
                  } ${canInteract && (sqPieceColor === turn || target) ? 'cursor-pointer' : 'cursor-default'}`}
                >
                  {isLast && (
                    <span className="absolute inset-0 bg-[#f59e0b]/25 pointer-events-none" />
                  )}
                  {isSelected && (
                    <span className="absolute inset-0 bg-[#22a06b]/30 ring-2 ring-inset ring-[#167a50] pointer-events-none" />
                  )}
                  {isKingInCheck && (
                    <span className="absolute inset-0 bg-[radial-gradient(circle,rgba(239,68,68,0.8)_0%,rgba(185,28,28,0.35)_65%,transparent_100%)] pointer-events-none" />
                  )}
                  {isMandatorySource && !isSelected && (
                    <span className="absolute inset-1 rounded-full ring-2 ring-[#f59e0b]/80 pointer-events-none" />
                  )}

                  {pieceNode && (
                    <div
                      draggable={canInteract && sqPieceColor === turn}
                      onDragStart={(e) => {
                        if (!canInteract || sqPieceColor !== turn) return;
                        setSelected(sq);
                        e.dataTransfer.setData('text/plain', sq);
                      }}
                      className="relative z-10 w-full h-full flex items-center justify-center"
                    >
                      {pieceNode}
                    </div>
                  )}

                  {target && !target.isCapture && (
                    <span className="relative z-20 w-3.5 h-3.5 rounded-full bg-[#167a50]/90 shadow-[0_0_8px_rgba(34,160,107,0.6)] pointer-events-none" />
                  )}
                  {target && target.isCapture && (
                    <span className="absolute inset-1 z-20 rounded-full border-[3px] border-[#22a06b]/95 shadow-[0_0_10px_rgba(34,160,107,0.5)] pointer-events-none" />
                  )}
                </button>
              );
            })
          )}

          {/* Chess Pawn Promotion Picker */}
          {promoPending && (
            <div className="absolute inset-0 z-30 bg-black/75 backdrop-blur-xs flex items-center justify-center">
              <div className="bg-[#161c26] border border-[#d4af37]/50 rounded-xl p-3 flex items-center gap-2 shadow-2xl">
                {(['q', 'r', 'b', 'n'] as const).map((p) => (
                  <button
                    key={p}
                    type="button"
                    onClick={() => {
                      onMove(promoPending.from, promoPending.to, p);
                      setPromoPending(null);
                      setSelected(null);
                    }}
                    className="w-14 h-14 rounded-lg bg-[#232b38] hover:bg-[#2f3a4b] border border-[#d4af37]/30 p-1.5 cursor-pointer"
                  >
                    <ChessPieceSvg type={p} color={turn} />
                  </button>
                ))}
              </div>
            </div>
          )}
        </div>

        {/* Right rank coordinates */}
        <div className="grid grid-rows-8 pl-1.5 text-[11px] font-medium text-[#b7a98a]/75 items-center">
          {rows.map((r) => (
            <span key={`right-${r}`}>{8 - r}</span>
          ))}
        </div>
      </div>

      {/* Bottom coordinates */}
      <div className="grid grid-cols-8 px-4 pt-1 text-[11px] font-medium tracking-wider text-[#b7a98a]/75 text-center">
        {cols.map((c) => (
          <span key={`bot-${c}`}>{FILES[c]}</span>
        ))}
      </div>
    </div>
  );
}
