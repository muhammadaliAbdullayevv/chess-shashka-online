'use client';

import React from 'react';
import { ShashkaPiece } from '@cso/game-core';

export function ShashkaPieceSvg({ piece }: { piece: Exclude<ShashkaPiece, null> }) {
  const isWhite = piece === 'w' || piece === 'W';
  const damka = piece === 'W' || piece === 'B';
  const uid = isWhite ? 'w' : 'b';

  return (
    <svg viewBox="0 0 100 100" className="w-[82%] h-[82%] drop-shadow-[0_4px_5px_rgba(0,0,0,0.65)] select-none">
      <defs>
        <radialGradient id={`disc-top-${uid}`} cx="36%" cy="30%" r="70%">
          {isWhite ? (
            <>
              <stop offset="0%" stopColor="#fffdf7" />
              <stop offset="55%" stopColor="#e8dfd0" />
              <stop offset="100%" stopColor="#b9ab94" />
            </>
          ) : (
            <>
              <stop offset="0%" stopColor="#464d5b" />
              <stop offset="52%" stopColor="#1e232c" />
              <stop offset="100%" stopColor="#0b0d12" />
            </>
          )}
        </radialGradient>
        <linearGradient id={`disc-rim-${uid}`} x1="0" y1="0" x2="0" y2="1">
          {isWhite ? (
            <>
              <stop offset="0%" stopColor="#cfc2ad" />
              <stop offset="100%" stopColor="#8a7c67" />
            </>
          ) : (
            <>
              <stop offset="0%" stopColor="#262c37" />
              <stop offset="100%" stopColor="#06080b" />
            </>
          )}
        </linearGradient>
        <linearGradient id="brass-crown" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stopColor="#f5de8a" />
          <stop offset="50%" stopColor="#cfa74a" />
          <stop offset="100%" stopColor="#8f6b23" />
        </linearGradient>
      </defs>

      {/* 3D thickness rim */}
      <ellipse cx="50" cy="55" rx="41" ry="39" fill={`url(#disc-rim-${uid})`} />
      {/* Main disc body */}
      <circle
        cx="50"
        cy="48"
        r="40"
        fill={`url(#disc-top-${uid})`}
        stroke={isWhite ? '#9c8f79' : '#3a4252'}
        strokeWidth="1.8"
      />
      {/* Lathe-turned concentric grooves */}
      <circle
        cx="50"
        cy="48"
        r="32"
        fill="none"
        stroke={isWhite ? 'rgba(110,95,72,0.38)' : 'rgba(255,255,255,0.12)'}
        strokeWidth="2.2"
      />
      <circle
        cx="50"
        cy="48"
        r="23"
        fill="none"
        stroke={isWhite ? 'rgba(255,255,255,0.72)' : 'rgba(0,0,0,0.55)'}
        strokeWidth="1.6"
      />
      <circle
        cx="50"
        cy="48"
        r="14"
        fill="none"
        stroke={isWhite ? 'rgba(110,95,72,0.34)' : 'rgba(255,255,255,0.1)'}
        strokeWidth="1.8"
      />

      {damka && (
        <g transform="translate(50,48)">
          <circle cx="0" cy="0" r="17" fill="rgba(12,15,20,0.45)" stroke="url(#brass-crown)" strokeWidth="1.5" />
          <path
            d="M-10,6 L-12,-4 L-5,1 L0,-8 L5,1 L12,-4 L10,6 Z"
            fill="url(#brass-crown)"
            stroke="#594112"
            strokeWidth="0.9"
            strokeLinejoin="round"
          />
          <rect x="-10" y="7" width="20" height="2.6" rx="1" fill="url(#brass-crown)" />
        </g>
      )}
    </svg>
  );
}

export function ChessPieceSvg({ type, color }: { type: 'p' | 'n' | 'b' | 'r' | 'q' | 'k'; color: 'w' | 'b' }) {
  const isWhite = color === 'w';
  const gradId = `cp-${color}-${type}`;
  const stroke = isWhite ? '#3b3328' : '#0a0c10';
  const detailStroke = isWhite ? '#7a6c56' : '#808b9e';

  return (
    <svg viewBox="0 0 45 45" className="w-[86%] h-[86%] drop-shadow-[0_4px_4px_rgba(0,0,0,0.62)] select-none">
      <defs>
        <linearGradient id={gradId} x1="0" y1="0" x2="1" y2="1">
          {isWhite ? (
            <>
              <stop offset="0%" stopColor="#fffdf7" />
              <stop offset="55%" stopColor="#ebe1cf" />
              <stop offset="100%" stopColor="#bfb198" />
            </>
          ) : (
            <>
              <stop offset="0%" stopColor="#434b5a" />
              <stop offset="50%" stopColor="#1e232d" />
              <stop offset="100%" stopColor="#090b0f" />
            </>
          )}
        </linearGradient>
      </defs>

      {type === 'p' && (
        <g stroke={stroke} strokeWidth="1.4" strokeLinecap="round" strokeLinejoin="round">
          <path
            d="M22.5,9 C19.5,9 17.5,11.2 17.5,14 C17.5,15.8 18.4,17.4 19.8,18.2 C16.6,19.7 15,23.2 15,27.5 C15,29.7 16,31.4 17.2,32.5 L12.5,36.5 C11.5,37.4 12,39 13.4,39 L31.6,39 C33,39 33.5,37.4 32.5,36.5 L27.8,32.5 C29,31.4 30,29.7 30,27.5 C30,23.2 28.4,19.7 25.2,18.2 C26.6,17.4 27.5,15.8 27.5,14 C27.5,11.2 25.5,9 22.5,9 Z"
            fill={`url(#${gradId})`}
          />
          <path d="M16.5,32.5 L28.5,32.5" stroke={detailStroke} strokeWidth="1.1" />
        </g>
      )}

      {type === 'r' && (
        <g stroke={stroke} strokeWidth="1.4" strokeLinecap="round" strokeLinejoin="round" fill={`url(#${gradId})`}>
          <path d="M9,39 L36,39 L36,36 L9,36 Z" />
          <path d="M12,36 L12,32 L33,32 L33,36 Z" />
          <path d="M11,14 L11,9 L15,9 L15,11.5 L20,11.5 L20,9 L25,9 L25,11.5 L30,11.5 L30,9 L34,9 L34,14" />
          <path d="M34,14 L31,17 L14,17 L11,14" />
          <path d="M31,17 L31,29.5 L14,29.5 L14,17" />
          <path d="M31,29.5 L32.5,32 L12.5,32 L14,29.5" />
          <path d="M14,29.5 L31,29.5" stroke={detailStroke} strokeWidth="1.1" />
        </g>
      )}

      {type === 'n' && (
        <g stroke={stroke} strokeWidth="1.4" strokeLinecap="round" strokeLinejoin="round">
          <path
            d="M22,10 C32.5,11 38.5,18 38,39 L15,39 C15,30 25,32.5 23,18 C21,20 18.5,22 15,24 C14.5,24.4 13.5,24.4 12.8,23.8 C11.8,22.9 11.4,21.4 12.4,20.2 C13.5,18.8 14.5,16.8 15,14.5 C15.4,12.5 17,10.5 20,10 L21,7.5 C21.8,8.5 22.5,9.2 22,10 Z"
            fill={`url(#${gradId})`}
          />
          <circle cx="17.5" cy="15.5" r="0.9" fill={detailStroke} stroke="none" />
          <path d="M24,13.5 C29,15 33,20.5 33.5,35.5" fill="none" stroke={detailStroke} strokeWidth="1.1" />
          <path d="M12,39 L38,39" stroke={stroke} strokeWidth="1.6" />
        </g>
      )}

      {type === 'b' && (
        <g stroke={stroke} strokeWidth="1.4" strokeLinecap="round" strokeLinejoin="round">
          <path
            d="M9,36 C12.4,35 19.1,36.4 22.5,34 C25.9,36.4 32.6,35 36,36 C36,36 37.6,36.5 39,38 C38.3,39 37.4,39 36,38.5 C32.6,37.5 25.9,39 22.5,37.5 C19.1,39 12.4,37.5 9,38.5 C7.6,39 6.7,39 6,38 C7.4,36.5 9,36 9,36 Z"
            fill={`url(#${gradId})`}
          />
          <path
            d="M15,32 C17.5,34.5 27.5,34.5 30,32 C30.5,30.5 30,30 30,30 C30,27.5 27.5,26 27.5,26 C33,24.5 33.5,14.5 22.5,10.5 C11.5,14.5 12,24.5 17.5,26 C17.5,26 15,27.5 15,30 C15,30 14.5,30.5 15,32 Z"
            fill={`url(#${gradId})`}
          />
          <circle cx="22.5" cy="8" r="2.3" fill={`url(#${gradId})`} />
          <path d="M17.5,26 L27.5,26 M15,30 L30,30 M22.5,15.5 L22.5,20.5 M20,18 L25,18" fill="none" stroke={detailStroke} strokeWidth="1.2" />
        </g>
      )}

      {type === 'q' && (
        <g stroke={stroke} strokeWidth="1.35" strokeLinecap="round" strokeLinejoin="round" fill={`url(#${gradId})`}>
          <circle cx="6" cy="12" r="2.2" />
          <circle cx="14" cy="9" r="2.2" />
          <circle cx="22.5" cy="8" r="2.4" />
          <circle cx="31" cy="9" r="2.2" />
          <circle cx="39" cy="12" r="2.2" />
          <path d="M9,26 C17.5,24.5 30,24.5 36,26 L38.5,13.5 L31,25 L30.7,10.9 L25.5,24.5 L22.5,10 L19.5,24.5 L14.3,10.9 L14,25 L6.5,13.5 L9,26 Z" />
          <path d="M9,26 C9,28 10.5,28 11.5,30 C12.5,31.5 12.5,31 12,33.5 C10.5,34.5 11,36 11,36 C9.5,37.5 11.5,38.5 11.5,38.5 C18,39.5 27,39.5 33.5,38.5 C33.5,38.5 35,37.5 33.5,36 C33.5,36 34.5,34.5 33,33.5 C32.5,31 32.5,31.5 33.5,30 C34.5,28 36,28 36,26 C27.5,24.5 17.5,24.5 9,26 Z" />
          <path d="M11.5,30 C15,29 30,29 33.5,30 M12,33.5 C18,32.5 27,32.5 33,33.5" fill="none" stroke={detailStroke} strokeWidth="1.1" />
        </g>
      )}

      {type === 'k' && (
        <g stroke={stroke} strokeWidth="1.4" strokeLinecap="round" strokeLinejoin="round" fill={`url(#${gradId})`}>
          <path d="M22.5,11.6 L22.5,6 M20,8 L25,8" fill="none" stroke={isWhite ? '#cfa74a' : '#d4af37'} strokeWidth="2" />
          <path d="M22.5,25 C22.5,25 27,17.5 25.5,14.5 C25.5,14.5 24.5,12 22.5,12 C20.5,12 19.5,14.5 19.5,14.5 C18,17.5 22.5,25 22.5,25 Z" />
          <path d="M11.5,37 C17,40.5 27,40.5 32.5,37 L32.5,30 C32.5,30 41.5,25.5 38.5,19.5 C34.5,13 25,16 22.5,23.5 L22.5,27 L22.5,23.5 C19,16 9.5,13 6.5,19.5 C3.5,25.5 11.5,29.5 11.5,29.5 L11.5,37 Z" />
          <path d="M11.5,30 C17,27 27,27 32.5,30 M11.5,33.5 C17,30.5 27,30.5 32.5,33.5 M11.5,37 C17,34 27,34 32.5,37" fill="none" stroke={detailStroke} strokeWidth="1.1" />
        </g>
      )}
    </svg>
  );
}
