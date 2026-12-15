# Chess & Shashka Online

Real-time cross-platform **Chess** & **Uzbekistan (Russian) Shashka** built with a shared Node.js/TypeScript backend, Next.js website, and Native Kotlin + Jetpack Compose Android app in the **Dark Obsidian & Marble Grandmaster** theme.

## Structure
- `packages/game-core` — Chess (`chess.js`) + Uzbekistan Russian Shashka rules engine (mandatory captures, backward captures, mid-capture Damka promotion, flying Damka) & Alpha-Beta bots.
- `packages/i18n` — Translations for `uz-Latn` (Oʻzbekcha), `uz-Cyrl` (Ўзбекча), `ru` (Русский), and `en` (English).
- `apps/server` — Express + Socket.IO authoritative game server, matchmaking, friend invite codes, clocks, ELO ratings, Guest-first + email account upgrade, Postgres + JSON fallback.
- `apps/web` — Next.js 15 + Tailwind CSS website with custom SVG Staunton chess pieces, lathe-turned Shashka discs, and marble/slate board.
- `apps/android` — Native Kotlin + Jetpack Compose Android app with Canvas marble board, offline bots, and Socket.IO online play.
- `deploy/` — Docker Compose + Nginx config pre-configured for the `shashkaChess` subdomain.

## Local Development

1. **Install & Test Core Engine:**
   ```bash
   npm install
   npm test
   ```
2. **Start Backend (`http://localhost:4000`):**
   ```bash
   npm run dev:server
   ```
3. **Start Website (`http://localhost:3000`):**
   ```bash
   npm run dev:web
   ```
4. **Native Android App:**
   - Open `apps/android` in **Android Studio**, or build from CLI.
   - Emulator connects automatically to `http://10.0.2.2:4000`, or tap the **Settings** gear icon in-app to point to your VPS URL (`https://shashkaChess.YOUR_DOMAIN.com`).

## Deploying to Your VPS (`shashkaChess` Subdomain)
1. Replace `YOUR_DOMAIN.com` in `deploy/nginx.conf` and `deploy/docker-compose.yml`.
2. Point DNS `A` record for `shashkaChess.YOUR_DOMAIN.com` to your VPS IP.
3. On your VPS:
   ```bash
   cd deploy
   PUBLIC_URL=https://shashkaChess.YOUR_DOMAIN.com JWT_SECRET=your_secret POSTGRES_PASSWORD=your_pg_pass docker compose up -d --build
   ```
4. Add HTTPS with Certbot (`certbot --nginx` or host Nginx reverse proxy in front of port 80).
