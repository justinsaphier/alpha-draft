# Alpha Draft

A fantasy-sports-style platform for stock picking. Six to ten players draft a sector-balanced, duplicate-free roster of six stocks, then re-commit every month to a long or short call on each holding — plus one 2x-levered pick. Scores are computed from real closing prices, and a season-long leaderboard tracks who called it best.

Built as a Software Studio backend project — full CRUD, two-role authentication, and a real database. Price data comes from a market-data API, but only as a scheduled backend ingestion job: the live app never calls the API in real time, so nothing external is on the critical path during a demo.

## Why This Project

Everyone has opinions about which stocks are overvalued or undervalued, but there's no easy, low-stakes way to actually test those calls against friends. Alpha Draft turns that into a season-long competition with real structure: you can't just pick your six favorite tech names and coast, and you can't set a roster once and forget about it — every month forces a fresh long/short decision, plus a bet on which one call you believe in most.

## League Format

- **6–10 players per league**, configurable when the league is created.  
- **6-round snake draft** — draft order is randomized once at season start, then reverses each round.  
- **6 roster spots**, one filled per round:  
  1. **Technology** — its own dedicated spot, since it's the largest sector by market weight in the S\&P 500\.  
  2. **Financials / Real Estate**  
  3. **Healthcare / Consumer Staples**  
  4. **Energy / Materials**  
  5. **Industrials / Consumer Discretionary**  
  6. **Utilities / Communication Services**

Each round is restricted to that round's eligible sector(s), and a stock is removed from the pool league-wide the moment anyone drafts it — no duplicate tickers.

## How It Works

### 1\. The Draft

Players fill their six roster spots one round at a time, snake-style, choosing from that round's eligible sector pool. A completed roster satisfies all six spots with no duplicate tickers anywhere in the league.

### 2\. Monthly Long/Short Calls \+ Levered Pick

The roster changes only through trades and free-agent pickups (see [Running the league](#running-the-league)). Each month, every player:

- Chooses **long or short** for each of their six holdings.  
- Designates **exactly one** of the six as that month's **levered pick** — its return counts double (2x), win or lose.

Calls lock once the month begins.

### 3\. Pricing & Scoring

- A scheduled ingestion job pulls each stock's closing price from a market-data API (see [Pricing Source](#pricing-source) below) and stores it in the app's own `price_snapshots` table.  
- All scoring and leaderboard logic reads only from that stored data — never live from the API — so a network issue or rate limit never affects the running app or a live demo.  
- Monthly team score \= sum across all six spots of `(± return) × leverage`, where the sign flips for a short and the levered spot gets a 2x multiplier.

## Pricing Source

Price data comes from **Twelve Data** (`/quote`, free tier: 8 calls a minute, so a full refresh of the 503-stock S&P 500 pool takes about an hour). Set `TWELVE_DATA_API_KEY` in `skeleton/.env`.

- **Ingestion, not live lookup.** Admin (or a scheduled task) triggers the monthly refresh; results are cached in `price_snapshots` and reused for every score/leaderboard calculation.  
- **Admin override fallback.** If the API fails to return a price for a stock, or returns something clearly wrong, Admin can manually enter or correct that stock's closing price. Manual entries are flagged as `source: manual` versus `source: api` so the team can always see where a price came from.  
- **Adjusted close.** The ingestion job should request split/dividend-adjusted closing prices where the API supports it, so a stock split mid-month doesn't read as a huge (and fake) price move.  
- **API key handling.** Store the key in a `.env` file, gitignored — never commit it to the shared repo.

## Company Descriptions

The short description of each company comes from Wikipedia (CC BY-SA 4.0, credited on every card) and is stored in `skeleton/src/main/resources/stock-blurbs.json`, so the app never asks Wikipedia for anything while it runs. `python scripts/build_stock_blurbs.py` rebuilds the file; run it when companies join the index. An admin can rewrite one description with "Edit description" on the stock's page, which is kept in the `stock_blurb_overrides` table and wins over the file.

## Roles & Permissions

| Role | Can do |
| :---- | :---- |
| **Admin** | Manage the stock pool and sector assignments, trigger the monthly price refresh job, manually override/backfill a price when the API fails, manage league/season settings |
| **Player** | Draft stocks (within league rules), submit monthly long/short calls and levered-pick selection (until locked), view leaderboard and own roster history |

The two-role split is a real authentication requirement, not just a feature: Admin's job didn't disappear when pricing became API-driven — it shifted from manual data entry to managing the pool, triggering ingestion, and handling exceptions.

## Run it locally in two minutes

You need Java 17 and Node.js. No `.env`, database or API key: dev mode runs offline on its own database with demo data.

1. **Backend**, from `skeleton/`:
   ```
   ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
   ```
   Windows PowerShell: `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"`. It serves http://localhost:8080. The first start takes about 20 seconds longer while it builds the demo data, and prints the accounts when it is done.
2. **Frontend**, from `frontend/`: `npm install && npm run dev`, then open http://localhost:5173.

Every demo account's password is `alphadraft`:

| Account | Who | Try |
| :---- | :---- | :---- |
| `admin@alphadraft.test` | League Office (admin) | Open and run any league from its settings, refresh prices, edit the stock pool |
| `alex@alphadraft.test` | Alex Rivera | The main test account: commissioner of Draft Night and on the clock there, owes next month's calls in Wall Street Showdown, can join Rookie Open |
| `blake@alphadraft.test`, `casey@alphadraft.test`, `dana@alphadraft.test`, `emery@alphadraft.test`, `finley@alphadraft.test`, `gray@alphadraft.test` | Blake Chen, Casey Morgan, Dana Okafor, Emery Brooks, Finley Park, Gray Nakamura | Other players' views; Blake is the commissioner of Rookie Open, Casey holds a trophy |

| Demo league | Phase | What it shows |
| :---- | :---- | :---- |
| Rookie Open | Sign-ups | Three players in, seats open, Emery's request waiting for Blake, its commissioner, the draft about a day away |
| Draft Night | Draft | Round 2 under way and Alex on the clock with an hour to pick (if the hour runs out the app picks for them, from their queue first, and the clock moves on, as it would for anyone). Alex has a queue ready; Blake and Casey draft automatically |
| Wall Street Showdown | Season | A six-month season three months in: scored months, live scores for this month, calls for next month sent by everyone but Alex, a trade offer waiting for Alex, a finished trade and a stock on waivers |
| Founders Cup | Complete | A finished three-month season with standings and Casey's trophy |

How dev mode works:

- **Its own database.** An H2 file under `skeleton/.dev-data/` (git-ignored), in PostgreSQL mode. To start again from scratch, stop the backend and delete that folder, or start once with `-Dspring-boot.run.arguments=--app.dev.reset=true` added to the command (in PowerShell, in double quotes like the profile). The demo leagues are dated from the day they were built, so a reset gives fresh dates.
- **Simulated prices.** Every stock follows a repeatable random walk, one close per weekday (no holidays) after 4 PM New York time. The admin's price refresh, the weekday 4:30 PM price job, live scores and price history all work offline. When the backend starts after a few days off, it fills in the missing days and closes any month that ended meanwhile.
- **No outside services, even if `skeleton/.env` exists.** The dev profile overrides every setting `.env` feeds, refuses to start on anything but H2, cannot call Twelve Data and writes emails to the backend log instead of sending them (password-reset links included, so you can follow them).
- **Any local port** may call the API (`app.cors.allowed-origin-patterns`), so a second frontend on 5174 works too.
- Settings live in `skeleton/src/main/resources/application-dev.properties`; the demo data in `skeleton/src/main/java/com/alphadraft/skeleton/dev/` (`DemoDataSeeder` has one method per league, `DemoSteps` the actions to build new ones, `DemoCast` the players).

### Production setup

The deployed app runs on Supabase PostgreSQL with real prices and email. To run that setup locally:

1. `cd skeleton`, copy `.env.example` to `.env`, and fill in the Supabase **Session pooler** connection (Supabase → Connect), a `JWT_SECRET`, and an `ADMIN_EMAIL` / `ADMIN_PASSWORD`.
2. `./mvnw spring-boot:run` (Windows PowerShell: `.\mvnw.cmd spring-boot:run`), with no profile. The app reads `.env` itself, creates or updates its tables, seeds every S&P 500 stock (from `skeleton/src/main/resources/starter-stocks.txt`) into an empty table, and creates the admin account. It runs on http://localhost:8080.

Optional settings (environment variables, or `.env`):

| Variable | Default | Meaning |
| :---- | :---- | :---- |
| `JWT_EXPIRATION_MINUTES` | `43200` (30 days) | How long a sign-in lasts. The app swaps its token for a fresh one with `POST /auth/refresh` while it is open; changing or resetting a password signs out every older session. |
| `TWELVE_DATA_API_KEY` | none | Closing prices. Without it the price refresh is skipped. |
| `FINNHUB_API_KEY` | none | Live prices, and the company headlines on stock pages and in the draft room. Without it the pages link to Yahoo Finance instead of showing headlines. |
| `APP_NEWS_ENABLED` | `true` | Set to `false` to show no headlines even with a Finnhub key. |
| `APP_NEWS_CALLS_PER_MINUTE` | `30` | The most Finnhub calls spent on headlines. The free plan allows 60 a minute in all, shared with live prices. |
| `MAIL_PROVIDER` | picked from the keys below | `brevo`, `resend`, `smtp`, or `log` (writes whole emails, reset links included, to the log). See [Email](#email). |
| `BREVO_API_KEY` / `RESEND_API_KEY` | none | The provider's key. Keep it out of git. |
| `MAIL_FROM`, `MAIL_FROM_NAME` | none, `Alpha Draft` | The sender. The address must be one the provider has verified. |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` | none | Only for `smtp`, which Render's free plan blocks. |
| `APP_FRONTEND_URL` | the allowed CORS origin | The site's address, for links in emails. |
| `PUBLIC_API_URL` | Render's own address | The backend's address, for one-click unsubscribe. |
| `PRICE_CRON_TOKEN` | none | Turns on `/prices/scheduled` for the daily GitHub Actions refresh. |

### Email

Password resets and league emails need an email provider. Without one the site still runs, but **nobody can reset a password**, and the backend log says `NO EMAIL WILL BE SENT` at startup. Render's free plan blocks SMTP, so use a provider with an HTTPS API. Brevo's free plan works without owning a domain:

1. Create a free account at brevo.com.
2. Under **Senders**, add the address the emails should come from (your own is fine) and confirm it with the code Brevo sends.
3. If Brevo says transactional email is not active yet, ask its support to turn it on. That can take a day or two.
4. Create an API key under **SMTP & API → API keys**.
5. On Render, open the backend service → **Environment** and add `MAIL_PROVIDER=brevo`, `BREVO_API_KEY`, `MAIL_FROM` (the address from step 2) and, if you like, `MAIL_FROM_NAME`. Check that `APP_FRONTEND_URL` or the allowed CORS origin is the site's address, then save so it redeploys.
6. Use **Forgot password?** on the site with your own account. If nothing arrives, look in spam, then in the backend log.

If you own a domain, Resend works the same way: verify the domain there and set `MAIL_PROVIDER=resend` and `RESEND_API_KEY`. Mail sent from your own domain is also less likely to land in spam.

Emails are sent in the background with a few retries, and waiting reset emails are lost if the backend restarts. Players choose which league emails they get under **Profile → Email notifications**, and get at most one of each kind a day. Two exceptions: trade emails can come once an hour, because offers expire, and a draft with a pick timer of an hour or more sends one email for each of your turns. Every league email has an unsubscribe link, signed with `JWT_SECRET`; changing that secret breaks the links in old emails.

**What's implemented now:**

| Concern | Where |
| :---- | :---- |
| Supabase connection and JPA settings | `skeleton/src/main/resources/application.properties` |
| Entities and relationship | `model/User.java`, `model/Stock.java` (`@ManyToOne` `draftedBy` → `User`), `repository/StockAuditEntry.java` |
| Repositories | `repository/UserRepository.java`, `StockJpaRepository.java`, `StockAuditJpaRepository.java` |
| Sign-up and sign-in (backend only, BCrypt, JWT) | `auth/AuthController.java`, `AuthService.java`, `TokenService.java` |
| Backend role enforcement | `config/SecurityConfig.java`, `auth/JwtAuthenticationFilter.java` |
| Admin account | `config/AdminAccountSeeder.java` (from `ADMIN_EMAIL` / `ADMIN_PASSWORD`) |
| Frontend role enforcement | `frontend/src/pages/StocksPage.jsx` (admin-only controls), `auth/AuthContext.jsx` |

Anyone who signs up is a **PLAYER**, who can view the stock pool. Only the **ADMIN** can add, edit or delete stocks. Those requests return 403 for a player and 401 when signed out.

## Data Model (proposed)

| Table | Purpose | Key fields |
| :---- | :---- | :---- |
| `sectors` | Sector reference list | `id`, `name` |
| `stocks` | Draftable ticker pool, tagged to a roster spot | `id`, `ticker`, `name`, `sector_id`, `roster_spot`, `is_drafted` |
| `users` | Accounts | `id`, `email`, `password_hash`, `role` (admin/player) |
| `leagues` | A season/league instance | `id`, `name`, `player_count` (6–10), `roster_size` (6) |
| `draft_picks` | Who drafted what, and in which round/spot | `id`, `league_id`, `user_id`, `stock_id` (unique), `roster_spot`, `pick_number` |
| `monthly_positions` | Each player's call per stock per month | `id`, `user_id`, `stock_id`, `month`, `direction` (long/short), `is_levered`, `locked_at` |
| `price_snapshots` | Closing prices, API-sourced or admin-overridden | `id`, `stock_id`, `month`, `close_price`, `source` (api/manual) |
| `monthly_scores` | Cached computed scores (optional but recommended) | `id`, `user_id`, `month`, `score` |

Full CRUD lives most clearly on `monthly_positions` (create/read/update/delete a call before lock) and on Admin's management of `stocks` and `price_snapshots`.

## Class Diagram
![Alpha Draft class diagram](docs/class-diagram.png)
The domain model above is exported from [`docs/class-diagram.drawio`]
(docs/class-diagram.drawio). Open that file with the Draw.io Integration
extension in VS Code to edit it, then re-export `docs/class-diagram.png`
(File → Export as → PNG) and commit both files.

## Design Pattern Register

Design patterns we've applied to real problems in this codebase, with where to find them.

| Pattern | Where | Problem it solves | Ticket |
| :---- | :---- | :---- | :---- |
| **Strategy** | `skeleton/src/main/java/com/alphadraft/skeleton/validation/` (`StockValidationRule` plus `RequiredFieldsRule`, `AllowedSectorRule`, `UniqueTickerRule`), used by `StockService.createStock` / `updateStock` | A stock must pass several checks before it is saved: every field is filled in, the sector is one of the 11 GICS sectors, and no other stock already uses the ticker. Without a pattern these checks become one long if/else block inside `StockService` that grows with every new rule. Each check is now its own class with the same `validate(stock, idBeingUpdated)` method. Spring injects every rule into `StockService`, which runs them all and returns a 400 with `{ "errors": { field: message } }` if any fail. Adding a rule means adding one class; `StockService` doesn't change. Each rule has its own unit tests in `skeleton/src/test/.../validation/`. | SCRUM-23 |
| **Strategy** | `frontend/src/strategies/stockListStrategies.js`, used by `frontend/src/components/StockList.jsx` | Users need to sort the stock pool several ways (date added, ticker A–Z / Z–A, company name, sector) and filter it by sector. Without a pattern this becomes a growing if/else chain inside `StockList`. Each sort is now an interchangeable object with the same `{ label, compare }` shape, and each filter has the same `{ label, matches }` shape, so `StockList` just applies whichever one the user picks. This keeps `StockList` open for extension but closed for modification (Open/Closed Principle): adding a new sort or filter means adding one entry to the strategies file; `StockList` doesn't change. Tested in `stockListStrategies.test.js`. | SCRUM-26 |
| **Decorator** | `skeleton/src/main/java/com/alphadraft/skeleton/repository/AuditingStockRepository.java`, wired in `config/RepositoryConfig.java` | Admins add, edit and delete stocks in the shared pool, and nothing recorded what changed or when. Logging inside every `StockService` method would give the service a second job and is easy to forget in new methods. `AuditingStockRepository` implements `StockRepository` and wraps another one: each `save` / `deleteById` goes to the real repository unchanged, then a `StockAuditEntry` (CREATE, UPDATE or DELETE, stock id, ticker, time) is added to the audit log. `RepositoryConfig` does the wrapping in one line, `new AuditingStockRepository(new InMemoryStockRepository())`, so `StockService` and the storage don't change. Tests are in `skeleton/src/test/.../repository/AuditingStockRepositoryTest.java`. | Stock pool audit |

## Suggested Tech Stack

- **Backend:** Flask \+ SQLAlchemy (ORM makes the sector/spot validation and scoring logic much cleaner than raw SQL)  
- **Database:** SQLite for local dev, Postgres if deploying somewhere persistent  
- **Auth:** Flask-Login or Flask-JWT-Extended for the two-role system  
- **Price ingestion:** A Python script/module using `requests` against the chosen API, triggered by an Admin-facing endpoint (simplest) or a scheduled job (APScheduler or a cron-triggered script, if the team wants full automation)  
- **Frontend:** Jinja templates for a fast MVP, or a lightweight React frontend if the team wants a more modern client  
- **Dev environment:** VS Code, with a shared `.vscode/` config (recommended extensions, launch config) so everyone's debugging setup matches  
- **Version control:** GitHub, trunk-based with short-lived feature branches per Jira ticket; `.env` (API keys) gitignored

## Suggested Task Breakdown

**Auth & Roles**

- Set up user model with Admin/Player roles  
- Registration/login flow  
- Route-level permission checks (Admin-only endpoints)

**League & Draft Engine**

- League/season creation (Admin), configurable 6–10 player capacity  
- Stock pool \+ sector/roster-spot setup (Admin)  
- 6-round snake draft pick flow, one round per roster spot  
- No-duplicate validation across the league  
- Draft completion check (all 6 spots filled)

**Monthly Positions**

- Submit long/short call per stock  
- Select one levered (2x) pick per month  
- Lock mechanism (no edits after month start)  
- View own roster \+ position history

**Pricing & Ingestion**

- Integrate chosen market-data API client  
- Monthly price refresh job → `price_snapshots`  
- Flag stocks missing a price after refresh  
- Admin manual override/backfill flow

**Scoring & Leaderboard**

- Scoring calculation (per-stock return, long/short sign flip, leverage multiplier)  
- Season leaderboard view/API  
- Historical monthly breakdown per player

**Frontend / UX**

- Draft board UI (round-by-round, spot-restricted)  
- Monthly call \+ levered-pick submission UI  
- Leaderboard \+ roster views  
- Admin console (stock pool, price refresh/override)

**QA & Deployment**

- Unit tests on scoring \+ validation logic, especially the leverage multiplier and short sign flip (highest priority — this is what a grader will poke at)  
- Seed data / pre-loaded demo season so the leaderboard looks real on demo day  
- Deployment (or a reliable local demo setup)

## Open Decisions To Finalize

A few rules the team should settle explicitly before they come up mid-sprint:

- **Tie-breaker** for identical leaderboard scores.  
- **Corporate actions** — what happens if a held stock is acquired or delisted mid-season.  
- **Price-entry immutability** — should a finalized month's prices be locked/audit-logged rather than freely editable.


## Running the league

Start the backend and frontend as in [Run it locally in two minutes](#run-it-locally-in-two-minutes); the demo leagues show every step below already under way.

1. Any player can **create a league** and becomes its **commissioner**. They pick the name, size (6–10 teams), first month, length (1 to 12 months), pick timer and, if they like, a draft day.
2. Friends join straight away with the **invite link** (or its code). Anyone else can ask to join an open league, and the commissioner accepts or declines. Bot teams fill the empty seats when the draft starts.
3. The **draft** starts by itself at the set time, or when the commissioner starts it. Bots pick on their turns; players pick in the Draft room, where they can also line up a **queue** of favourites. If a player's time runs out, the first queued stock that fits the round is drafted for them, or a random one if none fits. **Autodraft** makes a player's picks the same way, as soon as they come up.
4. The **season** starts by itself when its first month begins, at least a day after the draft so that everyone can set their calls. The commissioner can start it sooner.
5. Each month, players set long or short on every roster stock and one 2x pick, then submit. Calls lock when the month starts; calls that were saved but not submitted still count, and a player who saved nothing carries over last month's calls. Bots submit random calls.
6. Each month closes by itself once it is over and its prices are in. The commissioner can also close it, or correct a price by hand; corrections are recorded in the league's log.

The commissioner does all of this under the league's **Settings**, where every player can also rename their team, change its color, or leave before the draft. The site admin can do the same in every league, and runs the ones without a commissioner (all leagues made before commissioners existed).

### Trades and roster moves

- **Trades** swap stocks one for one within the same roster spot, for any number of spots. They are allowed from the end of the draft until the second-to-last month locks; seasons of one or two months have none. An offer lapses after 72 hours, or when the month's calls lock if that is sooner.
- **Free agents**: a team adds a stock nobody holds by dropping its own from the same spot, once a month by default. A dropped stock is on waivers for 48 hours; of the teams that claim it, the one lowest in the standings gets it.
- **League home**: the scoreboard re-ranks the teams at live prices while a month is played; a month’s calls are shown to others only once it locks. The activity feed and the league chat are for that league’s players and manager. Chat messages are plain text, up to 500 characters and 10 a minute; players delete their own and the manager can delete any.
- **Ties** in the standings go to the team with the better best month, then to the one that joined first.
- **When a move counts**: from the next month whose calls are still open. The live month, finished months and the draft board never change. The new stock takes over the old one's call (long or short, and the 2x).
- **Bots** answer offers at once by comparing 3-month returns, and take one offer per team a month.
- **League rules** (managers): a 24-hour review in which a trade can be vetoed (off by default), whether bots trade, and 0 to 3 adds a month.
- Offers, reviews and waivers that come due are settled once a minute (`app.league.moves-check-ms`), when someone opens the league's trade pages, and before a month locks.

Points per month = sum over the roster of (±return % × 2 for the 2x pick), with a short call flipping the sign. The season total is the sum of finished months.

### Monthly recap and power rankings

- **Recap** (`/leagues/:id/recap`): each scored month's story, with awards, the best and worst calls, the closest matchup and the draft's steals and busts. Every sentence is a template filled from stored calls and prices.
- **The market** in both is the average stock in the pool, held long in all six spots with a 2x on one: seven times its average return. It is worked out from the stored daily closes, and left out for months without them.
- **Power rankings** (`/leagues/:id/power-rankings`): 50% season points, 25% latest month, 25% all-play record (a team's record if it had played every other team every month).
- **Add to calendar** downloads the league's draft day, call deadlines and scoring days as an `.ics` file.

## Database and authentication (for review)

**JPA and Supabase**
- Connection and schema settings: `skeleton/src/main/resources/application.properties` (`SUPABASE_DB_*` variables, `ddl-auto=update`).
- Repository wiring: `skeleton/src/main/java/com/alphadraft/skeleton/config/RepositoryConfig.java`.

**Data model (JPA entities and relationships)**
- Stocks: `model/Stock.java`. Each stock may belong to a player (`@ManyToOne User draftedBy`).
- Users: `model/User.java`.
- Daily closing prices: `model/DailyPrice.java`. `@ManyToOne Stock` (read-only association over the stored `stock_id`).
- League: `league/League.java`, `league/Team.java`, `league/DraftPick.java`, `league/CallSheet.java`, `league/CallPick.java`, `league/PriceSnapshot.java`, `league/LeagueAudit.java`, `league/DraftQueueEntry.java`, `league/AutodraftTeam.java`. Draft picks and call rows reach their team with `@ManyToOne Team`; price snapshots reach their stock with `@ManyToOne Stock`.
- Relationship test: `skeleton/src/test/java/com/alphadraft/skeleton/league/LeagueRelationshipsTest.java`.

**Sign-up and sign-in (through the backend only)**
- Backend: `auth/AuthController.java`, `auth/AuthService.java`, `auth/TokenService.java`, `auth/JwtAuthenticationFilter.java`.
- Frontend: `frontend/src/services/stockService.js` and `frontend/src/auth/AuthContext.jsx`. React calls only the backend; it never calls Supabase.

**Two roles, enforced on both ends**
- Backend: `config/SecurityConfig.java` (`/admin/**` and admin-only stock actions need `ROLE_ADMIN`; the league's player actions need a signed-in user).
- Frontend: `components/NavTabs.jsx` and `App.jsx` show admin screens only to admins.

**Restart persistence**
- `skeleton/src/test/java/com/alphadraft/skeleton/RestartPersistenceTest.java` starts the app twice against the same database and checks the data survives.
