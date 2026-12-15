import http from 'node:http';
import express from 'express';
import cors from 'cors';
import { Server } from 'socket.io';
import { GameType, TIME_CONTROLS } from '@cso/game-core';
import { createAuthRouter, verifyUserToken } from './auth.js';
import { RoomManager } from './rooms.js';
import { createStore } from './store.js';

const PORT = Number(process.env.PORT ?? 4000);
const CORS_ORIGIN = process.env.CORS_ORIGIN ?? '*';

async function main() {
  const store = createStore();
  await store.init();

  const app = express();
  app.use(cors({ origin: CORS_ORIGIN === '*' ? true : CORS_ORIGIN.split(','), credentials: true }));
  app.use(express.json());

  app.get('/health', (_req, res) => {
    res.json({ ok: true, service: 'chess-shashka-server', timeControls: TIME_CONTROLS });
  });

  app.use('/api/auth', createAuthRouter(store));

  const server = http.createServer(app);
  const io = new Server(server, {
    cors: {
      origin: CORS_ORIGIN === '*' ? true : CORS_ORIGIN.split(','),
      credentials: true
    }
  });

  const roomManager = new RoomManager(io, store);

  app.get('/api/rooms/:code', (req, res) => {
    const room = roomManager.getRoomByCode(req.params.code);
    if (!room) {
      res.status(404).json({ error: 'ROOM_NOT_FOUND' });
      return;
    }
    res.json({ room: roomManager.toSnapshot(room) });
  });

  app.get('/api/leaderboard', async (req, res) => {
    const gameType: GameType = req.query.game === 'shashka' ? 'shashka' : 'chess';
    const players = await store.getLeaderboard(gameType, 20);
    res.json({ gameType, players });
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
