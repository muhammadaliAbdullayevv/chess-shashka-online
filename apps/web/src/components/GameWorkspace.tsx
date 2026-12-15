'use client';

import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { io, Socket } from 'socket.io-client';
import {
  BotDifficulty,
  createChessState,
  createShashkaState,
  GameEndReason,
  GameStatus,
  GameType,
  getLegalShashkaSteps,
  MoveRecord,
  PlayerColor,
  ShashkaState,
  TIME_CONTROLS
} from '@cso/game-core';
import { Locale, SUPPORTED_LOCALES, t, TranslationKey } from '@cso/i18n';
import {
  Bot,
  Check,
  Copy,
  Crown,
  Flag,
  Globe,
  Grid2x2,
  Handshake,
  Home,
  Link2,
  LogIn,
  LogOut,
  Moon,
  RotateCcw,
  Sun,
  Swords,
  Trophy,
  User,
  Volume2,
  VolumeX
} from 'lucide-react';
import { BoardView } from './BoardView';
import { playBoardSound } from '../lib/sound';

function getApiUrl(): string {
  if (process.env.NEXT_PUBLIC_API_URL) return process.env.NEXT_PUBLIC_API_URL;
  if (typeof window !== 'undefined') {
    const { hostname, protocol, origin } = window.location;
    if (hostname !== 'localhost' && hostname !== '127.0.0.1' && !hostname.startsWith('192.168.')) {
      return origin;
    }
    return `${protocol}//${hostname}:4000`;
  }
  return 'http://localhost:4000';
}

interface UserProfile {
  id: string;
  username: string;
  email: string | null;
  isGuest: boolean;
  eloChess: number;
  eloShashka: number;
  gamesPlayed: number;
  wins: number;
}

interface SeatInfo {
  id: string;
  username: string;
  rating: number;
  isGuest: boolean;
  isBot: boolean;
  connected: boolean;
}

interface RoomSnapshot {
  roomId: string;
  code: string;
  gameType: GameType;
  mode: 'online' | 'friend' | 'bot';
  ranked: boolean;
  botDifficulty?: BotDifficulty;
  timeControl: { id: string; initialMs: number; incrementMs: number; label: string };
  white: SeatInfo | null;
  black: SeatInfo | null;
  whiteTimeMs: number;
  blackTimeMs: number;
  status: GameStatus;
  endReason?: GameEndReason;
  turn: PlayerColor;
  moves: MoveRecord[];
  drawOfferBy: PlayerColor | null;
  rematchVotes: PlayerColor[];
  chess?: { fen: string; inCheck: boolean };
  shashka?: {
    board: ShashkaState['board'];
    chainSquare: ShashkaState['chainSquare'];
    pendingCaptures: ShashkaState['pendingCaptures'];
  };
}

function formatClock(ms: number): string {
  const totalSec = Math.max(0, Math.ceil(ms / 1000));
  const min = Math.floor(totalSec / 60);
  const sec = totalSec % 60;
  return `${String(min).padStart(2, '0')}:${String(sec).padStart(2, '0')}`;
}

export function GameWorkspace({ initialRoomCode }: { initialRoomCode?: string }) {
  const [locale, setLocale] = useState<Locale>('uz-Latn');
  const [selectedGame, setSelectedGame] = useState<GameType>('shashka');
  const [selectedTc, setSelectedTc] = useState<string>('3+2');
  const [ranked, setRanked] = useState<boolean>(false);
  const [botDiff, setBotDiff] = useState<BotDifficulty>('medium');
  const [soundEnabled, setSoundEnabled] = useState<boolean>(true);
  const [isNight, setIsNight] = useState<boolean>(false);
  const [flipped, setFlipped] = useState<boolean>(false);
  const [mobileTab, setMobileTab] = useState<'home' | 'match' | 'ranking' | 'profile'>(
    initialRoomCode ? 'match' : 'home'
  );
  const [rankingGame, setRankingGame] = useState<GameType>('shashka');
  const [leaderboard, setLeaderboard] = useState<UserProfile[]>([]);
  const [rankingModalOpen, setRankingModalOpen] = useState<boolean>(false);

  const [token, setToken] = useState<string | null>(null);
  const [user, setUser] = useState<UserProfile | null>(null);
  const [searching, setSearching] = useState<boolean>(false);
  const [room, setRoom] = useState<RoomSnapshot | null>(null);
  const [joinCodeInput, setJoinCodeInput] = useState<string>(initialRoomCode ?? '');
  const [copiedLink, setCopiedLink] = useState<boolean>(false);
  const [bannerError, setBannerError] = useState<string | null>(null);

  const [authModalOpen, setAuthModalOpen] = useState<boolean>(false);
  const [authMode, setAuthMode] = useState<'login' | 'register'>('register');
  const [authUsername, setAuthUsername] = useState('');
  const [authEmail, setAuthEmail] = useState('');
  const [authPassword, setAuthPassword] = useState('');
  const [authError, setAuthError] = useState<string | null>(null);

  const [nowMs, setNowMs] = useState<number>(() => Date.now());
  const snapshotTimeRef = useRef<number>(Date.now());
  const socketRef = useRef<Socket | null>(null);
  const prevMoveCountRef = useRef<number>(0);

  const tr = useCallback((key: TranslationKey) => t(locale, key), [locale]);

  // Restore locale & Day/Night theme
  useEffect(() => {
    const saved = typeof window !== 'undefined' ? localStorage.getItem('cso_locale') : null;
    if (saved === 'en' || saved === 'uz-Latn' || saved === 'uz-Cyrl' || saved === 'ru') {
      setLocale(saved);
    }
    const savedTheme = typeof window !== 'undefined' ? localStorage.getItem('cso_theme') : null;
    if (savedTheme === 'night') {
      setIsNight(true);
      document.documentElement.setAttribute('data-theme', 'night');
    } else {
      document.documentElement.setAttribute('data-theme', 'day');
    }
  }, []);

  const toggleTheme = () => {
    setIsNight((prev) => {
      const next = !prev;
      const val = next ? 'night' : 'day';
      if (typeof window !== 'undefined') {
        localStorage.setItem('cso_theme', val);
        document.documentElement.setAttribute('data-theme', val);
      }
      return next;
    });
  };

  const changeLocale = (next: Locale) => {
    setLocale(next);
    if (typeof window !== 'undefined') localStorage.setItem('cso_locale', next);
  };

  // Ensure guest-first auth session
  useEffect(() => {
    let cancelled = false;
    async function bootstrapSession() {
      const savedToken = typeof window !== 'undefined' ? localStorage.getItem('cso_token') : null;
      if (savedToken) {
        const res = await fetch(`${getApiUrl()}/api/auth/me`, {
          headers: { Authorization: `Bearer ${savedToken}` }
        }).catch(() => null);
        if (res && res.ok) {
          const data = (await res.json()) as { user: UserProfile };
          if (!cancelled) {
            setToken(savedToken);
            setUser(data.user);
            return;
          }
        }
      }
      const guestRes = await fetch(`${getApiUrl()}/api/auth/guest`, { method: 'POST' }).catch(() => null);
      if (guestRes && guestRes.ok) {
        const data = (await guestRes.json()) as { token: string; user: UserProfile };
        if (!cancelled) {
          localStorage.setItem('cso_token', data.token);
          setToken(data.token);
          setUser(data.user);
        }
      }
    }
    void bootstrapSession();
    return () => {
      cancelled = true;
    };
  }, []);

  // Connect Socket.IO once token exists
  useEffect(() => {
    if (!token) return;
    const socket = io(getApiUrl(), {
      auth: { token },
      transports: ['websocket', 'polling']
    });
    socketRef.current = socket;

    socket.on('connect', () => {
      if (initialRoomCode) {
        socket.emit('room:join', { code: initialRoomCode });
      }
    });

    socket.on('queue:status', (payload: { searching: boolean }) => {
      setSearching(payload.searching);
    });

    socket.on('room:state', (nextRoom: RoomSnapshot) => {
      snapshotTimeRef.current = Date.now();
      setNowMs(Date.now());
      setRoom(nextRoom);
      setSelectedGame(nextRoom.gameType);
      setMobileTab('match');
      setBannerError(null);

      if (nextRoom.moves.length > prevMoveCountRef.current) {
        const last = nextRoom.moves[nextRoom.moves.length - 1];
        if (nextRoom.chess?.inCheck) {
          playBoardSound('check', soundEnabled);
        } else if (last?.captured) {
          playBoardSound('capture', soundEnabled);
        } else {
          playBoardSound('move', soundEnabled);
        }
      }
      prevMoveCountRef.current = nextRoom.moves.length;
    });

    socket.on('app:error', (payload: { code: string }) => {
      if (payload.code === 'RANKED_REQUIRES_LOGIN') {
        setBannerError(tr('rankedRequiresLogin'));
        setAuthModalOpen(true);
      } else {
        setBannerError(payload.code);
      }
    });

    return () => {
      socket.disconnect();
      socketRef.current = null;
    };
  }, [token, initialRoomCode, soundEnabled, tr]);

  // Fetch leaderboard when Ranking view is active
  useEffect(() => {
    if (mobileTab !== 'ranking' && !rankingModalOpen) return;
    let cancelled = false;
    fetch(`${getApiUrl()}/api/leaderboard?game=${rankingGame}`)
      .then((r) => (r.ok ? r.json() : null))
      .then((data: { players?: UserProfile[] } | null) => {
        if (!cancelled && data?.players) setLeaderboard(data.players);
      })
      .catch(() => null);
    return () => {
      cancelled = true;
    };
  }, [mobileTab, rankingModalOpen, rankingGame]);

  // Smooth local clock tick
  useEffect(() => {
    const id = setInterval(() => setNowMs(Date.now()), 250);
    return () => clearInterval(id);
  }, []);

  const previewChess = useMemo(() => createChessState(), []);
  const previewShashka = useMemo(() => createShashkaState('uzbekistan_ru'), []);

  const activeGameType = room?.gameType ?? selectedGame;
  const myColor: PlayerColor | null = useMemo(() => {
    if (!room || !user) return null;
    if (room.white?.id === user.id) return 'w';
    if (room.black?.id === user.id) return 'b';
    return null;
  }, [room, user]);

  const orientation: PlayerColor = useMemo(() => {
    const base: PlayerColor = myColor ?? 'w';
    if (!flipped) return base;
    return base === 'w' ? 'b' : 'w';
  }, [myColor, flipped]);

  const { liveWhiteMs, liveBlackMs } = useMemo(() => {
    if (!room) return { liveWhiteMs: 180_000, liveBlackMs: 180_000 };
    let w = room.whiteTimeMs;
    let b = room.blackTimeMs;
    if (room.status === 'active' && room.mode !== 'bot' && room.moves.length > 0) {
      const elapsed = Math.max(0, nowMs - snapshotTimeRef.current);
      if (room.turn === 'w') w = Math.max(0, w - elapsed);
      else b = Math.max(0, b - elapsed);
    }
    return { liveWhiteMs: w, liveBlackMs: b };
  }, [room, nowMs]);

  const canInteract = Boolean(
    room && room.status === 'active' && myColor !== null && room.turn === myColor
  );

  const shashkaHint = useMemo(() => {
    if (!room || room.gameType !== 'shashka' || room.status !== 'active' || !room.shashka) return null;
    if (myColor !== room.turn) return null;
    if (room.shashka.chainSquare) return tr('multiJumpHint');
    const legal = getLegalShashkaSteps({
      variant: 'uzbekistan_ru',
      board: room.shashka.board,
      turn: room.turn,
      chainSquare: room.shashka.chainSquare,
      pendingCaptures: room.shashka.pendingCaptures,
      damkaQuietPlies: 0,
      historyCounts: {},
      moves: [],
      status: 'active'
    });
    if (legal.some((s) => s.isCapture)) return tr('mustCaptureHint');
    return null;
  }, [room, myColor, tr]);

  const handleFindMatch = () => {
    if (!socketRef.current) return;
    if (ranked && user?.isGuest) {
      setBannerError(tr('rankedRequiresLogin'));
      setAuthModalOpen(true);
      return;
    }
    socketRef.current.emit('queue:join', {
      gameType: selectedGame,
      timeControlId: selectedTc,
      ranked
    });
  };

  const handleCreateFriendRoom = () => {
    socketRef.current?.emit('room:create_friend', {
      gameType: selectedGame,
      timeControlId: selectedTc
    });
  };

  const handleStartBot = () => {
    socketRef.current?.emit('room:create_bot', {
      gameType: selectedGame,
      difficulty: botDiff,
      timeControlId: selectedTc
    });
  };

  const handleJoinCode = () => {
    const clean = joinCodeInput.trim().toUpperCase();
    if (!clean) return;
    socketRef.current?.emit('room:join', { code: clean });
  };

  const handleMove = (from: string, to: string, promotion?: 'q' | 'r' | 'b' | 'n') => {
    if (!room) return;
    socketRef.current?.emit('game:move', { roomId: room.roomId, from, to, promotion });
  };

  const copyInviteLink = async () => {
    if (!room || typeof window === 'undefined') return;
    const url = `${window.location.origin}/play/${room.code}`;
    await navigator.clipboard.writeText(url);
    setCopiedLink(true);
    setTimeout(() => setCopiedLink(false), 2000);
  };

  const submitAuth = async (e: React.FormEvent) => {
    e.preventDefault();
    setAuthError(null);
    const endpoint = authMode === 'register' ? '/api/auth/register' : '/api/auth/login';
    const body =
      authMode === 'register'
        ? { username: authUsername, email: authEmail, password: authPassword }
        : { identifier: authEmail || authUsername, password: authPassword };

    const res = await fetch(`${getApiUrl()}${endpoint}`, {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        ...(token ? { Authorization: `Bearer ${token}` } : {})
      },
      body: JSON.stringify(body)
    }).catch(() => null);

    if (!res) {
      setAuthError('Network error');
      return;
    }
    const data = (await res.json()) as { token?: string; user?: UserProfile; error?: string };
    if (!res.ok || !data.token || !data.user) {
      setAuthError(data.error ?? 'Authentication failed');
      return;
    }

    localStorage.setItem('cso_token', data.token);
    setToken(data.token);
    setUser(data.user);
    setAuthModalOpen(false);
    setBannerError(null);
  };

  const signOutToGuest = async () => {
    const res = await fetch(`${getApiUrl()}/api/auth/guest`, { method: 'POST' }).catch(() => null);
    if (res && res.ok) {
      const data = (await res.json()) as { token: string; user: UserProfile };
      localStorage.setItem('cso_token', data.token);
      setToken(data.token);
      setUser(data.user);
      setRanked(false);
    }
  };

  const topSeat = orientation === 'w' ? room?.black : room?.white;
  const bottomSeat = orientation === 'w' ? room?.white : room?.black;
  const topClock = orientation === 'w' ? liveBlackMs : liveWhiteMs;
  const bottomClock = orientation === 'w' ? liveWhiteMs : liveBlackMs;
  const topActive = room?.status === 'active' && room.turn !== orientation;
  const bottomActive = room?.status === 'active' && room.turn === orientation;

  const statusText = useMemo(() => {
    if (!room) return null;
    if (room.status === 'waiting') return tr('waitingForFriend');
    if (room.status === 'active') {
      if (room.mode === 'bot' && myColor !== room.turn) return tr('botThinking');
      return myColor === room.turn ? tr('yourTurn') : tr('opponentTurn');
    }
    const base =
      room.status === 'white_wins'
        ? tr('whiteWins')
        : room.status === 'black_wins'
          ? tr('blackWins')
          : tr('draw');
    const reasonKey = room.endReason ? (`reason_${room.endReason}` as TranslationKey) : null;
    return reasonKey ? `${base} — ${tr(reasonKey)}` : base;
  }, [room, myColor, tr]);

  return (
    <div className="min-h-screen flex flex-col text-[var(--sky-text)]">
      {/* Top Sky Azure Header */}
      <header className="border-b border-[var(--sky-border)] bg-[var(--sky-nav)] backdrop-blur-md sticky top-0 z-30">
        <div className="max-w-7xl mx-auto px-4 h-16 flex items-center justify-between gap-4">
          <div className="flex items-center gap-3 min-w-0">
            <div className="w-9 h-9 rounded-xl sky-btn flex items-center justify-center shrink-0">
              <Crown className="w-5 h-5" />
            </div>
            <div className="min-w-0">
              <h1 className="text-sm sm:text-base font-extrabold tracking-tight text-[var(--sky-text)] truncate">
                {tr('appName')}
              </h1>
              <p className="hidden md:block text-[11px] font-medium text-[var(--sky-muted)] truncate">{tr('tagline')}</p>
            </div>
          </div>

          {/* Game Switcher Tabs */}
          <nav className="hidden sm:flex items-center gap-1 bg-[var(--sky-surface-alt)] p-1 rounded-xl border border-[var(--sky-border)]">
            <button
              type="button"
              onClick={() => setSelectedGame('shashka')}
              className={`px-3.5 py-1.5 rounded-lg text-xs font-bold transition cursor-pointer ${
                activeGameType === 'shashka'
                  ? 'bg-[var(--sky-surface)] text-[var(--sky-primary-solid)] shadow-xs'
                  : 'text-[var(--sky-muted)] hover:text-[var(--sky-text)]'
              }`}
            >
              {tr('navShashka')}
            </button>
            <button
              type="button"
              onClick={() => setSelectedGame('chess')}
              className={`px-3.5 py-1.5 rounded-lg text-xs font-bold transition cursor-pointer ${
                activeGameType === 'chess'
                  ? 'bg-[var(--sky-surface)] text-[var(--sky-primary-solid)] shadow-xs'
                  : 'text-[var(--sky-muted)] hover:text-[var(--sky-text)]'
              }`}
            >
              {tr('navChess')}
            </button>
            <button
              type="button"
              onClick={() => setRankingModalOpen(true)}
              className="hidden lg:inline-flex items-center gap-1 px-3.5 py-1.5 rounded-lg text-xs font-bold text-[var(--sky-muted)] hover:text-[var(--sky-text)] cursor-pointer"
            >
              <Trophy className="w-3.5 h-3.5 text-[var(--sky-primary-solid)]" />
              {tr('navRanking')}
            </button>
          </nav>

          {/* Right Controls: Day/Night, Language, Sound, Account */}
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={toggleTheme}
              title="Day / Night"
              className="p-2 rounded-xl bg-[var(--sky-surface-alt)] border border-[var(--sky-border)] text-[var(--sky-primary-solid)] cursor-pointer"
            >
              {isNight ? <Sun className="w-4 h-4" /> : <Moon className="w-4 h-4" />}
            </button>

            <div className="flex items-center gap-1.5 bg-[var(--sky-surface-alt)] border border-[var(--sky-border)] rounded-xl px-2.5 py-1.5">
              <Globe className="w-3.5 h-3.5 text-[var(--sky-primary-solid)]" />
              <select
                value={locale}
                onChange={(e) => changeLocale(e.target.value as Locale)}
                aria-label="Language"
                className="bg-transparent text-xs font-semibold text-[var(--sky-text)] focus:outline-none cursor-pointer"
              >
                {SUPPORTED_LOCALES.map((loc) => (
                  <option key={loc.code} value={loc.code} className="bg-[var(--sky-surface)] text-[var(--sky-text)]">
                    {loc.nativeName}
                  </option>
                ))}
              </select>
            </div>

            <button
              type="button"
              onClick={() => setSoundEnabled((s) => !s)}
              title={tr('sound')}
              className="hidden sm:inline-flex p-2 rounded-xl bg-[var(--sky-surface-alt)] border border-[var(--sky-border)] text-[var(--sky-muted)] cursor-pointer"
            >
              {soundEnabled ? <Volume2 className="w-4 h-4 text-[var(--sky-primary-solid)]" /> : <VolumeX className="w-4 h-4" />}
            </button>

            {user?.isGuest ? (
              <button
                type="button"
                onClick={() => setAuthModalOpen(true)}
                className="flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-[var(--sky-accent-soft)] border border-[var(--sky-primary-solid)]/30 text-xs font-bold text-[var(--sky-accent-text)] cursor-pointer"
              >
                <LogIn className="w-3.5 h-3.5" />
                <span className="hidden md:inline">{user.username}</span>
                <span>{tr('signIn')}</span>
              </button>
            ) : (
              <div className="flex items-center gap-1.5">
                <div className="flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-[var(--sky-accent-soft)] border border-[var(--sky-primary-solid)]/30 text-xs font-bold text-[var(--sky-accent-text)]">
                  <User className="w-3.5 h-3.5" />
                  <span>{user?.username}</span>
                  <span className="tabular-nums">
                    ({selectedGame === 'chess' ? user?.eloChess : user?.eloShashka})
                  </span>
                </div>
                <button
                  type="button"
                  onClick={signOutToGuest}
                  title={tr('signOut')}
                  className="p-2 rounded-xl bg-[var(--sky-surface-alt)] border border-[var(--sky-border)] text-[var(--sky-muted)] cursor-pointer"
                >
                  <LogOut className="w-3.5 h-3.5" />
                </button>
              </div>
            )}
          </div>
        </div>
      </header>

      {/* Main 3-Column Grandmaster Workspace (Desktop) + 4-Tab Flow (Mobile) */}
      <main className="flex-1 max-w-7xl w-full mx-auto px-4 pt-4 pb-24 lg:py-5 grid grid-cols-1 lg:grid-cols-12 gap-5 items-start">
        {/* Left Column: Players, Clocks & Match Launcher */}
        <section className={`lg:col-span-3 space-y-3 order-2 lg:order-1 ${mobileTab === 'home' || mobileTab === 'match' ? 'block' : 'hidden lg:block'}`}>
          {/* Player Cards (when in a room) */}
          {room ? (
            <div className={`space-y-2.5 ${mobileTab === 'match' ? 'block' : 'hidden lg:block'}`}>
              {/* Top Opponent Card */}
              <div
                className={`rounded-xl p-3.5 bg-[var(--sky-surface)] border transition ${
                  topActive ? 'border-[var(--sky-primary-solid)] shadow-[0_0_18px_rgba(212,175,55,0.12)]' : 'border-[var(--sky-border)]'
                }`}
              >
                <div className="flex items-center justify-between gap-2">
                  <div className="flex items-center gap-2.5 min-w-0">
                    <div className="w-9 h-9 rounded-full bg-[var(--sky-surface-alt)] border border-[var(--sky-primary-solid)] flex items-center justify-center font-semibold text-sm text-[var(--sky-text)] font-bold shrink-0">
                      {(topSeat?.username ?? '?')[0]}
                    </div>
                    <div className="min-w-0">
                      <div className="text-sm font-medium truncate">
                        {topSeat ? topSeat.username : tr('waitingForFriend')}
                      </div>
                      <div className="text-xs text-[var(--sky-muted)] tabular-nums">
                        {topSeat ? `ELO ${topSeat.rating}` : `${tr('shareCode')}: ${room.code}`}
                      </div>
                    </div>
                  </div>
                  <div className="text-lg font-mono font-semibold tabular-nums px-2.5 py-1 rounded-lg bg-[var(--sky-surface-alt)] border border-[var(--sky-border)] text-[var(--sky-text)] font-bold">
                    {formatClock(topClock)}
                  </div>
                </div>
              </div>

              {/* Bottom Self Card */}
              <div
                className={`rounded-xl p-3.5 bg-[var(--sky-surface)] border transition ${
                  bottomActive ? 'border-[var(--sky-primary-solid)] shadow-[0_0_18px_rgba(212,175,55,0.12)]' : 'border-[var(--sky-border)]'
                }`}
              >
                <div className="flex items-center justify-between gap-2">
                  <div className="flex items-center gap-2.5 min-w-0">
                    <div className="w-9 h-9 rounded-full bg-[var(--sky-accent-soft)] border border-[var(--sky-primary-solid)] flex items-center justify-center font-semibold text-sm text-[var(--sky-text)] font-bold shrink-0">
                      {(bottomSeat?.username ?? '?')[0]}
                    </div>
                    <div className="min-w-0">
                      <div className="text-sm font-medium truncate">{bottomSeat?.username ?? tr('guestLabel')}</div>
                      <div className="text-xs text-[var(--sky-muted)] tabular-nums">
                        {bottomSeat ? `ELO ${bottomSeat.rating}` : ''}
                      </div>
                    </div>
                  </div>
                  <div className="text-lg font-mono font-semibold tabular-nums px-2.5 py-1 rounded-lg bg-[var(--sky-surface-alt)] border border-[var(--sky-border)] text-[var(--sky-text)] font-bold">
                    {formatClock(bottomClock)}
                  </div>
                </div>
              </div>

              {/* Friend Invite Share Card when waiting */}
              {room.mode === 'friend' && room.status === 'waiting' && (
                <div className="rounded-xl p-3.5 bg-[var(--sky-accent-soft)] border border-[var(--sky-primary-solid)] space-y-2.5">
                  <div className="flex items-center justify-between text-xs">
                    <span className="text-[var(--sky-muted)]">{tr('shareCode')}</span>
                    <span className="font-mono font-bold tracking-widest text-sm text-[var(--sky-text)] font-bold">{room.code}</span>
                  </div>
                  <button
                    type="button"
                    onClick={copyInviteLink}
                    className="w-full sky-btn rounded-lg py-2 px-3 text-xs font-semibold flex items-center justify-center gap-1.5 cursor-pointer"
                  >
                    {copiedLink ? <Check className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
                    {copiedLink ? tr('linkCopied') : tr('copyLink')}
                  </button>
                </div>
              )}
            </div>
          ) : null}

          {/* Match Setup Panel (Home tab on mobile, always visible on desktop) */}
          <div className={`rounded-xl p-4 bg-[var(--sky-surface)] border border-[var(--sky-border)] space-y-3.5 ${mobileTab === 'home' ? 'block' : 'hidden lg:block'}`}>
            {/* Mobile game switcher */}
            <div className="grid grid-cols-2 gap-1.5 sm:hidden">
              <button
                type="button"
                onClick={() => setSelectedGame('shashka')}
                className={`py-2 rounded-lg text-xs font-medium cursor-pointer ${
                  selectedGame === 'shashka' ? 'sky-btn' : 'bg-[var(--sky-surface-alt)] text-[var(--sky-text)]'
                }`}
              >
                {tr('navShashka')}
              </button>
              <button
                type="button"
                onClick={() => setSelectedGame('chess')}
                className={`py-2 rounded-lg text-xs font-medium cursor-pointer ${
                  selectedGame === 'chess' ? 'sky-btn' : 'bg-[var(--sky-surface-alt)] text-[var(--sky-text)]'
                }`}
              >
                {tr('navChess')}
              </button>
            </div>

            <div className="flex items-center justify-between">
              <span className="text-xs font-semibold uppercase tracking-wider text-[var(--sky-accent-text)]">
                {selectedGame === 'shashka' ? tr('gameShashka') : tr('gameChess')}
              </span>
              <div className="flex items-center gap-1">
                {TIME_CONTROLS.map((tc) => (
                  <button
                    key={tc.id}
                    type="button"
                    onClick={() => setSelectedTc(tc.id)}
                    className={`px-2 py-1 rounded text-[11px] font-mono cursor-pointer ${
                      selectedTc === tc.id
                        ? 'bg-[var(--sky-accent-soft)] text-[var(--sky-text)] font-bold border border-[var(--sky-primary-solid)]'
                        : 'bg-[var(--sky-surface-alt)] text-[var(--sky-muted)]'
                    }`}
                  >
                    {tc.label}
                  </button>
                ))}
              </div>
            </div>

            {/* Online PvP */}
            <div className="space-y-2 pt-1 border-t border-[var(--sky-border)]">
              <div className="flex items-center justify-between text-xs">
                <span className="text-[var(--sky-text)] flex items-center gap-1.5 font-medium">
                  <Swords className="w-3.5 h-3.5 text-[var(--sky-primary-solid)]" />
                  {tr('modeOnline')}
                </span>
                <label className="flex items-center gap-1.5 text-[11px] text-[var(--sky-muted)] cursor-pointer">
                  <input
                    type="checkbox"
                    checked={ranked}
                    onChange={(e) => setRanked(e.target.checked)}
                    className="accent-[var(--sky-primary-solid)]"
                  />
                  {ranked ? tr('ranked') : tr('casual')}
                </label>
              </div>
              {searching ? (
                <button
                  type="button"
                  onClick={() => socketRef.current?.emit('queue:leave')}
                  className="w-full py-2.5 rounded-lg bg-red-950/60 border border-red-500/40 text-xs font-semibold text-red-200 cursor-pointer"
                >
                  {tr('searchingMatch')} ({tr('cancelSearch')})
                </button>
              ) : (
                <button
                  type="button"
                  onClick={handleFindMatch}
                  className="w-full sky-btn py-2.5 rounded-lg text-xs font-semibold cursor-pointer"
                >
                  {tr('findMatch')}
                </button>
              )}
            </div>

            {/* Friend Invite Link */}
            <div className="space-y-2 pt-2 border-t border-[var(--sky-border)]">
              <button
                type="button"
                onClick={handleCreateFriendRoom}
                className="w-full py-2 rounded-lg bg-[var(--sky-surface-alt)] hover:bg-[var(--sky-accent-soft)] border border-[var(--sky-primary-solid)] text-xs font-medium text-[var(--sky-text)] font-bold flex items-center justify-center gap-1.5 cursor-pointer"
              >
                <Link2 className="w-3.5 h-3.5 text-[var(--sky-primary-solid)]" />
                {tr('createFriendLink')}
              </button>
              <div className="flex gap-1.5">
                <input
                  value={joinCodeInput}
                  onChange={(e) => setJoinCodeInput(e.target.value.toUpperCase())}
                  placeholder={tr('joinByCode')}
                  className="flex-1 min-w-0 bg-[var(--sky-surface-alt)] border border-[var(--sky-border)] rounded-lg px-2.5 py-1.5 text-xs font-mono uppercase focus:outline-none focus:border-[var(--sky-primary-solid)]"
                />
                <button
                  type="button"
                  onClick={handleJoinCode}
                  className="px-3 py-1.5 rounded-lg bg-[var(--sky-surface-alt)] hover:bg-[#313c54] text-xs font-medium cursor-pointer"
                >
                  {tr('join')}
                </button>
              </div>
            </div>

            {/* Play vs Bot */}
            <div className="space-y-2 pt-2 border-t border-[var(--sky-border)]">
              <div className="flex items-center justify-between text-xs">
                <span className="text-[var(--sky-text)] flex items-center gap-1.5 font-medium">
                  <Bot className="w-3.5 h-3.5 text-[var(--sky-primary-solid)]" />
                  {tr('modeBot')}
                </span>
                <div className="flex gap-1">
                  {(['easy', 'medium', 'hard'] as const).map((d) => (
                    <button
                      key={d}
                      type="button"
                      onClick={() => setBotDiff(d)}
                      className={`px-2 py-0.5 rounded text-[11px] cursor-pointer ${
                        botDiff === d
                          ? 'bg-[var(--sky-accent-soft)] text-[var(--sky-text)] font-bold border border-[var(--sky-primary-solid)]'
                          : 'bg-[var(--sky-surface-alt)] text-[var(--sky-muted)]'
                      }`}
                    >
                      {d === 'easy'
                        ? tr('difficultyEasy')
                        : d === 'medium'
                          ? tr('difficultyMedium')
                          : tr('difficultyHard')}
                    </button>
                  ))}
                </div>
              </div>
              <button
                type="button"
                onClick={handleStartBot}
                className="w-full py-2 rounded-lg bg-[var(--sky-surface-alt)] hover:bg-[var(--sky-accent-soft)] border border-[var(--sky-border)] text-xs font-medium text-[var(--sky-text)] cursor-pointer"
              >
                {tr('startBotGame')}
              </button>
            </div>
          </div>

          {bannerError && (
            <div className="rounded-xl p-3 bg-amber-950/50 border border-amber-500/40 text-xs text-amber-200">
              {bannerError}
            </div>
          )}
        </section>

        {/* Center Column: Realistic Marble & Obsidian Board */}
        <section className={`lg:col-span-6 flex-col items-center order-1 lg:order-2 ${mobileTab === 'match' ? 'flex' : 'hidden lg:flex'}`}>
          <div className="w-full max-w-[540px] space-y-2.5">
            {statusText && (
              <div className="flex items-center justify-between px-3.5 py-2 rounded-xl bg-[var(--sky-surface)] border border-[var(--sky-border)] text-xs">
                <span className="font-medium text-[var(--sky-text)] font-bold">{statusText}</span>
                {shashkaHint && (
                  <span className="px-2 py-0.5 rounded-full bg-amber-500/15 border border-amber-400/40 text-amber-300 font-medium">
                    {shashkaHint}
                  </span>
                )}
              </div>
            )}

            <BoardView
              gameType={activeGameType}
              orientation={orientation}
              turn={room?.turn ?? 'w'}
              canInteract={canInteract}
              lastMove={
                room && room.moves.length > 0
                  ? {
                      from: room.moves[room.moves.length - 1].from,
                      to: room.moves[room.moves.length - 1].to
                    }
                  : null
              }
              chessFen={
                activeGameType === 'chess'
                  ? room?.chess?.fen ?? previewChess.fen
                  : undefined
              }
              chessInCheck={room?.chess?.inCheck}
              shashkaState={
                activeGameType === 'shashka'
                  ? room?.shashka ?? {
                      board: previewShashka.board,
                      chainSquare: null,
                      pendingCaptures: []
                    }
                  : undefined
              }
              onMove={handleMove}
            />
          </div>
        </section>

        {/* Right Column: Moves Log & Match Controls */}
        <section className={`lg:col-span-3 space-y-3 order-3 ${mobileTab === 'match' ? 'block' : 'hidden lg:block'}`}>
          <div className="rounded-xl bg-[var(--sky-surface)] border border-[var(--sky-border)] p-4 flex flex-col gap-3">
            <div className="flex items-center justify-between border-b border-[var(--sky-border)] pb-2">
              <h2 className="text-sm font-semibold text-[var(--sky-text)] font-bold">{tr('moves')}</h2>
              <button
                type="button"
                onClick={() => setFlipped((f) => !f)}
                className="flex items-center gap-1 text-xs text-[var(--sky-muted)] hover:text-[var(--sky-text)] cursor-pointer"
              >
                <RotateCcw className="w-3.5 h-3.5" />
                {tr('flipBoard')}
              </button>
            </div>

            <div className="h-56 overflow-y-auto pr-1 text-xs font-mono space-y-1">
              {!room || room.moves.length === 0 ? (
                <div className="text-[#64748b] font-sans py-6 text-center">{tr('noMovesYet')}</div>
              ) : (
                Array.from({ length: Math.ceil(room.moves.length / 2) }, (_, idx) => {
                  const wMove = room.moves[idx * 2];
                  const bMove = room.moves[idx * 2 + 1];
                  return (
                    <div
                      key={idx}
                      className="grid grid-cols-[28px_1fr_1fr] gap-2 px-2 py-1 rounded bg-[var(--sky-surface-alt)] tabular-nums"
                    >
                      <span className="text-[#64748b]">{idx + 1}.</span>
                      <span className="text-[var(--sky-text)] font-bold">{wMove?.notation ?? ''}</span>
                      <span className="text-[var(--sky-text)]">{bMove?.notation ?? ''}</span>
                    </div>
                  );
                })
              )}
            </div>

            {/* Draw Offer Notification */}
            {room && room.status === 'active' && room.drawOfferBy && room.drawOfferBy !== myColor && (
              <div className="rounded-lg p-2.5 bg-[var(--sky-accent-soft)] border border-[var(--sky-primary-solid)] space-y-2 text-xs">
                <div className="text-[var(--sky-text)] font-bold font-medium">{tr('drawOffered')}</div>
                <div className="grid grid-cols-2 gap-1.5">
                  <button
                    type="button"
                    onClick={() => socketRef.current?.emit('game:draw_respond', { roomId: room.roomId, accept: true })}
                    className="py-1.5 rounded bg-emerald-700 hover:bg-emerald-600 text-[var(--sky-text)] font-medium cursor-pointer"
                  >
                    {tr('acceptDraw')}
                  </button>
                  <button
                    type="button"
                    onClick={() => socketRef.current?.emit('game:draw_respond', { roomId: room.roomId, accept: false })}
                    className="py-1.5 rounded bg-[#252f42] text-[var(--sky-text)] font-medium cursor-pointer"
                  >
                    {tr('declineDraw')}
                  </button>
                </div>
              </div>
            )}

            {/* Action Buttons */}
            {room && room.status === 'active' && myColor && (
              <div className="grid grid-cols-2 gap-2 pt-1 border-t border-[var(--sky-border)]">
                {room.mode !== 'bot' && (
                  <button
                    type="button"
                    onClick={() => socketRef.current?.emit('game:draw_offer', { roomId: room.roomId })}
                    className="py-2 rounded-lg bg-[var(--sky-surface-alt)] hover:bg-[var(--sky-accent-soft)] border border-[var(--sky-border)] text-xs font-medium flex items-center justify-center gap-1.5 cursor-pointer"
                  >
                    <Handshake className="w-3.5 h-3.5 text-[var(--sky-primary-solid)]" />
                    {tr('offerDraw')}
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => socketRef.current?.emit('game:resign', { roomId: room.roomId })}
                  className={`py-2 rounded-lg bg-[#24181d] hover:bg-[#341f27] border border-red-500/35 text-xs font-medium text-red-200 flex items-center justify-center gap-1.5 cursor-pointer ${
                    room.mode === 'bot' ? 'col-span-2' : ''
                  }`}
                >
                  <Flag className="w-3.5 h-3.5" />
                  {tr('resign')}
                </button>
              </div>
            )}

            {room && room.status !== 'active' && room.status !== 'waiting' && myColor && (
              <button
                type="button"
                onClick={() => socketRef.current?.emit('game:rematch', { roomId: room.roomId })}
                className="w-full sky-btn py-2.5 rounded-lg text-xs font-semibold cursor-pointer"
              >
                {tr('rematch')}
              </button>
            )}
          </div>
        </section>

        {/* Mobile Ranking Tab */}
        {mobileTab === 'ranking' && (
          <section className="lg:hidden space-y-3">
            <div className="grid grid-cols-2 gap-2 bg-[var(--sky-surface)] p-1.5 rounded-xl border border-[var(--sky-border)]">
              {(['shashka', 'chess'] as const).map((g) => (
                <button
                  key={g}
                  type="button"
                  onClick={() => setRankingGame(g)}
                  className={`py-2 rounded-lg text-xs font-medium cursor-pointer ${
                    rankingGame === g ? 'bg-[var(--sky-accent-soft)] text-[var(--sky-text)] font-bold border border-[var(--sky-primary-solid)]' : 'text-[var(--sky-muted)]'
                  }`}
                >
                  {g === 'shashka' ? tr('navShashka') : tr('navChess')}
                </button>
              ))}
            </div>
            <div className="space-y-2">
              {leaderboard.length === 0 ? (
                <div className="rounded-xl p-6 bg-[var(--sky-surface)] border border-[var(--sky-border)] text-center text-xs text-[var(--sky-muted)]">
                  {tr('leaderboardEmpty')}
                </div>
              ) : (
                leaderboard.map((p, idx) => (
                  <div
                    key={p.id}
                    className="flex items-center justify-between px-4 py-3 rounded-xl bg-[var(--sky-surface)] border border-[var(--sky-border)]"
                  >
                    <div className="flex items-center gap-3">
                      <span className="font-mono font-bold text-sm text-[var(--sky-primary-solid)]">#{idx + 1}</span>
                      <div>
                        <div className="text-sm font-medium text-[var(--sky-text)]">{p.username}</div>
                        <div className="text-[11px] text-[var(--sky-muted)]">
                          {tr('winsLabel')}: {p.wins} / {p.gamesPlayed}
                        </div>
                      </div>
                    </div>
                    <span className="font-mono font-bold text-[var(--sky-text)] font-bold tabular-nums">
                      {rankingGame === 'chess' ? p.eloChess : p.eloShashka}
                    </span>
                  </div>
                ))
              )}
            </div>
          </section>
        )}

        {/* Mobile Profile Tab */}
        {mobileTab === 'profile' && (
          <section className="lg:hidden space-y-3">
            <div className="rounded-xl p-4 bg-[var(--sky-surface)] border border-[var(--sky-primary-solid)] flex items-center justify-between">
              <div className="flex items-center gap-3">
                <div className="w-11 h-11 rounded-full bg-[var(--sky-surface-alt)] border border-[#d4af37] flex items-center justify-center font-bold text-[var(--sky-text)] font-bold">
                  {(user?.username ?? 'G')[0]}
                </div>
                <div>
                  <div className="text-sm font-semibold text-[var(--sky-text)]">{user?.username ?? tr('guestLabel')}</div>
                  <div className="text-xs text-[var(--sky-primary-solid)]">
                    {user?.isGuest ? tr('guestLabel') : user?.email}
                  </div>
                </div>
              </div>
              {user?.isGuest ? (
                <button
                  type="button"
                  onClick={() => setAuthModalOpen(true)}
                  className="sky-btn px-3 py-1.5 rounded-lg text-xs font-semibold cursor-pointer"
                >
                  {tr('signIn')}
                </button>
              ) : (
                <button
                  type="button"
                  onClick={signOutToGuest}
                  className="px-3 py-1.5 rounded-lg bg-[#24181d] border border-red-500/35 text-xs text-red-200 cursor-pointer"
                >
                  {tr('signOut')}
                </button>
              )}
            </div>

            <div className="grid grid-cols-3 gap-2">
              <div className="rounded-xl p-3 bg-[var(--sky-surface)] border border-[var(--sky-border)]">
                <div className="text-[11px] text-[var(--sky-muted)]">{tr('navShashka')}</div>
                <div className="text-base font-mono font-bold text-[var(--sky-text)] font-bold">{user?.eloShashka ?? 1200}</div>
              </div>
              <div className="rounded-xl p-3 bg-[var(--sky-surface)] border border-[var(--sky-border)]">
                <div className="text-[11px] text-[var(--sky-muted)]">{tr('navChess')}</div>
                <div className="text-base font-mono font-bold text-[var(--sky-text)] font-bold">{user?.eloChess ?? 1200}</div>
              </div>
              <div className="rounded-xl p-3 bg-[var(--sky-surface)] border border-[var(--sky-border)]">
                <div className="text-[11px] text-[var(--sky-muted)]">{tr('gamesPlayed')}</div>
                <div className="text-base font-mono font-bold text-[var(--sky-text)] font-bold">{user?.gamesPlayed ?? 0}</div>
              </div>
            </div>
          </section>
        )}
      </main>

      {/* Mobile Bottom Navigation Bar */}
      <nav className="lg:hidden fixed bottom-0 inset-x-0 z-30 bg-[var(--sky-nav)] backdrop-blur-md border-t border-[var(--sky-border)] grid grid-cols-4 h-16">
        {(
          [
            ['home', tr('navHome'), Home],
            ['match', tr('navMatch'), Grid2x2],
            ['ranking', tr('navRanking'), Trophy],
            ['profile', tr('navProfile'), User]
          ] as const
        ).map(([tab, label, Icon]) => {
          const active = mobileTab === tab;
          return (
            <button
              key={tab}
              type="button"
              onClick={() => setMobileTab(tab)}
              className={`flex flex-col items-center justify-center gap-1 text-[11px] font-medium cursor-pointer ${
                active ? 'text-[var(--sky-primary-solid)]' : 'text-[var(--sky-muted)]'
              }`}
            >
              <Icon className="w-4 h-4" />
              <span>{label}</span>
            </button>
          );
        })}
      </nav>

      {/* Desktop Ranking Modal */}
      {rankingModalOpen && (
        <div className="fixed inset-0 z-50 bg-black/75 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="w-full max-w-lg rounded-2xl bg-[var(--sky-surface)] border border-[var(--sky-primary-solid)] p-5 space-y-4 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-semibold text-[var(--sky-text)] font-bold">{tr('navRanking')}</h3>
              <button
                type="button"
                onClick={() => setRankingModalOpen(false)}
                className="text-xs text-[var(--sky-muted)] hover:text-[var(--sky-text)] cursor-pointer"
              >
                ✕
              </button>
            </div>
            <div className="grid grid-cols-2 gap-1.5 bg-[var(--sky-surface-alt)] p-1 rounded-lg">
              {(['shashka', 'chess'] as const).map((g) => (
                <button
                  key={g}
                  type="button"
                  onClick={() => setRankingGame(g)}
                  className={`py-1.5 rounded text-xs font-medium cursor-pointer ${
                    rankingGame === g ? 'bg-[var(--sky-accent-soft)] text-[var(--sky-text)] font-bold' : 'text-[var(--sky-muted)]'
                  }`}
                >
                  {g === 'shashka' ? tr('navShashka') : tr('navChess')}
                </button>
              ))}
            </div>
            <div className="max-h-72 overflow-y-auto space-y-2">
              {leaderboard.length === 0 ? (
                <div className="py-6 text-center text-xs text-[var(--sky-muted)]">{tr('leaderboardEmpty')}</div>
              ) : (
                leaderboard.map((p, idx) => (
                  <div
                    key={p.id}
                    className="flex items-center justify-between px-3.5 py-2.5 rounded-xl bg-[var(--sky-surface-alt)] border border-[var(--sky-border)]"
                  >
                    <div className="flex items-center gap-3">
                      <span className="font-mono font-bold text-xs text-[var(--sky-primary-solid)]">#{idx + 1}</span>
                      <span className="text-sm text-[var(--sky-text)]">{p.username}</span>
                    </div>
                    <span className="font-mono font-bold text-sm text-[var(--sky-text)] font-bold tabular-nums">
                      {rankingGame === 'chess' ? p.eloChess : p.eloShashka}
                    </span>
                  </div>
                ))
              )}
            </div>
          </div>
        </div>
      )}

      {/* Sign In / Upgrade Guest Modal */}
      {authModalOpen && (
        <div className="fixed inset-0 z-50 bg-black/75 backdrop-blur-xs flex items-center justify-center p-4">
          <div className="w-full max-w-md rounded-2xl bg-[var(--sky-surface)] border border-[var(--sky-primary-solid)] p-6 space-y-4 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-semibold text-[var(--sky-text)] font-bold">
                {authMode === 'register' ? tr('register') : tr('signIn')}
              </h3>
              <button
                type="button"
                onClick={() => setAuthModalOpen(false)}
                className="text-xs text-[var(--sky-muted)] hover:text-[var(--sky-text)] cursor-pointer"
              >
                ✕
              </button>
            </div>

            {user?.isGuest && authMode === 'register' && (
              <p className="text-xs text-[var(--sky-accent-text)] bg-[var(--sky-surface-alt)] rounded-lg p-2.5 border border-[var(--sky-border)]">
                {tr('upgradeGuestHint')}
              </p>
            )}

            <div className="grid grid-cols-2 gap-1.5 bg-[var(--sky-surface-alt)] p-1 rounded-lg">
              <button
                type="button"
                onClick={() => setAuthMode('register')}
                className={`py-1.5 rounded text-xs font-medium cursor-pointer ${
                  authMode === 'register' ? 'bg-[var(--sky-accent-soft)] text-[var(--sky-text)] font-bold' : 'text-[var(--sky-muted)]'
                }`}
              >
                {tr('register')}
              </button>
              <button
                type="button"
                onClick={() => setAuthMode('login')}
                className={`py-1.5 rounded text-xs font-medium cursor-pointer ${
                  authMode === 'login' ? 'bg-[var(--sky-accent-soft)] text-[var(--sky-text)] font-bold' : 'text-[var(--sky-muted)]'
                }`}
              >
                {tr('signIn')}
              </button>
            </div>

            <form onSubmit={submitAuth} className="space-y-3">
              {authMode === 'register' && (
                <div>
                  <label className="block text-xs text-[var(--sky-muted)] mb-1">{tr('username')}</label>
                  <input
                    required
                    value={authUsername}
                    onChange={(e) => setAuthUsername(e.target.value)}
                    className="w-full bg-[var(--sky-surface-alt)] border border-[var(--sky-border)] rounded-lg px-3 py-2 text-sm focus:outline-none focus:border-[#d4af37]"
                  />
                </div>
              )}
              <div>
                <label className="block text-xs text-[var(--sky-muted)] mb-1">
                  {authMode === 'register' ? tr('email') : `${tr('email')} / ${tr('username')}`}
                </label>
                <input
                  required
                  value={authEmail}
                  onChange={(e) => setAuthEmail(e.target.value)}
                  className="w-full bg-[var(--sky-surface-alt)] border border-[var(--sky-border)] rounded-lg px-3 py-2 text-sm focus:outline-none focus:border-[#d4af37]"
                />
              </div>
              <div>
                <label className="block text-xs text-[var(--sky-muted)] mb-1">{tr('password')}</label>
                <input
                  required
                  type="password"
                  minLength={6}
                  value={authPassword}
                  onChange={(e) => setAuthPassword(e.target.value)}
                  className="w-full bg-[var(--sky-surface-alt)] border border-[var(--sky-border)] rounded-lg px-3 py-2 text-sm focus:outline-none focus:border-[#d4af37]"
                />
              </div>

              {authError && <div className="text-xs text-red-400">{authError}</div>}

              <button type="submit" className="w-full sky-btn py-2.5 rounded-lg text-sm font-semibold cursor-pointer">
                {authMode === 'register' ? tr('register') : tr('signIn')}
              </button>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
