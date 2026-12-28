import crypto from 'node:crypto';
import fs from 'node:fs';
import http from 'node:http';
import path from 'node:path';
import express, { NextFunction, Request, Response } from 'express';
import cors from 'cors';
import { Server } from 'socket.io';
import { TIME_CONTROLS } from '@cso/game-core';
import { createAuthRouter, verifyUserToken } from './auth.js';
import { RoomManager } from './rooms.js';
import { createStore, LeaderboardScope, toPublicUser, toSelfUser } from './store.js';

const PORT = Number(process.env.PORT ?? 4000);
const DEFAULT_ALLOWED_ORIGINS = [
  'https://shashkachess.mabdullayev.dev',
  'http://localhost:3000',
  'http://127.0.0.1:3000'
];
const CORS_ORIGINS = process.env.CORS_ORIGIN
  ? process.env.CORS_ORIGIN.split(',').map((s) => s.trim()).filter(Boolean)
  : DEFAULT_ALLOWED_ORIGINS;

function corsOriginCheck(origin: string | undefined, callback: (err: Error | null, allow?: boolean) => void) {
  // Allow native mobile / curl requests without an Origin header, or allowed web origins
  if (!origin || CORS_ORIGINS.includes('*') || CORS_ORIGINS.includes(origin)) {
    callback(null, true);
    return;
  }
  callback(null, false);
}

function createRateLimiter(windowMs: number, maxHits: number) {
  const buckets = new Map<string, { count: number; resetAt: number }>();
  return (req: Request, res: Response, next: NextFunction) => {
    const key = `${req.ip ?? 'unknown'}:${req.baseUrl}${req.path}`;
    const now = Date.now();
    const cur = buckets.get(key);
    if (!cur || cur.resetAt <= now) {
      buckets.set(key, { count: 1, resetAt: now + windowMs });
      if (buckets.size > 5000) {
        for (const [k, v] of buckets) {
          if (v.resetAt <= now) buckets.delete(k);
        }
      }
      next();
      return;
    }
    if (cur.count >= maxHits) {
      res.status(429).json({ error: 'TOO_MANY_REQUESTS' });
      return;
    }
    cur.count += 1;
    next();
  };
}

interface DailyChallengeDef {
  id: string;
  title: string;
  subtitle: string;
  gameType: 'chess';
  fen: string;
  solutionFrom: string;
  solutionTo: string;
  hint: string;
}

const DAILY_CHALLENGES: DailyChallengeDef[] = [
  {
    id: 'dc-back-rank-1',
    title: 'Back-Rank Mate in 1',
    subtitle: 'White to move — deliver an instant checkmate.',
    gameType: 'chess',
    fen: '6k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1',
    solutionFrom: 'd1',
    solutionTo: 'd8',
    hint: 'Look at the undefended 8th rank with your Rook.'
  },
  {
    id: 'dc-queen-mate-2',
    title: 'Royal Finish in 1',
    subtitle: 'White to move — find the forced checkmate.',
    gameType: 'chess',
    fen: 'r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4',
    solutionFrom: 'h5',
    solutionTo: 'f7',
    hint: 'Your Queen and Bishop both target the f7 square.'
  },
  {
    id: 'dc-smothered-3',
    title: 'Knight’s Royal Fork',
    subtitle: 'White to move — deliver checkmate with the Queen.',
    gameType: 'chess',
    fen: '5rk1/5ppp/8/8/8/5N2/5PPP/3Q2K1 w - - 0 1',
    solutionFrom: 'd1',
    solutionTo: 'd8',
    hint: 'Capture the defender or strike the back rank.'
  }
];

function getTodayDailyChallenge() {
  const today = new Date().toISOString().slice(0, 10);
  const dayNum = Math.floor(Date.now() / 86_400_000);
  const def = DAILY_CHALLENGES[dayNum % DAILY_CHALLENGES.length];
  return { date: today, ...def };
}

function getAuthUserId(req: Request): string | null {
  const header = req.headers.authorization;
  if (!header?.startsWith('Bearer ')) return null;
  return verifyUserToken(header.slice(7).trim());
}

async function main() {
  const store = createStore();
  await store.init();

  const app = express();
  app.set('trust proxy', 1);
  app.use(cors({ origin: corsOriginCheck, credentials: true }));
  app.use(express.json({ limit: '64kb' }));

  const authRateLimit = createRateLimiter(60_000, 30);
  const apiWriteRateLimit = createRateLimiter(60_000, 60);

  app.get('/health', (_req, res) => {
    res.json({ ok: true, service: 'chess-shashka-server', timeControls: TIME_CONTROLS });
  });

  const dataDir = path.resolve(process.cwd(), 'data');
  const apkFilePath = path.join(dataDir, 'chess-shashka.apk');
  const releaseMetaPath = path.join(dataDir, 'app-release.json');

  let cachedApkDigest: { mtimeMs: number; size: number; sha256: string } | null = null;

  const getReleaseInfo = () => {
    let meta = {
      versionCode: 3,
      versionName: '1.2.0',
      apkUrl: 'https://shashkachess.mabdullayev.dev/download/chess-shashka.apk',
      releaseNotes:
        'Royal Emerald Tabletop Home redesign: instant playable 8x8 board on Home with zero scrolling, tactile 3D game push-buttons, carved walnut dock, and zero unnecessary animations.',
      forceUpdate: false
    };
    if (fs.existsSync(releaseMetaPath)) {
      try {
        const parsed = JSON.parse(fs.readFileSync(releaseMetaPath, 'utf8')) as Partial<typeof meta>;
        meta = { ...meta, ...parsed };
      } catch {
        // fallback to default
      }
    }
    let sizeBytes = 0;
    let sha256: string | null = null;
    if (fs.existsSync(apkFilePath)) {
      const stat = fs.statSync(apkFilePath);
      sizeBytes = stat.size;
      if (cachedApkDigest && cachedApkDigest.mtimeMs === stat.mtimeMs && cachedApkDigest.size === stat.size) {
        sha256 = cachedApkDigest.sha256;
      } else {
        const hash = crypto.createHash('sha256');
        hash.update(fs.readFileSync(apkFilePath));
        sha256 = hash.digest('hex');
        cachedApkDigest = { mtimeMs: stat.mtimeMs, size: stat.size, sha256 };
      }
    }
    return { ...meta, sizeBytes, sha256, available: fs.existsSync(apkFilePath) };
  };

  app.get('/api/app/version', (_req, res) => {
    res.setHeader('Cache-Control', 'no-store');
    res.json(getReleaseInfo());
  });

  const sendApkHandler = (_req: Request, res: Response) => {
    if (!fs.existsSync(apkFilePath)) {
      res.status(404).json({ error: 'APK_NOT_AVAILABLE' });
      return;
    }
    const info = getReleaseInfo();
    const stat = fs.statSync(apkFilePath);
    res.setHeader('Content-Type', 'application/vnd.android.package-archive');
    res.setHeader('Content-Disposition', `attachment; filename="chess-shashka-v${info.versionName}.apk"`);
    res.setHeader('Content-Length', String(stat.size));
    res.setHeader('Cache-Control', 'no-store');
    fs.createReadStream(apkFilePath).pipe(res);
  };

  app.get('/download/chess-shashka.apk', sendApkHandler);
  app.get('/api/app/download', sendApkHandler);

  app.use('/api/auth', authRateLimit, createAuthRouter(store));

  const server = http.createServer(app);
  const io = new Server(server, {
    cors: {
      origin: corsOriginCheck,
      credentials: true
    }
  });

  const roomManager = new RoomManager(io, store);

  app.get('/api/rooms/:code', (req, res) => {
    const uid = getAuthUserId(req);
    if (!uid) {
      res.status(401).json({ error: 'UNAUTHORIZED' });
      return;
    }
    const room = roomManager.getRoomByCode(req.params.code);
    if (!room) {
      res.status(404).json({ error: 'ROOM_NOT_FOUND' });
      return;
    }
    res.json({ room: roomManager.toSnapshot(room) });
  });

  app.get('/api/leaderboard', async (req, res) => {
    const raw = String(req.query.game ?? 'overall');
    const scope: LeaderboardScope =
      raw === 'chess' ? 'chess' : raw === 'shashka' ? 'shashka' : 'overall';
    const limit = Math.min(100, Math.max(10, Number(req.query.limit ?? 50)));
    const players = await store.getLeaderboard(scope, limit);
    const uid = getAuthUserId(req);
    const myRank = uid ? await store.getUserRank(uid, scope) : null;
    const me = uid ? await store.getUserById(uid) : null;
    res.json({
      gameType: scope,
      players,
      myRank,
      currentUser: me ? toPublicUser(me) : null
    });
  });

  app.get('/api/online-players', async (_req, res) => {
    const onlineIds = roomManager.getOnlineUserIds();
    const players = [];
    for (const id of onlineIds.slice(0, 30)) {
      const u = await store.getUserById(id);
      if (u) players.push(toPublicUser(u));
    }
    res.json({ count: onlineIds.length, players });
  });

  app.get('/api/profile', async (req, res) => {
    const uid = getAuthUserId(req);
    if (!uid) {
      res.status(401).json({ error: 'UNAUTHORIZED' });
      return;
    }
    const u = await store.getUserById(uid);
    if (!u) {
      res.status(404).json({ error: 'USER_NOT_FOUND' });
      return;
    }
    const matches = await store.getUserMatches(uid, 20);
    res.json({ user: toSelfUser(u), matches });
  });

  app.get('/api/profile/:id', async (req, res) => {
    const uid = getAuthUserId(req);
    if (!uid) {
      res.status(401).json({ error: 'UNAUTHORIZED' });
      return;
    }
    const u = await store.getUserById(req.params.id);
    if (!u) {
      res.status(404).json({ error: 'USER_NOT_FOUND' });
      return;
    }
    const matches = await store.getUserMatches(u.id, 15);
    const online = roomManager.getOnlineUserIds().includes(u.id);
    res.json({ user: toPublicUser(u), matches, online });
  });

  app.patch('/api/profile', apiWriteRateLimit, async (req, res) => {
    const uid = getAuthUserId(req);
    if (!uid) {
      res.status(401).json({ error: 'UNAUTHORIZED' });
      return;
    }
    const u = await store.getUserById(uid);
    if (!u) {
      res.status(404).json({ error: 'USER_NOT_FOUND' });
      return;
    }
    const { username, bio, avatarId } = (req.body ?? {}) as {
      username?: string;
      bio?: string;
      avatarId?: string;
    };
    if (typeof username === 'string') {
      const clean = username.trim();
      if (clean.length < 3 || clean.length > 24 || !/^[A-Za-z0-9_.-]+$/.test(clean)) {
        res.status(400).json({ error: 'INVALID_USERNAME' });
        return;
      }
      const existing = await store.getUserByUsername(clean);
      if (existing && existing.id !== u.id) {
        res.status(409).json({ error: 'USERNAME_TAKEN' });
        return;
      }
      u.username = clean;
    }
    if (typeof bio === 'string') {
      u.bio = bio.trim().slice(0, 80) || 'Always improving...';
    }
    if (typeof avatarId === 'string' && avatarId.trim().length > 0) {
      u.avatarId = avatarId.trim().slice(0, 24);
    }
    await store.updateUser(u);
    res.json({ user: toSelfUser(u) });
  });

  app.get('/api/players/search', async (req, res) => {
    const q = String(req.query.q ?? '');
    const onlineSet = new Set(roomManager.getOnlineUserIds());
    const users = await store.searchUsers(q, 20);
    res.json({
      players: users.map((p) => ({ ...p, online: onlineSet.has(p.id) }))
    });
  });

  app.get('/api/friends', async (req, res) => {
    const uid = getAuthUserId(req);
    if (!uid) {
      res.status(401).json({ error: 'UNAUTHORIZED' });
      return;
    }
    const u = await store.getUserById(uid);
    if (!u) {
      res.status(404).json({ error: 'USER_NOT_FOUND' });
      return;
    }
    const onlineSet = new Set(roomManager.getOnlineUserIds());
    const friends = [];
    for (const fid of u.friends ?? []) {
      const f = await store.getUserById(fid);
      if (f) friends.push({ ...toPublicUser(f), online: onlineSet.has(f.id) });
    }
    const requests = [];
    for (const rid of u.incomingFriendRequests ?? []) {
      const r = await store.getUserById(rid);
      if (r) requests.push({ ...toPublicUser(r), online: onlineSet.has(r.id) });
    }
    res.json({ friends, requests });
  });

  app.post('/api/friends/request', apiWriteRateLimit, async (req, res) => {
    const uid = getAuthUserId(req);
    if (!uid) {
      res.status(401).json({ error: 'UNAUTHORIZED' });
      return;
    }
    const { targetId } = (req.body ?? {}) as { targetId?: string };
    if (!targetId || typeof targetId !== 'string' || targetId === uid) {
      res.status(400).json({ error: 'INVALID_TARGET' });
      return;
    }
    const target = await store.getUserById(targetId);
    if (!target) {
      res.status(404).json({ error: 'USER_NOT_FOUND' });
      return;
    }
    if ((target.friends ?? []).includes(uid)) {
      res.json({ ok: true, alreadyFriends: true });
      return;
    }
    target.incomingFriendRequests = Array.from(new Set([...(target.incomingFriendRequests ?? []), uid]));
    await store.updateUser(target);
    res.json({ ok: true });
  });

  app.post('/api/friends/respond', apiWriteRateLimit, async (req, res) => {
    const uid = getAuthUserId(req);
    if (!uid) {
      res.status(401).json({ error: 'UNAUTHORIZED' });
      return;
    }
    const { requesterId, accept } = (req.body ?? {}) as { requesterId?: string; accept?: boolean };
    const u = await store.getUserById(uid);
    const reqUser = requesterId && typeof requesterId === 'string' ? await store.getUserById(requesterId) : null;
    if (!u || !reqUser) {
      res.status(404).json({ error: 'USER_NOT_FOUND' });
      return;
    }
    if (!(u.incomingFriendRequests ?? []).includes(reqUser.id)) {
      res.status(400).json({ error: 'NO_PENDING_REQUEST' });
      return;
    }
    u.incomingFriendRequests = (u.incomingFriendRequests ?? []).filter((id) => id !== reqUser.id);
    if (accept) {
      u.friends = Array.from(new Set([...(u.friends ?? []), reqUser.id]));
      reqUser.friends = Array.from(new Set([...(reqUser.friends ?? []), u.id]));
      await store.updateUser(reqUser);
    }
    await store.updateUser(u);
    res.json({ ok: true });
  });

  app.get('/api/daily-challenge', async (req, res) => {
    const challenge = getTodayDailyChallenge();
    const uid = getAuthUserId(req);
    const u = uid ? await store.getUserById(uid) : null;
    const completed = Boolean(u && u.dailyChallengeCompletedDate === challenge.date);
    res.json({ challenge, completed });
  });

  app.post('/api/daily-challenge/complete', apiWriteRateLimit, async (req, res) => {
    const uid = getAuthUserId(req);
    if (!uid) {
      res.status(401).json({ error: 'UNAUTHORIZED' });
      return;
    }
    const { from, to } = (req.body ?? {}) as { from?: string; to?: string };
    const challenge = getTodayDailyChallenge();
    if (
      typeof from !== 'string' ||
      typeof to !== 'string' ||
      from !== challenge.solutionFrom ||
      to !== challenge.solutionTo
    ) {
      res.status(400).json({ error: 'INCORRECT_SOLUTION' });
      return;
    }
    const u = await store.getUserById(uid);
    if (!u) {
      res.status(404).json({ error: 'USER_NOT_FOUND' });
      return;
    }
    if (u.dailyChallengeCompletedDate !== challenge.date) {
      u.dailyChallengeCompletedDate = challenge.date;
      u.dailyChallengesSolved = (u.dailyChallengesSolved ?? 0) + 1;
      await store.updateUser(u);
    }
    res.json({ ok: true, user: toSelfUser(u) });
  });

  app.get('/api/tournaments', async (req, res) => {
    const uid = getAuthUserId(req);
    const list = await store.getTournaments();
    res.json({
      tournaments: list.map((t) => ({
        ...t,
        participantCount: t.participants.length,
        joined: uid ? t.participants.includes(uid) : false
      }))
    });
  });

  app.post('/api/tournaments/:id/join', apiWriteRateLimit, async (req, res) => {
    const uid = getAuthUserId(req);
    if (!uid) {
      res.status(401).json({ error: 'UNAUTHORIZED' });
      return;
    }
    const u = await store.getUserById(uid);
    if (!u) {
      res.status(404).json({ error: 'USER_NOT_FOUND' });
      return;
    }
    if (u.isGuest) {
      res.status(403).json({ error: 'REGISTERED_ACCOUNT_REQUIRED' });
      return;
    }
    const list = await store.getTournaments();
    const target = list.find((t) => t.id === req.params.id);
    if (!target) {
      res.status(404).json({ error: 'TOURNAMENT_NOT_FOUND' });
      return;
    }
    const playerElo = target.gameType === 'chess' ? u.eloChess : u.eloShashka;
    if (playerElo < target.minElo) {
      res.status(403).json({ error: 'ELO_TOO_LOW' });
      return;
    }
    if (!target.participants.includes(uid) && target.participants.length >= target.maxPlayers) {
      res.status(409).json({ error: 'TOURNAMENT_FULL' });
      return;
    }
    const updated = await store.joinTournament(req.params.id, uid);
    if (!updated) {
      res.status(404).json({ error: 'TOURNAMENT_NOT_FOUND' });
      return;
    }
    res.json({
      ok: true,
      tournament: {
        ...updated,
        participantCount: updated.participants.length,
        joined: updated.participants.includes(uid)
      }
    });
  });

  io.use(async (socket, next) => {
    const token =
      (socket.handshake.auth?.token as string | undefined) ??
      (socket.handshake.headers.authorization?.replace(/^Bearer\s+/i, '') || undefined);
    const userId = verifyUserToken(token);
    if (!userId) {
      next(new Error('UNAUTHORIZED'));
      return;
    }
    const user = await store.getUserById(userId);
    if (!user) {
      next(new Error('UNAUTHORIZED'));
      return;
    }
    socket.data.userId = user.id;
    next();
  });

  io.on('connection', (socket) => {
    void roomManager.attachSocketHandlers(socket, socket.data.userId as string);
  });

  server.listen(PORT, '0.0.0.0', () => {
    console.log(`Chess & Shashka server listening on http://0.0.0.0:${PORT}`);
  });
}

main().catch((err) => {
  console.error('Fatal server startup error:', err);
  process.exit(1);
});
