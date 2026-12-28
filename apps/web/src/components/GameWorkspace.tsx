'use client';

import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { io, Socket } from 'socket.io-client';
import { Chess } from 'chess.js';
import {
  applyChessMove,
  applyShashkaStep,
  chooseChessBotMove,
  chooseShashkaBotTurn,
  createChessState,
  createShashkaState,
  evaluateChessPosition,
  evaluateShashkaPosition,
  getLegalChessMoves,
  getLegalShashkaSteps,
  TIME_CONTROLS,
  type BotDifficulty,
  type ChessState,
  type GameEndReason,
  type GameStatus,
  type GameType,
  type PlayerColor,
  type ShashkaState
} from '@cso/game-core';
import { SUPPORTED_LOCALES, t, type Locale, type TranslationKey } from '@cso/i18n';
import {
  ArrowLeft,
  BarChart3,
  Bell,
  Calendar,
  Check,
  ChevronRight,
  Clock,
  Copy,
  Crown,
  Edit3,
  Flag,
  Flame,
  Handshake,
  Home,
  Lightbulb,
  LogIn,
  MessageSquare,
  RotateCcw,
  Search,
  Settings,
  Shield,
  Sparkles,
  Star,
  Swords,
  Trophy,
  Undo2,
  User,
  UserPlus,
  Users,
  Volume2,
  VolumeX,
  X
} from 'lucide-react';
import { BoardView } from './BoardView';
import {
  AchievementHexBadge,
  AVATAR_PRESETS,
  Checkers3DArt,
  Chess3DArt,
  GoldCrownLogo,
  PlayerAvatar
} from './PremiumArtwork';
import { RatingChart, type RatingPoint } from './RatingChart';
import { playCaptureSound, playMoveSound, playNotifySound } from '@/lib/sound';

const API_URL = process.env.NEXT_PUBLIC_API_URL || 'http://localhost:4000';
const EMOTES: TranslationKey[] = ['emote_nice_move', 'emote_well_played', 'emote_good_luck', 'emote_thanks'];

type NavTab = 'home' | 'rankings' | 'friends' | 'profile';
type OverlayScreen = 'none' | 'bot_setup' | 'tournaments' | 'online_setup' | 'matchmaking' | 'arena';

interface AchievementItem {
  id: string;
  title: string;
  description: string;
  unlocked: boolean;
  progress: number;
  target: number;
  tier: 'gold' | 'silver' | 'emerald' | 'purple';
}

interface PublicUser {
  id: string;
  shortId?: string;
  username: string;
  email: string | null;
  isGuest: boolean;
  eloChess: number;
  eloShashka: number;
  overallElo?: number;
  gamesPlayed: number;
  wins: number;
  losses?: number;
  draws?: number;
  chessGames?: number;
  shashkaGames?: number;
  winStreak?: number;
  bestStreak?: number;
  lastEloDeltaChess?: number;
  lastEloDeltaShashka?: number;
  bio?: string;
  avatarId?: string;
  dailyChallengeCompletedDate?: string | null;
  dailyChallengesSolved?: number;
  ratingHistory?: RatingPoint[];
  achievements?: AchievementItem[];
  online?: boolean;
}

interface MatchRecord {
  id: string;
  gameType: GameType;
  ranked: boolean;
  whiteId: string;
  blackId: string;
  whiteName?: string;
  blackName?: string;
  eloDeltaWhite?: number;
  eloDeltaBlack?: number;
  status: GameStatus;
  endReason?: GameEndReason;
  createdAt: string;
}

interface TournamentItem {
  id: string;
  title: string;
  gameType: GameType;
  timeControlId: string;
  startsAt: string;
  minElo: number;
  maxPlayers: number;
  participantCount: number;
  joined: boolean;
  status: 'upcoming' | 'live' | 'completed';
}

interface DailyChallengeItem {
  date: string;
  id: string;
  title: string;
  subtitle: string;
  gameType: 'chess';
  fen: string;
  solutionFrom: string;
  solutionTo: string;
  hint: string;
}

interface RoomPlayerSnapshot {
  id: string;
  username: string;
  rating: number;
  isGuest: boolean;
  isBot: boolean;
  connected?: boolean;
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
  white: RoomPlayerSnapshot | null;
  black: RoomPlayerSnapshot | null;
  whiteTimeMs: number;
  blackTimeMs: number;
  turn: PlayerColor;
  status: GameStatus;
  endReason?: GameEndReason;
  eloDeltaWhite?: number;
  eloDeltaBlack?: number;
  drawOfferBy: PlayerColor | null;
  rematchVotes: PlayerColor[];
  moves?: Array<{
    ply: number;
    color: PlayerColor;
    notation: string;
    from: string;
    to: string;
    captured?: boolean;
  }>;
  chess?: ChessState;
  shashka?: ShashkaState;
}

interface LocalBotMatch {
  gameType: GameType;
  difficulty: BotDifficulty;
  playerColor: PlayerColor;
  timeControlId: string;
  whiteTimeMs: number;
  blackTimeMs: number;
  chess?: ChessState;
  shashka?: ShashkaState;
  chessHistory: ChessState[];
  shashkaHistory: ShashkaState[];
}

const BOT_LEVELS: Array<{
  id: BotDifficulty;
  label: string;
  elo: number;
  desc: string;
  bars: number;
}> = [
  { id: 'beginner', label: 'Beginner', elo: 750, desc: 'Learns openings and makes occasional slips', bars: 1 },
  { id: 'easy', label: 'Easy', elo: 1050, desc: 'Casual club play with basic tactics', bars: 2 },
  { id: 'medium', label: 'Medium', elo: 1400, desc: 'Solid positional play & multi-move tactics', bars: 3 },
  { id: 'hard', label: 'Hard', elo: 1750, desc: 'Deep search with sharp tactical calculation', bars: 4 },
  { id: 'expert', label: 'Expert', elo: 2100, desc: 'Maximum engine depth for serious challengers', bars: 5 }
];

function formatClock(ms: number): string {
  const totalSec = Math.max(0, Math.ceil(ms / 1000));
  const min = Math.floor(totalSec / 60);
  const sec = totalSec % 60;
  return `${String(min).padStart(2, '0')}:${String(sec).padStart(2, '0')}`;
}

export function GameWorkspace({ initialRoomCode }: { initialRoomCode?: string }) {
  const [locale, setLocale] = useState<Locale>('en');
  const [tab, setTab] = useState<NavTab>('home');
  const [screen, setScreen] = useState<OverlayScreen>('none');
  const [soundEnabled, setSoundEnabled] = useState(true);
  const [breakReminder, setBreakReminder] = useState(false);

  // Auth & Profile state
  const [token, setToken] = useState<string | null>(null);
  const [user, setUser] = useState<PublicUser | null>(null);
  const [recentMatches, setRecentMatches] = useState<MatchRecord[]>([]);
  const [authModalOpen, setAuthModalOpen] = useState(false);
  const [authTab, setAuthTab] = useState<'login' | 'register'>('register');
  const [authUsername, setAuthUsername] = useState('');
  const [authEmail, setAuthEmail] = useState('');
  const [authPassword, setAuthPassword] = useState('');
  const [authError, setAuthError] = useState<string | null>(null);

  // Profile sub-tabs & Edit modal
  const [profileTab, setProfileTab] = useState<'overview' | 'achievements' | 'history'>('overview');
  const [editProfileOpen, setEditProfileOpen] = useState(false);
  const [editUsername, setEditUsername] = useState('');
  const [editBio, setEditBio] = useState('');
  const [editAvatarId, setEditAvatarId] = useState('crown');
  const [editStatus, setEditStatus] = useState<string | null>(null);

  // Rankings
  const [rankScope, setRankScope] = useState<'overall' | GameType>('overall');
  const [leaderboard, setLeaderboard] = useState<PublicUser[]>([]);
  const [myRank, setMyRank] = useState<{ rank: number; total: number } | null>(null);
  const [rankLoading, setRankLoading] = useState(false);

  // Online players, Friends, Tournaments, Daily Challenge
  const [onlineCount, setOnlineCount] = useState(0);
  const [onlinePlayers, setOnlinePlayers] = useState<PublicUser[]>([]);
  const [friends, setFriends] = useState<PublicUser[]>([]);
  const [friendRequests, setFriendRequests] = useState<PublicUser[]>([]);
  const [friendSearch, setFriendSearch] = useState('');
  const [searchResults, setSearchResults] = useState<PublicUser[]>([]);
  const [tournaments, setTournaments] = useState<TournamentItem[]>([]);
  const [dailyChallenge, setDailyChallenge] = useState<DailyChallengeItem | null>(null);
  const [dailyCompleted, setDailyCompleted] = useState(false);
  const [dailyModalOpen, setDailyModalOpen] = useState(false);
  const [dailyFen, setDailyFen] = useState('');
  const [dailySelected, setDailySelected] = useState<string | null>(null);
  const [dailyFeedback, setDailyFeedback] = useState<string | null>(null);
  const [dailyShowHint, setDailyShowHint] = useState(false);

  // Setup & Game state
  const [setupGame, setSetupGame] = useState<GameType>('chess');
  const [setupTimeControl, setSetupTimeControl] = useState('5+0');
  const [setupBotDifficulty, setSetupBotDifficulty] = useState<BotDifficulty>('medium');
  const [setupBotColor, setSetupBotColor] = useState<'w' | 'b' | 'random'>('w');
  const [joinCodeInput, setJoinCodeInput] = useState(initialRoomCode ?? '');

  // Live Match state
  const [room, setRoom] = useState<RoomSnapshot | null>(null);
  const [localBot, setLocalBot] = useState<LocalBotMatch | null>(null);
  const [selectedSquare, setSelectedSquare] = useState<string | null>(null);
  const [hintMove, setHintMove] = useState<{ from: string; to: string } | null>(null);
  const [showAnalysis, setShowAnalysis] = useState(false);
  const [showKingInfo, setShowKingInfo] = useState(false);
  const [showGameSettings, setShowGameSettings] = useState(false);
  const [showResignConfirm, setShowResignConfirm] = useState(false);
  const [showEmotes, setShowEmotes] = useState(false);
  const [emotesMuted, setEmotesMuted] = useState(false);
  const [activeEmoteToast, setActiveEmoteToast] = useState<string | null>(null);
  const [boardFlipped, setBoardFlipped] = useState(false);
  const [searchElapsed, setSearchElapsed] = useState(0);
  const [toast, setToast] = useState<string | null>(null);
  const [nowTick, setNowTick] = useState(Date.now());
  const [showAppSettings, setShowAppSettings] = useState(false);
  const [showOnlineDrawer, setShowOnlineDrawer] = useState(false);
  const [pendingPromotion, setPendingPromotion] = useState<{ from: string; to: string } | null>(null);
  const [incomingChallenge, setIncomingChallenge] = useState<{
    roomId: string;
    code: string;
    gameType: GameType;
    timeControlId: string;
    fromUserId: string;
    fromUsername: string;
  } | null>(null);
  const [showBreakModal, setShowBreakModal] = useState(false);

  const socketRef = useRef<Socket | null>(null);
  const localeRef = useRef<Locale>(locale);
  const emotesMutedRef = useRef(emotesMuted);
  const screenRef = useRef(screen);

  useEffect(() => { localeRef.current = locale; }, [locale]);
  useEffect(() => { emotesMutedRef.current = emotesMuted; }, [emotesMuted]);
  useEffect(() => { screenRef.current = screen; }, [screen]);

  const showToast = useCallback((msg: string) => {
    setToast(msg);
    setTimeout(() => setToast((cur) => (cur === msg ? null : cur)), 3200);
  }, []);

  // Load saved preferences
  useEffect(() => {
    const savedLocale = localStorage.getItem('cso_locale') as Locale | null;
    if (savedLocale && SUPPORTED_LOCALES.some((l) => l.code === savedLocale)) setLocale(savedLocale);
    const savedSound = localStorage.getItem('cso_sound');
    if (savedSound === 'false') setSoundEnabled(false);
    const savedBreak = localStorage.getItem('cso_break_reminder');
    if (savedBreak === 'true') setBreakReminder(true);
  }, []);

  // Auth bootstrap
  const refreshProfile = useCallback(async (authToken: string) => {
    try {
      const res = await fetch(`${API_URL}/api/profile`, {
        headers: { Authorization: `Bearer ${authToken}` }
      });
      if (res.ok) {
        const data = (await res.json()) as { user: PublicUser; matches: MatchRecord[] };
        setUser(data.user);
        setRecentMatches(data.matches ?? []);
      }
    } catch {
      // ignore
    }
  }, []);

  useEffect(() => {
    let active = true;
    async function bootstrap() {
      const savedToken = localStorage.getItem('cso_token');
      if (savedToken) {
        try {
          const meRes = await fetch(`${API_URL}/api/profile`, {
            headers: { Authorization: `Bearer ${savedToken}` }
          });
          if (meRes.ok) {
            const data = (await meRes.json()) as { user: PublicUser; matches: MatchRecord[] };
            if (active) {
              setToken(savedToken);
              setUser(data.user);
              setRecentMatches(data.matches ?? []);
            }
            return;
          }
        } catch {
          // fallback to guest
        }
      }
      try {
        const guestRes = await fetch(`${API_URL}/api/auth/guest`, { method: 'POST' });
        if (guestRes.ok) {
          const data = (await guestRes.json()) as { token: string; user: PublicUser };
          localStorage.setItem('cso_token', data.token);
          if (active) {
            setToken(data.token);
            setUser(data.user);
          }
        }
      } catch {
        // Offline mode still works for local bot play
      }
    }
    void bootstrap();
    return () => {
      active = false;
    };
  }, []);

  // Fetch live online players, daily challenge, tournaments
  const loadHomeData = useCallback(async (authToken?: string | null) => {
    const headers: HeadersInit = authToken ? { Authorization: `Bearer ${authToken}` } : {};
    try {
      const [onlineRes, dailyRes, tournRes] = await Promise.all([
        fetch(`${API_URL}/api/online-players`),
        fetch(`${API_URL}/api/daily-challenge`, { headers }),
        fetch(`${API_URL}/api/tournaments`, { headers })
      ]);
      if (onlineRes.ok) {
        const d = (await onlineRes.json()) as { count: number; players: PublicUser[] };
        setOnlineCount(d.count);
        setOnlinePlayers(d.players);
      }
      if (dailyRes.ok) {
        const d = (await dailyRes.json()) as { challenge: DailyChallengeItem; completed: boolean };
        setDailyChallenge(d.challenge);
        setDailyCompleted(d.completed);
      }
      if (tournRes.ok) {
        const d = (await tournRes.json()) as { tournaments: TournamentItem[] };
        setTournaments(d.tournaments);
      }
    } catch {
      // ignore offline
    }
  }, []);

  useEffect(() => {
    void loadHomeData(token);
    const id = setInterval(() => void loadHomeData(token), 15_000);
    return () => clearInterval(id);
  }, [token, loadHomeData]);

  // Fetch Leaderboard
  const loadLeaderboard = useCallback(async () => {
    setRankLoading(true);
    try {
      const headers: HeadersInit = token ? { Authorization: `Bearer ${token}` } : {};
      const res = await fetch(`${API_URL}/api/leaderboard?game=${rankScope}`, { headers });
      if (res.ok) {
        const d = (await res.json()) as {
          players: PublicUser[];
          myRank: { rank: number; total: number } | null;
        };
        setLeaderboard(d.players ?? []);
        setMyRank(d.myRank ?? null);
      }
    } catch {
      // ignore
    } finally {
      setRankLoading(false);
    }
  }, [rankScope, token]);

  useEffect(() => {
    if (tab === 'rankings') void loadLeaderboard();
  }, [tab, loadLeaderboard]);

  // Fetch Friends
  const loadFriends = useCallback(async () => {
    if (!token) return;
    try {
      const res = await fetch(`${API_URL}/api/friends`, {
        headers: { Authorization: `Bearer ${token}` }
      });
      if (res.ok) {
        const d = (await res.json()) as { friends: PublicUser[]; requests: PublicUser[] };
        setFriends(d.friends ?? []);
        setFriendRequests(d.requests ?? []);
      }
    } catch {
      // ignore
    }
  }, [token]);

  useEffect(() => {
    if (tab === 'friends') void loadFriends();
  }, [tab, loadFriends]);

  // Socket.IO connection
  useEffect(() => {
    if (!token) return;
    const socket = io(API_URL, { auth: { token }, transports: ['websocket', 'polling'] });
    socketRef.current = socket;

    socket.on('room:state', (snap: RoomSnapshot) => {
      setRoom(snap);
      setLocalBot(null);
      setSelectedSquare(null);
      setHintMove(null);
      setScreen('arena');
      if (snap.status !== 'active' && snap.status !== 'waiting') {
        void refreshProfile(token);
      }
    });

    socket.on('queue:status', (payload: { searching: boolean }) => {
      if (payload.searching) {
        setSearchElapsed(0);
        setScreen('matchmaking');
      }
    });

    socket.on('game:emote', (payload: { emote: string }) => {
      if (!emotesMutedRef.current) {
        setActiveEmoteToast(t(localeRef.current, payload.emote as TranslationKey));
        setTimeout(() => setActiveEmoteToast(null), 2600);
      }
    });

    socket.on(
      'friend:challenged',
      (payload: {
        roomId: string;
        code: string;
        gameType: GameType;
        timeControlId: string;
        fromUserId: string;
        fromUsername: string;
      }) => {
        setIncomingChallenge(payload);
        if (soundEnabled) playNotifySound();
      }
    );

    socket.on('connect_error', (err) => {
      showToast(`Connection issue: ${err.message}`);
    });

    socket.on('room:error', (payload: { error?: string; code?: string }) => {
      showToast(payload.error ?? payload.code ?? 'Room error');
    });

    socket.on('app:error', (payload: { code?: string }) => {
      if (screenRef.current === 'matchmaking') setScreen('none');
      showToast(
        payload.code === 'ROOM_NOT_FOUND'
          ? 'Room code not found'
          : payload.code ?? 'Connection error'
      );
    });

    if (initialRoomCode) {
      socket.emit('room:join', { code: initialRoomCode });
    }

    return () => {
      socket.disconnect();
      socketRef.current = null;
    };
  }, [token, initialRoomCode, refreshProfile, showToast, soundEnabled]);

  // Break / Prayer 30-min optional reminder timer
  useEffect(() => {
    if (!breakReminder) return;
    const id = setInterval(() => {
      setShowBreakModal(true);
      if (soundEnabled) playNotifySound();
    }, 30 * 60_000);
    return () => clearInterval(id);
  }, [breakReminder, soundEnabled]);

  // Search elapsed timer
  useEffect(() => {
    if (screen !== 'matchmaking') return;
    const id = setInterval(() => setSearchElapsed((s) => s + 1), 1000);
    return () => clearInterval(id);
  }, [screen]);

  // Local clock tick (with timeout detection)
  useEffect(() => {
    const id = setInterval(() => {
      setNowTick(Date.now());
      setLocalBot((cur) => {
        if (!cur) return cur;
        const status = cur.gameType === 'chess' ? cur.chess?.status : cur.shashka?.status;
        if (status !== 'active') return cur;
        const turn = cur.gameType === 'chess' ? cur.chess?.turn : cur.shashka?.turn;
        if (turn === 'w') {
          const next = Math.max(0, cur.whiteTimeMs - 1000);
          if (next === 0) {
            return {
              ...cur,
              whiteTimeMs: 0,
              chess: cur.chess ? { ...cur.chess, status: 'black_wins', endReason: 'timeout' } : undefined,
              shashka: cur.shashka ? { ...cur.shashka, status: 'black_wins', endReason: 'timeout' } : undefined
            };
          }
          return { ...cur, whiteTimeMs: next };
        }
        const next = Math.max(0, cur.blackTimeMs - 1000);
        if (next === 0) {
          return {
            ...cur,
            blackTimeMs: 0,
            chess: cur.chess ? { ...cur.chess, status: 'white_wins', endReason: 'timeout' } : undefined,
            shashka: cur.shashka ? { ...cur.shashka, status: 'white_wins', endReason: 'timeout' } : undefined
          };
        }
        return { ...cur, blackTimeMs: next };
      });
    }, 1000);
    return () => clearInterval(id);
  }, []);

  // Local Bot AI turn runner
  useEffect(() => {
    if (!localBot) return;
    const status = localBot.gameType === 'chess' ? localBot.chess?.status : localBot.shashka?.status;
    if (status !== 'active') return;
    const turn = localBot.gameType === 'chess' ? localBot.chess?.turn : localBot.shashka?.turn;
    if (turn === localBot.playerColor) return;

    const timer = setTimeout(() => {
      setLocalBot((cur) => {
        if (!cur) return cur;
        if (cur.gameType === 'chess' && cur.chess && cur.chess.status === 'active') {
          const move = chooseChessBotMove(cur.chess.fen, cur.difficulty);
          if (!move) return cur;
          const res = applyChessMove(cur.chess, move.from, move.to, move.promotion);
          if (!res) return cur;
          if (soundEnabled) {
            if (res.captured) playCaptureSound();
            else playMoveSound();
          }
          return { ...cur, chess: res.state };
        }
        if (cur.gameType === 'shashka' && cur.shashka && cur.shashka.status === 'active') {
          const steps = chooseShashkaBotTurn(cur.shashka, cur.difficulty);
          if (!steps || steps.length === 0) return cur;
          let st = cur.shashka;
          let captured = false;
          for (const s of steps) {
            const res = applyShashkaStep(st, s.from, s.to);
            if (!res) break;
            st = res.state;
            if (res.captured) captured = true;
          }
          if (soundEnabled) {
            if (captured) playCaptureSound();
            else playMoveSound();
          }
          return { ...cur, shashka: st };
        }
        return cur;
      });
    }, 360);

    return () => clearTimeout(timer);
  }, [localBot, soundEnabled]);

  // Derived active match state (either online room or local bot match)
  const activeGameType: GameType = localBot?.gameType ?? room?.gameType ?? 'chess';
  const activeChess = localBot?.chess ?? room?.chess;
  const activeShashka: ShashkaState | undefined = useMemo(() => {
    if (localBot?.shashka) return localBot.shashka;
    if (!room?.shashka) return undefined;
    return {
      variant: 'uzbekistan_ru',
      board: room.shashka.board,
      turn: room.turn,
      chainSquare: room.shashka.chainSquare ?? null,
      pendingCaptures: room.shashka.pendingCaptures ?? [],
      damkaQuietPlies: 0,
      historyCounts: {},
      moves: room.moves ?? [],
      status: room.status,
      endReason: room.endReason
    };
  }, [localBot, room]);
  const activeStatus: GameStatus =
    (activeGameType === 'chess' ? activeChess?.status : activeShashka?.status) ?? room?.status ?? 'active';
  const activeTurn: PlayerColor =
    (activeGameType === 'chess' ? activeChess?.turn : activeShashka?.turn) ?? room?.turn ?? 'w';
  const activeMoves = useMemo(
    () => (activeGameType === 'chess' ? activeChess?.moves : activeShashka?.moves) ?? room?.moves ?? [],
    [activeGameType, activeChess, activeShashka, room]
  );

  const myColor: PlayerColor = useMemo(() => {
    if (localBot) return localBot.playerColor;
    if (room && user) {
      if (room.black?.id === user.id) return 'b';
    }
    return 'w';
  }, [localBot, room, user]);

  const orientation: PlayerColor = boardFlipped ? (myColor === 'w' ? 'b' : 'w') : myColor;
  const isMyTurn = activeStatus === 'active' && activeTurn === myColor;

  const lastMove = useMemo(() => {
    if (activeMoves.length === 0) return null;
    const m = activeMoves[activeMoves.length - 1];
    return { from: m.from, to: m.to };
  }, [activeMoves]);

  const legalTargets = useMemo(() => {
    if (!selectedSquare || !isMyTurn) return [];
    if (activeGameType === 'chess' && activeChess) {
      return getLegalChessMoves(activeChess.fen, selectedSquare).map((m) => m.to);
    }
    if (activeGameType === 'shashka' && activeShashka) {
      return getLegalShashkaSteps(activeShashka)
        .filter((s) => s.from === selectedSquare)
        .map((s) => s.to);
    }
    return [];
  }, [selectedSquare, isMyTurn, activeGameType, activeChess, activeShashka]);

  const evalScore = useMemo(() => {
    if (activeGameType === 'chess' && activeChess) {
      return evaluateChessPosition(activeChess.fen);
    }
    if (activeGameType === 'shashka' && activeShashka) {
      return evaluateShashkaPosition(activeShashka);
    }
    return 0;
  }, [activeGameType, activeChess, activeShashka]);

  const handleStartLocalBot = () => {
    const tc = TIME_CONTROLS.find((x) => x.id === setupTimeControl) ?? TIME_CONTROLS[2];
    const resolvedColor: PlayerColor =
      setupBotColor === 'random' ? (Math.random() < 0.5 ? 'w' : 'b') : setupBotColor;
    setRoom(null);
    setBoardFlipped(false);
    setSelectedSquare(null);
    setHintMove(null);
    setShowAnalysis(false);
    setShowKingInfo(false);
    setLocalBot({
      gameType: setupGame,
      difficulty: setupBotDifficulty,
      playerColor: resolvedColor,
      timeControlId: tc.id,
      whiteTimeMs: tc.initialMs,
      blackTimeMs: tc.initialMs,
      chess: setupGame === 'chess' ? createChessState() : undefined,
      shashka: setupGame === 'shashka' ? createShashkaState('uzbekistan_ru') : undefined,
      chessHistory: [],
      shashkaHistory: []
    });
    setScreen('arena');
  };

  const executeChessMove = (from: string, to: string, promotion?: 'q' | 'r' | 'b' | 'n') => {
    if (localBot?.gameType === 'chess' && localBot.chess) {
      const prev = localBot.chess;
      const res = applyChessMove(prev, from, to, promotion);
      if (res) {
        if (soundEnabled) {
          if (res.captured) playCaptureSound();
          else playMoveSound();
        }
        setLocalBot({
          ...localBot,
          chess: res.state,
          chessHistory: [...localBot.chessHistory, prev]
        });
        setSelectedSquare(null);
      }
    } else if (room && socketRef.current) {
      socketRef.current.emit('game:move', {
        roomId: room.roomId,
        from,
        to,
        promotion: promotion ?? 'q'
      });
      if (soundEnabled) playMoveSound();
      setSelectedSquare(null);
    }
  };

  const handleSquareClick = (sq: string) => {
    if (!isMyTurn) return;
    setHintMove(null);

    if (selectedSquare && legalTargets.includes(sq)) {
      if (activeGameType === 'chess' && activeChess) {
        const isPromo = getLegalChessMoves(activeChess.fen, selectedSquare).some(
          (m) => m.to === sq && Boolean(m.promotion)
        );
        if (isPromo) {
          setPendingPromotion({ from: selectedSquare, to: sq });
          return;
        }
        executeChessMove(selectedSquare, sq);
        return;
      }

      if (localBot?.gameType === 'shashka' && localBot.shashka) {
        const prev = localBot.shashka;
        const res = applyShashkaStep(prev, selectedSquare, sq);
        if (res) {
          if (soundEnabled) {
            if (res.captured) playCaptureSound();
            else playMoveSound();
          }
          setLocalBot({
            ...localBot,
            shashka: res.state,
            shashkaHistory: [...localBot.shashkaHistory, prev]
          });
          setSelectedSquare(res.state.chainSquare ? sq : null);
        }
      } else if (room && socketRef.current) {
        socketRef.current.emit('game:move', {
          roomId: room.roomId,
          from: selectedSquare,
          to: sq
        });
        if (soundEnabled) playMoveSound();
        setSelectedSquare(null);
      }
      return;
    }

    // Select own piece
    if (activeGameType === 'chess' && activeChess) {
      const moves = getLegalChessMoves(activeChess.fen, sq);
      setSelectedSquare(moves.length > 0 ? sq : null);
    } else if (activeGameType === 'shashka' && activeShashka) {
      const steps = getLegalShashkaSteps(activeShashka).filter((s) => s.from === sq);
      setSelectedSquare(steps.length > 0 ? sq : null);
    }
  };

  const handleUndo = () => {
    if (!localBot) {
      showToast('Undo is available in offline Bot matches');
      return;
    }
    if (localBot.gameType === 'chess' && localBot.chessHistory.length > 0) {
      const prev = localBot.chessHistory[localBot.chessHistory.length - 1];
      setLocalBot({
        ...localBot,
        chess: prev,
        chessHistory: localBot.chessHistory.slice(0, -1)
      });
      setSelectedSquare(null);
      setHintMove(null);
    } else if (localBot.gameType === 'shashka' && localBot.shashkaHistory.length > 0) {
      const prev = localBot.shashkaHistory[localBot.shashkaHistory.length - 1];
      setLocalBot({
        ...localBot,
        shashka: prev,
        shashkaHistory: localBot.shashkaHistory.slice(0, -1)
      });
      setSelectedSquare(null);
      setHintMove(null);
    }
  };

  const handleHint = () => {
    if (!isMyTurn) return;
    if (activeGameType === 'chess' && activeChess) {
      const best = chooseChessBotMove(activeChess.fen, 'medium');
      if (best) {
        setHintMove({ from: best.from, to: best.to });
        setSelectedSquare(best.from);
        if (soundEnabled) playNotifySound();
      }
    } else if (activeGameType === 'shashka' && activeShashka) {
      const steps = chooseShashkaBotTurn(activeShashka, 'medium');
      if (steps && steps.length > 0) {
        setHintMove({ from: steps[0].from, to: steps[0].to });
        setSelectedSquare(steps[0].from);
        if (soundEnabled) playNotifySound();
      }
    }
  };

  const handleResign = () => {
    setShowResignConfirm(false);
    setShowGameSettings(false);
    if (localBot) {
      const winStatus: GameStatus = localBot.playerColor === 'w' ? 'black_wins' : 'white_wins';
      setLocalBot({
        ...localBot,
        chess: localBot.chess ? { ...localBot.chess, status: winStatus, endReason: 'resignation' } : undefined,
        shashka: localBot.shashka ? { ...localBot.shashka, status: winStatus, endReason: 'resignation' } : undefined
      });
    } else if (room && socketRef.current) {
      socketRef.current.emit('game:resign', { roomId: room.roomId });
    }
  };

  // Daily Challenge interactive handler
  const openDailyChallenge = () => {
    if (!dailyChallenge) return;
    setDailyFen(dailyChallenge.fen);
    setDailySelected(null);
    setDailyFeedback(null);
    setDailyShowHint(false);
    setDailyModalOpen(true);
  };

  const handleDailySquareClick = async (sq: string) => {
    if (!dailyChallenge || !dailyFen || dailyCompleted) return;
    if (dailySelected) {
      const moves = getLegalChessMoves(dailyFen, dailySelected);
      if (moves.some((m) => m.to === sq)) {
        if (dailySelected === dailyChallenge.solutionFrom && sq === dailyChallenge.solutionTo) {
          const fromSol = dailySelected;
          const chess = new Chess(dailyFen);
          chess.move({ from: fromSol, to: sq, promotion: 'q' });
          setDailyFen(chess.fen());
          setDailySelected(null);
          setDailyFeedback('Brilliant! Checkmate — Daily Challenge solved!');
          if (soundEnabled) playCaptureSound();
          if (token) {
            try {
              const res = await fetch(`${API_URL}/api/daily-challenge/complete`, {
                method: 'POST',
                headers: {
                  'Content-Type': 'application/json',
                  Authorization: `Bearer ${token}`
                },
                body: JSON.stringify({ from: fromSol, to: sq })
              });
              if (res.ok) {
                setDailyCompleted(true);
                void refreshProfile(token);
              }
            } catch {
              // ignore
            }
          }
          return;
        }
        setDailyFeedback('Not quite! Try finding the forcing checkmate move.');
        setDailySelected(null);
        return;
      }
    }
    const moves = getLegalChessMoves(dailyFen, sq);
    setDailySelected(moves.length > 0 ? sq : null);
  };

  // Auth submit
  const handleAuthSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setAuthError(null);
    const endpoint = authTab === 'login' ? '/api/auth/login' : '/api/auth/register';
    const body =
      authTab === 'login'
        ? { identifier: authEmail, password: authPassword }
        : { username: authUsername, email: authEmail, password: authPassword };
    try {
      const res = await fetch(`${API_URL}${endpoint}`, {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          ...(token ? { Authorization: `Bearer ${token}` } : {})
        },
        body: JSON.stringify(body)
      });
      const data = (await res.json()) as { token?: string; user?: PublicUser; error?: string };
      if (!res.ok || !data.token || !data.user) {
        setAuthError(data.error ?? 'Authentication failed');
        return;
      }
      localStorage.setItem('cso_token', data.token);
      setToken(data.token);
      setUser(data.user);
      setAuthModalOpen(false);
      showToast(`Welcome, ${data.user.username}!`);
    } catch {
      setAuthError('Server unreachable');
    }
  };

  // Edit profile submit
  const handleSaveProfile = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!token) return;
    setEditStatus(null);
    try {
      const res = await fetch(`${API_URL}/api/profile`, {
        method: 'PATCH',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${token}`
        },
        body: JSON.stringify({
          username: editUsername,
          bio: editBio,
          avatarId: editAvatarId
        })
      });
      const data = (await res.json()) as { user?: PublicUser; error?: string };
      if (!res.ok || !data.user) {
        setEditStatus(data.error ?? 'Could not save profile');
        return;
      }
      setUser(data.user);
      setEditProfileOpen(false);
      showToast('Profile updated');
    } catch {
      setEditStatus('Server unreachable');
    }
  };

  // Search players for Friends
  const handleFriendSearch = async (q: string) => {
    setFriendSearch(q);
    if (q.trim().length < 2) {
      setSearchResults([]);
      return;
    }
    try {
      const res = await fetch(`${API_URL}/api/players/search?q=${encodeURIComponent(q)}`);
      if (res.ok) {
        const d = (await res.json()) as { players: PublicUser[] };
        setSearchResults(d.players.filter((p) => p.id !== user?.id));
      }
    } catch {
      // ignore
    }
  };

  const handleSendFriendRequest = async (targetId: string) => {
    if (!token) return;
    try {
      const res = await fetch(`${API_URL}/api/friends/request`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
        body: JSON.stringify({ targetId })
      });
      if (res.ok) showToast('Friend request sent');
    } catch {
      // ignore
    }
  };

  const handleRespondFriend = async (requesterId: string, accept: boolean) => {
    if (!token) return;
    try {
      const res = await fetch(`${API_URL}/api/friends/respond`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
        body: JSON.stringify({ requesterId, accept })
      });
      if (res.ok) {
        showToast(accept ? 'Friend added!' : 'Request declined');
        void loadFriends();
      }
    } catch {
      // ignore
    }
  };

  const handleJoinTournament = async (id: string) => {
    if (!token) {
      setAuthModalOpen(true);
      return;
    }
    try {
      const res = await fetch(`${API_URL}/api/tournaments/${id}/join`, {
        method: 'POST',
        headers: { Authorization: `Bearer ${token}` }
      });
      if (res.ok) {
        showToast('Registered for tournament!');
        void loadHomeData(token);
        void refreshProfile(token);
      }
    } catch {
      // ignore
    }
  };

  const startOnlineQueue = (game: GameType) => {
    if (!socketRef.current) {
      showToast('Connecting to server...');
      return;
    }
    setSetupGame(game);
    socketRef.current.emit('queue:join', {
      gameType: game,
      timeControlId: setupTimeControl,
      ranked: !user?.isGuest
    });
    setSearchElapsed(0);
    setScreen('matchmaking');
  };

  const createFriendRoom = (game: GameType) => {
    if (!socketRef.current) {
      showToast('Connecting to server...');
      return;
    }
    socketRef.current.emit('room:create_friend', {
      gameType: game,
      timeControlId: setupTimeControl
    });
  };

  const joinFriendByCode = () => {
    const clean = joinCodeInput.trim().toUpperCase();
    if (!clean || !socketRef.current) return;
    socketRef.current.emit('room:join', { code: clean });
  };

  const winRate =
    user && user.gamesPlayed > 0 ? Math.round((user.wins / user.gamesPlayed) * 100) : 0;

  // =========================================================================
  // RENDER: MATCH ARENA (CHESS & CHECKERS BATTLE SCREENS)
  // =========================================================================
  if (screen === 'arena' && (room || localBot)) {
    const isChess = activeGameType === 'chess';
    const oppName = localBot
      ? isChess
        ? 'ChessPro Bot'
        : 'Checkers Bot'
      : myColor === 'w'
        ? room?.black?.username ?? 'Waiting for opponent...'
        : room?.white?.username ?? 'Opponent';

    const oppSubtitle = localBot
      ? BOT_LEVELS.find((b) => b.id === localBot.difficulty)?.label ?? localBot.difficulty
      : `${myColor === 'w' ? room?.black?.rating ?? 1200 : room?.white?.rating ?? 1200} ELO`;

    const myTimeMs = localBot
      ? myColor === 'w'
        ? localBot.whiteTimeMs
        : localBot.blackTimeMs
      : myColor === 'w'
        ? room?.whiteTimeMs ?? 300_000
        : room?.blackTimeMs ?? 300_000;

    const oppTimeMs = localBot
      ? myColor === 'w'
        ? localBot.blackTimeMs
        : localBot.whiteTimeMs
      : myColor === 'w'
        ? room?.blackTimeMs ?? 300_000
        : room?.whiteTimeMs ?? 300_000;

    const activeClockMs = activeTurn === myColor ? myTimeMs : oppTimeMs;
    const oppSeat = room ? (myColor === 'w' ? room.black : room.white) : null;
    const reconnectSec =
      oppSeat?.reconnectDeadlineAt && oppSeat.connected === false
        ? Math.max(0, Math.ceil((oppSeat.reconnectDeadlineAt - nowTick) / 1000))
        : null;

    const matchFinished = activeStatus !== 'active' && activeStatus !== 'waiting';
    const iWon =
      (activeStatus === 'white_wins' && myColor === 'w') ||
      (activeStatus === 'black_wins' && myColor === 'b');

    const myEloDelta = room
      ? myColor === 'w'
        ? room.eloDeltaWhite
        : room.eloDeltaBlack
      : undefined;

    const evalDisplay =
      Math.abs(evalScore) >= 50_000
        ? evalScore > 0
          ? '+M'
          : '-M'
        : `${evalScore >= 0 ? '+' : ''}${(evalScore / 100).toFixed(1)}`;
    const whiteBarPct = Math.max(8, Math.min(92, 50 + evalScore / 24));

    return (
      <div
        className="min-h-screen flex flex-col justify-between pb-4"
        style={{
          background: isChess
            ? 'radial-gradient(circle at 50% 15%, #162442 0%, #080F1E 65%)'
            : 'radial-gradient(circle at 50% 15%, #0B3025 0%, #061412 65%)'
        }}
      >
        {/* Top Battle HUD */}
        <header className="max-w-4xl w-full mx-auto px-3 pt-3 pb-2">
          <div className="flex items-center justify-between gap-2">
            {/* Left: Current Player */}
            <div className="flex items-center gap-2.5 min-w-0">
              <button
                type="button"
                onClick={() => {
                  setScreen('none');
                  setRoom(null);
                  setLocalBot(null);
                }}
                className="w-9 h-9 rounded-xl bg-[#111E32]/90 border border-[#263752] flex items-center justify-center text-[#A9B6CC] hover:text-white shrink-0"
                aria-label="Back"
              >
                <ArrowLeft className="w-4 h-4" />
              </button>
              <PlayerAvatar
                username={user?.username ?? 'Player'}
                avatarId={user?.avatarId}
                size="md"
                ring={isChess ? 'gold' : 'emerald'}
                online
              />
              <div className="min-w-0">
                <div className="text-xs sm:text-sm font-bold text-[#F7F9FF] truncate">
                  {user?.username ?? 'Player'}
                </div>
                <div className="flex items-center gap-1 text-[11px] font-bold text-[#FFD34D]">
                  <span>{isChess ? user?.eloChess ?? 1200 : user?.eloShashka ?? 1200}</span>
                  <Star className="w-3 h-3 fill-[#F5B923] text-[#F5B923]" />
                </div>
              </div>
            </div>

            {/* Center: Clock + Turn Pill */}
            <div
              className={`px-3.5 py-1.5 rounded-2xl border text-center shrink-0 ${
                isChess
                  ? 'bg-[#0B1426]/90 border-[#F5B923]/40 shadow-[0_0_20px_rgba(245,185,35,0.16)]'
                  : 'bg-[#071D18]/90 border-[#00C878]/45 shadow-[0_0_20px_rgba(0,200,120,0.18)]'
              }`}
            >
              <div className="flex items-center justify-center gap-1.5 font-mono text-lg sm:text-xl font-extrabold text-[#F7F9FF]">
                <Clock className={`w-4 h-4 ${isChess ? 'text-[#FFD34D]' : 'text-[#19E68C]'}`} />
                <span>{formatClock(activeClockMs)}</span>
              </div>
              <div className="flex items-center justify-center gap-1.5 text-[11px] font-bold">
                <span
                  className={`w-2 h-2 rounded-full ${
                    isMyTurn
                      ? isChess
                        ? 'bg-[#FFD34D]'
                        : 'bg-[#19E68C]'
                      : 'bg-[#71819B]'
                  }`}
                />
                <span className={isMyTurn ? (isChess ? 'text-[#FFD34D]' : 'text-[#19E68C]') : 'text-[#A9B6CC]'}>
                  {activeStatus === 'waiting'
                    ? 'Waiting for Friend'
                    : matchFinished
                      ? iWon
                        ? 'Victory'
                        : activeStatus === 'draw'
                          ? 'Draw'
                          : 'Finished'
                      : isMyTurn
                        ? 'Your Turn'
                        : `${oppName}’s Turn`}
                </span>
              </div>
            </div>

            {/* Right: Opponent */}
            <div className="flex items-center gap-2.5 min-w-0 justify-end">
              <div className="min-w-0 text-right hidden sm:block">
                <div className="text-xs sm:text-sm font-bold text-[#F7F9FF] truncate">{oppName}</div>
                <div className="text-[11px] text-[#A9B6CC] truncate">{oppSubtitle}</div>
              </div>
              <PlayerAvatar
                username={oppName}
                isBot={Boolean(localBot || oppSeat?.isBot)}
                size="md"
                ring="default"
              />
            </div>
          </div>

          {/* Waiting friend code banner */}
          {room?.status === 'waiting' && (
            <div className="mt-2.5 gaming-card px-4 py-2.5 flex items-center justify-between gap-2 border-[#00C878]/40">
              <div className="text-xs sm:text-sm">
                <span className="text-[#A9B6CC]">Room Code: </span>
                <span className="font-mono font-extrabold text-[#FFD34D] tracking-widest">{room.code}</span>
              </div>
              <button
                type="button"
                onClick={() => {
                  const url = `${window.location.origin}/play/${room.code}`;
                  void navigator.clipboard.writeText(url);
                  showToast('Invite link copied!');
                }}
                className="btn-emerald px-3 py-1.5 text-xs inline-flex items-center gap-1.5"
              >
                <Copy className="w-3.5 h-3.5" />
                Copy Link
              </button>
            </div>
          )}

          {/* Reconnect grace warning */}
          {reconnectSec !== null && (
            <div className="mt-2 px-3 py-1.5 rounded-xl bg-[#F5B923]/15 border border-[#F5B923]/40 text-xs text-[#FFD34D] text-center font-semibold">
              Opponent disconnected — {reconnectSec}s reconnect grace remaining
            </div>
          )}

          {/* Optional Analysis Bar */}
          {showAnalysis && (
            <div className="mt-2.5 gaming-card px-3.5 py-2 flex items-center gap-3">
              <span className="text-xs font-bold text-[#FFD34D] w-12">{evalDisplay}</span>
              <div className="flex-1 h-2.5 rounded-full bg-[#1C2B43] overflow-hidden">
                <div
                  className="h-full transition-all duration-300"
                  style={{
                    width: `${whiteBarPct}%`,
                    background: isChess
                      ? 'linear-gradient(90deg, #FFD34D, #F5B923)'
                      : 'linear-gradient(90deg, #19E68C, #00C878)'
                  }}
                />
              </div>
              <span className="text-[11px] text-[#A9B6CC]">Engine Eval</span>
            </div>
          )}

          {/* Optional King / Flying Damka Rules Info */}
          {showKingInfo && !isChess && (
            <div className="mt-2.5 gaming-card px-3.5 py-2.5 border-[#00C878]/40 text-xs text-[#A9B6CC] flex items-center justify-between gap-2">
              <span>
                <strong className="text-[#19E68C]">Uzbekistan Shashka Rules:</strong> Mandatory captures (including backward), multi-jumps, and flying Damka (King) across full diagonals.
              </span>
              <button type="button" onClick={() => setShowKingInfo(false)} className="text-[#71819B] hover:text-white">
                <X className="w-4 h-4" />
              </button>
            </div>
          )}
        </header>

        {/* Main Board + Desktop Move Sidebar */}
        <main className="max-w-5xl w-full mx-auto px-2.5 sm:px-4 flex-1 flex flex-col lg:flex-row items-center justify-center gap-5">
          <div className="w-full max-w-[540px] relative">
            {activeEmoteToast && (
              <div className="absolute -top-3 right-3 z-30 px-3 py-1.5 rounded-full bg-[#111E32] border border-[#F5B923]/50 text-xs font-bold text-[#FFD34D] shadow-lg">
                {activeEmoteToast}
              </div>
            )}
            <BoardView
              gameType={activeGameType}
              chessFen={activeChess?.fen}
              shashkaState={activeShashka}
              orientation={orientation}
              selectedSquare={selectedSquare}
              legalTargets={legalTargets}
              lastMove={lastMove}
              hintMove={hintMove}
              inCheckColor={activeChess?.inCheck ? activeChess.turn : null}
              onSquareClick={handleSquareClick}
            />
          </div>

          {/* Desktop Move History & Quick Info */}
          <aside className="hidden lg:flex flex-col w-72 gaming-card p-4 self-stretch max-h-[540px]">
            <div className="flex items-center justify-between mb-3">
              <span className="text-xs font-bold uppercase tracking-wider text-[#A9B6CC]">Move History</span>
              <span className="text-xs font-semibold text-[#71819B]">
                {activeMoves.length} moves
              </span>
            </div>
            <div className="flex-1 overflow-y-auto space-y-1 pr-1 text-xs">
              {activeMoves.length === 0 ? (
                <p className="text-[#71819B] text-center py-8">Make the opening move</p>
              ) : (
                activeMoves.map((m, idx) => (
                  <div
                    key={idx}
                    className="flex items-center justify-between px-2.5 py-1.5 rounded-lg bg-[#0B1426]/70"
                  >
                    <span className="text-[#71819B] font-mono">#{m.ply}</span>
                    <span className="font-bold text-[#F7F9FF]">{m.notation}</span>
                    <span className="text-[#A9B6CC] font-mono">
                      {m.from}→{m.to}
                    </span>
                  </div>
                ))
              )}
            </div>
            <div className="mt-3 pt-3 border-t border-[#1C2B43] flex items-center justify-between text-xs text-[#A9B6CC]">
              <span>Opp Clock</span>
              <span className="font-mono font-bold text-[#F7F9FF]">{formatClock(oppTimeMs)}</span>
            </div>
          </aside>
        </main>

        {/* Bottom 4-Action Battle Controls + Status Bar */}
        <footer className="max-w-xl w-full mx-auto px-3 mt-3 space-y-2.5">
          <div className="gaming-card px-2 py-2 grid grid-cols-4 gap-1.5">
            <button
              type="button"
              onClick={handleUndo}
              disabled={!localBot}
              className="flex flex-col items-center justify-center gap-1 py-2 rounded-xl hover:bg-[#17243A] disabled:opacity-35 transition"
            >
              <Undo2 className="w-5 h-5 text-[#F7F9FF]" />
              <span className="text-[11px] font-semibold text-[#A9B6CC]">Undo</span>
            </button>

            <button
              type="button"
              onClick={handleHint}
              disabled={!isMyTurn}
              className="flex flex-col items-center justify-center gap-1 py-2 rounded-xl hover:bg-[#17243A] disabled:opacity-35 transition"
            >
              <Lightbulb className={`w-5 h-5 ${isChess ? 'text-[#FFD34D]' : 'text-[#19E68C]'}`} />
              <span className="text-[11px] font-semibold text-[#A9B6CC]">Hint</span>
            </button>

            {isChess ? (
              <button
                type="button"
                onClick={() => setShowAnalysis((v) => !v)}
                className={`flex flex-col items-center justify-center gap-1 py-2 rounded-xl transition ${
                  showAnalysis ? 'bg-[#F5B923]/15 text-[#FFD34D]' : 'hover:bg-[#17243A]'
                }`}
              >
                <BarChart3 className="w-5 h-5 text-[#F7F9FF]" />
                <span className="text-[11px] font-semibold text-[#A9B6CC]">Analysis</span>
              </button>
            ) : (
              <button
                type="button"
                onClick={() => setShowKingInfo((v) => !v)}
                className={`flex flex-col items-center justify-center gap-1 py-2 rounded-xl transition ${
                  showKingInfo ? 'bg-[#00C878]/15 text-[#19E68C]' : 'hover:bg-[#17243A]'
                }`}
              >
                <Crown className="w-5 h-5 text-[#FFD34D]" />
                <span className="text-[11px] font-semibold text-[#A9B6CC]">King</span>
              </button>
            )}

            <button
              type="button"
              onClick={() => setShowGameSettings(true)}
              className="flex flex-col items-center justify-center gap-1 py-2 rounded-xl hover:bg-[#17243A] transition"
            >
              <Settings className="w-5 h-5 text-[#F7F9FF]" />
              <span className="text-[11px] font-semibold text-[#A9B6CC]">Settings</span>
            </button>
          </div>

          {/* Compact Battle Stats Strip */}
          <div className="flex items-center justify-between px-3 py-2 rounded-2xl bg-[#0B1426]/90 border border-[#1C2B43] text-xs">
            <span className="inline-flex items-center gap-1.5 text-[#FFD34D] font-bold">
              <Trophy className="w-3.5 h-3.5" />
              Win Streak: {user?.winStreak ?? 0}
            </span>
            <span className="inline-flex items-center gap-1 text-[#20D47A] font-bold">
              <Star className="w-3.5 h-3.5 fill-[#FFD34D] text-[#FFD34D]" />
              {isChess
                ? `${(user?.lastEloDeltaChess ?? 0) >= 0 ? '+' : ''}${user?.lastEloDeltaChess ?? 0} ELO`
                : `${(user?.lastEloDeltaShashka ?? 0) >= 0 ? '+' : ''}${user?.lastEloDeltaShashka ?? 0} ELO`}
            </span>
            <span className="text-[#A9B6CC] font-semibold">
              Total Games: {user?.gamesPlayed ?? 0}
            </span>
          </div>
        </footer>

        {/* Game Settings Modal (Flip, Sound, Emotes, Draw Offer, Resign) */}
        {showGameSettings && (
          <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
            <div className="gaming-card w-full max-w-sm p-5 space-y-3">
              <div className="flex items-center justify-between">
                <h3 className="text-base font-extrabold text-[#F7F9FF]">Match Controls</h3>
                <button type="button" onClick={() => setShowGameSettings(false)} className="text-[#71819B] hover:text-white">
                  <X className="w-5 h-5" />
                </button>
              </div>

              <button
                type="button"
                onClick={() => {
                  setBoardFlipped((f) => !f);
                  setShowGameSettings(false);
                }}
                className="w-full px-4 py-3 rounded-xl bg-[#0B1426] border border-[#263752] flex items-center justify-between text-sm font-semibold"
              >
                <span className="inline-flex items-center gap-2.5">
                  <RotateCcw className="w-4 h-4 text-[#FFD34D]" /> Flip Board
                </span>
              </button>

              <button
                type="button"
                onClick={() => {
                  const next = !soundEnabled;
                  setSoundEnabled(next);
                  localStorage.setItem('cso_sound', String(next));
                }}
                className="w-full px-4 py-3 rounded-xl bg-[#0B1426] border border-[#263752] flex items-center justify-between text-sm font-semibold"
              >
                <span className="inline-flex items-center gap-2.5">
                  {soundEnabled ? <Volume2 className="w-4 h-4 text-[#19E68C]" /> : <VolumeX className="w-4 h-4 text-[#71819B]" />}
                  Sound Effects
                </span>
                <span className="text-xs text-[#A9B6CC]">{soundEnabled ? 'ON' : 'OFF'}</span>
              </button>

              {room && (
                <>
                  <button
                    type="button"
                    onClick={() => {
                      setShowGameSettings(false);
                      setShowEmotes(true);
                    }}
                    className="w-full px-4 py-3 rounded-xl bg-[#0B1426] border border-[#263752] flex items-center justify-between text-sm font-semibold"
                  >
                    <span className="inline-flex items-center gap-2.5">
                      <MessageSquare className="w-4 h-4 text-[#4D9CFF]" /> Quick Emotes
                    </span>
                  </button>

                  <button
                    type="button"
                    onClick={() => {
                      socketRef.current?.emit('game:draw_offer', { roomId: room.roomId });
                      setShowGameSettings(false);
                      showToast('Draw offer sent');
                    }}
                    className="w-full px-4 py-3 rounded-xl bg-[#0B1426] border border-[#263752] flex items-center justify-between text-sm font-semibold"
                  >
                    <span className="inline-flex items-center gap-2.5">
                      <Handshake className="w-4 h-4 text-[#FFD34D]" /> Offer Draw
                    </span>
                  </button>
                </>
              )}

              {activeStatus === 'active' && (
                <button
                  type="button"
                  onClick={() => {
                    setShowGameSettings(false);
                    setShowResignConfirm(true);
                  }}
                  className="w-full px-4 py-3 rounded-xl bg-[#FF5268]/15 border border-[#FF5268]/45 text-[#FF5268] flex items-center justify-center gap-2 text-sm font-bold"
                >
                  <Flag className="w-4 h-4" /> Resign Match
                </button>
              )}
            </div>
          </div>
        )}

        {/* Quick Emotes Modal */}
        {showEmotes && room && (
          <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
            <div className="gaming-card w-full max-w-xs p-5 space-y-3">
              <div className="flex items-center justify-between">
                <h3 className="text-sm font-bold text-[#F7F9FF]">Quick Emotes</h3>
                <button type="button" onClick={() => setShowEmotes(false)} className="text-[#71819B]">
                  <X className="w-4 h-4" />
                </button>
              </div>
              <div className="grid grid-cols-2 gap-2">
                {EMOTES.map((ek) => (
                  <button
                    key={ek}
                    type="button"
                    onClick={() => {
                      socketRef.current?.emit('game:emote', { roomId: room.roomId, emote: ek });
                      setShowEmotes(false);
                    }}
                    className="px-3 py-2.5 rounded-xl bg-[#0B1426] border border-[#263752] text-xs font-semibold hover:border-[#FFD34D]"
                  >
                    {t(locale, ek)}
                  </button>
                ))}
              </div>
              <button
                type="button"
                onClick={() => setEmotesMuted((m) => !m)}
                className="w-full py-2 rounded-xl bg-[#17243A] text-xs text-[#A9B6CC] font-semibold"
              >
                {emotesMuted ? 'Unmute Opponent Emotes' : 'Mute Opponent Emotes'}
              </button>
            </div>
          </div>
        )}

        {/* Resign Confirmation Modal */}
        {showResignConfirm && (
          <div className="fixed inset-0 z-50 bg-black/75 backdrop-blur-sm flex items-center justify-center p-4">
            <div className="gaming-card w-full max-w-xs p-5 space-y-4">
              <h3 className="text-base font-extrabold text-[#F7F9FF]">Resign this match?</h3>
              <p className="text-xs text-[#A9B6CC]">
                Your opponent will win the match immediately.
              </p>
              <div className="grid grid-cols-2 gap-2.5">
                <button
                  type="button"
                  onClick={() => setShowResignConfirm(false)}
                  className="py-2.5 rounded-xl bg-[#17243A] border border-[#263752] text-xs font-bold text-[#F7F9FF]"
                >
                  Keep Playing
                </button>
                <button
                  type="button"
                  onClick={handleResign}
                  className="py-2.5 rounded-xl bg-[#FF5268] text-white text-xs font-bold"
                >
                  Yes, Resign
                </button>
              </div>
            </div>
          </div>
        )}

        {/* Incoming Draw Offer Dialog */}
        {room?.drawOfferBy && room.drawOfferBy !== myColor && activeStatus === 'active' && (
          <div className="fixed inset-0 z-50 bg-black/75 backdrop-blur-sm flex items-center justify-center p-4">
            <div className="gaming-card card-gold-glow w-full max-w-xs p-5 space-y-4 text-center">
              <h3 className="text-base font-extrabold text-[#FFD34D]">Draw Offer</h3>
              <p className="text-xs text-[#A9B6CC]">{oppName} offered a draw. Do you accept?</p>
              <div className="grid grid-cols-2 gap-2.5">
                <button
                  type="button"
                  onClick={() => socketRef.current?.emit('game:draw_respond', { roomId: room.roomId, accept: false })}
                  className="py-2.5 rounded-xl bg-[#17243A] border border-[#263752] text-xs font-bold text-[#FF5268]"
                >
                  Decline
                </button>
                <button
                  type="button"
                  onClick={() => socketRef.current?.emit('game:draw_respond', { roomId: room.roomId, accept: true })}
                  className="btn-emerald py-2.5 text-xs"
                >
                  Accept Draw
                </button>
              </div>
            </div>
          </div>
        )}

        {/* Chess Pawn Promotion Picker */}
        {pendingPromotion && (
          <div className="fixed inset-0 z-50 bg-black/75 backdrop-blur-sm flex items-center justify-center p-4">
            <div className="gaming-card card-gold-glow w-full max-w-xs p-5 space-y-3 text-center">
              <h3 className="text-base font-extrabold text-[#FFD34D]">Promote Pawn</h3>
              <div className="grid grid-cols-4 gap-2">
                {(['q', 'r', 'b', 'n'] as const).map((p) => (
                  <button
                    key={p}
                    type="button"
                    aria-label={`Promote to ${p}`}
                    onClick={() => {
                      const target = pendingPromotion;
                      setPendingPromotion(null);
                      if (target) executeChessMove(target.from, target.to, p);
                    }}
                    className="py-3 rounded-xl bg-[#17243A] border border-[#F5B923]/60 text-2xl hover:bg-[#F5B923]/20"
                  >
                    {p === 'q' ? '♕' : p === 'r' ? '♖' : p === 'b' ? '♗' : '♘'}
                  </button>
                ))}
              </div>
              <button
                type="button"
                onClick={() => setPendingPromotion(null)}
                className="text-xs text-[#A9B6CC] hover:text-white"
              >
                Cancel
              </button>
            </div>
          </div>
        )}

        {/* Match Finished Modal */}
        {matchFinished && (
          <div className="fixed inset-0 z-50 bg-black/75 backdrop-blur-sm flex items-center justify-center p-4">
            <div className="gaming-card card-gold-glow w-full max-w-sm p-6 text-center space-y-4">
              <div className="w-16 h-16 mx-auto rounded-2xl overflow-hidden border border-[#F5B923]/50 shadow-lg">
                <img src="/assets/gold-trophy.jpg" alt="Result" className="w-full h-full object-cover" />
              </div>
              <div>
                <h2 className="text-2xl font-extrabold text-[#FFD34D]">
                  {activeStatus === 'draw' ? 'Draw!' : iWon ? 'Victory!' : 'Defeat'}
                </h2>
                <p className="text-xs text-[#A9B6CC] mt-1">
                  {activeGameType === 'chess' ? activeChess?.endReason : activeShashka?.endReason ?? room?.endReason}
                </p>
                {typeof myEloDelta === 'number' && (
                  <p className={`text-sm font-extrabold mt-2 ${myEloDelta >= 0 ? 'text-[#20D47A]' : 'text-[#FF5268]'}`}>
                    {myEloDelta >= 0 ? `+${myEloDelta}` : myEloDelta} Rating Points
                  </p>
                )}
              </div>

              <div className="grid grid-cols-2 gap-2.5 pt-1">
                <button
                  type="button"
                  onClick={() => {
                    if (localBot) {
                      handleStartLocalBot();
                    } else if (room && socketRef.current) {
                      socketRef.current.emit('game:rematch', { roomId: room.roomId });
                      showToast('Rematch requested');
                    }
                  }}
                  className={isChess ? 'btn-gold py-3 text-sm' : 'btn-emerald py-3 text-sm'}
                >
                  Rematch
                </button>
                <button
                  type="button"
                  onClick={() => {
                    if (localBot) {
                      setLocalBot(null);
                      setScreen('bot_setup');
                    } else {
                      setRoom(null);
                      setScreen('none');
                    }
                  }}
                  className="py-3 rounded-2xl bg-[#17243A] border border-[#263752] text-sm font-bold text-[#F7F9FF]"
                >
                  {localBot ? 'Change Level' : 'Home'}
                </button>
              </div>
            </div>
          </div>
        )}
      </div>
    );
  }

  // =========================================================================
  // RENDER: MATCHMAKING OVERLAY
  // =========================================================================
  if (screen === 'matchmaking') {
    return (
      <div className="min-h-screen flex items-center justify-center p-4">
        <div className="gaming-card card-gold-glow w-full max-w-md p-6 text-center space-y-6">
          <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-[#00C878]/15 border border-[#00C878]/40 text-xs font-bold text-[#19E68C]">
            <span className="w-2 h-2 rounded-full bg-[#19E68C] animate-ping" />
            Matching Opponent • {Math.floor(searchElapsed / 60)}:{String(searchElapsed % 60).padStart(2, '0')}
          </div>

          <div className="flex items-center justify-around">
            <div className="flex flex-col items-center gap-2">
              <PlayerAvatar username={user?.username ?? 'You'} avatarId={user?.avatarId} size="lg" ring="gold" online />
              <span className="text-sm font-bold text-[#F7F9FF]">{user?.username ?? 'You'}</span>
              <span className="text-xs text-[#FFD34D] font-bold">
                {setupGame === 'chess' ? user?.eloChess ?? 1200 : user?.eloShashka ?? 1200} ELO
              </span>
            </div>

            <div className="text-2xl font-extrabold text-[#FFD34D]">VS</div>

            <div className="flex flex-col items-center gap-2">
              <div className="w-14 h-14 rounded-full bg-[#17243A] border-2 border-dashed border-[#263752] flex items-center justify-center text-xl font-extrabold text-[#71819B] animate-pulse">
                ?
              </div>
              <span className="text-sm font-bold text-[#A9B6CC]">Searching...</span>
              <span className="text-xs text-[#71819B]">{setupTimeControl}</span>
            </div>
          </div>

          <button
            type="button"
            onClick={() => {
              socketRef.current?.emit('queue:leave');
              setScreen('none');
            }}
            className="w-full py-3 rounded-2xl bg-[#17243A] border border-[#263752] text-sm font-bold text-[#F7F9FF] hover:border-[#FF5268]"
          >
            Cancel Search
          </button>
        </div>
      </div>
    );
  }

  // =========================================================================
  // RENDER: DEDICATED PLAY WITH BOT SETUP SCREEN
  // =========================================================================
  if (screen === 'bot_setup') {
    return (
      <div className="min-h-screen pb-10">
        <div className="max-w-xl mx-auto px-4 pt-5 space-y-5">
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={() => setScreen('none')}
              className="w-10 h-10 rounded-xl bg-[#111E32] border border-[#263752] flex items-center justify-center text-[#A9B6CC] hover:text-white"
            >
              <ArrowLeft className="w-5 h-5" />
            </button>
            <div>
              <h1 className="text-xl font-extrabold text-[#F7F9FF]">Play with Bot</h1>
              <p className="text-xs text-[#A9B6CC]">Choose game, AI strength, color, and clock</p>
            </div>
          </div>

          {/* Bot Hero Card */}
          <div className="gaming-card card-emerald-glow p-4 flex items-center gap-4">
            <img
              src="/assets/ai-robot.jpg"
              alt="AI Opponent"
              className="w-16 h-16 rounded-2xl object-cover ring-2 ring-[#4D9CFF]/50"
            />
            <div>
              <div className="text-sm font-extrabold text-[#F7F9FF]">
                {setupGame === 'chess' ? 'ChessPro Engine' : 'Uzbekistan Shashka AI'}
              </div>
              <p className="text-xs text-[#A9B6CC] mt-0.5">
                Offline matches do not affect your competitive online ELO.
              </p>
            </div>
          </div>

          {/* Game Selector */}
          <div className="grid grid-cols-2 gap-3">
            <button
              type="button"
              onClick={() => setSetupGame('chess')}
              className={`gaming-card p-3.5 flex items-center gap-3 ${
                setupGame === 'chess' ? 'card-gold-glow' : 'opacity-75'
              }`}
            >
              <Chess3DArt className="w-10 h-10 shrink-0" />
              <div className="text-left">
                <div className="text-sm font-extrabold text-[#F7F9FF]">Chess</div>
                <div className="text-[11px] text-[#A9B6CC]">FIDE Classic</div>
              </div>
            </button>

            <button
              type="button"
              onClick={() => setSetupGame('shashka')}
              className={`gaming-card p-3.5 flex items-center gap-3 ${
                setupGame === 'shashka' ? 'card-emerald-glow' : 'opacity-75'
              }`}
            >
              <Checkers3DArt className="w-11 h-10 shrink-0" />
              <div className="text-left">
                <div className="text-sm font-extrabold text-[#F7F9FF]">Checkers</div>
                <div className="text-[11px] text-[#A9B6CC]">Uzbekistan 8×8</div>
              </div>
            </button>
          </div>

          {/* 5 Difficulty Levels */}
          <div className="space-y-2">
            <label className="text-xs font-bold uppercase tracking-wider text-[#A9B6CC]">
              AI Difficulty (5 Levels)
            </label>
            <div className="space-y-2">
              {BOT_LEVELS.map((lvl) => {
                const active = setupBotDifficulty === lvl.id;
                return (
                  <button
                    key={lvl.id}
                    type="button"
                    onClick={() => setSetupBotDifficulty(lvl.id)}
                    className={`w-full gaming-card p-3.5 flex items-center justify-between text-left ${
                      active
                        ? setupGame === 'chess'
                          ? 'card-gold-glow'
                          : 'card-emerald-glow'
                        : ''
                    }`}
                  >
                    <div>
                      <div className="flex items-center gap-2">
                        <span className="text-sm font-extrabold text-[#F7F9FF]">{lvl.label}</span>
                        <span className="text-[11px] font-bold px-2 py-0.5 rounded-full bg-[#0B1426] text-[#FFD34D]">
                          ~{lvl.elo} ELO
                        </span>
                      </div>
                      <p className="text-xs text-[#A9B6CC] mt-0.5">{lvl.desc}</p>
                    </div>
                    <div className="flex items-end gap-1 h-5">
                      {[1, 2, 3, 4, 5].map((b) => (
                        <span
                          key={b}
                          className={`w-1.5 rounded-full ${
                            b <= lvl.bars
                              ? setupGame === 'chess'
                                ? 'bg-[#F5B923]'
                                : 'bg-[#00C878]'
                              : 'bg-[#263752]'
                          }`}
                          style={{ height: `${b * 20}%` }}
                        />
                      ))}
                    </div>
                  </button>
                );
              })}
            </div>
          </div>

          {/* Color & Time Control */}
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div className="gaming-card p-3.5 space-y-2">
              <div className="text-xs font-bold text-[#A9B6CC]">Play As</div>
              <div className="grid grid-cols-3 gap-1.5">
                {(['w', 'random', 'b'] as const).map((c) => (
                  <button
                    key={c}
                    type="button"
                    onClick={() => setSetupBotColor(c)}
                    className={`py-2 rounded-xl text-xs font-bold border ${
                      setupBotColor === c
                        ? 'bg-[#F5B923]/20 border-[#F5B923] text-[#FFD34D]'
                        : 'bg-[#0B1426] border-[#263752] text-[#A9B6CC]'
                    }`}
                  >
                    {c === 'w' ? 'White' : c === 'b' ? 'Black' : 'Random'}
                  </button>
                ))}
              </div>
            </div>

            <div className="gaming-card p-3.5 space-y-2">
              <div className="text-xs font-bold text-[#A9B6CC]">Time Control</div>
              <div className="grid grid-cols-4 gap-1.5">
                {TIME_CONTROLS.map((tc) => (
                  <button
                    key={tc.id}
                    type="button"
                    onClick={() => setSetupTimeControl(tc.id)}
                    className={`py-2 rounded-xl text-xs font-bold border ${
                      setupTimeControl === tc.id
                        ? 'bg-[#00C878]/20 border-[#00C878] text-[#19E68C]'
                        : 'bg-[#0B1426] border-[#263752] text-[#A9B6CC]'
                    }`}
                  >
                    {tc.label}
                  </button>
                ))}
              </div>
            </div>
          </div>

          <button
            type="button"
            onClick={handleStartLocalBot}
            className={`w-full py-4 text-base ${setupGame === 'chess' ? 'btn-gold' : 'btn-emerald'}`}
          >
            Start {setupGame === 'chess' ? 'Chess' : 'Checkers'} vs Bot
          </button>
        </div>
      </div>
    );
  }

  // =========================================================================
  // RENDER: TOURNAMENTS SCREEN
  // =========================================================================
  if (screen === 'tournaments') {
    return (
      <div className="min-h-screen pb-10">
        <div className="max-w-xl mx-auto px-4 pt-5 space-y-5">
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={() => setScreen('none')}
              className="w-10 h-10 rounded-xl bg-[#111E32] border border-[#263752] flex items-center justify-center text-[#A9B6CC]"
            >
              <ArrowLeft className="w-5 h-5" />
            </button>
            <h1 className="text-xl font-extrabold text-[#F7F9FF]">Tournaments</h1>
          </div>

          <div className="gaming-card card-gold-glow p-4 flex items-center gap-4">
            <img src="/assets/gold-trophy.jpg" alt="Tournaments" className="w-16 h-16 rounded-2xl object-cover" />
            <div>
              <h2 className="text-base font-extrabold text-[#FFD34D]">Club Competitions</h2>
              <p className="text-xs text-[#A9B6CC] mt-0.5">
                Free community tournaments — zero entry fees, zero wagering.
              </p>
            </div>
          </div>

          <div className="space-y-3">
            {tournaments.map((tr) => (
              <div key={tr.id} className="gaming-card p-4 space-y-3">
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <span
                      className={`inline-block text-[10px] font-extrabold uppercase px-2 py-0.5 rounded-full mb-1.5 ${
                        tr.gameType === 'chess'
                          ? 'bg-[#F5B923]/15 text-[#FFD34D]'
                          : 'bg-[#00C878]/15 text-[#19E68C]'
                      }`}
                    >
                      {tr.gameType === 'chess' ? 'Chess' : 'Uzbekistan Checkers'} • {tr.timeControlId}
                    </span>
                    <h3 className="text-base font-bold text-[#F7F9FF]">{tr.title}</h3>
                    <p className="text-xs text-[#A9B6CC] mt-0.5">
                      Min ELO: {tr.minElo} • {tr.participantCount} / {tr.maxPlayers} registered
                    </p>
                  </div>
                  <button
                    type="button"
                    disabled={tr.joined}
                    onClick={() => void handleJoinTournament(tr.id)}
                    className={`px-4 py-2 text-xs shrink-0 ${
                      tr.joined
                        ? 'rounded-xl bg-[#17243A] text-[#20D47A] font-bold border border-[#20D47A]/40'
                        : tr.gameType === 'chess'
                          ? 'btn-gold'
                          : 'btn-emerald'
                    }`}
                  >
                    {tr.joined ? 'Registered' : 'Join'}
                  </button>
                </div>
              </div>
            ))}
          </div>
        </div>
      </div>
    );
  }

  // =========================================================================
  // MAIN SHELL: HOME, RANKINGS, FRIENDS, PROFILE + BOTTOM NAV
  // =========================================================================
  return (
    <div className="min-h-screen pb-24">
      {toast && (
        <div className="fixed top-4 left-1/2 -translate-x-1/2 z-50 px-4 py-2.5 rounded-2xl bg-[#17243A] border border-[#F5B923]/50 text-xs font-bold text-[#F7F9FF] shadow-2xl">
          {toast}
        </div>
      )}

      {/* Desktop Top Nav */}
      <div className="hidden md:block border-b border-[#1C2B43] bg-[#080F1E]/85 backdrop-blur-md sticky top-0 z-30">
        <div className="max-w-5xl mx-auto px-6 h-16 flex items-center justify-between">
          <div className="flex items-center gap-2.5">
            <GoldCrownLogo className="w-8 h-8" />
            <span className="font-display text-lg font-extrabold tracking-tight">
              <span className="text-[#F7F9FF]">Chess &amp; </span>
              <span className="text-[#FFD34D]">Checkers</span>
            </span>
          </div>
          <nav className="flex items-center gap-1.5">
            {([
              { id: 'home', label: t(locale, 'navHome'), icon: Home },
              { id: 'rankings', label: t(locale, 'navRanking'), icon: Trophy },
              { id: 'friends', label: t(locale, 'navFriends'), icon: Users },
              { id: 'profile', label: t(locale, 'navProfile'), icon: User }
            ] as const).map((item) => {
              const Icon = item.icon;
              const active = tab === item.id;
              return (
                <button
                  key={item.id}
                  type="button"
                  onClick={() => setTab(item.id)}
                  className={`px-4 py-2 rounded-xl text-sm font-bold inline-flex items-center gap-2 transition ${
                    active
                      ? 'bg-[#F5B923]/15 text-[#FFD34D] border border-[#F5B923]/40'
                      : 'text-[#A9B6CC] hover:text-white'
                  }`}
                >
                  <Icon className="w-4 h-4" />
                  {item.label}
                </button>
              );
            })}
          </nav>
          <button
            type="button"
            onClick={() => setShowAppSettings(true)}
            className="w-9 h-9 rounded-xl bg-[#111E32] border border-[#263752] flex items-center justify-center text-[#A9B6CC] hover:text-white"
            aria-label="Settings"
          >
            <Settings className="w-4 h-4" />
          </button>
        </div>
      </div>

      <div className="max-w-xl md:max-w-3xl mx-auto px-4 pt-4 space-y-5">
        {/* ======================== HOME TAB ======================== */}
        {tab === 'home' && (
          <>
            {/* Mobile Home Header */}
            <header className="flex items-center justify-between md:hidden">
              <div className="flex items-center gap-2.5">
                <GoldCrownLogo className="w-9 h-9" />
                <div className="leading-tight">
                  <div className="font-display text-lg font-extrabold text-[#F7F9FF]">Chess &amp;</div>
                  <div className="font-display text-lg font-extrabold text-[#FFD34D] -mt-1">Checkers</div>
                </div>
              </div>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={() => showToast(dailyCompleted ? 'Daily Challenge completed!' : 'New Daily Challenge ready!')}
                  className="w-10 h-10 rounded-xl bg-[#111E32] border border-[#263752] flex items-center justify-center text-[#F7F9FF]"
                  aria-label="Notifications"
                >
                  <Bell className="w-5 h-5" />
                </button>
                <button
                  type="button"
                  onClick={() => setShowAppSettings(true)}
                  className="w-10 h-10 rounded-xl bg-[#111E32] border border-[#263752] flex items-center justify-center text-[#F7F9FF]"
                  aria-label="Settings"
                >
                  <Settings className="w-5 h-5" />
                </button>
              </div>
            </header>

            {/* Cinematic 3D Hero Section */}
            <section className="relative rounded-[24px] overflow-hidden border border-[#263752] shadow-2xl">
              <img
                src="/assets/hero-arena.jpg"
                alt="Chess and Checkers 3D Arena"
                className="w-full h-52 sm:h-64 object-cover animate-float-slow"
              />
              <div className="absolute inset-0 bg-gradient-to-t from-[#080F1E] via-[#080F1E]/35 to-transparent" />
              <div className="absolute bottom-0 inset-x-0 p-5 text-center">
                <h1 className="font-display text-2xl sm:text-3xl font-extrabold tracking-tight">
                  <span className="text-[#F7F9FF]">{t(locale, 'heroTitlePrefix')}</span>
                  <span className="text-[#FFD34D]">{t(locale, 'heroTitleAccent')}</span>
                </h1>
                <p className="text-xs sm:text-sm text-[#A9B6CC] mt-1">
                  {t(locale, 'heroSubtitle')}
                </p>
              </div>
            </section>

            {/* 4 Interactive Main Game Selection Cards */}
            <section className="grid grid-cols-2 gap-3.5">
              {/* Card 1: Play Online */}
              <button
                type="button"
                onClick={() => {
                  setSetupGame('chess');
                  setScreen('online_setup');
                }}
                className="gaming-card gaming-card-interactive card-emerald-glow p-4 text-center flex flex-col items-center justify-between relative overflow-hidden min-h-[172px]"
                style={{
                  background: 'linear-gradient(160deg, rgba(16, 48, 38, 0.72) 0%, rgba(17, 30, 50, 0.96) 65%)'
                }}
              >
                <Chess3DArt className="w-16 h-16" />
                <div className="mt-2">
                  <div className="text-base font-extrabold text-[#F7F9FF]">Play Online</div>
                  <p className="text-[11px] text-[#A9B6CC] mt-0.5 leading-snug">
                    Challenge players around the world
                  </p>
                </div>
                <span className="absolute bottom-3 right-3 w-6 h-6 rounded-full bg-[#0B1426]/80 border border-[#F5B923]/50 flex items-center justify-center text-[#FFD34D]">
                  <ChevronRight className="w-3.5 h-3.5" />
                </span>
              </button>

              {/* Card 2: Play with Bot */}
              <button
                type="button"
                onClick={() => setScreen('bot_setup')}
                className="gaming-card gaming-card-interactive card-emerald-glow p-4 text-center flex flex-col items-center justify-between relative overflow-hidden min-h-[172px]"
                style={{
                  background: 'linear-gradient(160deg, rgba(14, 54, 52, 0.72) 0%, rgba(17, 30, 50, 0.96) 65%)'
                }}
              >
                <img
                  src="/assets/ai-robot.jpg"
                  alt="Play with AI Bot"
                  className="w-16 h-16 rounded-2xl object-cover shadow-lg ring-1 ring-[#4D9CFF]/40"
                />
                <div className="mt-2">
                  <div className="text-base font-extrabold text-[#F7F9FF]">Play with Bot</div>
                  <p className="text-[11px] text-[#A9B6CC] mt-0.5 leading-snug">
                    Improve your skills vs AI
                  </p>
                </div>
                <span className="absolute bottom-3 right-3 w-6 h-6 rounded-full bg-[#0B1426]/80 border border-[#00C878]/50 flex items-center justify-center text-[#19E68C]">
                  <ChevronRight className="w-3.5 h-3.5" />
                </span>
              </button>

              {/* Card 3: Play Checkers */}
              <button
                type="button"
                onClick={() => {
                  setSetupGame('shashka');
                  setScreen('online_setup');
                }}
                className="gaming-card gaming-card-interactive card-emerald-glow p-4 text-center flex flex-col items-center justify-between relative overflow-hidden min-h-[172px]"
                style={{
                  background: 'linear-gradient(160deg, rgba(66, 52, 16, 0.55) 0%, rgba(14, 52, 38, 0.92) 100%)'
                }}
              >
                <Checkers3DArt className="w-20 h-16" />
                <div className="mt-2">
                  <div className="text-base font-extrabold text-[#F7F9FF]">Play Checkers</div>
                  <p className="text-[11px] text-[#A9B6CC] mt-0.5 leading-snug">
                    Classic &amp; exciting Uzbekistan 8×8
                  </p>
                </div>
                <span className="absolute bottom-3 right-3 w-6 h-6 rounded-full bg-[#0B1426]/80 border border-[#00C878]/50 flex items-center justify-center text-[#19E68C]">
                  <ChevronRight className="w-3.5 h-3.5" />
                </span>
              </button>

              {/* Card 4: Tournaments */}
              <button
                type="button"
                onClick={() => setScreen('tournaments')}
                className="gaming-card gaming-card-interactive card-gold-glow p-4 text-center flex flex-col items-center justify-between relative overflow-hidden min-h-[172px]"
                style={{
                  background: 'linear-gradient(160deg, rgba(84, 56, 12, 0.65) 0%, rgba(17, 30, 50, 0.96) 72%)'
                }}
              >
                <img
                  src="/assets/gold-trophy.jpg"
                  alt="Tournaments"
                  className="w-16 h-16 rounded-2xl object-cover shadow-lg ring-1 ring-[#F5B923]/40"
                />
                <div className="mt-2">
                  <div className="text-base font-extrabold text-[#F7F9FF]">Tournaments</div>
                  <p className="text-[11px] text-[#A9B6CC] mt-0.5 leading-snug">
                    Join club competitions
                  </p>
                </div>
                <span className="absolute bottom-3 right-3 w-6 h-6 rounded-full bg-[#0B1426]/80 border border-[#F5B923]/50 flex items-center justify-center text-[#FFD34D]">
                  <ChevronRight className="w-3.5 h-3.5" />
                </span>
              </button>
            </section>

            {/* Daily Challenge Banner */}
            <section className="gaming-card p-3.5 flex items-center justify-between gap-3">
              <div className="flex items-center gap-3 min-w-0">
                <div className="w-11 h-11 rounded-2xl bg-[#F5B923]/15 border border-[#F5B923]/40 flex items-center justify-center text-[#FFD34D] shrink-0">
                  <Calendar className="w-5 h-5" />
                </div>
                <div className="min-w-0">
                  <div className="text-sm font-extrabold text-[#F7F9FF] flex items-center gap-2">
                    <span>Daily Challenge</span>
                    {dailyCompleted && (
                      <span className="text-[10px] px-2 py-0.5 rounded-full bg-[#20D47A]/20 text-[#20D47A]">
                        Solved
                      </span>
                    )}
                  </div>
                  <p className="text-xs text-[#A9B6CC] truncate">
                    {dailyChallenge?.title ?? 'Solve today’s tactical puzzle!'}
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={openDailyChallenge}
                className="btn-gold px-4 py-2 text-xs inline-flex items-center gap-1 shrink-0"
              >
                {dailyCompleted ? 'Replay' : 'Play'}
                <ChevronRight className="w-3.5 h-3.5" />
              </button>
            </section>

            {/* Live Online Players Strip */}
            <section
              onClick={() => setShowOnlineDrawer(true)}
              className="gaming-card gaming-card-interactive p-3.5 flex items-center justify-between gap-3 cursor-pointer"
            >
              <div className="flex items-center gap-3">
                <div className="w-11 h-11 rounded-2xl bg-[#00C878]/15 border border-[#00C878]/35 flex items-center justify-center text-[#19E68C]">
                  <Users className="w-5 h-5" />
                </div>
                <div>
                  <div className="text-sm font-extrabold text-[#F7F9FF]">Online Players</div>
                  <div className="text-xs text-[#20D47A] font-semibold flex items-center gap-1.5">
                    <span className="w-2 h-2 rounded-full bg-[#20D47A]" />
                    {onlineCount} online now
                  </div>
                </div>
              </div>
              <div className="flex items-center gap-2">
                <div className="flex -space-x-2">
                  {onlinePlayers.slice(0, 4).map((p) => (
                    <PlayerAvatar key={p.id} username={p.username} avatarId={p.avatarId} size="sm" />
                  ))}
                </div>
                <ChevronRight className="w-4 h-4 text-[#71819B]" />
              </div>
            </section>

            {/* Recent Games Section */}
            <section className="space-y-2.5">
              <div className="flex items-center justify-between">
                <h2 className="text-sm font-extrabold text-[#F7F9FF]">Recent Games</h2>
                <button
                  type="button"
                  onClick={() => {
                    setTab('profile');
                    setProfileTab('history');
                  }}
                  className="text-xs font-bold text-[#FFD34D]"
                >
                  View all
                </button>
              </div>
              {recentMatches.length === 0 ? (
                <div className="gaming-card p-4 text-center text-xs text-[#71819B]">
                  No completed online matches yet. Start a match to record your game history.
                </div>
              ) : (
                <div className="space-y-2">
                  {recentMatches.slice(0, 3).map((m) => {
                    const isWhite = m.whiteId === user?.id;
                    const opp = isWhite ? m.blackName ?? 'Opponent' : m.whiteName ?? 'Opponent';
                    const won =
                      (m.status === 'white_wins' && isWhite) || (m.status === 'black_wins' && !isWhite);
                    const delta = isWhite ? m.eloDeltaWhite : m.eloDeltaBlack;
                    return (
                      <div key={m.id} className="gaming-card px-4 py-3 flex items-center justify-between">
                        <div>
                          <div className="text-sm font-bold text-[#F7F9FF]">vs {opp}</div>
                          <div className="text-[11px] text-[#A9B6CC]">
                            {m.gameType === 'chess' ? 'Chess' : 'Checkers'} •{' '}
                            {m.status === 'draw' ? 'Draw' : won ? 'Win' : 'Loss'}
                          </div>
                        </div>
                        {typeof delta === 'number' && (
                          <span
                            className={`text-xs font-extrabold ${
                              delta >= 0 ? 'text-[#20D47A]' : 'text-[#FF5268]'
                            }`}
                          >
                            {delta >= 0 ? `+${delta}` : delta}
                          </span>
                        )}
                      </div>
                    );
                  })}
                </div>
              )}
            </section>
          </>
        )}

        {/* ======================== RANKINGS TAB ======================== */}
        {tab === 'rankings' && (
          <div className="space-y-5">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2.5">
                <Trophy className="w-6 h-6 text-[#FFD34D]" />
                <h1 className="font-display text-2xl font-extrabold text-[#F7F9FF]">Rankings</h1>
              </div>
              <button
                type="button"
                onClick={() => void loadLeaderboard()}
                className="px-3 py-1.5 rounded-xl bg-[#111E32] border border-[#263752] text-xs font-bold text-[#A9B6CC]"
              >
                Refresh
              </button>
            </div>

            {/* Filter Pills: Overall / Chess / Checkers */}
            <div className="grid grid-cols-3 gap-2">
              {([
                { id: 'overall', label: 'Overall' },
                { id: 'chess', label: 'Chess' },
                { id: 'shashka', label: 'Checkers' }
              ] as const).map((f) => {
                const active = rankScope === f.id;
                return (
                  <button
                    key={f.id}
                    type="button"
                    onClick={() => setRankScope(f.id)}
                    className={`py-2.5 rounded-full text-xs font-extrabold transition ${
                      active
                        ? 'btn-gold'
                        : 'bg-[#111E32] border border-[#263752] text-[#A9B6CC] hover:text-white'
                    }`}
                  >
                    {f.label}
                  </button>
                );
              })}
            </div>

            {rankLoading ? (
              <div className="gaming-card p-8 text-center text-sm text-[#A9B6CC]">Loading leaderboard...</div>
            ) : leaderboard.length === 0 ? (
              <div className="gaming-card p-8 text-center space-y-3">
                <Trophy className="w-10 h-10 text-[#FFD34D] mx-auto" />
                <p className="text-sm text-[#A9B6CC]">
                  No registered ranked players yet. Create an account and play online to claim #1!
                </p>
                <button
                  type="button"
                  onClick={() => setAuthModalOpen(true)}
                  className="btn-gold px-5 py-2.5 text-xs"
                >
                  Create Account
                </button>
              </div>
            ) : (
              <>
                {/* Top 3 Podium */}
                <div className="grid grid-cols-3 items-end gap-2.5 pt-4">
                  {[leaderboard[1], leaderboard[0], leaderboard[2]].map((p, slot) => {
                    const pos = slot === 0 ? 2 : slot === 1 ? 1 : 3;
                    if (!p) return <div key={pos} />;
                    const elo =
                      rankScope === 'chess'
                        ? p.eloChess
                        : rankScope === 'shashka'
                          ? p.eloShashka
                          : p.overallElo ?? Math.round((p.eloChess + p.eloShashka) / 2);
                    return (
                      <div
                        key={p.id}
                        className={`rounded-2xl border p-3 text-center flex flex-col items-center ${
                          pos === 1
                            ? 'bg-gradient-to-b from-[#F5B923]/30 to-[#111E32] border-[#FFD34D]/60 pb-5 shadow-[0_0_28px_rgba(245,185,35,0.22)]'
                            : pos === 2
                              ? 'bg-gradient-to-b from-[#94A3B8]/25 to-[#111E32] border-[#CBD5E1]/40 pb-3'
                              : 'bg-gradient-to-b from-[#EA9B52]/25 to-[#111E32] border-[#EA9B52]/40 pb-2.5'
                        }`}
                      >
                        {pos === 1 && <Crown className="w-5 h-5 text-[#FFD34D] mb-1" />}
                        <PlayerAvatar
                          username={p.username}
                          avatarId={p.avatarId}
                          size={pos === 1 ? 'lg' : 'md'}
                          ring={pos === 1 ? 'gold' : pos === 2 ? 'silver' : 'bronze'}
                        />
                        <div className="text-2xl font-extrabold text-[#F7F9FF] mt-1.5">{pos}</div>
                        <div className="text-xs font-bold text-[#F7F9FF] truncate w-full">{p.username}</div>
                        <div className="text-xs font-extrabold text-[#FFD34D] flex items-center gap-1 mt-0.5">
                          <span>{elo}</span>
                          <Star className="w-3 h-3 fill-[#F5B923] text-[#F5B923]" />
                        </div>
                      </div>
                    );
                  })}
                </div>

                {/* Ranked Rows (#4+) */}
                <div className="gaming-card divide-y divide-[#1C2B43] overflow-hidden">
                  {leaderboard.slice(3).map((p, idx) => {
                    const rank = idx + 4;
                    const elo =
                      rankScope === 'chess'
                        ? p.eloChess
                        : rankScope === 'shashka'
                          ? p.eloShashka
                          : p.overallElo ?? Math.round((p.eloChess + p.eloShashka) / 2);
                    const delta =
                      rankScope === 'shashka' ? p.lastEloDeltaShashka ?? 0 : p.lastEloDeltaChess ?? 0;
                    const isMe = p.id === user?.id;
                    return (
                      <div
                        key={p.id}
                        className={`px-4 py-3 flex items-center justify-between ${
                          isMe ? 'bg-[#F5B923]/12 border-l-4 border-[#FFD34D]' : ''
                        }`}
                      >
                        <div className="flex items-center gap-3 min-w-0">
                          <span className="w-6 text-xs font-extrabold text-[#A9B6CC]">{rank}</span>
                          <PlayerAvatar username={p.username} avatarId={p.avatarId} size="sm" />
                          <span className="text-sm font-bold text-[#F7F9FF] truncate">{p.username}</span>
                        </div>
                        <div className="flex items-center gap-3 shrink-0">
                          <span className="text-sm font-extrabold text-[#F7F9FF] inline-flex items-center gap-1">
                            <Star className="w-3.5 h-3.5 fill-[#F5B923] text-[#F5B923]" />
                            {elo}
                          </span>
                          <span
                            className={`w-10 text-right text-xs font-bold ${
                              delta > 0 ? 'text-[#20D47A]' : delta < 0 ? 'text-[#FF5268]' : 'text-[#71819B]'
                            }`}
                          >
                            {delta > 0 ? `↑+${delta}` : delta < 0 ? `↓${delta}` : '—'}
                          </span>
                        </div>
                      </div>
                    );
                  })}
                </div>
              </>
            )}

            {/* Pinned Current User Row */}
            {user && (
              <div className="gaming-card card-gold-glow px-4 py-3 flex items-center justify-between">
                <div className="flex items-center gap-3">
                  <span className="text-sm font-extrabold text-[#FFD34D]">
                    {myRank ? `#${myRank.rank}` : '—'}
                  </span>
                  <PlayerAvatar username={user.username} avatarId={user.avatarId} size="sm" ring="gold" />
                  <div>
                    <div className="text-sm font-bold text-[#F7F9FF]">{user.username}</div>
                    {user.isGuest && (
                      <div className="text-[10px] text-[#A9B6CC]">Sign in to join ranked leaderboard</div>
                    )}
                  </div>
                </div>
                <span className="text-sm font-extrabold text-[#FFD34D]">
                  {rankScope === 'chess'
                    ? user.eloChess
                    : rankScope === 'shashka'
                      ? user.eloShashka
                      : user.overallElo ?? Math.round((user.eloChess + user.eloShashka) / 2)}
                </span>
              </div>
            )}
          </div>
        )}

        {/* ======================== FRIENDS TAB ======================== */}
        {tab === 'friends' && (
          <div className="space-y-5">
            <h1 className="font-display text-2xl font-extrabold text-[#F7F9FF]">Friends</h1>

            {/* Search Players */}
            <div className="gaming-card p-3 flex items-center gap-2.5">
              <Search className="w-4 h-4 text-[#71819B]" />
              <input
                type="text"
                value={friendSearch}
                onChange={(e) => void handleFriendSearch(e.target.value)}
                placeholder="Search registered players by username..."
                className="bg-transparent text-sm text-[#F7F9FF] placeholder-[#71819B] outline-none flex-1"
              />
            </div>

            {searchResults.length > 0 && (
              <div className="gaming-card divide-y divide-[#1C2B43]">
                {searchResults.map((p) => (
                  <div key={p.id} className="px-4 py-3 flex items-center justify-between">
                    <div className="flex items-center gap-3">
                      <PlayerAvatar username={p.username} avatarId={p.avatarId} size="sm" online={p.online} />
                      <div>
                        <div className="text-sm font-bold text-[#F7F9FF]">{p.username}</div>
                        <div className="text-[11px] text-[#A9B6CC]">
                          Chess {p.eloChess} • Checkers {p.eloShashka}
                        </div>
                      </div>
                    </div>
                    <button
                      type="button"
                      onClick={() => void handleSendFriendRequest(p.id)}
                      className="btn-emerald px-3 py-1.5 text-xs inline-flex items-center gap-1"
                    >
                      <UserPlus className="w-3.5 h-3.5" /> Add
                    </button>
                  </div>
                ))}
              </div>
            )}

            {/* Incoming Requests */}
            {friendRequests.length > 0 && (
              <div className="space-y-2">
                <h2 className="text-xs font-bold uppercase tracking-wider text-[#FFD34D]">Friend Requests</h2>
                {friendRequests.map((r) => (
                  <div key={r.id} className="gaming-card px-4 py-3 flex items-center justify-between">
                    <div className="flex items-center gap-3">
                      <PlayerAvatar username={r.username} avatarId={r.avatarId} size="sm" />
                      <span className="text-sm font-bold">{r.username}</span>
                    </div>
                    <div className="flex items-center gap-2">
                      <button
                        type="button"
                        onClick={() => void handleRespondFriend(r.id, true)}
                        className="btn-emerald px-3 py-1.5 text-xs"
                      >
                        Accept
                      </button>
                      <button
                        type="button"
                        onClick={() => void handleRespondFriend(r.id, false)}
                        className="px-3 py-1.5 rounded-xl bg-[#17243A] text-xs text-[#A9B6CC]"
                      >
                        Decline
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}

            {/* Quick Private Invite Card */}
            <div className="gaming-card card-emerald-glow p-4 space-y-3">
              <div className="text-sm font-extrabold text-[#F7F9FF]">Play a Friend via Invite Link</div>
              <div className="grid grid-cols-2 gap-2.5">
                <button
                  type="button"
                  onClick={() => createFriendRoom('chess')}
                  className="btn-gold py-2.5 text-xs"
                >
                  Create Chess Room
                </button>
                <button
                  type="button"
                  onClick={() => createFriendRoom('shashka')}
                  className="btn-emerald py-2.5 text-xs"
                >
                  Create Checkers Room
                </button>
              </div>
              <div className="flex gap-2">
                <input
                  type="text"
                  value={joinCodeInput}
                  onChange={(e) => setJoinCodeInput(e.target.value.toUpperCase())}
                  placeholder="Enter Room Code (e.g. A7K9P2)"
                  className="flex-1 px-3 py-2 rounded-xl bg-[#0B1426] border border-[#263752] text-xs font-mono text-[#F7F9FF] outline-none"
                />
                <button
                  type="button"
                  onClick={joinFriendByCode}
                  className="px-4 py-2 rounded-xl bg-[#17243A] border border-[#F5B923]/50 text-xs font-bold text-[#FFD34D]"
                >
                  Join
                </button>
              </div>
            </div>

            {/* Friend List */}
            <div className="space-y-2">
              <h2 className="text-xs font-bold uppercase tracking-wider text-[#A9B6CC]">
                Your Friends ({friends.length})
              </h2>
              {friends.length === 0 ? (
                <div className="gaming-card p-6 text-center text-xs text-[#71819B]">
                  No friends added yet. Search for a player above or share a private room link.
                </div>
              ) : (
                friends.map((f) => (
                  <div key={f.id} className="gaming-card px-4 py-3 flex items-center justify-between">
                    <div className="flex items-center gap-3">
                      <PlayerAvatar username={f.username} avatarId={f.avatarId} size="md" online={f.online} />
                      <div>
                        <div className="text-sm font-bold text-[#F7F9FF]">{f.username}</div>
                        <div className="text-[11px] text-[#A9B6CC]">
                          {f.online ? 'Online now' : 'Offline'} • ELO {f.eloChess}
                        </div>
                      </div>
                    </div>
                    <div className="flex items-center gap-1.5">
                      <button
                        type="button"
                        onClick={() => {
                          socketRef.current?.emit('friend:challenge', {
                            targetUserId: f.id,
                            gameType: 'chess',
                            timeControlId: setupTimeControl
                          });
                        }}
                        className="btn-gold px-2.5 py-1.5 text-xs inline-flex items-center gap-1"
                      >
                        <Swords className="w-3.5 h-3.5" /> Chess
                      </button>
                      <button
                        type="button"
                        onClick={() => {
                          socketRef.current?.emit('friend:challenge', {
                            targetUserId: f.id,
                            gameType: 'shashka',
                            timeControlId: setupTimeControl
                          });
                        }}
                        className="btn-emerald px-2.5 py-1.5 text-xs inline-flex items-center gap-1"
                      >
                        Checkers
                      </button>
                    </div>
                  </div>
                ))
              )}
            </div>
          </div>
        )}

        {/* ======================== PROFILE TAB ======================== */}
        {tab === 'profile' && (
          <div className="space-y-5">
            <div className="flex items-center justify-between">
              <h1 className="font-display text-2xl font-extrabold text-[#F7F9FF]">Profile</h1>
              <button
                type="button"
                onClick={() => setShowAppSettings(true)}
                className="w-10 h-10 rounded-xl bg-[#111E32] border border-[#263752] flex items-center justify-center text-[#F7F9FF]"
              >
                <Settings className="w-5 h-5" />
              </button>
            </div>

            {/* Profile Hero */}
            <div className="flex items-center gap-4">
              <PlayerAvatar
                username={user?.username ?? 'Player'}
                avatarId={user?.avatarId}
                size="xl"
                ring="gold"
                online
              />
              <div className="min-w-0 flex-1">
                <div className="flex items-center gap-2">
                  <h2 className="text-xl font-extrabold text-[#F7F9FF] truncate">
                    {user?.username ?? 'Guest'}
                  </h2>
                  <Crown className="w-5 h-5 text-[#FFD34D] shrink-0" />
                </div>
                <div className="text-xs text-[#71819B] font-mono">ID: {user?.shortId ?? '#10001'}</div>
                <p className="text-xs text-[#A9B6CC] italic mt-1 truncate">
                  {user?.bio ?? 'Always improving...'}
                </p>
                {user?.isGuest && (
                  <button
                    type="button"
                    onClick={() => setAuthModalOpen(true)}
                    className="mt-2 btn-gold px-3.5 py-1.5 text-xs inline-flex items-center gap-1.5"
                  >
                    <LogIn className="w-3.5 h-3.5" /> Sign In / Save Progress
                  </button>
                )}
              </div>
            </div>

            {/* 4 Statistics Cards */}
            <div className="grid grid-cols-4 gap-2">
              <div className="gaming-card p-3 text-center">
                <Shield className="w-4 h-4 text-[#F7F9FF] mx-auto mb-1" />
                <div className="text-base sm:text-lg font-extrabold text-[#F7F9FF]">
                  {user?.eloChess ?? 1200}
                </div>
                <div className="text-[10px] text-[#A9B6CC]">Chess ELO</div>
              </div>
              <div className="gaming-card p-3 text-center">
                <Sparkles className="w-4 h-4 text-[#19E68C] mx-auto mb-1" />
                <div className="text-base sm:text-lg font-extrabold text-[#F7F9FF]">
                  {user?.eloShashka ?? 1200}
                </div>
                <div className="text-[10px] text-[#A9B6CC]">Checkers</div>
              </div>
              <div className="gaming-card p-3 text-center">
                <Trophy className="w-4 h-4 text-[#FFD34D] mx-auto mb-1" />
                <div className="text-base sm:text-lg font-extrabold text-[#F7F9FF]">
                  {user?.wins ?? 0}
                </div>
                <div className="text-[10px] text-[#A9B6CC]">Total Wins</div>
              </div>
              <div className="gaming-card p-3 text-center">
                <Flame className="w-4 h-4 text-[#FFD34D] mx-auto mb-1" />
                <div className="text-base sm:text-lg font-extrabold text-[#F7F9FF]">{winRate}%</div>
                <div className="text-[10px] text-[#A9B6CC]">Win Rate</div>
              </div>
            </div>

            {/* Profile Sub-tabs: Overview / Achievements / History */}
            <div className="flex border-b border-[#1C2B43]">
              {(['overview', 'achievements', 'history'] as const).map((pt) => (
                <button
                  key={pt}
                  type="button"
                  onClick={() => setProfileTab(pt)}
                  className={`flex-1 pb-2.5 text-sm font-bold capitalize border-b-2 transition ${
                    profileTab === pt
                      ? 'border-[#FFD34D] text-[#FFD34D]'
                      : 'border-transparent text-[#A9B6CC]'
                  }`}
                >
                  {pt}
                </button>
              ))}
            </div>

            {profileTab === 'overview' && (
              <div className="space-y-4">
                <RatingChart history={user?.ratingHistory ?? []} />

                {/* Game Breakdown */}
                <div className="gaming-card p-4 grid grid-cols-3 gap-3 text-center">
                  <div>
                    <div className="text-lg font-extrabold text-[#20D47A]">{user?.wins ?? 0}</div>
                    <div className="text-[11px] text-[#A9B6CC]">Wins</div>
                  </div>
                  <div>
                    <div className="text-lg font-extrabold text-[#FF5268]">{user?.losses ?? 0}</div>
                    <div className="text-[11px] text-[#A9B6CC]">Losses</div>
                  </div>
                  <div>
                    <div className="text-lg font-extrabold text-[#A9B6CC]">{user?.draws ?? 0}</div>
                    <div className="text-[11px] text-[#A9B6CC]">Draws</div>
                  </div>
                </div>

                {/* Top 4 Achievements Preview */}
                <div className="space-y-2.5">
                  <div className="flex items-center justify-between">
                    <span className="text-sm font-extrabold text-[#F7F9FF] inline-flex items-center gap-1.5">
                      <Star className="w-4 h-4 fill-[#F5B923] text-[#F5B923]" /> Achievements
                    </span>
                    <button
                      type="button"
                      onClick={() => setProfileTab('achievements')}
                      className="text-xs font-bold text-[#FFD34D]"
                    >
                      See All →
                    </button>
                  </div>
                  <div className="grid grid-cols-4 gap-2">
                    {(user?.achievements ?? []).slice(0, 4).map((ach) => (
                      <div key={ach.id} className="gaming-card p-2.5 text-center space-y-1.5">
                        <AchievementHexBadge id={ach.id} tier={ach.tier} unlocked={ach.unlocked} />
                        <div className="text-[10px] font-bold text-[#F7F9FF] truncate">{ach.title}</div>
                      </div>
                    ))}
                  </div>
                </div>
              </div>
            )}

            {profileTab === 'achievements' && (
              <div className="grid grid-cols-2 gap-3">
                {(user?.achievements ?? []).map((ach) => (
                  <div key={ach.id} className="gaming-card p-4 text-center space-y-2">
                    <AchievementHexBadge id={ach.id} tier={ach.tier} unlocked={ach.unlocked} />
                    <div className="text-sm font-extrabold text-[#F7F9FF]">{ach.title}</div>
                    <p className="text-[11px] text-[#A9B6CC]">{ach.description}</p>
                    <div className="text-[11px] font-bold text-[#FFD34D]">
                      {ach.progress} / {ach.target} {ach.unlocked ? '• Unlocked' : ''}
                    </div>
                  </div>
                ))}
              </div>
            )}

            {profileTab === 'history' && (
              <div className="space-y-2">
                {recentMatches.length === 0 ? (
                  <div className="gaming-card p-6 text-center text-xs text-[#71819B]">
                    No match history recorded yet.
                  </div>
                ) : (
                  recentMatches.map((m) => {
                    const isWhite = m.whiteId === user?.id;
                    const opp = isWhite ? m.blackName ?? 'Opponent' : m.whiteName ?? 'Opponent';
                    const won =
                      (m.status === 'white_wins' && isWhite) || (m.status === 'black_wins' && !isWhite);
                    return (
                      <div key={m.id} className="gaming-card px-4 py-3 flex items-center justify-between">
                        <div>
                          <div className="text-sm font-bold text-[#F7F9FF]">vs {opp}</div>
                          <div className="text-[11px] text-[#A9B6CC]">
                            {m.gameType === 'chess' ? 'Chess' : 'Checkers'} • {m.createdAt.slice(0, 10)}
                          </div>
                        </div>
                        <span
                          className={`text-xs font-extrabold px-2.5 py-1 rounded-full ${
                            m.status === 'draw'
                              ? 'bg-[#263752] text-[#A9B6CC]'
                              : won
                                ? 'bg-[#20D47A]/15 text-[#20D47A]'
                                : 'bg-[#FF5268]/15 text-[#FF5268]'
                          }`}
                        >
                          {m.status === 'draw' ? 'Draw' : won ? 'Victory' : 'Defeat'}
                        </span>
                      </div>
                    );
                  })
                )}
              </div>
            )}

            <button
              type="button"
              onClick={() => {
                setEditUsername(user?.username ?? '');
                setEditBio(user?.bio ?? 'Always improving...');
                setEditAvatarId(user?.avatarId ?? 'crown');
                setEditStatus(null);
                setEditProfileOpen(true);
              }}
              className="w-full py-3.5 rounded-2xl bg-[#111E32] border border-[#263752] text-sm font-bold text-[#F7F9FF] inline-flex items-center justify-center gap-2 hover:border-[#FFD34D]"
            >
              <Edit3 className="w-4 h-4 text-[#FFD34D]" /> Edit Profile
            </button>
          </div>
        )}
      </div>

      {/* Mobile Bottom 4-Tab Navigation */}
      <nav className="md:hidden fixed bottom-0 inset-x-0 z-40 bg-[#0B1426]/95 backdrop-blur-lg border-t border-[#1C2B43] px-3 py-2">
        <div className="max-w-md mx-auto grid grid-cols-4 gap-1">
          {([
            { id: 'home', label: t(locale, 'navHome'), icon: Home },
            { id: 'rankings', label: t(locale, 'navRanking'), icon: Trophy },
            { id: 'friends', label: t(locale, 'navFriends'), icon: Users },
            { id: 'profile', label: t(locale, 'navProfile'), icon: User }
          ] as const).map((item) => {
            const Icon = item.icon;
            const active = tab === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => setTab(item.id)}
                className={`flex flex-col items-center justify-center py-1.5 rounded-xl transition ${
                  active ? 'text-[#FFD34D]' : 'text-[#71819B]'
                }`}
              >
                <Icon className={`w-5 h-5 ${active ? 'drop-shadow-[0_0_8px_rgba(245,185,35,0.65)]' : ''}`} />
                <span className="text-[11px] font-bold mt-0.5">{item.label}</span>
                {active && <span className="w-5 h-0.5 rounded-full bg-[#FFD34D] mt-0.5" />}
              </button>
            );
          })}
        </div>
      </nav>

      {/* ======================== ONLINE / CHECKERS QUICK PLAY MODAL ======================== */}
      {screen === 'online_setup' && (
        <div className="fixed inset-0 z-50 bg-black/75 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="gaming-card w-full max-w-sm p-5 space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="text-lg font-extrabold text-[#F7F9FF]">
                {setupGame === 'chess' ? 'Play Chess' : 'Play Checkers'}
              </h3>
              <button type="button" onClick={() => setScreen('none')} className="text-[#71819B]">
                <X className="w-5 h-5" />
              </button>
            </div>

            <div className="space-y-2">
              <div className="text-xs font-bold text-[#A9B6CC]">Time Control</div>
              <div className="grid grid-cols-4 gap-1.5">
                {TIME_CONTROLS.map((tc) => (
                  <button
                    key={tc.id}
                    type="button"
                    onClick={() => setSetupTimeControl(tc.id)}
                    className={`py-2 rounded-xl text-xs font-bold border ${
                      setupTimeControl === tc.id
                        ? 'bg-[#F5B923]/20 border-[#F5B923] text-[#FFD34D]'
                        : 'bg-[#0B1426] border-[#263752] text-[#A9B6CC]'
                    }`}
                  >
                    {tc.label}
                  </button>
                ))}
              </div>
            </div>

            <button
              type="button"
              onClick={() => startOnlineQueue(setupGame)}
              className={`w-full py-3.5 text-sm ${setupGame === 'chess' ? 'btn-gold' : 'btn-emerald'}`}
            >
              Find Online Match
            </button>

            <div className="grid grid-cols-2 gap-2">
              <button
                type="button"
                onClick={() => createFriendRoom(setupGame)}
                className="py-2.5 rounded-xl bg-[#17243A] border border-[#263752] text-xs font-bold text-[#F7F9FF]"
              >
                Invite a Friend
              </button>
              <button
                type="button"
                onClick={() => setScreen('bot_setup')}
                className="py-2.5 rounded-xl bg-[#17243A] border border-[#263752] text-xs font-bold text-[#19E68C]"
              >
                Play vs Bot
              </button>
            </div>
          </div>
        </div>
      )}

      {/* ======================== DAILY CHALLENGE PUZZLE MODAL ======================== */}
      {dailyModalOpen && dailyChallenge && (
        <div className="fixed inset-0 z-50 bg-black/80 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="gaming-card card-gold-glow w-full max-w-md p-5 space-y-3">
            <div className="flex items-center justify-between">
              <div>
                <h3 className="text-base font-extrabold text-[#FFD34D]">{dailyChallenge.title}</h3>
                <p className="text-xs text-[#A9B6CC]">{dailyChallenge.subtitle}</p>
              </div>
              <button type="button" onClick={() => setDailyModalOpen(false)} className="text-[#71819B]">
                <X className="w-5 h-5" />
              </button>
            </div>

            <BoardView
              gameType="chess"
              chessFen={dailyFen}
              orientation="w"
              selectedSquare={dailySelected}
              legalTargets={dailySelected ? getLegalChessMoves(dailyFen, dailySelected).map((m) => m.to) : []}
              hintMove={
                dailyShowHint
                  ? { from: dailyChallenge.solutionFrom, to: dailyChallenge.solutionTo }
                  : null
              }
              onSquareClick={(sq) => void handleDailySquareClick(sq)}
            />

            {dailyFeedback && (
              <div className="px-3 py-2 rounded-xl bg-[#0B1426] border border-[#F5B923]/40 text-xs font-bold text-[#FFD34D] text-center">
                {dailyFeedback}
              </div>
            )}

            <div className="flex items-center justify-between gap-2">
              <button
                type="button"
                onClick={() => setDailyShowHint(true)}
                className="px-3.5 py-2 rounded-xl bg-[#17243A] border border-[#263752] text-xs font-bold text-[#FFD34D] inline-flex items-center gap-1.5"
              >
                <Lightbulb className="w-3.5 h-3.5" /> Show Hint
              </button>
              <button
                type="button"
                onClick={() => {
                  setDailyFen(dailyChallenge.fen);
                  setDailySelected(null);
                  setDailyFeedback(null);
                }}
                className="px-3.5 py-2 rounded-xl bg-[#17243A] text-xs font-bold text-[#A9B6CC]"
              >
                Reset
              </button>
            </div>
          </div>
        </div>
      )}

      {/* ======================== ONLINE PLAYERS DRAWER ======================== */}
      {showOnlineDrawer && (
        <div className="fixed inset-0 z-50 bg-black/75 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="gaming-card w-full max-w-sm p-5 space-y-3 max-h-[80vh] flex flex-col">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-extrabold text-[#F7F9FF]">
                Online Players ({onlineCount})
              </h3>
              <button type="button" onClick={() => setShowOnlineDrawer(false)} className="text-[#71819B]">
                <X className="w-5 h-5" />
              </button>
            </div>
            <div className="overflow-y-auto space-y-2">
              {onlinePlayers.length === 0 ? (
                <p className="text-xs text-[#71819B] text-center py-6">No other players connected right now.</p>
              ) : (
                onlinePlayers.map((p) => (
                  <div key={p.id} className="px-3 py-2.5 rounded-xl bg-[#0B1426] flex items-center justify-between">
                    <div className="flex items-center gap-2.5">
                      <PlayerAvatar username={p.username} avatarId={p.avatarId} size="sm" online />
                      <span className="text-xs font-bold text-[#F7F9FF]">{p.username}</span>
                    </div>
                    <span className="text-xs font-bold text-[#FFD34D]">{p.eloChess} ELO</span>
                  </div>
                ))
              )}
            </div>
          </div>
        </div>
      )}

      {/* ======================== EDIT PROFILE MODAL ======================== */}
      {editProfileOpen && (
        <div className="fixed inset-0 z-50 bg-black/75 backdrop-blur-sm flex items-center justify-center p-4">
          <form onSubmit={(e) => void handleSaveProfile(e)} className="gaming-card w-full max-w-sm p-5 space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-extrabold text-[#F7F9FF]">Edit Profile</h3>
              <button type="button" onClick={() => setEditProfileOpen(false)} className="text-[#71819B]">
                <X className="w-5 h-5" />
              </button>
            </div>

            <div className="space-y-1.5">
              <label className="text-xs font-bold text-[#A9B6CC]">Avatar</label>
              <div className="grid grid-cols-6 gap-2">
                {AVATAR_PRESETS.map((av) => (
                  <button
                    key={av.id}
                    type="button"
                    onClick={() => setEditAvatarId(av.id)}
                    className={`w-10 h-10 rounded-full bg-gradient-to-br ${av.bg} flex items-center justify-center text-white font-bold ${
                      editAvatarId === av.id ? 'ring-2 ring-[#FFD34D] scale-105' : 'opacity-70'
                    }`}
                  >
                    {av.symbol}
                  </button>
                ))}
              </div>
            </div>

            <div className="space-y-1">
              <label className="text-xs font-bold text-[#A9B6CC]">Username</label>
              <input
                type="text"
                value={editUsername}
                onChange={(e) => setEditUsername(e.target.value)}
                className="w-full px-3 py-2.5 rounded-xl bg-[#0B1426] border border-[#263752] text-sm text-[#F7F9FF] outline-none"
              />
            </div>

            <div className="space-y-1">
              <label className="text-xs font-bold text-[#A9B6CC]">Bio</label>
              <input
                type="text"
                value={editBio}
                onChange={(e) => setEditBio(e.target.value)}
                maxLength={80}
                className="w-full px-3 py-2.5 rounded-xl bg-[#0B1426] border border-[#263752] text-sm text-[#F7F9FF] outline-none"
              />
            </div>

            {editStatus && <p className="text-xs text-[#FF5268] font-semibold">{editStatus}</p>}

            <button type="submit" className="btn-gold w-full py-3 text-sm">
              Save Changes
            </button>
          </form>
        </div>
      )}

      {/* ======================== AUTH MODAL ======================== */}
      {authModalOpen && (
        <div className="fixed inset-0 z-50 bg-black/75 backdrop-blur-sm flex items-center justify-center p-4">
          <form onSubmit={(e) => void handleAuthSubmit(e)} className="gaming-card w-full max-w-sm p-5 space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-extrabold text-[#F7F9FF]">
                {authTab === 'login' ? 'Sign In' : 'Create Account'}
              </h3>
              <button type="button" onClick={() => setAuthModalOpen(false)} className="text-[#71819B]">
                <X className="w-5 h-5" />
              </button>
            </div>

            <div className="grid grid-cols-2 gap-1.5 bg-[#0B1426] p-1 rounded-xl">
              <button
                type="button"
                onClick={() => setAuthTab('register')}
                className={`py-2 rounded-lg text-xs font-bold ${
                  authTab === 'register' ? 'bg-[#F5B923] text-[#080F1E]' : 'text-[#A9B6CC]'
                }`}
              >
                Register
              </button>
              <button
                type="button"
                onClick={() => setAuthTab('login')}
                className={`py-2 rounded-lg text-xs font-bold ${
                  authTab === 'login' ? 'bg-[#F5B923] text-[#080F1E]' : 'text-[#A9B6CC]'
                }`}
              >
                Sign In
              </button>
            </div>

            {authTab === 'register' && (
              <input
                type="text"
                required
                placeholder="Username"
                value={authUsername}
                onChange={(e) => setAuthUsername(e.target.value)}
                className="w-full px-3 py-2.5 rounded-xl bg-[#0B1426] border border-[#263752] text-sm text-[#F7F9FF] outline-none"
              />
            )}
            <input
              type={authTab === 'login' ? 'text' : 'email'}
              required
              placeholder={authTab === 'login' ? 'Email or Username' : 'Email'}
              value={authEmail}
              onChange={(e) => setAuthEmail(e.target.value)}
              className="w-full px-3 py-2.5 rounded-xl bg-[#0B1426] border border-[#263752] text-sm text-[#F7F9FF] outline-none"
            />
            <input
              type="password"
              required
              placeholder="Password (min 6 chars)"
              value={authPassword}
              onChange={(e) => setAuthPassword(e.target.value)}
              className="w-full px-3 py-2.5 rounded-xl bg-[#0B1426] border border-[#263752] text-sm text-[#F7F9FF] outline-none"
            />

            {authError && <p className="text-xs text-[#FF5268] font-semibold">{authError}</p>}

            <button type="submit" className="btn-gold w-full py-3 text-sm">
              {authTab === 'login' ? 'Sign In' : 'Create Account'}
            </button>
          </form>
        </div>
      )}

      {/* ======================== APP SETTINGS MODAL ======================== */}
      {showAppSettings && (
        <div className="fixed inset-0 z-50 bg-black/75 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="gaming-card w-full max-w-sm p-5 space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-extrabold text-[#F7F9FF]">{t(locale, 'btnSettings')}</h3>
              <button type="button" aria-label="Close settings" onClick={() => setShowAppSettings(false)} className="text-[#71819B] hover:text-white">
                <X className="w-5 h-5" />
              </button>
            </div>

            <div className="flex items-center justify-between py-2 border-b border-[#1C2B43]">
              <span className="text-sm font-semibold">Sound Effects</span>
              <button
                type="button"
                onClick={() => {
                  const next = !soundEnabled;
                  setSoundEnabled(next);
                  localStorage.setItem('cso_sound', String(next));
                }}
                className={`px-3 py-1 rounded-full text-xs font-bold ${
                  soundEnabled ? 'bg-[#00C878] text-[#051610]' : 'bg-[#17243A] text-[#A9B6CC]'
                }`}
              >
                {soundEnabled ? 'ON' : 'OFF'}
              </button>
            </div>

            <div className="flex items-center justify-between py-2 border-b border-[#1C2B43]">
              <div>
                <div className="text-sm font-semibold">Break / Prayer Reminder</div>
                <div className="text-[11px] text-[#71819B]">Optional 30-min gentle nudge</div>
              </div>
              <button
                type="button"
                onClick={() => {
                  const next = !breakReminder;
                  setBreakReminder(next);
                  localStorage.setItem('cso_break_reminder', String(next));
                }}
                className={`px-3 py-1 rounded-full text-xs font-bold ${
                  breakReminder ? 'bg-[#00C878] text-[#051610]' : 'bg-[#17243A] text-[#A9B6CC]'
                }`}
              >
                {breakReminder ? 'ON' : 'OFF'}
              </button>
            </div>

            <div className="space-y-2">
              <div className="text-xs font-bold text-[#A9B6CC]">Language</div>
              <div className="grid grid-cols-2 gap-2">
                {SUPPORTED_LOCALES.map((loc) => (
                  <button
                    key={loc.code}
                    type="button"
                    onClick={() => {
                      setLocale(loc.code);
                      localStorage.setItem('cso_locale', loc.code);
                    }}
                    className={`py-2 px-3 rounded-xl text-xs font-bold border flex items-center justify-between ${
                      locale === loc.code
                        ? 'bg-[#F5B923]/20 border-[#F5B923] text-[#FFD34D]'
                        : 'bg-[#0B1426] border-[#263752] text-[#A9B6CC]'
                    }`}
                  >
                    <span>{loc.nativeName}</span>
                    {locale === loc.code && <Check className="w-3.5 h-3.5" />}
                  </button>
                ))}
              </div>
            </div>
          </div>
        </div>
      )}
      {/* ======================== INCOMING FRIEND CHALLENGE MODAL ======================== */}
      {incomingChallenge && (
        <div className="fixed inset-0 z-50 bg-black/75 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="gaming-card card-gold-glow w-full max-w-xs p-5 space-y-4 text-center">
            <h3 className="text-base font-extrabold text-[#FFD34D]">
              {incomingChallenge.fromUsername} challenges you!
            </h3>
            <p className="text-xs text-[#A9B6CC]">
              {incomingChallenge.gameType === 'chess' ? 'Chess' : 'Checkers'} • {incomingChallenge.timeControlId} • Room {incomingChallenge.code}
            </p>
            <div className="grid grid-cols-2 gap-2.5">
              <button
                type="button"
                onClick={() => setIncomingChallenge(null)}
                className="py-2.5 rounded-xl bg-[#17243A] border border-[#263752] text-xs font-bold text-[#A9B6CC]"
              >
                Decline
              </button>
              <button
                type="button"
                onClick={() => {
                  socketRef.current?.emit('room:join', { code: incomingChallenge.code });
                  setIncomingChallenge(null);
                }}
                className={incomingChallenge.gameType === 'chess' ? 'btn-gold py-2.5 text-xs' : 'btn-emerald py-2.5 text-xs'}
              >
                Accept &amp; Play
              </button>
            </div>
          </div>
        </div>
      )}

      {/* ======================== BREAK / PRAYER REMINDER MODAL ======================== */}
      {showBreakModal && (
        <div className="fixed inset-0 z-50 bg-black/75 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="gaming-card card-emerald-glow w-full max-w-xs p-5 space-y-3 text-center">
            <h3 className="text-base font-extrabold text-[#19E68C]">
              {t(locale, 'breakDialogTitle')}
            </h3>
            <p className="text-xs text-[#A9B6CC]">{t(locale, 'breakDialogBody')}</p>
            <button
              type="button"
              onClick={() => setShowBreakModal(false)}
              className="btn-emerald w-full py-2.5 text-xs"
            >
              OK
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
