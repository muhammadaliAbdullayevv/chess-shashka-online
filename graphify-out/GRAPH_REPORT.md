# Graph Report - chessgameapp  (2026-12-18)

## Corpus Check
- 51 files · ~34,368 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 11 file(s) not represented in the graph (top: .xml 3, (none) 2, .properties 2)

## Summary
- 595 nodes · 1098 edges · 34 communities (24 shown, 10 thin omitted)
- Extraction: 99% EXTRACTED · 1% INFERRED · 0% AMBIGUOUS · INFERRED: 16 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `c796aee9`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- rooms.ts
- store.ts
- web/package.json
- server/package.json
- nginx
- ShashkaEngine
- OnlineClient
- shashka.ts
- ChessEngine
- compilerOptions
- MarbleBoard.kt
- game-core/package.json
- i18n/package.json
- i18n/src/index.ts
- compilerOptions
- PostgresStore
- package.json
- MainActivity.kt
- AppLocale
- server/tsconfig.json
- game-core/tsconfig.json
- i18n/tsconfig.json
- AppScreen
- Chess & Shashka Online
- postcss.config.mjs
- CLAUDE.md
- proxy.mjs
- MainScreen

## God Nodes (most connected - your core abstractions)
1. `OnlineClient` - 22 edges
2. `MainScreen()` - 20 edges
3. `RoomManager` - 18 edges
4. `GameWorkspace()` - 18 edges
5. `ChessEngine` - 17 edges
6. `ShashkaEngine` - 16 edges
7. `compilerOptions` - 16 edges
8. `applyShashkaStep()` - 16 edges
9. `GameType` - 16 edges
10. `DataStore` - 15 edges

## Surprising Connections (you probably didn't know these)
- `BoardView()` --calls--> `getLegalShashkaSteps()`  [EXTRACTED]
  apps/web/src/components/BoardView.tsx → packages/game-core/src/shashka.ts
- `EmoteEvent` --references--> `PlayerColor`  [EXTRACTED]
  apps/web/src/components/GameWorkspace.tsx → packages/game-core/src/types.ts
- `GameWorkspace()` --calls--> `applyShashkaStep()`  [EXTRACTED]
  apps/web/src/components/GameWorkspace.tsx → packages/game-core/src/shashka.ts
- `GameWorkspace()` --calls--> `getLegalShashkaSteps()`  [EXTRACTED]
  apps/web/src/components/GameWorkspace.tsx → packages/game-core/src/shashka.ts
- `GameWorkspace()` --calls--> `chooseShashkaBotTurn()`  [EXTRACTED]
  apps/web/src/components/GameWorkspace.tsx → packages/game-core/src/shashkaBot.ts

## Import Cycles
- None detected.

## Communities (34 total, 10 thin omitted)

### Community 0 - "rooms.ts"
Cohesion: 0.07
Nodes (54): ALLOWED_EMOTES, GameRoom, generateRoomCode(), QueueEntry, RoomMode, RoomPlayer, RoomSnapshot, computeEloDelta() (+46 more)

### Community 1 - "store.ts"
Cohesion: 0.08
Nodes (16): express@^4.21.2, createAuthRouter(), extractBearer(), signUserToken(), TokenPayload, verifyUserToken(), main(), PORT (+8 more)

### Community 2 - "web/package.json"
Cohesion: 0.06
Nodes (38): nextConfig, dependencies, chess.js@^1.1.0, @cso/game-core@*, @cso/i18n@*, lucide-react@^0.469.0, next@^15.1.6, react@^19.0.0 (+30 more)

### Community 3 - "server/package.json"
Cohesion: 0.07
Nodes (38): dependencies, bcryptjs@^2.4.3, cors@^2.8.5, @cso/game-core@*, jsonwebtoken@^9.0.2, pg@^8.13.1, socket.io@^4.8.1, devDependencies (+30 more)

### Community 4 - "nginx"
Cohesion: 0.06
Nodes (34): NEXT_PUBLIC_API_URL, args, context, dockerfile, CORS_ORIGIN, DATABASE_URL, JWT_SECRET, PORT (+26 more)

### Community 5 - "ShashkaEngine"
Cohesion: 0.16
Nodes (11): BotDifficulty, EASY, HARD, MEDIUM, Coord, PlayerColor, B, W (+3 more)

### Community 6 - "OnlineClient"
Cohesion: 0.08
Nodes (5): EmoteEvent, OnlineClient, OnlineRoomSnapshot, OnlineSeat, UserProfile

### Community 7 - "shashka.ts"
Cohesion: 0.15
Nodes (28): ALL_DIRS, applyShashkaStep(), boardSignature(), cloneBoard(), finalizeTurn(), getFilteredCaptureStepsForPiece(), getLegalShashkaFullTurns(), expand() (+20 more)

### Community 8 - "ChessEngine"
Cohesion: 0.26
Nodes (3): ChessEngine, ChessMove, ChessState

### Community 10 - "compilerOptions"
Cohesion: 0.11
Nodes (18): compilerOptions, allowJs, esModuleInterop, incremental, isolatedModules, jsx, lib, module (+10 more)

### Community 11 - "MarbleBoard.kt"
Cohesion: 0.09
Nodes (3): drawChessPiece(), drawShashkaDisc(), MarbleBoard()

### Community 12 - "game-core/package.json"
Cohesion: 0.13
Nodes (17): dependencies, chess.js@^1.1.0, devDependencies, @types/node@^22.0.0, typescript@^5.7.2, exports, chess.js, @types/node (+9 more)

### Community 13 - "i18n/package.json"
Cohesion: 0.18
Nodes (11): devDependencies, typescript@^5.7.2, exports, typescript, main, name, scripts, build (+3 more)

### Community 14 - "i18n/src/index.ts"
Cohesion: 0.17
Nodes (5): DICTS, Locale, LocaleMeta, SUPPORTED_LOCALES, TranslationKey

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

### Community 23 - "AppScreen"
Cohesion: 0.33
Nodes (6): AppScreen, ARENA, HOME, MATCHMAKING, PROFILE, RANKING

### Community 24 - "Chess & Shashka Online"
Cohesion: 0.40
Nodes (4): Chess & Shashka Online, Deploying to Your VPS (`shashkaChess` Subdomain), Local Development, Structure

### Community 31 - "proxy.mjs"
Cohesion: 0.29
Nodes (5): isBackendPath(), proxy, PROXY_PORT, SERVER_PORT, WEB_PORT

### Community 32 - "MainScreen"
Cohesion: 0.22
Nodes (13): ArenaScreenV3(), ChessCheckersBackdrop(), ClubPalette, DockActionChip(), formatClock(), GameHeroCardV3(), HomeScreenV3(), MainScreen() (+5 more)

## Knowledge Gaps
- **17 isolated node(s):** `W`, `B`, `EASY`, `MEDIUM`, `HARD` (+12 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 238 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **10 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `MainScreen()` connect `MainScreen` to `ShashkaEngine`, `OnlineClient`, `ChessEngine`, `MainScreen.kt`, `MainActivity.kt`?**
  _High betweenness centrality (0.040) - this node is a cross-community bridge._
- **Are the 2 inferred relationships involving `MainScreen()` (e.g. with `Coord` and `ShashkaState`) actually correct?**
  _`MainScreen()` has 2 INFERRED edges - model-reasoned connections that need verification._
- **What connects `W`, `B`, `EASY` to the rest of the system?**
  _17 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `rooms.ts` be split into smaller, more focused modules?**
  _Cohesion score 0.07243243243243243 - nodes in this community are weakly interconnected._
- **Why does `react` connect `rooms.ts` to `web/package.json`?**
  _High betweenness centrality (0.024) - this node is a cross-community bridge._
- **Should `store.ts` be split into smaller, more focused modules?**
  _Cohesion score 0.08333333333333333 - nodes in this community are weakly interconnected._
- **Why does `socket.io` connect `server/package.json` to `rooms.ts`, `store.ts`?**
  _High betweenness centrality (0.023) - this node is a cross-community bridge._