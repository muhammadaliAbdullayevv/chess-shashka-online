import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { Pool } from 'pg';
import { GameEndReason, GameStatus, GameType } from '@cso/game-core';

export interface RatingPoint {
  date: string;
  chess: number;
  shashka: number;
}

export interface UserRecord {
  id: string;
  username: string;
  email: string | null;
  passwordHash: string | null;
  isGuest: boolean;
  eloChess: number;
  eloShashka: number;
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
  ratingHistory?: RatingPoint[];
  friends?: string[];
  incomingFriendRequests?: string[];
  dailyChallengeCompletedDate?: string | null;
  dailyChallengesSolved?: number;
  tournamentsJoined?: string[];
  createdAt: string;
}

export interface AchievementItem {
  id: string;
  title: string;
  description: string;
  unlocked: boolean;
  progress: number;
  target: number;
  tier: 'gold' | 'silver' | 'emerald' | 'purple';
}

export interface PublicUser {
  id: string;
  shortId: string;
  username: string;
  email: string | null;
  isGuest: boolean;
  eloChess: number;
  eloShashka: number;
  overallElo: number;
  gamesPlayed: number;
  wins: number;
  losses: number;
  draws: number;
  chessGames: number;
  shashkaGames: number;
  winStreak: number;
  bestStreak: number;
  lastEloDeltaChess: number;
  lastEloDeltaShashka: number;
  bio: string;
  avatarId: string;
  dailyChallengeCompletedDate: string | null;
  dailyChallengesSolved: number;
  ratingHistory: RatingPoint[];
  achievements: AchievementItem[];
}

export interface MatchRecord {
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

export interface TournamentRecord {
  id: string;
  title: string;
  gameType: GameType;
  timeControlId: string;
  startsAt: string;
  minElo: number;
  maxPlayers: number;
  participants: string[];
  status: 'upcoming' | 'live' | 'completed';
}

export type LeaderboardScope = GameType | 'overall';

export function computeAchievements(u: UserRecord): AchievementItem[] {
  const wins = u.wins ?? 0;
  const games = u.gamesPlayed ?? 0;
  const bestStreak = u.bestStreak ?? u.winStreak ?? 0;
  const dailySolved = u.dailyChallengesSolved ?? 0;
  const tournaments = u.tournamentsJoined?.length ?? 0;

  return [
    {
      id: 'champion',
      title: 'Champion',
      description: 'Win 10 competitive or online games',
      unlocked: wins >= 10,
      progress: Math.min(wins, 10),
      target: 10,
      tier: 'gold'
    },
    {
      id: 'rising_star',
      title: 'Rising Star',
      description: 'Play your first 5 matches',
      unlocked: games >= 5,
      progress: Math.min(games, 5),
      target: 5,
      tier: 'silver'
    },
    {
      id: 'strategist',
      title: 'Strategist',
      description: 'Solve 3 Daily Challenges',
      unlocked: dailySolved >= 3,
      progress: Math.min(dailySolved, 3),
      target: 3,
      tier: 'emerald'
    },
    {
      id: 'winning_streak',
      title: 'Winning Streak',
      description: 'Achieve a 3-game win streak',
      unlocked: bestStreak >= 3,
      progress: Math.min(bestStreak, 3),
      target: 3,
      tier: 'purple'
    },
    {
      id: 'chess_master',
      title: 'Chess Master',
      description: 'Reach 1500 Chess ELO',
      unlocked: u.eloChess >= 1500,
      progress: Math.min(u.eloChess, 1500),
      target: 1500,
      tier: 'gold'
    },
    {
      id: 'checkers_master',
      title: 'Checkers Master',
      description: 'Reach 1500 Shashka ELO',
      unlocked: u.eloShashka >= 1500,
      progress: Math.min(u.eloShashka, 1500),
      target: 1500,
      tier: 'emerald'
    },
    {
      id: 'lucky_player',
      title: 'First Victory',
      description: 'Win your first online match',
      unlocked: wins >= 1,
      progress: Math.min(wins, 1),
      target: 1,
      tier: 'purple'
    },
    {
      id: 'tournament_contender',
      title: 'Tournament Contender',
      description: 'Register for a club tournament',
      unlocked: tournaments >= 1,
      progress: Math.min(tournaments, 1),
      target: 1,
      tier: 'gold'
    }
  ];
}

function numericShortId(id: string): string {
  let hash = 0;
  for (let i = 0; i < id.length; i++) {
    hash = (hash * 31 + id.charCodeAt(i)) >>> 0;
  }
  return `#${10000 + (hash % 89999)}`;
}

export function toPublicUser(u: UserRecord): PublicUser {
  const wins = u.wins ?? 0;
  const gamesPlayed = u.gamesPlayed ?? 0;
  const draws = u.draws ?? 0;
  const losses = u.losses ?? Math.max(0, gamesPlayed - wins - draws);
  const overallElo = Math.round((u.eloChess + u.eloShashka) / 2);
  const today = new Date().toISOString().slice(0, 10);
  const history =
    u.ratingHistory && u.ratingHistory.length > 0
      ? u.ratingHistory
      : [{ date: u.createdAt?.slice(0, 10) || today, chess: u.eloChess, shashka: u.eloShashka }];

  return {
    id: u.id,
    shortId: numericShortId(u.id),
    username: u.username,
    email: u.email,
    isGuest: u.isGuest,
    eloChess: u.eloChess,
    eloShashka: u.eloShashka,
    overallElo,
    gamesPlayed,
    wins,
    losses,
    draws,
    chessGames: u.chessGames ?? 0,
    shashkaGames: u.shashkaGames ?? 0,
    winStreak: u.winStreak ?? 0,
    bestStreak: u.bestStreak ?? u.winStreak ?? 0,
    lastEloDeltaChess: u.lastEloDeltaChess ?? 0,
    lastEloDeltaShashka: u.lastEloDeltaShashka ?? 0,
    bio: u.bio ?? 'Always improving...',
    avatarId: u.avatarId ?? 'crown',
    dailyChallengeCompletedDate: u.dailyChallengeCompletedDate ?? null,
    dailyChallengesSolved: u.dailyChallengesSolved ?? 0,
    ratingHistory: history,
    achievements: computeAchievements(u)
  };
}

export function computeEloDelta(ratingA: number, ratingB: number, scoreA: number, k = 32): number {
  const expectedA = 1 / (1 + Math.pow(10, (ratingB - ratingA) / 400));
  return Math.round(k * (scoreA - expectedA));
}

function defaultTournaments(): TournamentRecord[] {
  const now = Date.now();
  const h = 3_600_000;
  return [
    {
      id: 'tourn-uz-shashka-open',
      title: 'Uzbekistan Shashka Rapid Open',
      gameType: 'shashka',
      timeControlId: '5+0',
      startsAt: new Date(now + 4 * h).toISOString(),
      minElo: 1000,
      maxPlayers: 64,
      participants: [],
      status: 'upcoming'
    },
    {
      id: 'tourn-blitz-chess-cup',
      title: 'Grandmaster Blitz Chess Cup',
      gameType: 'chess',
      timeControlId: '3+2',
      startsAt: new Date(now + 8 * h).toISOString(),
      minElo: 1000,
      maxPlayers: 64,
      participants: [],
      status: 'upcoming'
    },
    {
      id: 'tourn-weekend-classic',
      title: 'Weekend Classical Arena',
      gameType: 'chess',
      timeControlId: '10+0',
      startsAt: new Date(now + 24 * h).toISOString(),
      minElo: 1200,
      maxPlayers: 128,
      participants: [],
      status: 'upcoming'
    }
  ];
}

export interface DataStore {
  init(): Promise<void>;
  getUserById(id: string): Promise<UserRecord | null>;
  getUserByEmail(email: string): Promise<UserRecord | null>;
  getUserByUsername(username: string): Promise<UserRecord | null>;
  createUser(user: UserRecord): Promise<UserRecord>;
  updateUser(user: UserRecord): Promise<UserRecord>;
  recordMatch(match: MatchRecord): Promise<void>;
  getUserMatches(userId: string, limit?: number): Promise<MatchRecord[]>;
  getLeaderboard(scope: LeaderboardScope, limit?: number): Promise<PublicUser[]>;
  getUserRank(userId: string, scope: LeaderboardScope): Promise<{ rank: number; total: number } | null>;
  searchUsers(query: string, limit?: number): Promise<PublicUser[]>;
  getTournaments(): Promise<TournamentRecord[]>;
  joinTournament(tournamentId: string, userId: string): Promise<TournamentRecord | null>;
}

function scoreForScope(u: UserRecord, scope: LeaderboardScope): number {
  if (scope === 'chess') return u.eloChess;
  if (scope === 'shashka') return u.eloShashka;
  return Math.round((u.eloChess + u.eloShashka) / 2);
}

class JsonFileStore implements DataStore {
  private filePath: string;
  private users = new Map<string, UserRecord>();
  private matches: MatchRecord[] = [];
  private tournaments: TournamentRecord[] = defaultTournaments();

  constructor(filePath: string) {
    this.filePath = filePath;
  }

  async init(): Promise<void> {
    fs.mkdirSync(path.dirname(this.filePath), { recursive: true });
    if (fs.existsSync(this.filePath)) {
      try {
        const raw = JSON.parse(fs.readFileSync(this.filePath, 'utf8')) as {
          users?: UserRecord[];
          matches?: MatchRecord[];
          tournaments?: TournamentRecord[];
        };
        for (const u of raw.users ?? []) this.users.set(u.id, u);
        this.matches = raw.matches ?? [];
        if (raw.tournaments && raw.tournaments.length > 0) {
          this.tournaments = raw.tournaments;
        }
      } catch {
        // Ignore corrupted dev file and start clean
      }
    }
  }

  private flush() {
    fs.writeFileSync(
      this.filePath,
      JSON.stringify(
        {
          users: Array.from(this.users.values()),
          matches: this.matches.slice(-1000),
          tournaments: this.tournaments
        },
        null,
        2
      )
    );
  }

  async getUserById(id: string) {
    return this.users.get(id) ?? null;
  }

  async getUserByEmail(email: string) {
    const lower = email.toLowerCase();
    for (const u of this.users.values()) {
      if (u.email?.toLowerCase() === lower) return u;
    }
    return null;
  }

  async getUserByUsername(username: string) {
    const lower = username.toLowerCase();
    for (const u of this.users.values()) {
      if (u.username.toLowerCase() === lower) return u;
    }
    return null;
  }

  async createUser(user: UserRecord) {
    this.users.set(user.id, user);
    this.flush();
    return user;
  }

  async updateUser(user: UserRecord) {
    this.users.set(user.id, user);
    this.flush();
    return user;
  }

  async recordMatch(match: MatchRecord) {
    this.matches.push(match);
    this.flush();
  }

  async getUserMatches(userId: string, limit = 20) {
    return this.matches
      .filter((m) => m.whiteId === userId || m.blackId === userId)
      .slice(-limit)
      .reverse();
  }

  async getLeaderboard(scope: LeaderboardScope, limit = 25) {
    return Array.from(this.users.values())
      .filter((u) => !u.isGuest)
      .sort((a, b) => scoreForScope(b, scope) - scoreForScope(a, scope))
      .slice(0, limit)
      .map(toPublicUser);
  }

  async getUserRank(userId: string, scope: LeaderboardScope) {
    const ranked = Array.from(this.users.values())
      .filter((u) => !u.isGuest)
      .sort((a, b) => scoreForScope(b, scope) - scoreForScope(a, scope));
    const idx = ranked.findIndex((u) => u.id === userId);
    if (idx === -1) return null;
    return { rank: idx + 1, total: ranked.length };
  }

  async searchUsers(query: string, limit = 15) {
    const q = query.trim().toLowerCase();
    if (!q) return [];
    return Array.from(this.users.values())
      .filter((u) => !u.isGuest && u.username.toLowerCase().includes(q))
      .slice(0, limit)
      .map(toPublicUser);
  }

  async getTournaments() {
    return this.tournaments;
  }

  async joinTournament(tournamentId: string, userId: string) {
    const t = this.tournaments.find((x) => x.id === tournamentId);
    if (!t) return null;
    if (!t.participants.includes(userId) && t.participants.length < t.maxPlayers) {
      t.participants.push(userId);
      const u = this.users.get(userId);
      if (u) {
        u.tournamentsJoined = Array.from(new Set([...(u.tournamentsJoined ?? []), tournamentId]));
      }
      this.flush();
    }
    return t;
  }
}

class PostgresStore implements DataStore {
  private pool: Pool;
  private tournaments: TournamentRecord[] = defaultTournaments();

  constructor(databaseUrl: string) {
    this.pool = new Pool({ connectionString: databaseUrl });
  }

  async init(): Promise<void> {
    await this.pool.query(`
      CREATE TABLE IF NOT EXISTS users (
        id TEXT PRIMARY KEY,
        username TEXT UNIQUE NOT NULL,
        email TEXT UNIQUE,
        password_hash TEXT,
        is_guest BOOLEAN NOT NULL DEFAULT true,
        elo_chess INTEGER NOT NULL DEFAULT 1200,
        elo_shashka INTEGER NOT NULL DEFAULT 1200,
        games_played INTEGER NOT NULL DEFAULT 0,
        wins INTEGER NOT NULL DEFAULT 0,
        created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
      );
      CREATE TABLE IF NOT EXISTS matches (
        id TEXT PRIMARY KEY,
        game_type TEXT NOT NULL,
        ranked BOOLEAN NOT NULL,
        white_id TEXT NOT NULL,
        black_id TEXT NOT NULL,
        status TEXT NOT NULL,
        end_reason TEXT,
        created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
      );
    `);
  }

  private mapRow(r: Record<string, unknown>): UserRecord {
    return {
      id: String(r.id),
      username: String(r.username),
      email: r.email ? String(r.email) : null,
      passwordHash: r.password_hash ? String(r.password_hash) : null,
      isGuest: Boolean(r.is_guest),
      eloChess: Number(r.elo_chess),
      eloShashka: Number(r.elo_shashka),
      gamesPlayed: Number(r.games_played),
      wins: Number(r.wins),
      createdAt: new Date(String(r.created_at)).toISOString()
    };
  }

  async getUserById(id: string) {
    const res = await this.pool.query('SELECT * FROM users WHERE id = $1', [id]);
    return res.rows[0] ? this.mapRow(res.rows[0]) : null;
  }

  async getUserByEmail(email: string) {
    const res = await this.pool.query('SELECT * FROM users WHERE LOWER(email) = LOWER($1)', [email]);
    return res.rows[0] ? this.mapRow(res.rows[0]) : null;
  }

  async getUserByUsername(username: string) {
    const res = await this.pool.query('SELECT * FROM users WHERE LOWER(username) = LOWER($1)', [username]);
    return res.rows[0] ? this.mapRow(res.rows[0]) : null;
  }

  async createUser(user: UserRecord) {
    await this.pool.query(
      `INSERT INTO users (id, username, email, password_hash, is_guest, elo_chess, elo_shashka, games_played, wins, created_at)
       VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10)`,
      [
        user.id,
        user.username,
        user.email,
        user.passwordHash,
        user.isGuest,
        user.eloChess,
        user.eloShashka,
        user.gamesPlayed,
        user.wins,
        user.createdAt
      ]
    );
    return user;
  }

  async updateUser(user: UserRecord) {
    await this.pool.query(
      `UPDATE users SET username=$2, email=$3, password_hash=$4, is_guest=$5, elo_chess=$6, elo_shashka=$7, games_played=$8, wins=$9 WHERE id=$1`,
      [
        user.id,
        user.username,
        user.email,
        user.passwordHash,
        user.isGuest,
        user.eloChess,
        user.eloShashka,
        user.gamesPlayed,
        user.wins
      ]
    );
    return user;
  }

  async recordMatch(match: MatchRecord) {
    await this.pool.query(
      `INSERT INTO matches (id, game_type, ranked, white_id, black_id, status, end_reason, created_at)
       VALUES ($1,$2,$3,$4,$5,$6,$7,$8)`,
      [
        match.id,
        match.gameType,
        match.ranked,
        match.whiteId,
        match.blackId,
        match.status,
        match.endReason ?? null,
        match.createdAt
      ]
    );
  }

  async getUserMatches(userId: string, limit = 20) {
    const res = await this.pool.query(
      `SELECT * FROM matches WHERE white_id = $1 OR black_id = $1 ORDER BY created_at DESC LIMIT $2`,
      [userId, limit]
    );
    return res.rows.map((r) => ({
      id: String(r.id),
      gameType: String(r.game_type) as GameType,
      ranked: Boolean(r.ranked),
      whiteId: String(r.white_id),
      blackId: String(r.black_id),
      status: String(r.status) as GameStatus,
      endReason: r.end_reason ? (String(r.end_reason) as GameEndReason) : undefined,
      createdAt: new Date(String(r.created_at)).toISOString()
    }));
  }

  async getLeaderboard(scope: LeaderboardScope, limit = 25) {
    const order =
      scope === 'chess'
        ? 'elo_chess DESC'
        : scope === 'shashka'
          ? 'elo_shashka DESC'
          : '(elo_chess + elo_shashka) DESC';
    const res = await this.pool.query(
      `SELECT * FROM users WHERE is_guest = false ORDER BY ${order} LIMIT $1`,
      [limit]
    );
    return res.rows.map((r) => toPublicUser(this.mapRow(r)));
  }

  async getUserRank(userId: string, scope: LeaderboardScope) {
    const list = await this.getLeaderboard(scope, 500);
    const idx = list.findIndex((u) => u.id === userId);
    if (idx === -1) return null;
    return { rank: idx + 1, total: list.length };
  }

  async searchUsers(query: string, limit = 15) {
    const res = await this.pool.query(
      `SELECT * FROM users WHERE is_guest = false AND LOWER(username) LIKE LOWER($1) LIMIT $2`,
      [`%${query.trim()}%`, limit]
    );
    return res.rows.map((r) => toPublicUser(this.mapRow(r)));
  }

  async getTournaments() {
    return this.tournaments;
  }

  async joinTournament(tournamentId: string, userId: string) {
    const t = this.tournaments.find((x) => x.id === tournamentId);
    if (!t) return null;
    if (!t.participants.includes(userId) && t.participants.length < t.maxPlayers) {
      t.participants.push(userId);
    }
    return t;
  }
}

export function createStore(): DataStore {
  if (process.env.DATABASE_URL) {
    return new PostgresStore(process.env.DATABASE_URL);
  }
  return new JsonFileStore(path.resolve(process.cwd(), 'data/store.json'));
}

export function newId(): string {
  return crypto.randomUUID();
}
