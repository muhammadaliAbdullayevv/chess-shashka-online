'use client';

import React, { useMemo } from 'react';
import { Chess } from 'chess.js';
import type { GameType, PlayerColor, ShashkaState } from '@cso/game-core';
import { ChessPieceSvg, ShashkaPieceSvg } from './Pieces';

const FILES = ['a', 'b', 'c', 'd', 'e', 'f', 'g', 'h'];

interface BoardViewProps {
  gameType: GameType;
  chessFen?: string;
  shashkaState?: ShashkaState;
  orientation: PlayerColor;
  selectedSquare: string | null;
  legalTargets: string[];
  lastMove?: { from: string; to: string } | null;
  hintMove?: { from: string; to: string } | null;
  inCheckColor?: PlayerColor | null;
  onSquareClick: (sq: string) => void;
}

export function BoardView({
  gameType,
  chessFen,
  shashkaState,
  orientation,
  selectedSquare,
  legalTargets,
  lastMove,
  hintMove,
  inCheckColor,
  onSquareClick
}: BoardViewProps) {
  const legalSet = useMemo(() => new Set(legalTargets), [legalTargets]);

  const chessBoard = useMemo(() => {
    if (gameType !== 'chess' || !chessFen) return null;
    const chess = new Chess(chessFen);
    return chess.board();
  }, [gameType, chessFen]);

  const rows = orientation === 'w' ? [0, 1, 2, 3, 4, 5, 6, 7] : [7, 6, 5, 4, 3, 2, 1, 0];
  const cols = orientation === 'w' ? [0, 1, 2, 3, 4, 5, 6, 7] : [7, 6, 5, 4, 3, 2, 1, 0];

  const isChess = gameType === 'chess';

  return (
    <div
      className={`${
        isChess ? 'wood-frame-chess' : 'wood-frame-checkers'
      } relative p-2.5 sm:p-3.5 rounded-[22px] select-none w-full max-w-[540px] mx-auto border border-[#3a2414]`}
    >
      <div className="relative aspect-square w-full grid grid-cols-8 grid-rows-8 rounded-[12px] overflow-hidden border border-black/50 shadow-inner">
        {rows.map((r, displayR) =>
          cols.map((c, displayC) => {
            const sq = `${FILES[c]}${8 - r}`;
            const isLight = (r + c) % 2 === 0;
            const isSelected = selectedSquare === sq;
            const isLegal = legalSet.has(sq);
            const isLast = lastMove && (lastMove.from === sq || lastMove.to === sq);
            const isHint = hintMove && (hintMove.from === sq || hintMove.to === sq);

            const chessCell = chessBoard ? chessBoard[r][c] : null;
            const shashkaCell = shashkaState ? shashkaState.board[r][c] : null;
            const hasPiece = Boolean(chessCell || shashkaCell);
            const isKingChecked =
              isChess && inCheckColor && chessCell?.type === 'k' && chessCell.color === inCheckColor;

            const sqClass = isChess
              ? isLight
                ? 'wood-sq-light-chess'
                : 'wood-sq-dark-chess'
              : isLight
                ? 'wood-sq-light-checkers'
                : 'wood-sq-dark-checkers';

            return (
              <button
                key={sq}
                type="button"
                onClick={() => onSquareClick(sq)}
                aria-label={sq}
                className={`relative flex items-center justify-center transition-all duration-150 focus:outline-none ${sqClass}`}
              >
                {isLast && (
                  <span
                    className={`absolute inset-0 pointer-events-none ${
                      isChess ? 'bg-[#F5B923]/30' : 'bg-[#00C878]/30'
                    }`}
                  />
                )}

                {isSelected && (
                  <span
                    className={`absolute inset-0 pointer-events-none ${
                      isChess
                        ? 'bg-[#FFD34D]/35 ring-2 ring-inset ring-[#FFD34D] shadow-[inset_0_0_18px_rgba(255,211,77,0.75)]'
                        : 'bg-[#19E68C]/35 ring-2 ring-inset ring-[#19E68C] shadow-[inset_0_0_18px_rgba(25,230,140,0.75)]'
                    }`}
                  />
                )}

                {isHint && !isSelected && (
                  <span
                    className={`absolute inset-0 pointer-events-none animate-pulse ${
                      isChess
                        ? 'bg-[#FFD34D]/35 ring-2 ring-inset ring-[#FFD34D]'
                        : 'bg-[#19E68C]/40 ring-2 ring-inset ring-[#19E68C]'
                    }`}
                  />
                )}

                {isKingChecked && (
                  <span className="absolute inset-0 bg-[#FF5268]/55 ring-2 ring-inset ring-[#FF5268] pointer-events-none" />
                )}

                {displayC === 0 && (
                  <span
                    className={`absolute top-0.5 left-1 text-[9px] sm:text-[10px] font-bold pointer-events-none ${
                      isLight ? 'text-[#5b3416]/85' : 'text-[#f3deb3]/85'
                    }`}
                  >
                    {8 - r}
                  </span>
                )}
                {displayR === 7 && (
                  <span
                    className={`absolute bottom-0.5 right-1 text-[9px] sm:text-[10px] font-bold pointer-events-none ${
                      isLight ? 'text-[#5b3416]/85' : 'text-[#f3deb3]/85'
                    }`}
                  >
                    {FILES[c]}
                  </span>
                )}

                {chessCell && (
                  <div className="w-[88%] h-[88%] z-10 pointer-events-none transition-transform duration-150">
                    <ChessPieceSvg type={chessCell.type} color={chessCell.color} />
                  </div>
                )}

                {shashkaCell && (
                  <div className="w-[88%] h-[88%] z-10 pointer-events-none transition-transform duration-150">
                    <ShashkaPieceSvg piece={shashkaCell} />
                  </div>
                )}

                {isLegal && !hasPiece && (
                  <span
                    className={`w-[30%] h-[30%] rounded-full z-20 pointer-events-none ${
                      isChess
                        ? 'bg-[#FFD34D]/80 shadow-[0_0_12px_rgba(255,211,77,0.85)]'
                        : 'bg-[#19E68C]/85 shadow-[0_0_12px_rgba(25,230,140,0.85)]'
                    }`}
                  />
                )}

                {isLegal && hasPiece && (
                  <span
                    className={`absolute inset-1 rounded-full border-[3.5px] z-20 pointer-events-none ${
                      isChess
                        ? 'border-[#FFD34D]/90 shadow-[0_0_14px_rgba(255,211,77,0.75)]'
                        : 'border-[#19E68C]/90 shadow-[0_0_14px_rgba(25,230,140,0.75)]'
                    }`}
                  />
                )}
              </button>
            );
          })
        )}
      </div>
    </div>
  );
}
