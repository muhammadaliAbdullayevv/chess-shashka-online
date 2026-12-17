'use client';

import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { io, Socket } from 'socket.io-client';
import {
  applyChessMove,
  applyShashkaStep,
  BotDifficulty,
  ChessState,
  chooseChessBotMove,
  chooseShashkaBotTurn,
  createChessState,
  createShashkaState,
  GameEndReason,
  GameStatus,
  GameType,
  getLegalShashkaSteps,
  MoveRecord,
  PlayerColor,
  ShashkaState
} from '@cso/game-core';
import { Locale, SUPPORTED_LOCALES, t, TranslationKey } from '@cso/i18n';
import {
  Check,
  Copy,
  Flag,
  Globe,
  Handshake,
  Home,
  LogOut,
  MessageCircle,
  Moon,
  Play,
  RefreshCw,
  RotateCcw,
  Sun,
  Trophy,
  Undo2,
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
  reconnectDeadlineAt?: number | null;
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
  eloDeltaWhite?: number;
  eloDeltaBlack?: number;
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

interface EmoteEvent {
  fromColor: PlayerColor;
  emote: string;
}

function formatClock(ms: number): string {
  const totalSec = Math.max(0, Math.ceil(ms / 1000));
  const min = Math.floor(totalSec / 60);
  const sec = totalSec % 60;
  return `${String(min).padStart(2, '0')}:${String(sec).padStart(2, '0')}`;
}

export function GameWorkspace({ initialRoomCode }: { initialRoomCode?: string }) {
  const [locale, setLocale] = useState<Locale>('uz-Latn');
  const [isNight, setIsNight] = useState<boolean>(true);
  const [selectedGame, setSelectedGame] = useState<GameType>('shashka');
  const [selectedTc, setSelectedTc] = useState<string>('3+2');
  const [botDiff, setBotDiff] = useState<BotDifficulty>('medium');
  const [soundEnabled, setSoundEnabled] = useState<boolean>(true);
  const [emotesMuted, setEmotesMuted] = useState<boolean>(false);
  const [breakReminders, setBreakReminders] = useState<boolean>(false);
  const [showBreakDialog, setShowBreakDialog] = useState<boolean>(false);
  const [flipped, setFlipped] = useState<boolean>(false);

  const [mobileView, setMobileView] = useState<'home' | 'matchmaking' | 'arena' | 'ranking' | 'profile'>(
    initialRoomCode ? 'arena' : 'home'
  );
  const [rankingGame, setRankingGame] = useState<GameType>('shashka');
  const [leaderboard, setLeaderboard] = useState<UserProfile[]>([]);
  const [rankingModalOpen, setRankingModalOpen] = useState<boolean>(false);

  const [token, setToken] = useState<string | null>(null);
  const [user, setUser] = useState<UserProfile | null>(null);
  const [searching, setSearching] = useState<boolean>(false);
  const [searchSec, setSearchSec] = useState<number>(0);

  // Online room vs Local Offline Bot (with Undo stack)
  const [playMode, setPlayMode] = useState<'online' | 'bot'>('online');
  const [room, setRoom] = useState<RoomSnapshot | null>(null);
  const [localShashka, setLocalShashka] = useState<ShashkaState>(() => createShashkaState('uzbekistan_ru'));
  const [localChess, setLocalChess] = useState<ChessState>(() => createChessState());
  const [shashkaUndo, setShashkaUndo] = useState<ShashkaState[]>([]);
  const [chessUndo, setChessUndo] = useState<ChessState[]>([]);
  const [botThinking, setBotThinking] = useState<boolean>(false);

  const [joinCodeInput, setJoinCodeInput] = useState<string>(initialRoomCode ?? '');
  const [copiedLink, setCopiedLink] = useState<boolean>(false);
  const [bannerError, setBannerError] = useState<string | null>(null);
  const [activeEmote, setActiveEmote] = useState<EmoteEvent | null>(null);
  const [emoteMenuOpen, setEmoteMenuOpen] = useState<boolean>(false);
  const [resignConfirmOpen, setResignConfirmOpen] = useState<boolean>(false);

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

  const formatEmote = useCallback(
    (raw: string) => {
      if (raw === 'nice_move') return tr('emote_nice_move');
      if (raw === 'good_luck') return tr('emote_good_luck');
      if (raw === 'well_played') return tr('emote_well_played');
      if (raw === 'thanks') return tr('emote_thanks');
      return raw;
    },
    [tr]
  );

  // Restore saved preferences
  useEffect(() => {
    if (typeof window === 'undefined') return;
    const savedLoc = localStorage.getItem('cso_locale');
    if (savedLoc === 'en' || savedLoc === 'uz-Latn' || savedLoc === 'uz-Cyrl' || savedLoc === 'ru') {
      setLocale(savedLoc);
    }
    const savedTheme = localStorage.getItem('cso_theme') ?? 'night';
    const night = savedTheme !== 'day';
    setIsNight(night);
    document.documentElement.setAttribute('data-theme', night ? 'night' : 'day');
    setEmotesMuted(localStorage.getItem('cso_emotes_muted') === '1');
    setBreakReminders(localStorage.getItem('cso_break_reminders') === '1');
  }, []);

  const toggleTheme = () => {
    setIsNight((prev) => {
      const next = !prev;
      const val = next ? 'night' : 'day';
      localStorage.setItem('cso_theme', val);
      document.documentElement.setAttribute('data-theme', val);
      return next;
    });
  };

  const changeLocale = (next: Locale) => {
    setLocale(next);
    localStorage.setItem('cso_locale', next);
  };

  // Optional 30-min Break / Prayer reminder
  useEffect(() => {
    if (!breakReminders) return;
    const id = setInterval(() => setShowBreakDialog(true), 30 * 60 * 1000);
    return () => clearInterval(id);
  }, [breakReminders]);

  // Guest-first session bootstrap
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

  // Connect Socket.IO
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
      if (payload.searching) {
        setSearchSec(0);
        setMobileView('matchmaking');
      }
    });

    socket.on('room:state', (nextRoom: RoomSnapshot) => {
      snapshotTimeRef.current = Date.now();
      setNowMs(Date.now());
      setSearching(false);
      setPlayMode('online');
      setRoom(nextRoom);
      setSelectedGame(nextRoom.gameType);
      setMobileView('arena');
      setBannerError(null);

      if (nextRoom.moves.length > prevMoveCountRef.current) {
        const last = nextRoom.moves[nextRoom.moves.length - 1];
        if (nextRoom.chess?.inCheck) playBoardSound('check', soundEnabled);
        else if (last?.captured) playBoardSound('capture', soundEnabled);
        else playBoardSound('move', soundEnabled);
      }
      prevMoveCountRef.current = nextRoom.moves.length;
    });

    socket.on('game:emote', (ev: EmoteEvent) => {
      if (!emotesMuted) setActiveEmote(ev);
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
  }, [token, initialRoomCode, soundEnabled, emotesMuted, tr]);

  useEffect(() => {
    if (!activeEmote) return;
    const id = setTimeout(() => setActiveEmote(null), 2800);
    return () => clearTimeout(id);
  }, [activeEmote]);

  const loadLeaderboard = useCallback(() => {
    fetch(`${getApiUrl()}/api/leaderboard?game=${rankingGame}`)
      .then((r) => (r.ok ? r.json() : null))
      .then((data: { players?: UserProfile[] } | null) => {
        if (data?.players) setLeaderboard(data.players);
      })
      .catch(() => null);
  }, [rankingGame]);

  useEffect(() => {
    if (mobileView !== 'ranking' && !rankingModalOpen) return;
    loadLeaderboard();
  }, [mobileView, rankingModalOpen, loadLeaderboard]);

  useEffect(() => {
    const id = setInterval(() => setNowMs(Date.now()), 250);
    return () => clearInterval(id);
  }, []);

  useEffect(() => {
    if (!searching) return;
    const id = setInterval(() => setSearchSec((s) => s + 1), 1000);
    return () => clearInterval(id);
  }, [searching]);

  const activeGameType = playMode === 'online' && room ? room.gameType : selectedGame;
  const myColor: PlayerColor = useMemo(() => {
    if (playMode === 'online' && room && user) {
      return room.black?.id === user.id ? 'b' : 'w';
    }
    return 'w';
  }, [playMode, room, user]);

  const orientation: PlayerColor = flipped ? (myColor === 'w' ? 'b' : 'w') : myColor;

  const activeTurn: PlayerColor = useMemo(() => {
    if (playMode === 'online' && room) return room.turn;
    return activeGameType === 'shashka' ? localShashka.turn : localChess.turn;
  }, [playMode, room, activeGameType, localShashka.turn, localChess.turn]);

  const activeStatus: GameStatus = useMemo(() => {
    if (playMode === 'online' && room) return room.status;
    return activeGameType === 'shashka' ? localShashka.status : localChess.status;
  }, [playMode, room, activeGameType, localShashka.status, localChess.status]);

  const activeMoves: MoveRecord[] = useMemo(() => {
    if (playMode === 'online' && room) return room.moves;
    return activeGameType === 'shashka' ? localShashka.moves : localChess.moves;
  }, [playMode, room, activeGameType, localShashka.moves, localChess.moves]);

  const { liveWhiteMs, liveBlackMs } = useMemo(() => {
    if (playMode !== 'online' || !room) return { liveWhiteMs: 300_000, liveBlackMs: 300_000 };
    let w = room.whiteTimeMs;
    let b = room.blackTimeMs;
    if (room.status === 'active' && room.mode !== 'bot' && room.moves.length > 0) {
      const elapsed = Math.max(0, nowMs - snapshotTimeRef.current);
      if (room.turn === 'w') w = Math.max(0, w - elapsed);
      else b = Math.max(0, b - elapsed);
    }
    return { liveWhiteMs: w, liveBlackMs: b };
  }, [playMode, room, nowMs]);

  const canInteract =
    activeStatus === 'active' &&
    activeTurn === myColor &&
    !botThinking &&
    (playMode === 'bot' || room !== null);

  const shashkaHint = useMemo(() => {
    if (activeGameType !== 'shashka' || activeStatus !== 'active' || activeTurn !== myColor) return null;
    const st =
      playMode === 'online' && room?.shashka
        ? {
            variant: 'uzbekistan_ru' as const,
            board: room.shashka.board,
            turn: room.turn,
            chainSquare: room.shashka.chainSquare,
            pendingCaptures: room.shashka.pendingCaptures,
            damkaQuietPlies: 0,
            historyCounts: {},
            moves: [],
            status: 'active' as const
          }
        : localShashka;
    if (st.chainSquare) return tr('multiJumpHint');
    if (getLegalShashkaSteps(st).some((s) => s.isCapture)) return tr('mustCaptureHint');
    return null;
  }, [activeGameType, activeStatus, activeTurn, myColor, playMode, room, localShashka, tr]);

  const handlePlayOnline = () => {
    socketRef.current?.emit('queue:join', {
      gameType: selectedGame,
      timeControlId: selectedTc,
      ranked: user?.isGuest === false
    });
  };

  const handleCreateFriendRoom = () => {
    socketRef.current?.emit('room:create_friend', {
      gameType: selectedGame,
      timeControlId: selectedTc
    });
  };

  const handleJoinCode = () => {
    const clean = joinCodeInput.trim().toUpperCase();
    if (!clean) return;
    socketRef.current?.emit('room:join', { code: clean });
  };

  const handleStartBot = () => {
    setPlayMode('bot');
    setRoom(null);
    setFlipped(false);
    setLocalShashka(createShashkaState('uzbekistan_ru'));
    setLocalChess(createChessState());
    setShashkaUndo([]);
    setChessUndo([]);
    setMobileView('arena');
  };

  const handleUndoBot = () => {
    if (playMode !== 'bot' || botThinking) return;
    if (activeGameType === 'shashka' && shashkaUndo.length > 0) {
      setLocalShashka(shashkaUndo[shashkaUndo.length - 1]);
      setShashkaUndo((u) => u.slice(0, -1));
    } else if (activeGameType === 'chess' && chessUndo.length > 0) {
      setLocalChess(chessUndo[chessUndo.length - 1]);
      setChessUndo((u) => u.slice(0, -1));
    }
  };

  const triggerBotTurn = async (nextShashka?: ShashkaState, nextChess?: ChessState) => {
    setBotThinking(true);
    await new Promise((r) => setTimeout(r, 320));
    if (activeGameType === 'shashka' && nextShashka && nextShashka.status === 'active') {
      const steps = chooseShashkaBotTurn(nextShashka, botDiff);
      if (steps) {
        let cur = nextShashka;
        for (let i = 0; i < steps.length; i++) {
          const applied = applyShashkaStep(cur, steps[i].from, steps[i].to);
          if (!applied) break;
          cur = applied.state;
          setLocalShashka(cur);
          playBoardSound(applied.captured ? 'capture' : 'move', soundEnabled);
          if (i < steps.length - 1) await new Promise((r) => setTimeout(r, 240));
        }
      }
    } else if (activeGameType === 'chess' && nextChess && nextChess.status === 'active') {
      const mv = chooseChessBotMove(nextChess.fen, botDiff);
      if (mv) {
        const applied = applyChessMove(nextChess, mv.from, mv.to, mv.promotion);
        if (applied) {
          setLocalChess(applied.state);
          playBoardSound(applied.state.inCheck ? 'check' : applied.captured ? 'capture' : 'move', soundEnabled);
        }
      }
    }
    setBotThinking(false);
  };

  const handleMove = (from: string, to: string, promotion?: 'q' | 'r' | 'b' | 'n') => {
    if (playMode === 'online' && room) {
      socketRef.current?.emit('game:move', { roomId: room.roomId, from, to, promotion });
      return;
    }
    if (activeGameType === 'shashka') {
      if (!localShashka.chainSquare) setShashkaUndo((u) => [...u.slice(-19), localShashka]);
      const res = applyShashkaStep(localShashka, from, to);
      if (!res) return;
      setLocalShashka(res.state);
      playBoardSound(res.captured ? 'capture' : 'move', soundEnabled);
      if (res.turnEnded && res.state.status === 'active') {
        void triggerBotTurn(res.state, undefined);
      }
    } else {
      setChessUndo((u) => [...u.slice(-19), localChess]);
      const res = applyChessMove(localChess, from, to, promotion);
      if (!res) return;
      setLocalChess(res.state);
      playBoardSound(res.state.inCheck ? 'check' : res.captured ? 'capture' : 'move', soundEnabled);
      if (res.state.status === 'active') {
        void triggerBotTurn(undefined, res.state);
      }
    }
  };

  const sendEmote = (emote: string) => {
    if (room) socketRef.current?.emit('game:emote', { roomId: room.roomId, emote });
    setActiveEmote({ fromColor: myColor, emote });
    setEmoteMenuOpen(false);
  };

  const copyInviteLink = async () => {
    if (!room || typeof window === 'undefined') return;
    await navigator.clipboard.writeText(`${window.location.origin}/play/${room.code}`);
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
    }
  };

  const topSeat = orientation === 'w' ? room?.black : room?.white;
  const bottomSeat = orientation === 'w' ? room?.white : room?.black;
  const topClock = orientation === 'w' ? liveBlackMs : liveWhiteMs;
  const bottomClock = orientation === 'w' ? liveWhiteMs : liveBlackMs;
  const topActive = activeStatus === 'active' && activeTurn !== orientation;
  const bottomActive = activeStatus === 'active' && activeTurn === orientation;
  const topReconnectSec = topSeat?.reconnectDeadlineAt
    ? Math.max(0, Math.ceil((topSeat.reconnectDeadlineAt - nowMs) / 1000))
    : null;
  const myEloDelta = myColor === 'w' ? room?.eloDeltaWhite : room?.eloDeltaBlack;

  return (
    <div className="min-h-screen flex flex-col text-[var(--club-text)]">
      {/* Desktop Header (Always on lg+) / Mobile Top Banner ONLY on Home! */}
      <header
        className={`border-b border-[var(--club-border)] bg-[var(--club-dock)] backdrop-blur-md sticky top-0 z-30 ${
          mobileView === 'home' ? 'block' : 'hidden lg:block'
        }`}
      >
        <div className="max-w-7xl mx-auto px-4 h-16 flex items-center justify-between gap-3">
          <div className="flex items-center gap-2.5 min-w-0">
            <div className="w-9 h-9 rounded-xl btn-emerald flex items-center justify-center font-black text-base shrink-0">
              ♞
            </div>
            <div className="min-w-0">
              <h1 className="text-sm sm:text-base font-extrabold tracking-tight truncate">{tr('appName')}</h1>
              <p className="text-xs font-semibold text-[var(--club-muted)] truncate">{tr('tagline')}</p>
            </div>
          </div>

          <nav className="hidden lg:flex items-center gap-1 bg-[var(--club-surface-alt)] p-1 rounded-xl border border-[var(--club-border)]">
            <button
              type="button"
              onClick={() => setSelectedGame('shashka')}
              className={`px-3.5 py-1.5 rounded-lg text-xs font-extrabold cursor-pointer ${
                activeGameType === 'shashka' ? 'bg-[var(--club-emerald)] text-white' : 'text-[var(--club-muted)]'
              }`}
            >
              {tr('navShashka')}
            </button>
            <button
              type="button"
              onClick={() => setSelectedGame('chess')}
              className={`px-3.5 py-1.5 rounded-lg text-xs font-extrabold cursor-pointer ${
                activeGameType === 'chess' ? 'bg-[var(--club-emerald)] text-white' : 'text-[var(--club-muted)]'
              }`}
            >
              {tr('navChess')}
            </button>
            <button
              type="button"
              onClick={() => setRankingModalOpen(true)}
              className="inline-flex items-center gap-1 px-3.5 py-1.5 rounded-lg text-xs font-extrabold text-[var(--club-muted)] hover:text-[var(--club-text)] cursor-pointer"
            >
              <Trophy className="w-3.5 h-3.5 text-[var(--club-amber)]" />
              {tr('navRanking')}
            </button>
          </nav>

          <div className="flex items-center gap-2 shrink-0">
            <span className="px-2.5 py-1 rounded-xl bg-[var(--club-amber-soft)] border border-[var(--club-amber)] text-xs font-extrabold tabular-nums text-[var(--club-amber)]">
              ♛ {selectedGame === 'chess' ? user?.eloChess ?? 1200 : user?.eloShashka ?? 1200}
            </span>
            <button
              type="button"
              onClick={toggleTheme}
              title={tr('appearance')}
              className="p-2 rounded-xl bg-[var(--club-surface-alt)] border border-[var(--club-border)] text-[var(--club-emerald-text)] cursor-pointer"
            >
              {isNight ? <Moon className="w-4 h-4" /> : <Sun className="w-4 h-4" />}
            </button>
            <div className="hidden sm:flex items-center gap-1.5 bg-[var(--club-surface-alt)] border border-[var(--club-border)] rounded-xl px-2.5 py-1.5">
              <Globe className="w-3.5 h-3.5 text-[var(--club-emerald-text)]" />
              <select
                value={locale}
                onChange={(e) => changeLocale(e.target.value as Locale)}
                className="bg-transparent text-xs font-bold focus:outline-none cursor-pointer"
              >
                {SUPPORTED_LOCALES.map((loc) => (
                  <option key={loc.code} value={loc.code} className="bg-[var(--club-surface-alt)]">
                    {loc.nativeName}
                  </option>
                ))}
              </select>
            </div>
            {user?.isGuest !== false ? (
              <button
                type="button"
                onClick={() => setAuthModalOpen(true)}
                className="hidden sm:inline-flex btn-indigo px-3.5 py-1.5 rounded-xl text-xs font-extrabold whitespace-nowrap cursor-pointer"
              >
                {tr('logIn')}
              </button>
            ) : (
              <button
                type="button"
                onClick={signOutToGuest}
                className="hidden sm:inline-flex p-2 rounded-xl bg-[var(--club-surface-alt)] border border-[var(--club-border)] cursor-pointer"
              >
                <LogOut className="w-4 h-4" />
              </button>
            )}
          </div>
        </div>
      </header>

      {/* Main Content */}
      <main className="flex-1 max-w-7xl w-full mx-auto px-2 sm:px-4 pt-3 pb-24 lg:py-5 grid grid-cols-1 lg:grid-cols-12 gap-5 items-start">
        {/* Left Column: Match Launcher (Home on mobile, always on desktop) */}
        <section className={`lg:col-span-3 space-y-3 order-2 lg:order-1 ${mobileView === 'home' ? 'block' : 'hidden lg:block'}`}>
          {/* Game Cards */}
          <div className="grid grid-cols-2 gap-2.5">
            {(['shashka', 'chess'] as const).map((g) => {
              const on = selectedGame === g;
              return (
                <button
                  key={g}
                  type="button"
                  onClick={() => setSelectedGame(g)}
                  className={`text-left rounded-2xl p-3 bg-[var(--club-surface)] border-2 transition cursor-pointer ${
                    on ? 'border-[var(--club-emerald)] shadow-md' : 'border-[var(--club-border)]'
                  }`}
                >
                  <div className="flex items-center justify-between gap-1">
                    <span className="px-2 py-0.5 rounded-lg text-xs font-extrabold bg-[var(--club-surface-alt)]">
                      {g === 'shashka' ? '8×8' : 'FIDE'}
                    </span>
                    {on && (
                      <span className="px-2 py-0.5 rounded-lg text-xs font-extrabold bg-[var(--club-emerald)] text-white">
                        {tr('activeBadge')}
                      </span>
                    )}
                  </div>
                  <div className="text-sm font-black mt-2">{g === 'shashka' ? tr('navShashka') : tr('navChess')}</div>
                  <div className="text-xs font-semibold text-[var(--club-muted)]">
                    {g === 'shashka' ? 'Uzbekistan' : 'Standard'}
                  </div>
                </button>
              );
            })}
          </div>

          {/* Play Online Card + Optional Time Control */}
          <div className="rounded-2xl p-3.5 bg-[var(--club-surface)] border border-[var(--club-border)] space-y-2.5">
            <button
              type="button"
              onClick={handlePlayOnline}
              className="w-full btn-emerald rounded-xl py-3 px-4 flex items-center justify-between cursor-pointer"
            >
              <div className="text-left">
                <div className="text-sm font-black">{tr('findMatch')}</div>
                <div className="text-xs font-semibold opacity-90">{tr('livePvpDesc')}</div>
              </div>
              <Play className="w-5 h-5 fill-current" />
            </button>
            <div className="grid grid-cols-3 gap-1.5">
              {[
                { id: '3+2', label: '3+2' },
                { id: '5+0', label: '5 min' },
                { id: '10+0', label: '10 min' }
              ].map((tc) => (
                <button
                  key={tc.id}
                  type="button"
                  onClick={() => setSelectedTc(tc.id)}
                  className={`py-1.5 rounded-lg text-xs font-extrabold border cursor-pointer ${
                    selectedTc === tc.id
                      ? 'bg-[var(--club-emerald-soft)] border-[var(--club-emerald)] text-[var(--club-emerald-text)]'
                      : 'bg-[var(--club-surface-alt)] border-[var(--club-border)] text-[var(--club-muted)]'
                  }`}
                >
                  {tc.label}
                </button>
              ))}
            </div>
          </div>

          {/* With Friend & Vs Bot AI */}
          <div className="grid grid-cols-2 gap-2.5">
            <button
              type="button"
              onClick={handleCreateFriendRoom}
              className="btn-indigo rounded-2xl p-3 text-left cursor-pointer"
            >
              <div className="text-sm font-black">{tr('modeFriend')}</div>
              <div className="text-xs font-semibold opacity-90 mt-0.5">{tr('withFriendDesc')}</div>
            </button>

            <div className="rounded-2xl p-3 bg-[var(--club-surface)] border border-[var(--club-border)] space-y-2">
              <button type="button" onClick={handleStartBot} className="w-full text-left cursor-pointer">
                <div className="text-sm font-black">{tr('modeBot')}</div>
                <div className="text-xs font-semibold text-[var(--club-muted)]">{tr('offline3Levels')}</div>
              </button>
              <div className="grid grid-cols-3 gap-1">
                {(['easy', 'medium', 'hard'] as const).map((d) => (
                  <button
                    key={d}
                    type="button"
                    onClick={() => setBotDiff(d)}
                    className={`py-1 rounded text-xs font-bold border cursor-pointer ${
                      botDiff === d
                        ? 'bg-[var(--club-emerald-soft)] border-[var(--club-emerald)] text-[var(--club-emerald-text)]'
                        : 'bg-[var(--club-surface-alt)] border-[var(--club-border)] text-[var(--club-muted)]'
                    }`}
                  >
                    {d === 'easy' ? tr('difficultyEasy') : d === 'medium' ? 'Med' : tr('difficultyHard')}
                  </button>
                ))}
              </div>
            </div>
          </div>

          {/* Interactive Room Code Join Box */}
          <div className="rounded-2xl p-2 bg-[var(--club-surface)] border border-[var(--club-border)] flex items-center gap-2">
            <input
              value={joinCodeInput}
              onChange={(e) => setJoinCodeInput(e.target.value.toUpperCase())}
              placeholder={`${tr('enterRoomCode')}: A7K9P2`}
              className="flex-1 min-w-0 bg-[var(--club-surface-alt)] border border-[var(--club-border)] rounded-xl px-3 py-2 text-xs font-mono font-bold uppercase focus:outline-none focus:border-[var(--club-emerald)]"
            />
            <button
              type="button"
              onClick={handleJoinCode}
              className="btn-amber px-4 py-2 rounded-xl text-xs font-black cursor-pointer"
            >
              {tr('join')}
            </button>
          </div>

          {bannerError && (
            <div className="rounded-xl p-3 bg-amber-500/15 border border-amber-500/40 text-xs font-semibold">
              {bannerError}
            </div>
          )}
        </section>

        {/* Matchmaking Screen (Mobile centered VS screen) */}
        {mobileView === 'matchmaking' && (
          <section className="lg:hidden flex flex-col items-center justify-center min-h-[75vh] px-4 space-y-5">
            <span className="px-3 py-1 rounded-full text-xs font-extrabold bg-[var(--club-emerald-soft)] border border-[var(--club-emerald)] text-[var(--club-emerald-text)]">
              {selectedGame === 'shashka' ? 'UZBEKISTAN SHASHKA' : 'CLASSIC CHESS'}
            </span>
            <div className="flex items-center gap-2 text-lg font-black font-mono">
              <span className="w-2.5 h-2.5 rounded-full bg-[var(--club-emerald)] animate-pulse" />
              <span>
                {tr('matchingOpponent')} 0:{String(searchSec).padStart(2, '0')}
              </span>
            </div>
            <div className="w-full max-w-sm rounded-3xl p-5 bg-[var(--club-surface)] border border-[var(--club-border)] grid grid-cols-[1fr_auto_1fr] items-center gap-3 text-center">
              <div className="space-y-1.5">
                <div className="w-16 h-16 mx-auto rounded-2xl btn-emerald flex items-center justify-center text-xl font-black">
                  {(user?.username ?? 'Y')[0]}
                </div>
                <div className="text-xs font-extrabold truncate">{user?.username ?? 'You'}</div>
                <div className="text-xs font-mono text-[var(--club-emerald-text)]">
                  {selectedGame === 'chess' ? user?.eloChess ?? 1200 : user?.eloShashka ?? 1200} ELO
                </div>
              </div>
              <div className="w-10 h-10 rounded-full bg-[var(--club-amber-soft)] border border-[var(--club-amber)] flex items-center justify-center text-xs font-black text-[var(--club-amber)]">
                VS
              </div>
              <div className="space-y-1.5">
                <div className="w-16 h-16 mx-auto rounded-2xl bg-[var(--club-surface-alt)] border-2 border-dashed border-[var(--club-border)] flex items-center justify-center text-xl font-black animate-pulse">
                  ?
                </div>
                <div className="text-xs font-bold text-[var(--club-muted)]">{tr('searchingMatch')}</div>
              </div>
            </div>
            <button
              type="button"
              onClick={() => {
                socketRef.current?.emit('queue:leave');
                setSearching(false);
                setMobileView('home');
              }}
              className="px-6 py-2.5 rounded-xl bg-[var(--club-surface)] border border-[var(--club-border)] text-xs font-extrabold cursor-pointer"
            >
              {tr('cancelSearch')}
            </button>
          </section>
        )}

        {/* Center Column: Match Arena (No Top Banner on mobile!) */}
        <section
          className={`lg:col-span-6 flex-col items-center order-1 lg:order-2 ${
            mobileView === 'arena' ? 'flex' : 'hidden lg:flex'
          }`}
        >
          <div className="w-full max-w-[540px] space-y-2">
            {/* Opponent Player Card */}
            <div
              className={`rounded-2xl px-3.5 py-2.5 bg-[var(--club-surface)] border-2 flex items-center justify-between transition ${
                topReconnectSec !== null
                  ? 'border-[var(--club-amber)]'
                  : topActive
                    ? 'border-[var(--club-emerald)] shadow-[0_0_16px_rgba(34,160,107,0.22)]'
                    : 'border-[var(--club-border)]'
              }`}
            >
              <div className="flex items-center gap-2.5 min-w-0">
                <div className="w-8 h-8 rounded-xl bg-[var(--club-surface-alt)] flex items-center justify-center font-black text-xs shrink-0">
                  {(playMode === 'online' ? topSeat?.username ?? '?' : 'B')[0]}
                </div>
                <div className="min-w-0">
                  <div className="text-xs font-extrabold truncate">
                    {playMode === 'online'
                      ? topSeat?.username ?? tr('waitingForFriend')
                      : `${activeGameType === 'chess' ? 'GrandBot' : 'DamkaBot'} (${botDiff})`}
                  </div>
                  <div className="text-xs font-semibold text-[var(--club-muted)]">
                    {topReconnectSec !== null
                      ? `${tr('reconnecting')} (${topReconnectSec}s)`
                      : `${playMode === 'online' ? topSeat?.rating ?? 1200 : botDiff === 'easy' ? 950 : botDiff === 'medium' ? 1400 : 1850} ELO`}
                  </div>
                </div>
              </div>
              <span
                className={`px-2.5 py-1 rounded-xl text-sm font-mono font-black tabular-nums ${
                  topActive ? 'bg-[var(--club-emerald)] text-white' : 'bg-[var(--club-surface-alt)]'
                }`}
              >
                {formatClock(topClock)}
              </span>
            </div>

            {/* Hints & Incoming Emote */}
            <div className="flex items-center justify-between px-1 min-h-5">
              <span className="text-xs font-extrabold text-[var(--club-emerald-text)]">
                {botThinking
                  ? tr('botThinking')
                  : shashkaHint ?? (activeStatus === 'active' ? (activeTurn === myColor ? tr('yourTurn') : tr('opponentTurn')) : '')}
              </span>
              {activeEmote && (
                <span className="px-2.5 py-0.5 rounded-lg bg-[var(--club-surface)] border border-[var(--club-emerald)] text-xs font-bold">
                  {formatEmote(activeEmote.emote)}
                </span>
              )}
            </div>

            {/* Walnut & Maple Board */}
            <BoardView
              gameType={activeGameType}
              orientation={orientation}
              turn={activeTurn}
              canInteract={canInteract}
              lastMove={
                activeMoves.length > 0
                  ? { from: activeMoves[activeMoves.length - 1].from, to: activeMoves[activeMoves.length - 1].to }
                  : null
              }
              chessFen={
                activeGameType === 'chess'
                  ? playMode === 'online'
                    ? room?.chess?.fen
                    : localChess.fen
                  : undefined
              }
              chessInCheck={
                activeGameType === 'chess'
                  ? playMode === 'online'
                    ? room?.chess?.inCheck
                    : localChess.inCheck
                  : undefined
              }
              shashkaState={
                activeGameType === 'shashka'
                  ? playMode === 'online' && room?.shashka
                    ? room.shashka
                    : {
                        board: localShashka.board,
                        chainSquare: localShashka.chainSquare,
                        pendingCaptures: localShashka.pendingCaptures
                      }
                  : undefined
              }
              onMove={handleMove}
            />

            {/* Self Card */}
            <div
              className={`rounded-2xl px-3.5 py-2.5 bg-[var(--club-surface)] border-2 flex items-center justify-between transition ${
                bottomActive ? 'border-[var(--club-emerald)] shadow-[0_0_16px_rgba(34,160,107,0.22)]' : 'border-[var(--club-border)]'
              }`}
            >
              <div className="flex items-center gap-2.5 min-w-0">
                <div className="w-8 h-8 rounded-xl btn-emerald flex items-center justify-center font-black text-xs shrink-0">
                  {(user?.username ?? 'Y')[0]}
                </div>
                <div className="min-w-0">
                  <div className="text-xs font-extrabold truncate">{user?.username ?? 'You'}</div>
                  <div className="text-xs font-semibold text-[var(--club-muted)]">
                    {activeGameType === 'chess' ? user?.eloChess ?? 1200 : user?.eloShashka ?? 1200} ELO
                  </div>
                </div>
              </div>
              <span
                className={`px-2.5 py-1 rounded-xl text-sm font-mono font-black tabular-nums ${
                  bottomActive ? 'bg-[var(--club-emerald)] text-white' : 'bg-[var(--club-surface-alt)]'
                }`}
              >
                {formatClock(bottomClock)}
              </span>
            </div>

            {/* Friend Invite Banner */}
            {playMode === 'online' && room?.mode === 'friend' && room.status === 'waiting' && (
              <div className="rounded-2xl p-3 bg-[var(--club-emerald-soft)] border border-[var(--club-emerald)] flex items-center justify-between gap-2">
                <span className="text-xs font-mono font-extrabold text-[var(--club-emerald-text)]">
                  {tr('shareCode')}: {room.code}
                </span>
                <button
                  type="button"
                  onClick={copyInviteLink}
                  className="btn-emerald px-3 py-1.5 rounded-xl text-xs font-black flex items-center gap-1 cursor-pointer"
                >
                  {copiedLink ? <Check className="w-3.5 h-3.5" /> : <Copy className="w-3.5 h-3.5" />}
                  {copiedLink ? tr('linkCopied') : tr('copyLink')}
                </button>
              </div>
            )}

            {/* Draw Offer Banner */}
            {playMode === 'online' && room?.status === 'active' && room.drawOfferBy && room.drawOfferBy !== myColor && (
              <div className="rounded-2xl p-3 bg-[var(--club-surface)] border border-[var(--club-emerald)] flex items-center justify-between gap-2">
                <span className="text-xs font-extrabold">{tr('drawOffered')}</span>
                <div className="flex gap-1.5">
                  <button
                    type="button"
                    onClick={() => socketRef.current?.emit('game:draw_respond', { roomId: room.roomId, accept: true })}
                    className="btn-emerald px-3 py-1.5 rounded-xl text-xs font-black cursor-pointer"
                  >
                    {tr('acceptDraw')}
                  </button>
                  <button
                    type="button"
                    onClick={() => socketRef.current?.emit('game:draw_respond', { roomId: room.roomId, accept: false })}
                    className="px-3 py-1.5 rounded-xl bg-[var(--club-surface-alt)] text-xs font-bold cursor-pointer"
                  >
                    {tr('declineDraw')}
                  </button>
                </div>
              </div>
            )}

            {/* Post-Match Result Card */}
            {activeStatus !== 'active' && activeStatus !== 'waiting' && (
              <div className="rounded-2xl p-3 bg-[var(--club-surface)] border-2 border-[var(--club-emerald)] flex items-center justify-between gap-2">
                <div className="text-sm font-black text-[var(--club-emerald-text)]">
                  {activeStatus === 'draw'
                    ? tr('draw')
                    : (activeStatus === 'white_wins' && myColor === 'w') || (activeStatus === 'black_wins' && myColor === 'b')
                      ? tr('victory')
                      : tr('defeat')}
                  {myEloDelta !== undefined ? ` (${myEloDelta >= 0 ? `+${myEloDelta}` : myEloDelta} ELO)` : ''}
                </div>
                <div className="flex gap-1.5">
                  <button
                    type="button"
                    onClick={() => (playMode === 'online' && room ? socketRef.current?.emit('game:rematch', { roomId: room.roomId }) : handleStartBot())}
                    className="btn-emerald px-3.5 py-1.5 rounded-xl text-xs font-black cursor-pointer"
                  >
                    {tr('rematch')}
                  </button>
                  <button
                    type="button"
                    onClick={() => setMobileView('home')}
                    className="lg:hidden px-3 py-1.5 rounded-xl bg-[var(--club-surface-alt)] text-xs font-bold cursor-pointer"
                  >
                    {tr('navHome')}
                  </button>
                </div>
              </div>
            )}

            {/* Mobile In-Game Action Dock */}
            <div className="lg:hidden grid grid-cols-4 gap-1.5 p-1.5 rounded-2xl bg-[var(--club-dock)] border border-[var(--club-border)]">
              <button
                type="button"
                onClick={() => setFlipped((f) => !f)}
                className="py-2 rounded-xl bg-[var(--club-surface-alt)] text-xs font-extrabold flex flex-col items-center gap-0.5 cursor-pointer"
              >
                <RotateCcw className="w-4 h-4" />
                <span>{tr('flipBoard')}</span>
              </button>
              {playMode === 'bot' ? (
                <button
                  type="button"
                  onClick={handleUndoBot}
                  className="py-2 rounded-xl bg-[var(--club-surface-alt)] text-xs font-extrabold flex flex-col items-center gap-0.5 cursor-pointer"
                >
                  <Undo2 className="w-4 h-4" />
                  <span>{tr('undoMove')}</span>
                </button>
              ) : (
                <button
                  type="button"
                  onClick={() => setEmoteMenuOpen((o) => !o)}
                  className="py-2 rounded-xl bg-[var(--club-emerald-soft)] text-[var(--club-emerald-text)] text-xs font-extrabold flex flex-col items-center gap-0.5 cursor-pointer"
                >
                  <MessageCircle className="w-4 h-4" />
                  <span>{tr('quickEmotes')}</span>
                </button>
              )}
              {playMode === 'online' && room && activeStatus === 'active' ? (
                <button
                  type="button"
                  onClick={() => socketRef.current?.emit('game:draw_offer', { roomId: room.roomId })}
                  className="py-2 rounded-xl bg-[var(--club-surface-alt)] text-xs font-extrabold flex flex-col items-center gap-0.5 cursor-pointer"
                >
                  <Handshake className="w-4 h-4" />
                  <span>{tr('offerDraw')}</span>
                </button>
              ) : (
                <button
                  type="button"
                  onClick={() => setMobileView('home')}
                  className="py-2 rounded-xl bg-[var(--club-surface-alt)] text-xs font-extrabold flex flex-col items-center gap-0.5 cursor-pointer"
                >
                  <Home className="w-4 h-4" />
                  <span>{tr('navHome')}</span>
                </button>
              )}
              <button
                type="button"
                onClick={() => setResignConfirmOpen(true)}
                className="py-2 rounded-xl bg-[var(--club-surface-alt)] text-rose-500 text-xs font-extrabold flex flex-col items-center gap-0.5 cursor-pointer"
              >
                <Flag className="w-4 h-4" />
                <span>{tr('resign')}</span>
              </button>
            </div>
          </div>
        </section>

        {/* Right Column: Moves Log & Controls (Desktop) */}
        <section className="hidden lg:block lg:col-span-3 space-y-3 order-3">
          <div className="rounded-2xl bg-[var(--club-surface)] border border-[var(--club-border)] p-4 space-y-3">
            <div className="flex items-center justify-between border-b border-[var(--club-border)] pb-2">
              <h2 className="text-sm font-black">{tr('moves')}</h2>
              <div className="flex items-center gap-2">
                {playMode === 'bot' && (
                  <button
                    type="button"
                    onClick={handleUndoBot}
                    className="flex items-center gap-1 text-xs font-bold text-[var(--club-emerald-text)] cursor-pointer"
                  >
                    <Undo2 className="w-3.5 h-3.5" />
                    {tr('undoMove')}
                  </button>
                )}
                <button
                  type="button"
                  onClick={() => setFlipped((f) => !f)}
                  className="flex items-center gap-1 text-xs font-bold text-[var(--club-muted)] cursor-pointer"
                >
                  <RotateCcw className="w-3.5 h-3.5" />
                  {tr('flipBoard')}
                </button>
              </div>
            </div>

            <div className="h-56 overflow-y-auto pr-1 text-xs font-mono space-y-1">
              {activeMoves.length === 0 ? (
                <div className="text-[var(--club-muted)] font-sans py-6 text-center">{tr('noMovesYet')}</div>
              ) : (
                Array.from({ length: Math.ceil(activeMoves.length / 2) }, (_, idx) => (
                  <div key={idx} className="grid grid-cols-[28px_1fr_1fr] gap-2 px-2 py-1 rounded bg-[var(--club-surface-alt)] tabular-nums">
                    <span className="text-[var(--club-muted)]">{idx + 1}.</span>
                    <span className="font-bold">{activeMoves[idx * 2]?.notation ?? ''}</span>
                    <span>{activeMoves[idx * 2 + 1]?.notation ?? ''}</span>
                  </div>
                ))
              )}
            </div>

            <div className="grid grid-cols-2 gap-2 pt-1 border-t border-[var(--club-border)]">
              <button
                type="button"
                onClick={() => setEmoteMenuOpen((o) => !o)}
                className="py-2 rounded-xl bg-[var(--club-emerald-soft)] text-[var(--club-emerald-text)] text-xs font-extrabold flex items-center justify-center gap-1.5 cursor-pointer"
              >
                <MessageCircle className="w-3.5 h-3.5" />
                {tr('quickEmotes')}
              </button>
              <button
                type="button"
                onClick={() => setResignConfirmOpen(true)}
                className="py-2 rounded-xl bg-[var(--club-surface-alt)] border border-[var(--club-border)] text-rose-500 text-xs font-extrabold flex items-center justify-center gap-1.5 cursor-pointer"
              >
                <Flag className="w-3.5 h-3.5" />
                {tr('resign')}
              </button>
            </div>
          </div>
        </section>

        {/* Mobile Ranking View (NO Top Banner!) */}
        {mobileView === 'ranking' && (
          <section className="lg:hidden space-y-3 px-2">
            <div className="flex items-center justify-between">
              <h2 className="text-xl font-black">{tr('navRanking')}</h2>
              <button
                type="button"
                onClick={loadLeaderboard}
                className="p-2 rounded-xl bg-[var(--club-surface)] border border-[var(--club-border)] cursor-pointer"
              >
                <RefreshCw className="w-4 h-4 text-[var(--club-emerald-text)]" />
              </button>
            </div>
            <div className="grid grid-cols-2 gap-1.5 p-1 rounded-2xl bg-[var(--club-surface)] border border-[var(--club-border)]">
              {(['shashka', 'chess'] as const).map((g) => (
                <button
                  key={g}
                  type="button"
                  onClick={() => setRankingGame(g)}
                  className={`py-2 rounded-xl text-xs font-extrabold cursor-pointer ${
                    rankingGame === g ? 'bg-[var(--club-emerald)] text-white' : 'text-[var(--club-muted)]'
                  }`}
                >
                  {g === 'shashka' ? tr('navShashka') : tr('navChess')}
                </button>
              ))}
            </div>
            <div className="space-y-2">
              {leaderboard.length === 0 ? (
                <div className="rounded-2xl p-6 bg-[var(--club-surface)] border border-[var(--club-border)] text-center text-xs text-[var(--club-muted)]">
                  {tr('leaderboardEmpty')}
                </div>
              ) : (
                leaderboard.map((p, idx) => {
                  const isMe = p.id === user?.id;
                  const badgeCls =
                    idx === 0
                      ? 'bg-[#F59E0B] text-[#2B1702]'
                      : idx === 1
                        ? 'bg-[#CBD5E1] text-[#0F172A]'
                        : idx === 2
                          ? 'bg-[#B45309] text-white'
                          : 'bg-[var(--club-surface-alt)] text-[var(--club-muted)]';
                  return (
                    <div
                      key={p.id}
                      className={`flex items-center justify-between px-3.5 py-2.5 rounded-2xl border ${
                        isMe
                          ? 'bg-[var(--club-emerald-soft)] border-[var(--club-emerald)] border-l-4'
                          : 'bg-[var(--club-surface)] border-[var(--club-border)]'
                      }`}
                    >
                      <div className="flex items-center gap-3">
                        <span className={`w-7 h-7 rounded-full flex items-center justify-center text-xs font-black font-mono ${badgeCls}`}>
                          #{idx + 1}
                        </span>
                        <div>
                          <div className="text-sm font-extrabold">{p.username}</div>
                          <div className="text-xs text-[var(--club-muted)]">
                            {tr('winsLabel')}: {p.wins} / {p.gamesPlayed}
                          </div>
                        </div>
                      </div>
                      <span className="font-mono font-black text-sm text-[var(--club-emerald-text)] tabular-nums">
                        {rankingGame === 'chess' ? p.eloChess : p.eloShashka}
                      </span>
                    </div>
                  );
                })
              )}
            </div>
          </section>
        )}

        {/* Mobile Profile View (NO Top Banner!) */}
        {mobileView === 'profile' && (
          <section className="lg:hidden space-y-3 px-2">
            <h2 className="text-xl font-black">{tr('navProfile')}</h2>
            <div className="rounded-2xl p-3.5 bg-[var(--club-surface)] border border-[var(--club-border)] flex items-center justify-between gap-2">
              <div className="flex items-center gap-3 min-w-0">
                <div className="w-11 h-11 rounded-xl btn-emerald flex items-center justify-center font-black text-base shrink-0">
                  {(user?.username ?? 'P')[0]}
                </div>
                <div className="min-w-0">
                  <div className="text-sm font-extrabold truncate">{user?.username ?? 'Player'}</div>
                  <div className="text-xs font-bold text-[var(--club-emerald-text)]">{tr('tagline')}</div>
                </div>
              </div>
              {user?.isGuest !== false ? (
                <button
                  type="button"
                  onClick={() => setAuthModalOpen(true)}
                  className="btn-indigo px-4 py-2 rounded-xl text-xs font-black whitespace-nowrap shrink-0 cursor-pointer"
                >
                  {tr('logIn')}
                </button>
              ) : (
                <button
                  type="button"
                  onClick={signOutToGuest}
                  className="px-3 py-1.5 rounded-xl bg-[var(--club-surface-alt)] border border-[var(--club-border)] text-xs font-bold text-rose-500 whitespace-nowrap cursor-pointer"
                >
                  {tr('signOut')}
                </button>
              )}
            </div>

            <div className="grid grid-cols-2 gap-2">
              <div className="rounded-2xl p-3 bg-[var(--club-surface)] border border-[var(--club-border)]">
                <div className="text-xs font-bold text-[var(--club-muted)]">{tr('navShashka')}</div>
                <div className="text-lg font-mono font-black text-[var(--club-emerald-text)]">{user?.eloShashka ?? 1200}</div>
              </div>
              <div className="rounded-2xl p-3 bg-[var(--club-surface)] border border-[var(--club-border)]">
                <div className="text-xs font-bold text-[var(--club-muted)]">{tr('navChess')}</div>
                <div className="text-lg font-mono font-black text-[var(--club-emerald-text)]">{user?.eloChess ?? 1200}</div>
              </div>
              <div className="rounded-2xl p-3 bg-[var(--club-surface)] border border-[var(--club-border)]">
                <div className="text-xs font-bold text-[var(--club-muted)]">{tr('gamesPlayed')}</div>
                <div className="text-lg font-mono font-black">{user?.gamesPlayed ?? 0}</div>
              </div>
              <div className="rounded-2xl p-3 bg-[var(--club-surface)] border border-[var(--club-border)]">
                <div className="text-xs font-bold text-[var(--club-muted)]">{tr('winRate')}</div>
                <div className="text-lg font-mono font-black">
                  {user && user.gamesPlayed > 0 ? `${Math.round((user.wins * 100) / user.gamesPlayed)}%` : '0%'}
                </div>
              </div>
            </div>

            <div className="rounded-2xl p-3.5 bg-[var(--club-surface)] border border-[var(--club-border)] space-y-3 text-xs font-bold">
              <div className="flex items-center justify-between">
                <span>{tr('appearance')}</span>
                <button
                  type="button"
                  onClick={toggleTheme}
                  className="px-3 py-1.5 rounded-xl bg-[var(--club-surface-alt)] border border-[var(--club-border)] cursor-pointer"
                >
                  {isNight ? tr('nightMode') : tr('dayMode')}
                </button>
              </div>
              <div className="flex items-center justify-between border-t border-[var(--club-border)] pt-2.5">
                <span>{tr('soundHaptics')}</span>
                <button
                  type="button"
                  onClick={() => setSoundEnabled((s) => !s)}
                  className={`px-3 py-1 rounded-lg font-black cursor-pointer ${
                    soundEnabled ? 'bg-[var(--club-emerald)] text-white' : 'bg-[var(--club-surface-alt)] text-[var(--club-muted)]'
                  }`}
                >
                  {soundEnabled ? 'ON' : 'OFF'}
                </button>
              </div>
              <div className="flex items-center justify-between border-t border-[var(--club-border)] pt-2.5">
                <div>
                  <div>{tr('breakReminder')}</div>
                  <div className="text-xs font-normal text-[var(--club-muted)]">{tr('breakReminderDesc')}</div>
                </div>
                <button
                  type="button"
                  onClick={() => {
                    const next = !breakReminders;
                    setBreakReminders(next);
                    localStorage.setItem('cso_break_reminders', next ? '1' : '0');
                  }}
                  className={`px-3 py-1 rounded-lg font-black cursor-pointer ${
                    breakReminders ? 'bg-[var(--club-emerald)] text-white' : 'bg-[var(--club-surface-alt)] text-[var(--club-muted)]'
                  }`}
                >
                  {breakReminders ? 'ON' : 'OFF'}
                </button>
              </div>
              <div className="border-t border-[var(--club-border)] pt-2.5 grid grid-cols-2 gap-1.5">
                {SUPPORTED_LOCALES.map((loc) => (
                  <button
                    key={loc.code}
                    type="button"
                    onClick={() => changeLocale(loc.code)}
                    className={`py-2 rounded-xl border-2 text-xs font-extrabold cursor-pointer ${
                      locale === loc.code
                        ? 'bg-[var(--club-emerald)] border-[var(--club-emerald)] text-white'
                        : 'bg-[var(--club-surface-alt)] border-[var(--club-border)] text-[var(--club-muted)]'
                    }`}
                  >
                    {loc.nativeName}
                  </button>
                ))}
              </div>
            </div>
          </section>
        )}
      </main>

      {/* Mobile 3-Tab Bottom Dock (Home, Ranking, Profile) */}
      {(mobileView === 'home' || mobileView === 'ranking' || mobileView === 'profile') && (
        <nav className="lg:hidden fixed bottom-2 inset-x-3 z-30 p-1.5 rounded-2xl bg-[var(--club-dock)] backdrop-blur-md border border-[var(--club-border)] shadow-xl grid grid-cols-3 gap-1.5">
          {(
            [
              ['home', tr('navHome'), Home],
              ['ranking', tr('navRanking'), Trophy],
              ['profile', tr('navProfile'), User]
            ] as const
          ).map(([tab, label, Icon]) => {
            const active = mobileView === tab;
            return (
              <button
                key={tab}
                type="button"
                onClick={() => setMobileView(tab)}
                className={`py-2 rounded-xl flex flex-col items-center justify-center gap-0.5 text-xs font-extrabold cursor-pointer ${
                  active ? 'bg-[var(--club-emerald)] text-white shadow' : 'text-[var(--club-muted)]'
                }`}
              >
                <Icon className="w-4 h-4" />
                <span>{label}</span>
              </button>
            );
          })}
        </nav>
      )}

      {/* Quick Emotes Modal */}
      {emoteMenuOpen && (
        <div className="fixed inset-0 z-50 bg-black/65 flex items-center justify-center p-4">
          <div className="w-full max-w-sm rounded-2xl bg-[var(--club-surface)] border border-[var(--club-border)] p-5 space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-black">{tr('quickEmotes')}</h3>
              <button type="button" onClick={() => setEmoteMenuOpen(false)} className="text-xs font-bold cursor-pointer">
                ✕
              </button>
            </div>
            <div className="flex justify-around text-2xl">
              {['😎', '👏', '🤝', '😮', '🤔'].map((e) => (
                <button key={e} type="button" onClick={() => sendEmote(e)} className="hover:scale-110 transition cursor-pointer">
                  {e}
                </button>
              ))}
            </div>
            <div className="grid grid-cols-2 gap-2">
              {(['nice_move', 'good_luck', 'well_played', 'thanks'] as const).map((k) => (
                <button
                  key={k}
                  type="button"
                  onClick={() => sendEmote(k)}
                  className="py-2 rounded-xl bg-[var(--club-surface-alt)] border border-[var(--club-border)] text-xs font-bold cursor-pointer"
                >
                  {formatEmote(k)}
                </button>
              ))}
            </div>
            <div className="flex items-center justify-between pt-2 border-t border-[var(--club-border)] text-xs font-bold">
              <span>{tr('muteEmotes')}</span>
              <button
                type="button"
                onClick={() => {
                  const next = !emotesMuted;
                  setEmotesMuted(next);
                  localStorage.setItem('cso_emotes_muted', next ? '1' : '0');
                }}
                className={`px-3 py-1 rounded-lg font-black cursor-pointer ${
                  emotesMuted ? 'bg-[var(--club-emerald)] text-white' : 'bg-[var(--club-surface-alt)] text-[var(--club-muted)]'
                }`}
              >
                {emotesMuted ? 'ON' : 'OFF'}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Resign Confirmation Modal */}
      {resignConfirmOpen && (
        <div className="fixed inset-0 z-50 bg-black/65 flex items-center justify-center p-4">
          <div className="w-full max-w-sm rounded-2xl bg-[var(--club-surface)] border border-[var(--club-border)] p-5 space-y-4 text-center">
            <h3 className="text-base font-black">{tr('resignConfirmTitle')}</h3>
            <p className="text-xs text-[var(--club-muted)]">{tr('resignConfirmBody')}</p>
            <div className="grid grid-cols-2 gap-2.5">
              <button
                type="button"
                onClick={() => {
                  setResignConfirmOpen(false);
                  if (playMode === 'online' && room) socketRef.current?.emit('game:resign', { roomId: room.roomId });
                  else if (activeGameType === 'shashka') setLocalShashka((s) => ({ ...s, status: 'black_wins' }));
                  else setLocalChess((s) => ({ ...s, status: 'black_wins' }));
                }}
                className="py-2.5 rounded-xl bg-rose-600 text-white text-xs font-black cursor-pointer"
              >
                {tr('yesResign')}
              </button>
              <button
                type="button"
                onClick={() => setResignConfirmOpen(false)}
                className="btn-emerald py-2.5 rounded-xl text-xs font-black cursor-pointer"
              >
                {tr('keepPlaying')}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Break / Prayer Reminder Modal */}
      {showBreakDialog && (
        <div className="fixed inset-0 z-50 bg-black/65 flex items-center justify-center p-4">
          <div className="w-full max-w-sm rounded-2xl bg-[var(--club-surface)] border border-[var(--club-emerald)] p-5 space-y-3 text-center">
            <h3 className="text-base font-black">{tr('breakDialogTitle')}</h3>
            <p className="text-xs text-[var(--club-muted)]">{tr('breakDialogBody')}</p>
            <button type="button" onClick={() => setShowBreakDialog(false)} className="w-full btn-emerald py-2.5 rounded-xl text-xs font-black cursor-pointer">
              OK
            </button>
          </div>
        </div>
      )}

      {/* Desktop Ranking Modal */}
      {rankingModalOpen && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <div className="w-full max-w-lg rounded-2xl bg-[var(--club-surface)] border border-[var(--club-border)] p-5 space-y-4 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-black">{tr('navRanking')}</h3>
              <button type="button" onClick={() => setRankingModalOpen(false)} className="text-xs font-bold cursor-pointer">✕</button>
            </div>
            <div className="grid grid-cols-2 gap-1.5 bg-[var(--club-surface-alt)] p-1 rounded-xl">
              {(['shashka', 'chess'] as const).map((g) => (
                <button
                  key={g}
                  type="button"
                  onClick={() => setRankingGame(g)}
                  className={`py-1.5 rounded-lg text-xs font-extrabold cursor-pointer ${
                    rankingGame === g ? 'bg-[var(--club-emerald)] text-white' : 'text-[var(--club-muted)]'
                  }`}
                >
                  {g === 'shashka' ? tr('navShashka') : tr('navChess')}
                </button>
              ))}
            </div>
            <div className="max-h-72 overflow-y-auto space-y-2">
              {leaderboard.length === 0 ? (
                <div className="py-6 text-center text-xs text-[var(--club-muted)]">{tr('leaderboardEmpty')}</div>
              ) : (
                leaderboard.map((p, idx) => (
                  <div
                    key={p.id}
                    className={`flex items-center justify-between px-3.5 py-2.5 rounded-xl border ${
                      p.id === user?.id
                        ? 'bg-[var(--club-emerald-soft)] border-[var(--club-emerald)]'
                        : 'bg-[var(--club-surface-alt)] border-[var(--club-border)]'
                    }`}
                  >
                    <div className="flex items-center gap-3">
                      <span className="font-mono font-black text-xs text-[var(--club-amber)]">#{idx + 1}</span>
                      <span className="text-sm font-bold">{p.username}</span>
                    </div>
                    <span className="font-mono font-black text-sm text-[var(--club-emerald-text)] tabular-nums">
                      {rankingGame === 'chess' ? p.eloChess : p.eloShashka}
                    </span>
                  </div>
                ))
              )}
            </div>
          </div>
        </div>
      )}

      {/* Auth Modal */}
      {authModalOpen && (
        <div className="fixed inset-0 z-50 bg-black/70 flex items-center justify-center p-4">
          <div className="w-full max-w-md rounded-2xl bg-[var(--club-surface)] border border-[var(--club-border)] p-6 space-y-4 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-black">{authMode === 'register' ? tr('register') : tr('logIn')}</h3>
              <button type="button" onClick={() => setAuthModalOpen(false)} className="text-xs font-bold cursor-pointer">✕</button>
            </div>
            <div className="grid grid-cols-2 gap-1.5 bg-[var(--club-surface-alt)] p-1 rounded-xl">
              <button
                type="button"
                onClick={() => setAuthMode('register')}
                className={`py-1.5 rounded-lg text-xs font-extrabold cursor-pointer ${
                  authMode === 'register' ? 'bg-[var(--club-emerald)] text-white' : 'text-[var(--club-muted)]'
                }`}
              >
                {tr('register')}
              </button>
              <button
                type="button"
                onClick={() => setAuthMode('login')}
                className={`py-1.5 rounded-lg text-xs font-extrabold cursor-pointer ${
                  authMode === 'login' ? 'bg-[var(--club-emerald)] text-white' : 'text-[var(--club-muted)]'
                }`}
              >
                {tr('logIn')}
              </button>
            </div>
            <form onSubmit={submitAuth} className="space-y-3">
              {authMode === 'register' && (
                <div>
                  <label className="block text-xs font-bold text-[var(--club-muted)] mb-1">{tr('username')}</label>
                  <input
                    required
                    value={authUsername}
                    onChange={(e) => setAuthUsername(e.target.value)}
                    className="w-full bg-[var(--club-surface-alt)] border border-[var(--club-border)] rounded-xl px-3 py-2 text-sm"
                  />
                </div>
              )}
              <div>
                <label className="block text-xs font-bold text-[var(--club-muted)] mb-1">
                  {authMode === 'register' ? tr('email') : `${tr('email')} / ${tr('username')}`}
                </label>
                <input
                  required
                  value={authEmail}
                  onChange={(e) => setAuthEmail(e.target.value)}
                  className="w-full bg-[var(--club-surface-alt)] border border-[var(--club-border)] rounded-xl px-3 py-2 text-sm"
                />
              </div>
              <div>
                <label className="block text-xs font-bold text-[var(--club-muted)] mb-1">{tr('password')}</label>
                <input
                  required
                  type="password"
                  minLength={6}
                  value={authPassword}
                  onChange={(e) => setAuthPassword(e.target.value)}
                  className="w-full bg-[var(--club-surface-alt)] border border-[var(--club-border)] rounded-xl px-3 py-2 text-sm"
                />
              </div>
              {authError && <div className="text-xs text-rose-500 font-bold">{authError}</div>}
              <button type="submit" className="w-full btn-emerald py-2.5 rounded-xl text-sm font-black cursor-pointer">
                {authMode === 'register' ? tr('register') : tr('logIn')}
              </button>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
