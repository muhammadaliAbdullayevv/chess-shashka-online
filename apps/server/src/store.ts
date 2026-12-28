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

export interface SelfUser extends PublicUser {
  email: string | null;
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

export function toSelfUser(u: UserRecord): SelfUser {
  return {
    ...toPublicUser(u),
    email: u.email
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

  async getLeaderboard(scope: LeaderboardScope, limit = 50) {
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

  async searchUsers(query: string, limit = 20) {
    const q = query.trim().toLowerCase().replace(/^#/, '');
    if (!q) return [];
    return Array.from(this.users.values())
      .filter(
        (u) =>
          u.username.toLowerCase().includes(q) ||
          numericShortId(u.id).slice(1).includes(q)
      )
      .sort((a, b) => Number(a.isGuest) - Number(b.isGuest))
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
        losses INTEGER NOT NULL DEFAULT 0,
        draws INTEGER NOT NULL DEFAULT 0,
        chess_games INTEGER NOT NULL DEFAULT 0,
        shashka_games INTEGER NOT NULL DEFAULT 0,
        win_streak INTEGER NOT NULL DEFAULT 0,
        best_streak INTEGER NOT NULL DEFAULT 0,
        last_elo_delta_chess INTEGER NOT NULL DEFAULT 0,
        last_elo_delta_shashka INTEGER NOT NULL DEFAULT 0,
        bio TEXT NOT NULL DEFAULT 'Always improving...',
        avatar_id TEXT NOT NULL DEFAULT 'crown',
        rating_history JSONB NOT NULL DEFAULT '[]'::jsonb,
        friends JSONB NOT NULL DEFAULT '[]'::jsonb,
        incoming_friend_requests JSONB NOT NULL DEFAULT '[]'::jsonb,
        daily_challenge_completed_date TEXT,
        daily_challenges_solved INTEGER NOT NULL DEFAULT 0,
        tournaments_joined JSONB NOT NULL DEFAULT '[]'::jsonb,
        created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
      );
      ALTER TABLE users ADD COLUMN IF NOT EXISTS losses INTEGER NOT NULL DEFAULT 0;
      ALTER TABLE users ADD COLUMN IF NOT EXISTS draws INTEGER NOT NULL DEFAULT 0;
      ALTER TABLE users ADD COLUMN IF NOT EXISTS chess_games INTEGER NOT NULL DEFAULT 0;
      ALTER TABLE users ADD COLUMN IF NOT EXISTS shashka_games INTEGER NOT NULL DEFAULT 0;
      ALTER TABLE users ADD COLUMN IF NOT EXISTS win_streak INTEGER NOT NULL DEFAULT 0;
      ALTER TABLE users ADD COLUMN IF NOT EXISTS best_streak INTEGER NOT NULL DEFAULT 0;
      ALTER TABLE users ADD COLUMN IF NOT EXISTS last_elo_delta_chess INTEGER NOT NULL DEFAULT 0;
      ALTER TABLE users ADD COLUMN IF NOT EXISTS last_elo_delta_shashka INTEGER NOT NULL DEFAULT 0;
      ALTER TABLE users ADD COLUMN IF NOT EXISTS bio TEXT NOT NULL DEFAULT 'Always improving...';
      ALTER TABLE users ADD COLUMN IF NOT EXISTS avatar_id TEXT NOT NULL DEFAULT 'crown';
      ALTER TABLE users ADD COLUMN IF NOT EXISTS rating_history JSONB NOT NULL DEFAULT '[]'::jsonb;
      ALTER TABLE users ADD COLUMN IF NOT EXISTS friends JSONB NOT NULL DEFAULT '[]'::jsonb;
      ALTER TABLE users ADD COLUMN IF NOT EXISTS incoming_friend_requests JSONB NOT NULL DEFAULT '[]'::jsonb;
      ALTER TABLE users ADD COLUMN IF NOT EXISTS daily_challenge_completed_date TEXT;
      ALTER TABLE users ADD COLUMN IF NOT EXISTS daily_challenges_solved INTEGER NOT NULL DEFAULT 0;
      ALTER TABLE users ADD COLUMN IF NOT EXISTS tournaments_joined JSONB NOT NULL DEFAULT '[]'::jsonb;

      CREATE TABLE IF NOT EXISTS matches (
        id TEXT PRIMARY KEY,
        game_type TEXT NOT NULL,
        ranked BOOLEAN NOT NULL,
        white_id TEXT NOT NULL,
        black_id TEXT NOT NULL,
        white_name TEXT,
        black_name TEXT,
        elo_delta_white INTEGER,
        elo_delta_black INTEGER,
        status TEXT NOT NULL,
        end_reason TEXT,
        created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
      );
      ALTER TABLE matches ADD COLUMN IF NOT EXISTS white_name TEXT;
      ALTER TABLE matches ADD COLUMN IF NOT EXISTS black_name TEXT;
      ALTER TABLE matches ADD COLUMN IF NOT EXISTS elo_delta_white INTEGER;
      ALTER TABLE matches ADD COLUMN IF NOT EXISTS elo_delta_black INTEGER;

      CREATE TABLE IF NOT EXISTS tournaments (
        id TEXT PRIMARY KEY,
        title TEXT NOT NULL,
        game_type TEXT NOT NULL,
        time_control_id TEXT NOT NULL,
        starts_at TIMESTAMPTZ NOT NULL,
        min_elo INTEGER NOT NULL DEFAULT 1000,
        max_players INTEGER NOT NULL DEFAULT 64,
        participants JSONB NOT NULL DEFAULT '[]'::jsonb,
        status TEXT NOT NULL DEFAULT 'upcoming'
      );
    `);

    const tRes = await this.pool.query('SELECT COUNT(*)::int AS cnt FROM tournaments');
    if (Number(tRes.rows[0]?.cnt ?? 0) === 0) {
      for (const t of this.tournaments) {
        await this.pool.query(
          `INSERT INTO tournaments (id, title, game_type, time_control_id, starts_at, min_elo, max_players, participants, status)
           VALUES ($1,$2,$3,$4,$5,$6,$7,$8::jsonb,$9) ON CONFLICT (id) DO NOTHING`,
          [t.id, t.title, t.gameType, t.timeControlId, t.startsAt, t.minElo, t.maxPlayers, JSON.stringify(t.participants), t.status]
        );
      }
    }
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
      losses: Number(r.losses ?? 0),
      draws: Number(r.draws ?? 0),
      chessGames: Number(r.chess_games ?? 0),
      shashkaGames: Number(r.shashka_games ?? 0),
      winStreak: Number(r.win_streak ?? 0),
      bestStreak: Number(r.best_streak ?? 0),
      lastEloDeltaChess: Number(r.last_elo_delta_chess ?? 0),
      lastEloDeltaShashka: Number(r.last_elo_delta_shashka ?? 0),
      bio: r.bio ? String(r.bio) : 'Always improving...',
      avatarId: r.avatar_id ? String(r.avatar_id) : 'crown',
      ratingHistory: Array.isArray(r.rating_history) ? (r.rating_history as RatingPoint[]) : [],
      friends: Array.isArray(r.friends) ? (r.friends as string[]) : [],
      incomingFriendRequests: Array.isArray(r.incoming_friend_requests) ? (r.incoming_friend_requests as string[]) : [],
      dailyChallengeCompletedDate: r.daily_challenge_completed_date ? String(r.daily_challenge_completed_date) : null,
      dailyChallengesSolved: Number(r.daily_challenges_solved ?? 0),
      tournamentsJoined: Array.isArray(r.tournaments_joined) ? (r.tournaments_joined as string[]) : [],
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
      `INSERT INTO users (id, username, email, password_hash, is_guest, elo_chess, elo_shashka, games_played, wins, losses, draws, chess_games, shashka_games, win_streak, best_streak, last_elo_delta_chess, last_elo_delta_shashka, bio, avatar_id, rating_history, friends, incoming_friend_requests, daily_challenge_completed_date, daily_challenges_solved, tournaments_joined, created_at)
       VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13,$14,$15,$16,$17,$18,$19,$20::jsonb,$21::jsonb,$22::jsonb,$23,$24,$25::jsonb,$26)`,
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
        user.losses ?? 0,
        user.draws ?? 0,
        user.chessGames ?? 0,
        user.shashkaGames ?? 0,
        user.winStreak ?? 0,
        user.bestStreak ?? 0,
        user.lastEloDeltaChess ?? 0,
        user.lastEloDeltaShashka ?? 0,
        user.bio ?? 'Always improving...',
        user.avatarId ?? 'crown',
        JSON.stringify(user.ratingHistory ?? []),
        JSON.stringify(user.friends ?? []),
        JSON.stringify(user.incomingFriendRequests ?? []),
        user.dailyChallengeCompletedDate ?? null,
        user.dailyChallengesSolved ?? 0,
        JSON.stringify(user.tournamentsJoined ?? []),
        user.createdAt
      ]
    );
    return user;
  }

  async updateUser(user: UserRecord) {
    await this.pool.query(
      `UPDATE users SET username=$2, email=$3, password_hash=$4, is_guest=$5, elo_chess=$6, elo_shashka=$7, games_played=$8, wins=$9, losses=$10, draws=$11, chess_games=$12, shashka_games=$13, win_streak=$14, best_streak=$15, last_elo_delta_chess=$16, last_elo_delta_shashka=$17, bio=$18, avatar_id=$19, rating_history=$20::jsonb, friends=$21::jsonb, incoming_friend_requests=$22::jsonb, daily_challenge_completed_date=$23, daily_challenges_solved=$24, tournaments_joined=$25::jsonb WHERE id=$1`,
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
        user.losses ?? 0,
        user.draws ?? 0,
        user.chessGames ?? 0,
        user.shashkaGames ?? 0,
        user.winStreak ?? 0,
        user.bestStreak ?? 0,
        user.lastEloDeltaChess ?? 0,
        user.lastEloDeltaShashka ?? 0,
        user.bio ?? 'Always improving...',
        user.avatarId ?? 'crown',
        JSON.stringify(user.ratingHistory ?? []),
        JSON.stringify(user.friends ?? []),
        JSON.stringify(user.incomingFriendRequests ?? []),
        user.dailyChallengeCompletedDate ?? null,
        user.dailyChallengesSolved ?? 0,
        JSON.stringify(user.tournamentsJoined ?? [])
      ]
    );
    return user;
  }

  async recordMatch(match: MatchRecord) {
    await this.pool.query(
      `INSERT INTO matches (id, game_type, ranked, white_id, black_id, white_name, black_name, elo_delta_white, elo_delta_black, status, end_reason, created_at)
       VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12)`,
      [
        match.id,
        match.gameType,
        match.ranked,
        match.whiteId,
        match.blackId,
        match.whiteName ?? null,
        match.blackName ?? null,
        match.eloDeltaWhite ?? null,
        match.eloDeltaBlack ?? null,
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
      whiteName: r.white_name ? String(r.white_name) : undefined,
      blackName: r.black_name ? String(r.black_name) : undefined,
      eloDeltaWhite: r.elo_delta_white != null ? Number(r.elo_delta_white) : undefined,
      eloDeltaBlack: r.elo_delta_black != null ? Number(r.elo_delta_black) : undefined,
      status: String(r.status) as GameStatus,
      endReason: r.end_reason ? (String(r.end_reason) as GameEndReason) : undefined,
      createdAt: new Date(String(r.created_at)).toISOString()
    }));
  }

  async getLeaderboard(scope: LeaderboardScope, limit = 50) {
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
    const u = await this.getUserById(userId);
    if (!u || u.isGuest) return null;
    const col =
      scope === 'chess'
        ? 'elo_chess'
        : scope === 'shashka'
          ? 'elo_shashka'
          : '(elo_chess + elo_shashka) / 2.0';
    const score = scoreForScope(u, scope);
    const res = await this.pool.query(
      `SELECT (SELECT COUNT(*)::int FROM users WHERE is_guest = false AND (${col}) > $1) + 1 AS rank,
              (SELECT COUNT(*)::int FROM users WHERE is_guest = false) AS total`,
      [score]
    );
    return { rank: Number(res.rows[0].rank), total: Number(res.rows[0].total) };
  }

  async searchUsers(query: string, limit = 20) {
    const res = await this.pool.query(
      `SELECT * FROM users WHERE LOWER(username) LIKE LOWER($1) ORDER BY is_guest ASC LIMIT $2`,
      [`%${query.trim()}%`, limit]
    );
    return res.rows.map((r) => toPublicUser(this.mapRow(r)));
  }

  async getTournaments() {
    const res = await this.pool.query('SELECT * FROM tournaments ORDER BY starts_at ASC');
    return res.rows.map((r) => ({
      id: String(r.id),
      title: String(r.title),
      gameType: String(r.game_type) as GameType,
      timeControlId: String(r.time_control_id),
      startsAt: new Date(String(r.starts_at)).toISOString(),
      minElo: Number(r.min_elo),
      maxPlayers: Number(r.max_players),
      participants: Array.isArray(r.participants) ? (r.participants as string[]) : [],
      status: String(r.status) as 'upcoming' | 'live' | 'completed'
    }));
  }

  async joinTournament(tournamentId: string, userId: string) {
    const tRes = await this.pool.query('SELECT * FROM tournaments WHERE id = $1', [tournamentId]);
    if (!tRes.rows[0]) return null;
    const row = tRes.rows[0];
    const participants: string[] = Array.isArray(row.participants) ? row.participants : [];
    const maxPlayers = Number(row.max_players);
    if (!participants.includes(userId) && participants.length < maxPlayers) {
      participants.push(userId);
      await this.pool.query('UPDATE tournaments SET participants = $2::jsonb WHERE id = $1', [
        tournamentId,
        JSON.stringify(participants)
      ]);
      const u = await this.getUserById(userId);
      if (u) {
        u.tournamentsJoined = Array.from(new Set([...(u.tournamentsJoined ?? []), tournamentId]));
        await this.updateUser(u);
      }
    }
    return {
      id: String(row.id),
      title: String(row.title),
      gameType: String(row.game_type) as GameType,
      timeControlId: String(row.time_control_id),
      startsAt: new Date(String(row.starts_at)).toISOString(),
      minElo: Number(row.min_elo),
      maxPlayers,
      participants,
      status: String(row.status) as 'upcoming' | 'live' | 'completed'
    };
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
