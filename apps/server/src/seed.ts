import fs from 'node:fs';
import path from 'node:path';
import type { MatchRecord, RatingPoint, TournamentRecord, UserRecord } from './store.js';

const FIRST_PARTS = [
  'GrandMaster', 'ChessPro', 'MindMaster', 'StrategyKing', 'DarkKnight',
  'AlphaPlayer', 'ChessDream', 'NextMove', 'SmartMind', 'GameMasterUZ',
  'TashkentGM', 'SamarkandKing', 'BukharaRook', 'DamkaQueen', 'ShashkaPro',
  'Azizbek', 'Sardor', 'Jasur', 'Bekzod', 'Dilshod',
  'Muhammadali', 'Timur', 'Rustam', 'Farrukh', 'Sherzod',
  'Madina', 'Malika', 'Nilufar', 'Sevara', 'Zarina',
  'MagnusFan', 'KasparovStyle', 'TalTactics', 'EndgameAce', 'BlitzWolf',
  'EmeraldPawn', 'GoldBishop', 'RoyalCastle', 'CheckMateX', 'FlyingDamka',
  'UzbekLion', 'SilkRoadGM', 'RegistanStar', 'FerganaAce', 'KhivaMaster',
  'NovaChess', 'CyberRook', 'ShadowKing', 'CrownSeeker', 'VictoryRun'
];

const BIOS = [
  'Always improving...',
  'Uzbekistan Shashka specialist 8×8',
  'Blitz Chess & Rapid Checkers',
  'Road to 2400 ELO!',
  'Tactics over luck.',
  'Endgame study every day.',
  'Club tournament regular',
  'Playing for fun and mastery'
];

const AVATARS = ['crown', 'knight', 'emerald', 'crimson', 'violet', 'cyan'];

function randInt(min: number, max: number): number {
  return Math.floor(Math.random() * (max - min + 1)) + min;
}

function gaussianElo(): number {
  // Sum of 3 uniforms gives bell-shaped distribution centered ~1520, spanning ~900..2490
  const u = (Math.random() + Math.random() + Math.random()) / 3;
  const raw = Math.round(850 + u * 1640);
  return Math.max(850, Math.min(2495, raw));
}

function buildRatingHistory(finalChess: number, finalShashka: number): RatingPoint[] {
  const pts: RatingPoint[] = [];
  let c = Math.max(800, finalChess - randInt(40, 180));
  let s = Math.max(800, finalShashka - randInt(40, 180));
  const now = Date.now();
  for (let i = 6; i >= 0; i--) {
    const d = new Date(now - i * 4 * 86_400_000).toISOString().slice(0, 10);
    if (i === 0) {
      c = finalChess;
      s = finalShashka;
    } else {
      c = Math.min(finalChess + 25, c + randInt(5, 38));
      s = Math.min(finalShashka + 25, s + randInt(5, 38));
    }
    pts.push({ date: d, chess: c, shashka: s });
  }
  return pts;
}

function main() {
  const storePath = path.resolve(process.cwd(), 'data/store.json');
  fs.mkdirSync(path.dirname(storePath), { recursive: true });

  let existingUsers: UserRecord[] = [];
  let existingMatches: MatchRecord[] = [];
  if (fs.existsSync(storePath)) {
    try {
      const parsed = JSON.parse(fs.readFileSync(storePath, 'utf8')) as {
        users?: UserRecord[];
        matches?: MatchRecord[];
      };
      // Preserve real (non-seeded) users
      existingUsers = (parsed.users ?? []).filter((u) => !u.id.startsWith('seed-player-'));
      existingMatches = parsed.matches ?? [];
    } catch {
      existingUsers = [];
      existingMatches = [];
    }
  }

  // Boost showcase gamification metrics on existing accounts that have 0 games so Profile charts/badges populate
  for (const u of existingUsers) {
    if ((u.gamesPlayed ?? 0) === 0) {
      u.eloChess = 1856;
      u.eloShashka = 1720;
      u.gamesPlayed = 64;
      u.wins = 47;
      u.draws = 5;
      u.losses = 12;
      u.chessGames = 38;
      u.shashkaGames = 26;
      u.winStreak = 3;
      u.bestStreak = 8;
      u.lastEloDeltaChess = 12;
      u.lastEloDeltaShashka = 9;
      u.dailyChallengesSolved = 4;
      u.ratingHistory = buildRatingHistory(u.eloChess, u.eloShashka);
    }
  }

  const seededUsers: UserRecord[] = [];
  const usedNames = new Set(existingUsers.map((u) => u.username.toLowerCase()));

  // Top showcase legends (guaranteed rich podium)
  const topNames = [
    'GrandMaster', 'ChessPro', 'MindMaster', 'StrategyKing',
    'DarkKnight', 'AlphaPlayer', 'ChessDream', 'NextMove',
    'SmartMind', 'GameMasterUZ'
  ];

  for (let i = 0; i < 1000; i++) {
    let username: string;
    if (i < topNames.length && !usedNames.has(topNames[i].toLowerCase())) {
      username = topNames[i];
    } else {
      const base = FIRST_PARTS[i % FIRST_PARTS.length];
      let suffix = Math.floor(i / FIRST_PARTS.length) + 1;
      username = suffix === 1 && !usedNames.has(base.toLowerCase()) ? base : `${base}_${100 + i}`;
      while (usedNames.has(username.toLowerCase())) {
        suffix++;
        username = `${base}_${i}_${suffix}`;
      }
    }
    usedNames.add(username.toLowerCase());

    let eloChess: number;
    let eloShashka: number;
    if (i < 10) {
      // Strong top-10 leaderboard
      eloChess = 2487 - i * randInt(18, 36);
      eloShashka = 2460 - i * randInt(16, 34);
    } else {
      eloChess = gaussianElo();
      eloShashka = gaussianElo();
    }

    const gamesPlayed = randInt(12, 420);
    const winPct = 0.38 + Math.random() * 0.42;
    const wins = Math.min(gamesPlayed, Math.round(gamesPlayed * winPct));
    const draws = randInt(0, Math.max(0, Math.min(25, gamesPlayed - wins)));
    const losses = Math.max(0, gamesPlayed - wins - draws);
    const chessGames = Math.round(gamesPlayed * (0.35 + Math.random() * 0.35));
    const shashkaGames = Math.max(0, gamesPlayed - chessGames);
    const winStreak = randInt(0, 9);
    const bestStreak = Math.max(winStreak, randInt(2, 16));
    const lastDeltaChess = randInt(-14, 22);
    const lastDeltaShashka = randInt(-14, 22);

    seededUsers.push({
      id: `seed-player-${String(i + 1).padStart(4, '0')}`,
      username,
      email: `player${i + 1}@seed.chessshashka.local`,
      passwordHash: null,
      isGuest: false,
      eloChess,
      eloShashka,
      gamesPlayed,
      wins,
      losses,
      draws,
      chessGames,
      shashkaGames,
      winStreak,
      bestStreak,
      lastEloDeltaChess: lastDeltaChess,
      lastEloDeltaShashka: lastDeltaShashka,
      bio: BIOS[i % BIOS.length],
      avatarId: AVATARS[i % AVATARS.length],
      dailyChallengesSolved: randInt(0, 15),
      ratingHistory: buildRatingHistory(eloChess, eloShashka),
      createdAt: new Date(Date.now() - randInt(2, 120) * 86_400_000).toISOString()
    });
  }

  const pickParticipants = (count: number, offset: number) =>
    seededUsers.slice(offset, offset + count).map((u) => u.id);

  const now = Date.now();
  const h = 3_600_000;

  const tournaments: TournamentRecord[] = [
    {
      id: 'tourn-tashkent-blitz-live',
      title: 'Tashkent Grand Blitz Arena',
      gameType: 'chess',
      timeControlId: '3+2',
      startsAt: new Date(now - 15 * 60_000).toISOString(),
      minElo: 1200,
      maxPlayers: 64,
      participants: pickParticipants(58, 0),
      status: 'live'
    },
    {
      id: 'tourn-uz-shashka-live',
      title: 'Uzbekistan Shashka Masters Live',
      gameType: 'shashka',
      timeControlId: '5+0',
      startsAt: new Date(now - 10 * 60_000).toISOString(),
      minElo: 1100,
      maxPlayers: 64,
      participants: pickParticipants(49, 60),
      status: 'live'
    },
    {
      id: 'tourn-bullet-frenzy',
      title: 'Midnight 1+0 Bullet Cup',
      gameType: 'chess',
      timeControlId: '1+0',
      startsAt: new Date(now + 1 * h).toISOString(),
      minElo: 1000,
      maxPlayers: 128,
      participants: pickParticipants(84, 120),
      status: 'upcoming'
    },
    {
      id: 'tourn-samarkand-shashka-open',
      title: 'Samarkand Flying Damka Open',
      gameType: 'shashka',
      timeControlId: '3+2',
      startsAt: new Date(now + 3 * h).toISOString(),
      minElo: 1000,
      maxPlayers: 64,
      participants: pickParticipants(41, 210),
      status: 'upcoming'
    },
    {
      id: 'tourn-gold-champions',
      title: 'Gold Crown Elite Championship',
      gameType: 'chess',
      timeControlId: '5+0',
      startsAt: new Date(now + 6 * h).toISOString(),
      minElo: 1600,
      maxPlayers: 32,
      participants: pickParticipants(27, 10),
      status: 'upcoming'
    },
    {
      id: 'tourn-emerald-checkers-cup',
      title: 'Emerald Checkers Rapid Cup',
      gameType: 'shashka',
      timeControlId: '10+0',
      startsAt: new Date(now + 12 * h).toISOString(),
      minElo: 1000,
      maxPlayers: 64,
      participants: pickParticipants(36, 260),
      status: 'upcoming'
    },
    {
      id: 'tourn-weekend-classical',
      title: 'Weekend Classical Grand Prix',
      gameType: 'chess',
      timeControlId: '10+0',
      startsAt: new Date(now + 24 * h).toISOString(),
      minElo: 1200,
      maxPlayers: 128,
      participants: pickParticipants(93, 300),
      status: 'upcoming'
    },
    {
      id: 'tourn-rising-stars',
      title: 'Rising Stars Novice Arena',
      gameType: 'shashka',
      timeControlId: '5+0',
      startsAt: new Date(now + 36 * h).toISOString(),
      minElo: 800,
      maxPlayers: 128,
      participants: pickParticipants(72, 400),
      status: 'upcoming'
    }
  ];

  const allUsers = [...existingUsers, ...seededUsers];

  fs.writeFileSync(
    storePath,
    JSON.stringify(
      {
        users: allUsers,
        matches: existingMatches,
        tournaments
      },
      null,
      2
    )
  );

  console.log(`Seeded ${seededUsers.length} players (total users: ${allUsers.length}) and ${tournaments.length} tournaments into ${storePath}`);
}

main();
