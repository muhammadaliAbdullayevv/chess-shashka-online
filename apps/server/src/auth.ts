import bcrypt from 'bcryptjs';
import jwt from 'jsonwebtoken';
import { Router, Request } from 'express';
import { DataStore, newId, toPublicUser, UserRecord } from './store.js';

const JWT_SECRET = process.env.JWT_SECRET ?? 'cso-dev-secret-change-in-production';

export interface TokenPayload {
  sub: string;
}

export function signUserToken(userId: string): string {
  return jwt.sign({ sub: userId } satisfies TokenPayload, JWT_SECRET, { expiresIn: '30d' });
}

export function verifyUserToken(token?: string | null): string | null {
  if (!token) return null;
  try {
    const decoded = jwt.verify(token, JWT_SECRET) as TokenPayload;
    return decoded.sub ?? null;
  } catch {
    return null;
  }
}

function extractBearer(req: Request): string | null {
  const header = req.headers.authorization;
  if (!header?.startsWith('Bearer ')) return null;
  return header.slice(7).trim();
}

export function createAuthRouter(store: DataStore): Router {
  const router = Router();

  router.post('/guest', async (_req, res) => {
    const suffix = Math.floor(1000 + Math.random() * 9000);
    const user: UserRecord = {
      id: newId(),
      username: `Guest_${suffix}`,
      email: null,
      passwordHash: null,
      isGuest: true,
      eloChess: 1200,
      eloShashka: 1200,
      gamesPlayed: 0,
      wins: 0,
      createdAt: new Date().toISOString()
    };
    await store.createUser(user);
    res.json({ token: signUserToken(user.id), user: toPublicUser(user) });
  });

  router.post('/register', async (req, res) => {
    const { username, email, password } = req.body as {
      username?: string;
      email?: string;
      password?: string;
    };

    const cleanName = (username ?? '').trim();
    const cleanEmail = (email ?? '').trim().toLowerCase();
    if (cleanName.length < 3 || cleanName.length > 24) {
      res.status(400).json({ error: 'INVALID_USERNAME' });
      return;
    }
    if (!cleanEmail.includes('@')) {
      res.status(400).json({ error: 'INVALID_EMAIL' });
      return;
    }
    if (!password || password.length < 6) {
      res.status(400).json({ error: 'PASSWORD_TOO_SHORT' });
      return;
    }

    const existingEmail = await store.getUserByEmail(cleanEmail);
    if (existingEmail) {
      res.status(409).json({ error: 'EMAIL_TAKEN' });
      return;
    }
    const existingName = await store.getUserByUsername(cleanName);
    if (existingName) {
      res.status(409).json({ error: 'USERNAME_TAKEN' });
      return;
    }

    const passwordHash = await bcrypt.hash(password, 10);
    const currentUserId = verifyUserToken(extractBearer(req));
    const currentGuest = currentUserId ? await store.getUserById(currentUserId) : null;

    if (currentGuest && currentGuest.isGuest) {
      const upgraded: UserRecord = {
        ...currentGuest,
        username: cleanName,
        email: cleanEmail,
        passwordHash,
        isGuest: false
      };
      await store.updateUser(upgraded);
      res.json({ token: signUserToken(upgraded.id), user: toPublicUser(upgraded) });
      return;
    }

    const created: UserRecord = {
      id: newId(),
      username: cleanName,
      email: cleanEmail,
      passwordHash,
      isGuest: false,
      eloChess: 1200,
      eloShashka: 1200,
      gamesPlayed: 0,
      wins: 0,
      createdAt: new Date().toISOString()
    };
    await store.createUser(created);
    res.json({ token: signUserToken(created.id), user: toPublicUser(created) });
  });

  router.post('/login', async (req, res) => {
    const { identifier, password } = req.body as { identifier?: string; password?: string };
    const idClean = (identifier ?? '').trim();
    if (!idClean || !password) {
      res.status(400).json({ error: 'MISSING_CREDENTIALS' });
      return;
    }

    const user = idClean.includes('@')
      ? await store.getUserByEmail(idClean)
      : await store.getUserByUsername(idClean);

    if (!user || !user.passwordHash) {
      res.status(401).json({ error: 'INVALID_CREDENTIALS' });
      return;
    }

    const valid = await bcrypt.compare(password, user.passwordHash);
    if (!valid) {
      res.status(401).json({ error: 'INVALID_CREDENTIALS' });
      return;
    }

    res.json({ token: signUserToken(user.id), user: toPublicUser(user) });
  });

  router.get('/me', async (req, res) => {
    const userId = verifyUserToken(extractBearer(req));
    if (!userId) {
      res.status(401).json({ error: 'UNAUTHORIZED' });
      return;
    }
    const user = await store.getUserById(userId);
    if (!user) {
      res.status(401).json({ error: 'UNAUTHORIZED' });
      return;
    }
    res.json({ user: toPublicUser(user) });
  });

  return router;
}
