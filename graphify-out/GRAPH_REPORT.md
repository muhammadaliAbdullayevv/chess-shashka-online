# Graph Report - chessgameapp  (2026-12-18)

## Corpus Check
- 53 files · ~43,666 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 11 file(s) not represented in the graph (top: .xml 3, (none) 2, .properties 2)

## Summary
- 658 nodes · 1200 edges · 39 communities (27 shown, 12 thin omitted)
- Extraction: 98% EXTRACTED · 2% INFERRED · 0% AMBIGUOUS · INFERRED: 20 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `36492cfb`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- rooms.ts
- RoomManager
- web/package.json
- server/package.json
- nginx
- ShashkaEngine
- OnlineClient
- shashka.ts
- ChessEngine
- MainScreen.kt
- compilerOptions
- game-core/package.json
- i18n/package.json
- i18n/src/index.ts
- compilerOptions
- PostgresStore
- package.json
- JsonFileStore
- AppLocale
- server/tsconfig.json
- game-core/tsconfig.json
- i18n/tsconfig.json
- DataStore
- Chess & Shashka Online
- postcss.config.mjs
- CLAUDE.md
- proxy.mjs
- auth.ts
- server/src/index.ts
- store.ts
- OverlayMode
- MarbleBoard
- BottomTab

## God Nodes (most connected - your core abstractions)
1. `OnlineClient` - 31 edges
2. `GameWorkspace()` - 28 edges
3. `MainScreen()` - 26 edges
4. `DataStore` - 20 edges
5. `RoomManager` - 19 edges
6. `ChessEngine` - 18 edges
7. `JsonFileStore` - 18 edges
8. `PostgresStore` - 18 edges
9. `ShashkaEngine` - 17 edges
10. `compilerOptions` - 16 edges

## Surprising Connections (you probably didn't know these)
- `TournamentRecord` --references--> `GameType`  [EXTRACTED]
  apps/server/src/store.ts → packages/game-core/src/types.ts
- `TournamentItem` --references--> `GameType`  [EXTRACTED]
  apps/web/src/components/GameWorkspace.tsx → packages/game-core/src/types.ts
- `GameWorkspace()` --calls--> `applyChessMove()`  [EXTRACTED]
  apps/web/src/components/GameWorkspace.tsx → packages/game-core/src/chess.ts
- `GameWorkspace()` --calls--> `applyShashkaStep()`  [EXTRACTED]
  apps/web/src/components/GameWorkspace.tsx → packages/game-core/src/shashka.ts
- `GameWorkspace()` --calls--> `getLegalShashkaSteps()`  [EXTRACTED]
  apps/web/src/components/GameWorkspace.tsx → packages/game-core/src/shashka.ts

## Import Cycles
- None detected.

## Communities (39 total, 12 thin omitted)

### Community 0 - "rooms.ts"
Cohesion: 0.06
Nodes (69): ALLOWED_EMOTES, GameRoom, generateRoomCode(), QueueEntry, RoomMode, RoomPlayer, RoomSnapshot, MatchRecord (+61 more)

### Community 1 - "RoomManager"
Cohesion: 0.31
Nodes (4): getTimeControl(), RoomManager, applyChessMove(), resolveChessStatus()

### Community 2 - "web/package.json"
Cohesion: 0.06
Nodes (39): nextConfig, dependencies, chess.js@^1.1.0, @cso/game-core@*, @cso/i18n@*, lucide-react@^0.469.0, next@^15.1.6, react-dom@^19.0.0 (+31 more)

### Community 3 - "server/package.json"
Cohesion: 0.07
Nodes (38): dependencies, bcryptjs@^2.4.3, cors@^2.8.5, @cso/game-core@*, jsonwebtoken@^9.0.2, pg@^8.13.1, socket.io@^4.8.1, devDependencies (+30 more)

### Community 4 - "nginx"
Cohesion: 0.06
Nodes (34): NEXT_PUBLIC_API_URL, args, context, dockerfile, CORS_ORIGIN, DATABASE_URL, JWT_SECRET, PORT (+26 more)

### Community 5 - "ShashkaEngine"
Cohesion: 0.15
Nodes (13): BotDifficulty, BEGINNER, EASY, EXPERT, HARD, MEDIUM, Coord, PlayerColor (+5 more)

### Community 6 - "OnlineClient"
Cohesion: 0.07
Nodes (9): AchievementInfo, DailyChallengeInfo, EmoteEvent, OnlineClient, OnlineRoomSnapshot, OnlineSeat, RatingPoint, TournamentInfo (+1 more)

### Community 7 - "shashka.ts"
Cohesion: 0.13
Nodes (28): ALL_DIRS, applyShashkaStep(), boardSignature(), cloneBoard(), coordToSquare(), finalizeTurn(), getFilteredCaptureStepsForPiece(), getLegalShashkaFullTurns() (+20 more)

### Community 8 - "ChessEngine"
Cohesion: 0.14
Nodes (8): ChessEngine, ChessMove, ChessState, MainActivity, ArenaActionButton(), BottomNavItem(), HomeModeCard(), MainScreen()

### Community 10 - "compilerOptions"
Cohesion: 0.11
Nodes (18): compilerOptions, allowJs, esModuleInterop, incremental, isolatedModules, jsx, lib, module (+10 more)

### Community 12 - "game-core/package.json"
Cohesion: 0.13
Nodes (17): dependencies, chess.js@^1.1.0, devDependencies, @types/node@^22.0.0, typescript@^5.7.2, exports, chess.js, @types/node (+9 more)

### Community 13 - "i18n/package.json"
Cohesion: 0.18
Nodes (11): devDependencies, typescript@^5.7.2, exports, typescript, main, name, scripts, build (+3 more)

### Community 14 - "i18n/src/index.ts"
Cohesion: 0.15
Nodes (6): DICTS, Locale, LocaleMeta, SUPPORTED_LOCALES, t(), TranslationKey

### Community 15 - "compilerOptions"
Cohesion: 0.17
Nodes (11): compilerOptions, declaration, esModuleInterop, forceConsistentCasingInFileNames, module, moduleResolution, resolveJsonModule, skipLibCheck (+3 more)

### Community 17 - "package.json"
Cohesion: 0.20
Nodes (9): name, private, scripts, build, dev:server, dev:web, test, version (+1 more)

### Community 19 - "AppLocale"
Cohesion: 0.29
Nodes (6): AppLocale, EN, RU, UZ_CYRL, UZ_LATN, Strings

### Community 20 - "server/tsconfig.json"
Cohesion: 0.29
Nodes (6): compilerOptions, outDir, rootDir, extends, include, ../../tsconfig.base.json

### Community 21 - "game-core/tsconfig.json"
Cohesion: 0.29
Nodes (6): compilerOptions, outDir, rootDir, extends, include, ../../tsconfig.base.json

### Community 22 - "i18n/tsconfig.json"
Cohesion: 0.29
Nodes (6): compilerOptions, outDir, rootDir, extends, include, ../../tsconfig.base.json

### Community 24 - "Chess & Shashka Online"
Cohesion: 0.40
Nodes (4): Chess & Shashka Online, Deploying to Your VPS (`shashkaChess` Subdomain), Local Development, Structure

### Community 31 - "proxy.mjs"
Cohesion: 0.29
Nodes (5): isBackendPath(), proxy, PROXY_PORT, SERVER_PORT, WEB_PORT

### Community 32 - "auth.ts"
Cohesion: 0.21
Nodes (8): express@^4.21.2, createAuthRouter(), extractBearer(), signUserToken(), TokenPayload, newId(), UserRecord, express

### Community 34 - "server/src/index.ts"
Cohesion: 0.24
Nodes (9): verifyUserToken(), DAILY_CHALLENGES, DailyChallengeDef, getAuthUserId(), getTodayDailyChallenge(), main(), PORT, createStore() (+1 more)

### Community 35 - "store.ts"
Cohesion: 0.20
Nodes (7): AchievementItem, computeAchievements(), numericShortId(), PublicUser, RatingPoint, toPublicUser(), TournamentRecord

### Community 36 - "OverlayMode"
Cohesion: 0.29
Nodes (7): OverlayMode, ARENA, BOT_SETUP, MATCHMAKING, NONE, ONLINE_SETUP, TOURNAMENTS

### Community 37 - "MarbleBoard"
Cohesion: 0.40
Nodes (3): drawChessPiece(), drawShashkaDisc(), MarbleBoard()

### Community 38 - "BottomTab"
Cohesion: 0.40
Nodes (5): BottomTab, FRIENDS, HOME, PROFILE, RANKINGS

## Knowledge Gaps
- **24 isolated node(s):** `W`, `B`, `BEGINNER`, `EASY`, `MEDIUM` (+19 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 270 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **12 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `MainScreen()` connect `ChessEngine` to `MarbleBoard`, `ShashkaEngine`, `OnlineClient`, `MainScreen.kt`, `AppLocale`?**
  _High betweenness centrality (0.052) - this node is a cross-community bridge._
- **Are the 5 inferred relationships involving `MainScreen()` (e.g. with `Coord` and `ShashkaState`) actually correct?**
  _`MainScreen()` has 5 INFERRED edges - model-reasoned connections that need verification._
- **What connects `W`, `B`, `BEGINNER` to the rest of the system?**
  _24 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `rooms.ts` be split into smaller, more focused modules?**
  _Cohesion score 0.06386554621848739 - nodes in this community are weakly interconnected._
- **Why does `OnlineClient` connect `OnlineClient` to `ChessEngine`?**
  _High betweenness centrality (0.027) - this node is a cross-community bridge._
- **Should `web/package.json` be split into smaller, more focused modules?**
  _Cohesion score 0.05919661733615222 - nodes in this community are weakly interconnected._
- **Why does `react` connect `rooms.ts` to `web/package.json`?**
  _High betweenness centrality (0.024) - this node is a cross-community bridge._