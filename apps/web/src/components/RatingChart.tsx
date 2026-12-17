'use client';

import React, { useMemo, useState } from 'react';

export interface RatingPoint {
  date: string;
  chess: number;
  shashka: number;
}

type RangeKey = '7d' | '30d' | '90d' | 'all';

export function RatingChart({ history }: { history: RatingPoint[] }) {
  const [range, setRange] = useState<RangeKey>('30d');

  const points = useMemo(() => {
    const safe = history.length > 0 ? history : [{ date: new Date().toISOString().slice(0, 10), chess: 1200, shashka: 1200 }];
    const cutoffDays = range === '7d' ? 7 : range === '30d' ? 30 : range === '90d' ? 90 : 3650;
    const cutoff = Date.now() - cutoffDays * 86_400_000;
    const filtered = safe.filter((p) => {
      const t = Date.parse(p.date);
      return Number.isNaN(t) || t >= cutoff;
    });
    const list = filtered.length > 0 ? filtered : safe.slice(-1);
    // If only 1 point exists, duplicate it horizontally so a clean line renders
    return list.length === 1 ? [list[0], { ...list[0] }] : list;
  }, [history, range]);

  const width = 460;
  const height = 170;
  const padL = 40;
  const padR = 14;
  const padT = 14;
  const padB = 26;
  const chartW = width - padL - padR;
  const chartH = height - padT - padB;

  const allVals = points.flatMap((p) => [p.chess, p.shashka]);
  const rawMin = Math.min(...allVals);
  const rawMax = Math.max(...allVals);
  const minVal = Math.max(400, Math.floor((rawMin - 100) / 100) * 100);
  const maxVal = Math.max(minVal + 300, Math.ceil((rawMax + 100) / 100) * 100);

  const xAt = (i: number) => padL + (i / Math.max(1, points.length - 1)) * chartW;
  const yAt = (v: number) => padT + chartH - ((v - minVal) / (maxVal - minVal)) * chartH;

  const chessPath = points.map((p, i) => `${i === 0 ? 'M' : 'L'} ${xAt(i).toFixed(1)} ${yAt(p.chess).toFixed(1)}`).join(' ');
  const shashkaPath = points.map((p, i) => `${i === 0 ? 'M' : 'L'} ${xAt(i).toFixed(1)} ${yAt(p.shashka).toFixed(1)}`).join(' ');

  const yTicks = [minVal, Math.round((minVal + maxVal) / 2), maxVal];

  return (
    <div className="gaming-card p-4">
      <div className="flex flex-wrap items-center justify-between gap-2 mb-3">
        <div className="flex items-center gap-4">
          <h3 className="text-sm font-bold text-[#F7F9FF]">Rating Progress</h3>
          <div className="flex items-center gap-3 text-xs text-[#A9B6CC]">
            <span className="inline-flex items-center gap-1.5">
              <span className="w-2.5 h-2.5 rounded-full bg-[#F5B923]" />
              Chess
            </span>
            <span className="inline-flex items-center gap-1.5">
              <span className="w-2.5 h-2.5 rounded-full bg-[#00C878]" />
              Checkers
            </span>
          </div>
        </div>
        <select
          value={range}
          onChange={(e) => setRange(e.target.value as RangeKey)}
          className="bg-[#0B1426] border border-[#263752] text-[#A9B6CC] text-xs font-semibold rounded-xl px-2.5 py-1.5 outline-none"
        >
          <option value="7d">Last 7 Days</option>
          <option value="30d">Last 30 Days</option>
          <option value="90d">Last 90 Days</option>
          <option value="all">All Time</option>
        </select>
      </div>

      <svg viewBox={`0 0 ${width} ${height}`} className="w-full h-auto overflow-visible">
        {yTicks.map((t) => {
          const y = yAt(t);
          return (
            <g key={t}>
              <line x1={padL} y1={y} x2={width - padR} y2={y} stroke="#1C2B43" strokeDasharray="3 3" />
              <text x={padL - 6} y={y + 4} textAnchor="end" fontSize="10" fill="#71819B">
                {t}
              </text>
            </g>
          );
        })}

        <path d={shashkaPath} fill="none" stroke="#00C878" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round" />
        <path d={chessPath} fill="none" stroke="#F5B923" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round" />

        {points.map((p, i) => (
          <g key={`${p.date}-${i}`}>
            <circle cx={xAt(i)} cy={yAt(p.shashka)} r="3.5" fill="#19E68C" stroke="#080F1E" strokeWidth="1.5" />
            <circle cx={xAt(i)} cy={yAt(p.chess)} r="3.5" fill="#FFD34D" stroke="#080F1E" strokeWidth="1.5" />
            {(i === 0 || i === points.length - 1 || i === Math.floor(points.length / 2)) && (
              <text x={xAt(i)} y={height - 6} textAnchor="middle" fontSize="10" fill="#71819B">
                {p.date.slice(5)}
              </text>
            )}
          </g>
        ))}
      </svg>
    </div>
  );
}
