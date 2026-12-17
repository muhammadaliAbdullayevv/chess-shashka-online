'use client';

import React from 'react';
import { Award, Crown, Flame, Shield, Sparkles, Star, Target, Trophy } from 'lucide-react';

export function GoldCrownLogo({ className = 'w-9 h-9' }: { className?: string }) {
  return (
    <svg viewBox="0 0 64 64" className={className} aria-hidden="true">
      <defs>
        <linearGradient id="crownGold" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stopColor="#FFF0A6" />
          <stop offset="45%" stopColor="#F5B923" />
          <stop offset="100%" stopColor="#B87A0B" />
        </linearGradient>
        <filter id="crownGlow" x="-20%" y="-20%" width="140%" height="140%">
          <feDropShadow dx="0" dy="3" stdDeviation="3" floodColor="#F5B923" floodOpacity="0.45" />
        </filter>
      </defs>
      <g filter="url(#crownGlow)">
        <path
          d="M9 46L6 22L20 31L32 14L44 31L58 22L55 46H9Z"
          fill="url(#crownGold)"
          stroke="#FFE68A"
          strokeWidth="1.6"
          strokeLinejoin="round"
        />
        <rect x="10" y="48" width="44" height="6" rx="3" fill="url(#crownGold)" />
        <circle cx="32" cy="12" r="3.4" fill="#FFF3B8" />
        <circle cx="7" cy="20" r="2.6" fill="#FFD34D" />
        <circle cx="57" cy="20" r="2.6" fill="#FFD34D" />
      </g>
    </svg>
  );
}

export function Chess3DArt({ className = 'w-16 h-16' }: { className?: string }) {
  return (
    <svg viewBox="0 0 96 96" className={className} aria-hidden="true">
      <defs>
        <linearGradient id="ivoryKing" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stopColor="#FFFFFF" />
          <stop offset="55%" stopColor="#E6ECF7" />
          <stop offset="100%" stopColor="#94A4BF" />
        </linearGradient>
        <linearGradient id="goldTrim" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stopColor="#FFE584" />
          <stop offset="100%" stopColor="#C58A13" />
        </linearGradient>
        <filter id="pieceShadow" x="-25%" y="-25%" width="150%" height="150%">
          <feDropShadow dx="0" dy="6" stdDeviation="5" floodColor="#000000" floodOpacity="0.55" />
        </filter>
      </defs>
      <g filter="url(#pieceShadow)">
        <rect x="45.5" y="10" width="5" height="14" rx="2" fill="url(#goldTrim)" />
        <rect x="41" y="14.5" width="14" height="4.5" rx="2" fill="url(#goldTrim)" />
        <path
          d="M36 30C36 25 42 22 48 22C54 22 60 25 60 30C60 35 55 39 54 44H42C41 39 36 35 36 30Z"
          fill="url(#ivoryKing)"
        />
        <rect x="37" y="44" width="22" height="5" rx="2.5" fill="url(#goldTrim)" />
        <path d="M40 49H56L62 72H34L40 49Z" fill="url(#ivoryKing)" />
        <rect x="28" y="72" width="40" height="7" rx="3.5" fill="url(#ivoryKing)" />
        <rect x="24" y="79" width="48" height="7" rx="3.5" fill="url(#goldTrim)" />
      </g>
    </svg>
  );
}

export function Checkers3DArt({ className = 'w-16 h-16' }: { className?: string }) {
  return (
    <svg viewBox="0 0 120 96" className={className} aria-hidden="true">
      <defs>
        <radialGradient id="obsidianDisc" cx="35%" cy="30%" r="70%">
          <stop offset="0%" stopColor="#4A5568" />
          <stop offset="45%" stopColor="#1B2230" />
          <stop offset="100%" stopColor="#090D16" />
        </radialGradient>
        <radialGradient id="ivoryDisc" cx="35%" cy="28%" r="70%">
          <stop offset="0%" stopColor="#FFFFFF" />
          <stop offset="60%" stopColor="#E4E9F2" />
          <stop offset="100%" stopColor="#A2AEC2" />
        </radialGradient>
        <filter id="discShadow" x="-20%" y="-20%" width="140%" height="140%">
          <feDropShadow dx="0" dy="6" stdDeviation="4" floodColor="#000000" floodOpacity="0.6" />
        </filter>
      </defs>
      <g filter="url(#discShadow)">
        <ellipse cx="42" cy="58" rx="30" ry="17" fill="#0A0F1A" />
        <ellipse cx="42" cy="52" rx="30" ry="17" fill="url(#obsidianDisc)" stroke="#3B475C" strokeWidth="1.5" />
        <ellipse cx="42" cy="51" rx="20" ry="11" fill="none" stroke="#19E68C" strokeOpacity="0.35" strokeWidth="1.4" />
        <ellipse cx="42" cy="51" rx="11" ry="6" fill="none" stroke="#FFFFFF" strokeOpacity="0.2" strokeWidth="1.2" />

        <ellipse cx="78" cy="64" rx="28" ry="16" fill="#78849B" />
        <ellipse cx="78" cy="58" rx="28" ry="16" fill="url(#ivoryDisc)" stroke="#FFFFFF" strokeWidth="1.4" />
        <ellipse cx="78" cy="57" rx="18" ry="10" fill="none" stroke="#99A6BC" strokeWidth="1.3" />
        <ellipse cx="78" cy="57" rx="9" ry="5" fill="none" stroke="#FFFFFF" strokeWidth="1.2" />
      </g>
    </svg>
  );
}

export const AVATAR_PRESETS = [
  { id: 'crown', label: 'Royal', bg: 'from-[#F5B923] to-[#9C6509]', symbol: '♛' },
  { id: 'knight', label: 'Knight', bg: 'from-[#3B82F6] to-[#1D4ED8]', symbol: '♞' },
  { id: 'emerald', label: 'Emerald', bg: 'from-[#19E68C] to-[#006B4B]', symbol: '⛃' },
  { id: 'crimson', label: 'Phoenix', bg: 'from-[#FF5268] to-[#9F1239]', symbol: '♜' },
  { id: 'violet', label: 'Mystic', bg: 'from-[#A855F7] to-[#581C87]', symbol: '♝' },
  { id: 'cyan', label: 'Cyber', bg: 'from-[#22D3EE] to-[#0E7490]', symbol: '♚' }
] as const;

export function PlayerAvatar({
  username,
  avatarId,
  isBot,
  size = 'md',
  ring = 'default',
  online = false
}: {
  username: string;
  avatarId?: string;
  isBot?: boolean;
  size?: 'sm' | 'md' | 'lg' | 'xl';
  ring?: 'default' | 'gold' | 'emerald' | 'silver' | 'bronze';
  online?: boolean;
}) {
  const sizeCls =
    size === 'sm'
      ? 'w-8 h-8 text-xs'
      : size === 'md'
        ? 'w-10 h-10 text-sm'
        : size === 'lg'
          ? 'w-14 h-14 text-lg'
          : 'w-20 h-20 text-2xl';

  const ringCls =
    ring === 'gold'
      ? 'ring-2 ring-[#FFD34D] shadow-[0_0_20px_rgba(245,185,35,0.45)]'
      : ring === 'emerald'
        ? 'ring-2 ring-[#19E68C] shadow-[0_0_18px_rgba(0,200,120,0.4)]'
        : ring === 'silver'
          ? 'ring-2 ring-[#CBD5E1] shadow-[0_0_16px_rgba(203,213,225,0.3)]'
          : ring === 'bronze'
            ? 'ring-2 ring-[#EA9B52] shadow-[0_0_16px_rgba(234,155,82,0.3)]'
            : 'ring-1 ring-[#263752]';

  const preset = AVATAR_PRESETS.find((p) => p.id === avatarId);

  return (
    <div className="relative inline-flex shrink-0">
      {isBot ? (
        <img
          src="/assets/ai-robot.jpg"
          alt="AI Bot"
          className={`${sizeCls} ${ringCls} rounded-full object-cover`}
        />
      ) : (
        <div
          className={`${sizeCls} ${ringCls} rounded-full bg-gradient-to-br ${
            preset ? preset.bg : 'from-[#263752] to-[#101C30]'
          } flex items-center justify-center font-extrabold text-white select-none`}
        >
          {preset ? preset.symbol : (username || 'P').slice(0, 1).toUpperCase()}
        </div>
      )}
      {online && (
        <span className="absolute -bottom-0.5 -right-0.5 w-3.5 h-3.5 rounded-full bg-[#20D47A] border-2 border-[#080F1E]" />
      )}
    </div>
  );
}

export function AchievementHexBadge({
  id,
  tier,
  unlocked
}: {
  id: string;
  tier: 'gold' | 'silver' | 'emerald' | 'purple';
  unlocked: boolean;
}) {
  const palette =
    tier === 'gold'
      ? 'from-[#FFD34D] via-[#F5B923] to-[#9E6B09] text-[#080F1E]'
      : tier === 'silver'
        ? 'from-[#E2E8F0] via-[#94A3B8] to-[#475569] text-[#080F1E]'
        : tier === 'emerald'
          ? 'from-[#19E68C] via-[#00C878] to-[#006B4B] text-[#051610]'
          : 'from-[#C084FC] via-[#9333EA] to-[#4C1D95] text-white';

  const Icon =
    id === 'champion'
      ? Crown
      : id === 'rising_star'
        ? Trophy
        : id === 'strategist'
          ? Target
          : id === 'winning_streak'
            ? Flame
            : id === 'chess_master'
              ? Shield
              : id === 'checkers_master'
                ? Award
                : id === 'tournament_contender'
                  ? Sparkles
                  : Star;

  return (
    <div
      className={`w-12 h-12 mx-auto flex items-center justify-center bg-gradient-to-br ${palette} shadow-lg transition-transform ${
        unlocked ? 'opacity-100 scale-100' : 'opacity-35 grayscale'
      }`}
      style={{
        clipPath: 'polygon(50% 0%, 95% 25%, 95% 75%, 50% 100%, 5% 75%, 5% 25%)'
      }}
    >
      <Icon className="w-5 h-5 stroke-[2.4]" />
    </div>
  );
}
