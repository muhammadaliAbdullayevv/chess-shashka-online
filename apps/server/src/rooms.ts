import crypto from 'node:crypto';
import { Server, Socket } from 'socket.io';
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
  MoveRecord,
  PlayerColor,
  ShashkaState,
  TIME_CONTROLS,
  TimeControl
} from '@cso/game-core';
import { computeEloDelta, DataStore, newId } from './store.js';

export type RoomMode = 'online' | 'friend' | 'bot';

const RECONNECT_GRACE_MS = 45_000;
const ALLOWED_EMOTES = new Set([
  '😎',
  '👏',
  '🤝',
  '😮',
  '🤔',
  'nice_move',
  'good_luck',
  'well_played',
  'thanks'
]);

export interface RoomPlayer {
  id: string;
  username: string;
  rating: number;
  isGuest: boolean;
  isBot: boolean;
  socketId: string | null;
  reconnectDeadlineAt?: number | null;
}

export interface GameRoom {
  roomId: string;
  code: string;
  gameType: GameType;
  mode: RoomMode;
  ranked: boolean;
  botDifficulty?: BotDifficulty;
  timeControl: TimeControl;
  white: RoomPlayer | null;
  black: RoomPlayer | null;
  whiteTimeMs: number;
  blackTimeMs: number;
  lastTickAt: number | null;
  status: GameStatus;
  endReason?: GameEndReason;
  eloDeltaWhite?: number;
  eloDeltaBlack?: number;
  drawOfferBy: PlayerColor | null;
  rematchVotes: PlayerColor[];
  chess?: ChessState;
  shashka?: ShashkaState;
  finalized: boolean;
}

export interface RoomSnapshot {
  roomId: string;
  code: string;
  gameType: GameType;
  mode: RoomMode;
  ranked: boolean;
  botDifficulty?: BotDifficulty;
  timeControl: TimeControl;
  white: (Omit<RoomPlayer, 'socketId'> & { connected: boolean }) | null;
  black: (Omit<RoomPlayer, 'socketId'> & { connected: boolean }) | null;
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
  chess?: {
    fen: string;
    inCheck: boolean;
  };
  shashka?: {
    board: ShashkaState['board'];
    chainSquare: ShashkaState['chainSquare'];
    pendingCaptures: ShashkaState['pendingCaptures'];
  };
}

interface QueueEntry {
  socketId: string;
  userId: string;
  username: string;
  rating: number;
  isGuest: boolean;
  gameType: GameType;
  timeControl: TimeControl;
  ranked: boolean;
}

function generateRoomCode(): string {
  const chars = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  let out = '';
  for (let i = 0; i < 6; i++) {
    out += chars[crypto.randomInt(0, chars.length)];
  }
  return out;
}

function getTimeControl(id?: string): TimeControl {
  return TIME_CONTROLS.find((t) => t.id === id) ?? TIME_CONTROLS[1]; // default 3+2
}

export class RoomManager {
  private io: Server;
  private store: DataStore;
  private roomsById = new Map<string, GameRoom>();
  private roomsByCode = new Map<string, GameRoom>();
  private queue: QueueEntry[] = [];
  private connectedUsers = new Map<string, number>();
  private finishedAt = new Map<string, number>();
  private timer: NodeJS.Timeout;

  private isUserOnline(userId: string): boolean {
    return (this.connectedUsers.get(userId) ?? 0) > 0;
  }

  getOnlineUserIds(): string[] {
    return Array.from(this.connectedUsers.keys());
  }

  constructor(io: Server, store: DataStore) {
    this.io = io;
    this.store = store;
    this.timer = setInterval(() => {
      void this.tickClocks();
    }, 500);
  }

  destroy() {
    clearInterval(this.timer);
  }

  getRoomByCode(code: string): GameRoom | undefined {
    return this.roomsByCode.get(code.toUpperCase());
  }

  private getCurrentTurn(room: GameRoom): PlayerColor {
    if (room.gameType === 'chess') return room.chess!.turn;
    return room.shashka!.turn;
  }

  private getMoves(room: GameRoom): MoveRecord[] {
    if (room.gameType === 'chess') return room.chess!.moves;
    return room.shashka!.moves;
  }

  private computeLiveClocks(room: GameRoom): { whiteTimeMs: number; blackTimeMs: number } {
    let w = room.whiteTimeMs;
    let b = room.blackTimeMs;
    if (room.status === 'active' && room.lastTickAt !== null && this.getMoves(room).length > 0) {
      const elapsed = Date.now() - room.lastTickAt;
      if (this.getCurrentTurn(room) === 'w') w = Math.max(0, w - elapsed);
      else b = Math.max(0, b - elapsed);
    }
    return { whiteTimeMs: w, blackTimeMs: b };
  }

  toSnapshot(room: GameRoom): RoomSnapshot {
    const clocks = this.computeLiveClocks(room);
    return {
      roomId: room.roomId,
      code: room.code,
      gameType: room.gameType,
      mode: room.mode,
      ranked: room.ranked,
      botDifficulty: room.botDifficulty,
      timeControl: room.timeControl,
      white: room.white
        ? {
            id: room.white.id,
            username: room.white.username,
            rating: room.white.rating,
            isGuest: room.white.isGuest,
            isBot: room.white.isBot,
            connected: room.white.isBot || room.white.socketId !== null,
            reconnectDeadlineAt: room.white.reconnectDeadlineAt ?? null
          }
        : null,
      black: room.black
        ? {
            id: room.black.id,
            username: room.black.username,
            rating: room.black.rating,
            isGuest: room.black.isGuest,
            isBot: room.black.isBot,
            connected: room.black.isBot || room.black.socketId !== null,
            reconnectDeadlineAt: room.black.reconnectDeadlineAt ?? null
          }
        : null,
      whiteTimeMs: clocks.whiteTimeMs,
      blackTimeMs: clocks.blackTimeMs,
      status: room.status,
      endReason: room.endReason,
      eloDeltaWhite: room.eloDeltaWhite,
      eloDeltaBlack: room.eloDeltaBlack,
      turn: this.getCurrentTurn(room),
      moves: this.getMoves(room),
      drawOfferBy: room.drawOfferBy,
      rematchVotes: room.rematchVotes,
      chess: room.chess
        ? {
            fen: room.chess.fen,
            inCheck: room.chess.inCheck
          }
        : undefined,
      shashka: room.shashka
        ? {
            board: room.shashka.board,
            chainSquare: room.shashka.chainSquare,
            pendingCaptures: room.shashka.pendingCaptures
          }
        : undefined
    };
  }

  private broadcast(room: GameRoom) {
    this.io.to(room.roomId).emit('room:state', this.toSnapshot(room));
  }

  private async tickClocks() {
    const now = Date.now();
    // Evict finished rooms after 20 minutes to prevent unbounded memory growth
    for (const [rid, endedAt] of this.finishedAt) {
      if (now - endedAt > 20 * 60_000) {
        const old = this.roomsById.get(rid);
        if (old) {
          this.roomsById.delete(rid);
          this.roomsByCode.delete(old.code);
        }
        this.finishedAt.delete(rid);
      }
    }
    for (const room of this.roomsById.values()) {
      if (room.status !== 'active' || room.mode === 'bot') continue;

      // Enforce 45s reconnect grace period on dropped human seats
      if (room.white && !room.white.isBot && room.white.reconnectDeadlineAt && now >= room.white.reconnectDeadlineAt) {
        room.status = 'black_wins';
        room.endReason = 'abandonment';
        room.lastTickAt = null;
        room.white.reconnectDeadlineAt = null;
        await this.finalizeGame(room);
        this.broadcast(room);
        continue;
      }
      if (room.black && !room.black.isBot && room.black.reconnectDeadlineAt && now >= room.black.reconnectDeadlineAt) {
        room.status = 'white_wins';
        room.endReason = 'abandonment';
        room.lastTickAt = null;
        room.black.reconnectDeadlineAt = null;
        await this.finalizeGame(room);
        this.broadcast(room);
        continue;
      }

      if (room.lastTickAt === null || this.getMoves(room).length === 0) continue;

      const elapsed = now - room.lastTickAt;
      const turn = this.getCurrentTurn(room);
      const remaining = (turn === 'w' ? room.whiteTimeMs : room.blackTimeMs) - elapsed;

      if (remaining <= 0) {
        if (turn === 'w') {
          room.whiteTimeMs = 0;
          room.status = 'black_wins';
        } else {
          room.blackTimeMs = 0;
          room.status = 'white_wins';
        }
        room.endReason = 'timeout';
        room.lastTickAt = null;
        await this.finalizeGame(room);
        this.broadcast(room);
      }
    }
  }

  private async finalizeGame(room: GameRoom) {
    if (room.finalized || room.status === 'active' || room.status === 'waiting') return;
    room.finalized = true;
    this.finishedAt.set(room.roomId, Date.now());

    if (!room.white || !room.black || room.white.isBot || room.black.isBot) return;

    const whiteScore = room.status === 'white_wins' ? 1 : room.status === 'black_wins' ? 0 : 0.5;
    const blackScore = 1 - whiteScore;

    const wUser = await this.store.getUserById(room.white.id);
    const bUser = await this.store.getUserById(room.black.id);

    const applyStats = (u: NonNullable<typeof wUser>, score: number) => {
      u.gamesPlayed += 1;
      if (room.gameType === 'chess') u.chessGames = (u.chessGames ?? 0) + 1;
      else u.shashkaGames = (u.shashkaGames ?? 0) + 1;
      if (score === 1) {
        u.wins += 1;
        u.winStreak = (u.winStreak ?? 0) + 1;
        u.bestStreak = Math.max(u.bestStreak ?? 0, u.winStreak);
      } else if (score === 0) {
        u.losses = (u.losses ?? 0) + 1;
        u.winStreak = 0;
      } else {
        u.draws = (u.draws ?? 0) + 1;
        u.winStreak = 0;
      }
    };

    if (wUser) applyStats(wUser, whiteScore);
    if (bUser) applyStats(bUser, blackScore);

    if (room.ranked && wUser && bUser && !wUser.isGuest && !bUser.isGuest) {
      if (room.gameType === 'chess') {
        const deltaW = computeEloDelta(wUser.eloChess, bUser.eloChess, whiteScore);
        const deltaB = computeEloDelta(bUser.eloChess, wUser.eloChess, blackScore);
        wUser.eloChess = Math.max(100, wUser.eloChess + deltaW);
        bUser.eloChess = Math.max(100, bUser.eloChess + deltaB);
        wUser.lastEloDeltaChess = deltaW;
        bUser.lastEloDeltaChess = deltaB;
        room.white.rating = wUser.eloChess;
        room.black.rating = bUser.eloChess;
        room.eloDeltaWhite = deltaW;
        room.eloDeltaBlack = deltaB;
      } else {
        const deltaW = computeEloDelta(wUser.eloShashka, bUser.eloShashka, whiteScore);
        const deltaB = computeEloDelta(bUser.eloShashka, wUser.eloShashka, blackScore);
        wUser.eloShashka = Math.max(100, wUser.eloShashka + deltaW);
        bUser.eloShashka = Math.max(100, bUser.eloShashka + deltaB);
        wUser.lastEloDeltaShashka = deltaW;
        bUser.lastEloDeltaShashka = deltaB;
        room.white.rating = wUser.eloShashka;
        room.black.rating = bUser.eloShashka;
        room.eloDeltaWhite = deltaW;
        room.eloDeltaBlack = deltaB;
      }
    }

    const today = new Date().toISOString().slice(0, 10);
    const pushHistory = (u: NonNullable<typeof wUser>) => {
      const hist = u.ratingHistory ? [...u.ratingHistory] : [];
      const last = hist[hist.length - 1];
      if (last && last.date === today) {
        last.chess = u.eloChess;
        last.shashka = u.eloShashka;
      } else {
        hist.push({ date: today, chess: u.eloChess, shashka: u.eloShashka });
      }
      u.ratingHistory = hist.slice(-90);
    };
    if (wUser) pushHistory(wUser);
    if (bUser) pushHistory(bUser);

    await this.store.recordMatch({
      id: room.roomId,
      gameType: room.gameType,
      ranked: room.ranked,
      whiteId: room.white.id,
      blackId: room.black.id,
      whiteName: room.white.username,
      blackName: room.black.username,
      eloDeltaWhite: room.eloDeltaWhite,
      eloDeltaBlack: room.eloDeltaBlack,
      status: room.status,
      endReason: room.endReason,
      createdAt: new Date().toISOString()
    });

    if (wUser) await this.store.updateUser(wUser);
    if (bUser) await this.store.updateUser(bUser);
  }

  private createRoomEntity(params: {
    gameType: GameType;
    mode: RoomMode;
    ranked: boolean;
    timeControl: TimeControl;
    white: RoomPlayer | null;
    black: RoomPlayer | null;
    status: GameStatus;
    botDifficulty?: BotDifficulty;
  }): GameRoom {
    let code = generateRoomCode();
    while (this.roomsByCode.has(code)) code = generateRoomCode();

    const room: GameRoom = {
      roomId: newId(),
      code,
      gameType: params.gameType,
      mode: params.mode,
      ranked: params.ranked,
      botDifficulty: params.botDifficulty,
      timeControl: params.timeControl,
      white: params.white,
      black: params.black,
      whiteTimeMs: params.timeControl.initialMs,
      blackTimeMs: params.timeControl.initialMs,
      lastTickAt: params.status === 'active' ? Date.now() : null,
      status: params.status,
      drawOfferBy: null,
      rematchVotes: [],
      chess: params.gameType === 'chess' ? createChessState() : undefined,
      shashka: params.gameType === 'shashka' ? createShashkaState('uzbekistan_ru') : undefined,
      finalized: false
    };

    this.roomsById.set(room.roomId, room);
    this.roomsByCode.set(room.code, room);
    return room;
  }

  async attachSocketHandlers(socket: Socket, userId: string) {
    this.connectedUsers.set(userId, (this.connectedUsers.get(userId) ?? 0) + 1);
    await socket.join(`user:${userId}`);
    // Auto-rejoin any active or waiting room on reconnect
    for (const room of this.roomsById.values()) {
      if (room.status !== 'active' && room.status !== 'waiting') continue;
      let rejoined = false;
      if (room.white?.id === userId) {
        room.white.socketId = socket.id;
        room.white.reconnectDeadlineAt = null;
        rejoined = true;
      }
      if (room.black?.id === userId) {
        room.black.socketId = socket.id;
        room.black.reconnectDeadlineAt = null;
        rejoined = true;
      }
      if (rejoined) {
        await socket.join(room.roomId);
        this.broadcast(room);
      }
    }

    const loadPlayer = async (gameType: GameType): Promise<RoomPlayer | null> => {
      const user = await this.store.getUserById(userId);
      if (!user) return null;
      return {
        id: user.id,
        username: user.username,
        rating: gameType === 'chess' ? user.eloChess : user.eloShashka,
        isGuest: user.isGuest,
        isBot: false,
        socketId: socket.id
      };
    };

    socket.on(
      'queue:join',
      async (payload: { gameType: GameType; timeControlId?: string; ranked?: boolean }) => {
        const gameType: GameType = payload.gameType === 'shashka' ? 'shashka' : 'chess';
        const tc = getTimeControl(payload.timeControlId);
        const player = await loadPlayer(gameType);
        if (!player) return;
        const ranked = player.isGuest ? false : Boolean(payload.ranked);

        // Remove any prior queue entry from this user/socket
        this.queue = this.queue.filter((q) => q.userId !== userId && q.socketId !== socket.id);

        const matchIdx = this.queue.findIndex(
          (q) =>
            q.gameType === gameType &&
            q.timeControl.id === tc.id &&
            q.ranked === ranked &&
            q.userId !== userId
        );

        if (matchIdx === -1) {
          this.queue.push({
            socketId: socket.id,
            userId: player.id,
            username: player.username,
            rating: player.rating,
            isGuest: player.isGuest,
            gameType,
            timeControl: tc,
            ranked
          });
          socket.emit('queue:status', { searching: true, gameType, timeControlId: tc.id, ranked });
          return;
        }

        const opp = this.queue.splice(matchIdx, 1)[0];
        const oppSocket = this.io.sockets.sockets.get(opp.socketId);
        if (!oppSocket) {
          // Stale socket; enqueue current player instead
          this.queue.push({
            socketId: socket.id,
            userId: player.id,
            username: player.username,
            rating: player.rating,
            isGuest: player.isGuest,
            gameType,
            timeControl: tc,
            ranked
          });
          socket.emit('queue:status', { searching: true, gameType, timeControlId: tc.id, ranked });
          return;
        }

        const oppPlayer: RoomPlayer = {
          id: opp.userId,
          username: opp.username,
          rating: opp.rating,
          isGuest: opp.isGuest,
          isBot: false,
          socketId: opp.socketId
        };

        const assignWhiteFirst = Math.random() < 0.5;
        const room = this.createRoomEntity({
          gameType,
          mode: 'online',
          ranked,
          timeControl: tc,
          white: assignWhiteFirst ? player : oppPlayer,
          black: assignWhiteFirst ? oppPlayer : player,
          status: 'active'
        });

        await socket.join(room.roomId);
        await oppSocket.join(room.roomId);
        socket.emit('queue:status', { searching: false });
        oppSocket.emit('queue:status', { searching: false });
        this.broadcast(room);
      }
    );

    socket.on('queue:leave', () => {
      this.queue = this.queue.filter((q) => q.socketId !== socket.id);
      socket.emit('queue:status', { searching: false });
    });

    socket.on('room:create_friend', async (payload: { gameType: GameType; timeControlId?: string }) => {
      const gameType: GameType = payload.gameType === 'shashka' ? 'shashka' : 'chess';
      const tc = getTimeControl(payload.timeControlId);
      const player = await loadPlayer(gameType);
      if (!player) return;

      const room = this.createRoomEntity({
        gameType,
        mode: 'friend',
        ranked: false,
        timeControl: tc,
        white: player,
        black: null,
        status: 'waiting'
      });

      await socket.join(room.roomId);
      this.broadcast(room);
    });

    socket.on(
      'room:create_bot',
      async (payload: {
        gameType: GameType;
        difficulty?: BotDifficulty;
        timeControlId?: string;
        playerColor?: PlayerColor;
      }) => {
        const gameType: GameType = payload.gameType === 'shashka' ? 'shashka' : 'chess';
        const difficulty: BotDifficulty = payload.difficulty ?? 'medium';
        const tc = getTimeControl(payload.timeControlId);
        const player = await loadPlayer(gameType);
        if (!player) return;

        const botRating =
          difficulty === 'beginner'
            ? 750
            : difficulty === 'easy'
              ? 1050
              : difficulty === 'medium'
                ? 1400
                : difficulty === 'hard'
                  ? 1750
                  : 2100;
        const botName =
          gameType === 'chess'
            ? `GrandBot (${difficulty})`
            : `DamkaBot (${difficulty})`;

        const botPlayer: RoomPlayer = {
          id: `bot-${difficulty}`,
          username: botName,
          rating: botRating,
          isGuest: false,
          isBot: true,
          socketId: null
        };

        const humanColor: PlayerColor = payload.playerColor === 'b' ? 'b' : 'w';
        const room = this.createRoomEntity({
          gameType,
          mode: 'bot',
          ranked: false,
          botDifficulty: difficulty,
          timeControl: tc,
          white: humanColor === 'w' ? player : botPlayer,
          black: humanColor === 'b' ? player : botPlayer,
          status: 'active'
        });

        await socket.join(room.roomId);
        this.broadcast(room);

        if (humanColor === 'b') {
          this.scheduleBotTurn(room);
        }
      }
    );

    socket.on(
      'friend:challenge',
      async (payload: { targetUserId: string; gameType: GameType; timeControlId?: string }) => {
        const gameType: GameType = payload.gameType === 'shashka' ? 'shashka' : 'chess';
        const tc = getTimeControl(payload.timeControlId);
        const player = await loadPlayer(gameType);
        if (!player) return;

        const room = this.createRoomEntity({
          gameType,
          mode: 'friend',
          ranked: false,
          timeControl: tc,
          white: player,
          black: null,
          status: 'waiting'
        });

        await socket.join(room.roomId);
        this.broadcast(room);

        if (payload.targetUserId && payload.targetUserId !== userId) {
          this.io.to(`user:${payload.targetUserId}`).emit('friend:challenged', {
            roomId: room.roomId,
            code: room.code,
            gameType: room.gameType,
            timeControlId: tc.id,
            fromUserId: player.id,
            fromUsername: player.username
          });
        }
      }
    );

    const handleJoinByCode = async (rawCode: string) => {
      const code = (rawCode ?? '').trim().toUpperCase();
      const room = this.roomsByCode.get(code);
      if (!room) {
        socket.emit('app:error', { code: 'ROOM_NOT_FOUND' });
        return;
      }

      const player = await loadPlayer(room.gameType);
      if (!player) return;

      // Reconnect if already one of the seated players
      if (room.white?.id === player.id) {
        room.white.socketId = socket.id;
        room.white.reconnectDeadlineAt = null;
        await socket.join(room.roomId);
        this.broadcast(room);
        return;
      }
      if (room.black?.id === player.id) {
        room.black.socketId = socket.id;
        room.black.reconnectDeadlineAt = null;
        await socket.join(room.roomId);
        this.broadcast(room);
        return;
      }

      // Join open seat in friend room
      if (!room.black && room.status === 'waiting') {
        room.black = player;
        room.status = 'active';
        room.lastTickAt = Date.now();
        await socket.join(room.roomId);
        this.broadcast(room);
        return;
      }

      // Otherwise join as spectator
      await socket.join(room.roomId);
      socket.emit('room:state', this.toSnapshot(room));
    };

    socket.on('room:join', async (payload: { code: string }) => {
      await handleJoinByCode(payload?.code);
    });

    socket.on('room:join_code', async (payload: { code: string }) => {
      await handleJoinByCode(payload?.code);
    });

    socket.on(
      'game:move',
      async (payload: {
        roomId?: string;
        from?: string;
        to?: string;
        promotion?: 'q' | 'r' | 'b' | 'n';
      }) => {
        if (
          !payload ||
          typeof payload.roomId !== 'string' ||
          typeof payload.from !== 'string' ||
          typeof payload.to !== 'string'
        ) {
          return;
        }
        const room = this.roomsById.get(payload.roomId);
        if (!room || room.status !== 'active') return;

        const turn = this.getCurrentTurn(room);
        const seat = turn === 'w' ? room.white : room.black;
        if (!seat || seat.isBot || seat.id !== userId) return;

        const now = Date.now();
        const hadMoves = this.getMoves(room).length > 0;

        if (room.gameType === 'chess' && room.chess) {
          const res = applyChessMove(room.chess, payload.from, payload.to, payload.promotion);
          if (!res) {
            socket.emit('app:error', { code: 'ILLEGAL_MOVE' });
            return;
          }
          if (hadMoves && room.lastTickAt !== null) {
            const elapsed = now - room.lastTickAt;
            if (turn === 'w') {
              room.whiteTimeMs = Math.max(0, room.whiteTimeMs - elapsed) + room.timeControl.incrementMs;
            } else {
              room.blackTimeMs = Math.max(0, room.blackTimeMs - elapsed) + room.timeControl.incrementMs;
            }
          }
          room.lastTickAt = now;
          room.chess = res.state;
          room.status = res.state.status;
          room.endReason = res.state.endReason;
          room.drawOfferBy = null;
        } else if (room.gameType === 'shashka' && room.shashka) {
          const res = applyShashkaStep(room.shashka, payload.from, payload.to);
          if (!res) {
            socket.emit('app:error', { code: 'ILLEGAL_MOVE' });
            return;
          }
          if (res.turnEnded && hadMoves && room.lastTickAt !== null) {
            const elapsed = now - room.lastTickAt;
            if (turn === 'w') {
              room.whiteTimeMs = Math.max(0, room.whiteTimeMs - elapsed) + room.timeControl.incrementMs;
            } else {
              room.blackTimeMs = Math.max(0, room.blackTimeMs - elapsed) + room.timeControl.incrementMs;
            }
            room.lastTickAt = now;
          } else if (!hadMoves) {
            room.lastTickAt = now;
          }
          room.shashka = res.state;
          room.status = res.state.status;
          room.endReason = res.state.endReason;
          if (res.turnEnded) room.drawOfferBy = null;
        }

        if (room.status !== 'active') {
          room.lastTickAt = null;
          await this.finalizeGame(room);
        }

        this.broadcast(room);

        if (room.status === 'active') {
          const nextTurn = this.getCurrentTurn(room);
          const nextSeat = nextTurn === 'w' ? room.white : room.black;
          if (nextSeat?.isBot) {
            this.scheduleBotTurn(room);
          }
        }
      }
    );

    socket.on('game:resign', async (payload: { roomId?: string }) => {
      if (!payload || typeof payload.roomId !== 'string') return;
      const room = this.roomsById.get(payload.roomId);
      if (!room || room.status !== 'active') return;
      const isWhite = room.white?.id === userId;
      const isBlack = room.black?.id === userId;
      if (!isWhite && !isBlack) return;

      room.status = isWhite ? 'black_wins' : 'white_wins';
      room.endReason = 'resignation';
      room.lastTickAt = null;
      await this.finalizeGame(room);
      this.broadcast(room);
    });

    socket.on('game:draw_offer', async (payload: { roomId?: string }) => {
      if (!payload || typeof payload.roomId !== 'string') return;
      const room = this.roomsById.get(payload.roomId);
      if (!room || room.status !== 'active' || room.mode === 'bot') return;
      const color: PlayerColor | null =
        room.white?.id === userId ? 'w' : room.black?.id === userId ? 'b' : null;
      if (!color) return;
      // Mutual agreement if opponent already offered a draw
      if (room.drawOfferBy && room.drawOfferBy !== color) {
        room.status = 'draw';
        room.endReason = 'agreement';
        room.lastTickAt = null;
        room.drawOfferBy = null;
        await this.finalizeGame(room);
      } else {
        room.drawOfferBy = color;
      }
      this.broadcast(room);
    });

    socket.on('game:draw_respond', async (payload: { roomId?: string; accept?: boolean }) => {
      if (!payload || typeof payload.roomId !== 'string') return;
      const room = this.roomsById.get(payload.roomId);
      if (!room || room.status !== 'active' || !room.drawOfferBy) return;
      const color: PlayerColor | null =
        room.white?.id === userId ? 'w' : room.black?.id === userId ? 'b' : null;
      if (!color || color === room.drawOfferBy) return;

      if (payload.accept) {
        room.status = 'draw';
        room.endReason = 'agreement';
        room.lastTickAt = null;
        room.drawOfferBy = null;
        await this.finalizeGame(room);
      } else {
        room.drawOfferBy = null;
      }
      this.broadcast(room);
    });

    socket.on('game:emote', (payload: { roomId?: string; emote?: string }) => {
      if (!payload || typeof payload.roomId !== 'string' || typeof payload.emote !== 'string') return;
      const room = this.roomsById.get(payload.roomId);
      if (!room || !ALLOWED_EMOTES.has(payload.emote)) return;
      const fromColor: PlayerColor | null =
        room.white?.id === userId ? 'w' : room.black?.id === userId ? 'b' : null;
      if (!fromColor) return;
      this.io.to(room.roomId).emit('game:emote', {
        roomId: room.roomId,
        fromColor,
        emote: payload.emote,
        ts: Date.now()
      });
    });

    socket.on('game:rematch', async (payload: { roomId?: string }) => {
      if (!payload || typeof payload.roomId !== 'string') return;
      const room = this.roomsById.get(payload.roomId);
      if (!room || room.status === 'active' || room.status === 'waiting') return;
      const color: PlayerColor | null =
        room.white?.id === userId ? 'w' : room.black?.id === userId ? 'b' : null;
      if (!color) return;

      if (!room.rematchVotes.includes(color)) {
        room.rematchVotes.push(color);
      }

      const botAutoAccept = room.mode === 'bot';
      if (botAutoAccept || room.rematchVotes.length >= 2) {
        this.finishedAt.delete(room.roomId);
        const oldWhite = room.white;
        const oldBlack = room.black;
        room.white = oldBlack;
        room.black = oldWhite;
        room.whiteTimeMs = room.timeControl.initialMs;
        room.blackTimeMs = room.timeControl.initialMs;
        room.lastTickAt = room.mode === 'bot' ? null : Date.now();
        room.status = 'active';
        room.endReason = undefined;
        room.eloDeltaWhite = undefined;
        room.eloDeltaBlack = undefined;
        room.drawOfferBy = null;
        room.rematchVotes = [];
        room.finalized = false;
        room.chess = room.gameType === 'chess' ? createChessState() : undefined;
        room.shashka = room.gameType === 'shashka' ? createShashkaState('uzbekistan_ru') : undefined;
        if (room.white && !room.white.isBot && room.white.socketId === null) {
          room.white.reconnectDeadlineAt = Date.now() + RECONNECT_GRACE_MS;
        }
        if (room.black && !room.black.isBot && room.black.socketId === null) {
          room.black.reconnectDeadlineAt = Date.now() + RECONNECT_GRACE_MS;
        }
        this.broadcast(room);
        if (room.white?.isBot) {
          this.scheduleBotTurn(room);
        }
        return;
      }

      this.broadcast(room);
    });

    socket.on('disconnect', () => {
      const remaining = (this.connectedUsers.get(userId) ?? 1) - 1;
      if (remaining <= 0) this.connectedUsers.delete(userId);
      else this.connectedUsers.set(userId, remaining);
      this.queue = this.queue.filter((q) => q.socketId !== socket.id);
      const deadline = Date.now() + RECONNECT_GRACE_MS;
      for (const room of this.roomsById.values()) {
        let changed = false;
        if (room.white?.socketId === socket.id) {
          if (this.isUserOnline(room.white.id)) {
            room.white.socketId = 'multi-tab';
          } else {
            room.white.socketId = null;
            if (room.status === 'active' && room.mode !== 'bot') {
              room.white.reconnectDeadlineAt = deadline;
            }
          }
          changed = true;
        }
        if (room.black?.socketId === socket.id) {
          if (this.isUserOnline(room.black.id)) {
            room.black.socketId = 'multi-tab';
          } else {
            room.black.socketId = null;
            if (room.status === 'active' && room.mode !== 'bot') {
              room.black.reconnectDeadlineAt = deadline;
            }
          }
          changed = true;
        }
        if (changed) this.broadcast(room);
      }
    });
  }

  private scheduleBotTurn(room: GameRoom) {
    const difficulty = room.botDifficulty ?? 'medium';
    setTimeout(() => {
      void this.executeBotTurn(room.roomId, difficulty);
    }, 350);
  }

  private async executeBotTurn(roomId: string, difficulty: BotDifficulty) {
    const room = this.roomsById.get(roomId);
    if (!room || room.status !== 'active') return;
    const turn = this.getCurrentTurn(room);
    const activeSeat = turn === 'w' ? room.white : room.black;
    if (!activeSeat?.isBot) return;

    if (room.gameType === 'chess' && room.chess) {
      const move = chooseChessBotMove(room.chess.fen, difficulty);
      if (!move) return;
      const res = applyChessMove(room.chess, move.from, move.to, move.promotion);
      if (!res) return;
      room.chess = res.state;
      room.status = res.state.status;
      room.endReason = res.state.endReason;
      room.lastTickAt = room.status === 'active' ? Date.now() : null;
      this.broadcast(room);
    } else if (room.gameType === 'shashka' && room.shashka) {
      const steps = chooseShashkaBotTurn(room.shashka, difficulty);
      if (!steps || steps.length === 0) return;

      for (let i = 0; i < steps.length; i++) {
        const s = steps[i];
        const res = applyShashkaStep(room.shashka, s.from, s.to);
        if (!res) break;
        room.shashka = res.state;
        room.status = res.state.status;
        room.endReason = res.state.endReason;
        if (room.status !== 'active') room.lastTickAt = null;
        this.broadcast(room);
        if (i < steps.length - 1) {
          await new Promise((r) => setTimeout(r, 260));
        }
      }
      if (room.status === 'active') room.lastTickAt = Date.now();
    }
  }
}
