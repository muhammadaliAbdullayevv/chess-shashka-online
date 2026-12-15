import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { Pool } from 'pg';
import { GameEndReason, GameStatus, GameType } from '@cso/game-core';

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
  createdAt: string;
}

export interface PublicUser {
  id: string;
  username: string;
  email: string | null;
  isGuest: boolean;
  eloChess: number;
  eloShashka: number;
  gamesPlayed: number;
  wins: number;
}

export interface MatchRecord {
  id: string;
  gameType: GameType;
  ranked: boolean;
  whiteId: string;
  blackId: string;
  status: GameStatus;
  endReason?: GameEndReason;
  createdAt: string;
}

export function toPublicUser(u: UserRecord): PublicUser {
  return {
    id: u.id,
    username: u.username,
    email: u.email,
    isGuest: u.isGuest,
    eloChess: u.eloChess,
    eloShashka: u.eloShashka,
    gamesPlayed: u.gamesPlayed,
    wins: u.wins
  };
}

export function computeEloDelta(ratingA: number, ratingB: number, scoreA: number, k = 32): number {
  const expectedA = 1 / (1 + Math.pow(10, (ratingB - ratingA) / 400));
  return Math.round(k * (scoreA - expectedA));
}

export interface DataStore {
  init(): Promise<void>;
  getUserById(id: string): Promise<UserRecord | null>;
  getUserByEmail(email: string): Promise<UserRecord | null>;
  getUserByUsername(username: string): Promise<UserRecord | null>;
  createUser(user: UserRecord): Promise<UserRecord>;
  updateUser(user: UserRecord): Promise<UserRecord>;
  recordMatch(match: MatchRecord): Promise<void>;
  getLeaderboard(gameType: GameType, limit?: number): Promise<PublicUser[]>;
}

class JsonFileStore implements DataStore {
  private filePath: string;
  private users = new Map<string, UserRecord>();
  private matches: MatchRecord[] = [];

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
        };
        for (const u of raw.users ?? []) this.users.set(u.id, u);
        this.matches = raw.matches ?? [];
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
          matches: this.matches.slice(-500)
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

  async getLeaderboard(gameType: GameType, limit = 20) {
    const key = gameType === 'chess' ? 'eloChess' : 'eloShashka';
    return Array.from(this.users.values())
      .filter((u) => !u.isGuest)
      .sort((a, b) => b[key] - a[key])
      .slice(0, limit)
      .map(toPublicUser);
  }
}

class PostgresStore implements DataStore {
  private pool: Pool;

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

  async getLeaderboard(gameType: GameType, limit = 20) {
    const col = gameType === 'chess' ? 'elo_chess' : 'elo_shashka';
    const res = await this.pool.query(
      `SELECT * FROM users WHERE is_guest = false ORDER BY ${col} DESC LIMIT $1`,
      [limit]
    );
    return res.rows.map((r) => toPublicUser(this.mapRow(r)));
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
