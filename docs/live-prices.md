# Live prices

Prices on the site can update about once a second while the market trades. Live trades are kept
in the backend's memory only: they are never written to the database, so nothing in the schema
changes. Scoring is unchanged and still uses stored closes; live prices only make the running
month-to-date numbers move.

## How it works

```
Finnhub WebSocket ──trades──▶ FinnhubLiveQuoteSource ─┐
(dev profile: SimulatedLiveQuoteSource) ──────────────┤
                                                      ▼
                         LivePriceService (latest trade per ticker, previous close from daily_prices)
                                                      │ changed tickers
                                                      ▼
            LiveStreamRegistry: once a second, each open stream gets one "quotes" event
                                                      │ Server-Sent Events
                                                      ▼
         browser: frontend/src/live (one shared stream per tab) ──▶ LivePrice, LiveBadge, livePoints
```

Backend code: `skeleton/src/main/java/com/alphadraft/skeleton/price/live/`. Frontend code:
`frontend/src/live/` and `frontend/src/styles/live.css`.

### Where prices come from

| Setup | Source | What pages show |
| --- | --- | --- |
| `dev` profile | `simulated`: a seeded random walk around the stored close, a trade every 250–1000 ms per ticker, at any hour | made-up prices, badge says SIMULATED |
| any other profile, `FINNHUB_API_KEY` set | `finnhub`: real trades from Finnhub's WebSocket | real prices, badge says LIVE during market hours |
| no key, or `app.live.enabled=false` | `none` | the last stored close, marked `live: false` |

The simulated source exists only under `@Profile("dev")`, so production can never show made-up
prices. The API key stays on the backend; browsers never see it or talk to Finnhub.

### Which tickers are streamed (the symbol budget)

Finnhub's free plan streams up to 50 symbols at once (`app.live.max-symbols`). The backend picks
them in this order and re-plans every 10 seconds and whenever a page opens or closes a stream:

1. stocks drafted in leagues that are in season, then in preseason, then drafting;
2. tickers that open pages are showing, most-watched first (a polling page counts for 10 s).

Only the difference is sent to Finnhub (subscribe/unsubscribe). Tickers on screen that did not fit
are refreshed through Finnhub's REST quote endpoint in turn, within `app.live.rest-calls-per-minute`
(free plan: 60 calls a minute), and not while the market is closed. If Finnhub says there are too
many symbols, the backend drops the lowest-priority ones and streams fewer from then on.

The connection opens only while something is watched and closes a minute after nothing is. It
reconnects with growing, jittered waits (1 s up to 60 s), and replaces a connection that has been
silent for 60 s during regular hours. Malformed messages are dropped.

## API

Both endpoints need a signed-in user: `Authorization: Bearer <token>`. Tokens in the URL are not
accepted. `symbols` is a comma-separated list of at most 60 tickers; tickers that are not in the
stock pool (or drafted in an active league) come back in `unknown`. The optional `client` is an id
for the browser tab, so a reconnecting tab replaces its own stream instead of opening a second one.

### `GET /prices/live?symbols=AAPL,MSFT&client=<tab id>`

One snapshot; this is also the once-a-second polling fallback.

```json
{
  "asOf": "2026-12-17T15:00:00.123Z",
  "session": "REGULAR",
  "source": "finnhub",
  "connected": true,
  "quotes": [
    { "ticker": "AAPL", "price": 232.1000, "prevClose": 230.5000, "change": 1.6000,
      "changePct": 0.6941, "at": "2026-12-17T14:59:59.871Z", "live": true }
  ],
  "unknown": []
}
```

- `session`: `PRE` (4:00–9:30 ET), `REGULAR` (9:30–16:00), `POST` (16:00–20:00) or `CLOSED`; weekdays
  only, holidays are not modelled.
- `price` is the latest trade, or the latest stored close when there is no newer trade
  (`live: false`, `at` = 4 PM ET of that day). `prevClose` is the latest stored close before the
  trade's day; `change` and `changePct` (in percent, 4 decimals) are against it, and null without it.
- A ticker with no stored close and no trade yet has no quote.

### `GET /prices/live/stream?symbols=AAPL,MSFT&client=<tab id>`

`text/event-stream`, sent with `Cache-Control: no-cache` and `X-Accel-Buffering: no`.

```
event:snapshot
data:{ ...the same JSON as GET /prices/live... }

event:quotes
data:{"asOf":"…","session":"REGULAR","quotes":[ ...only this stream's tickers that changed... ]}

event:status
data:{"asOf":"…","session":"POST","source":"finnhub","connected":true}

:hb
```

- `snapshot` always comes first.
- `quotes` comes at most once per `app.live.push-interval-ms` (1 s), only when something changed,
  with only the changed tickers at their latest price. A slow client gets the changes that piled up
  in its next event; nothing queues without limit.
- `status` comes when the feed connects or disconnects or the session changes.
- A `:hb` comment is sent after 15 s without anything else, to keep proxies from closing the stream.
- The server ends each stream after 15 minutes; the page reconnects at once, which also re-checks
  the token.

Errors are JSON `{ "message": "..." }`: 400 for a missing, malformed or too long `symbols`; 401
without a valid token; 429 (with `Retry-After: 5`) when the user already has 3 streams open; 503
(with `Retry-After: 5`) when the server has 200 streams open. The frontend polls on 429 and 503.

## Settings

Only `FINNHUB_API_KEY` is needed. The rest have defaults; the first four are in
`application.properties`.

| Setting | Default | Meaning |
| --- | --- | --- |
| `FINNHUB_API_KEY` (env) → `finnhub.api-key` | empty | Finnhub API key. Without it there is no live feed. Backend only. |
| `app.live.enabled` | `true` | `false` turns live prices off everywhere, including the dev profile. |
| `app.live.max-symbols` | `50` | Symbols streamed at once. |
| `app.live.push-interval-ms` | `1000` | How often browsers get a batch of changes (at least 100). |
| `app.live.heartbeat-ms` | `15000` | Heartbeat after this much silence. |
| `app.live.stream-timeout-ms` | `900000` | A stream ends after this; the page reconnects. |
| `app.live.max-streams-per-user` | `3` | Open streams per user (tabs). |
| `app.live.max-streams` | `200` | Open streams on the server. |
| `app.live.rest-calls-per-minute` | `50` | Finnhub REST quote calls a minute for on-screen tickers not streamed. |
| `app.live.finnhub.ws-url` | `wss://ws.finnhub.io` | Finnhub WebSocket. |
| `app.live.finnhub.rest-url` | `https://finnhub.io/api/v1` | Finnhub REST base. |
| `app.live.finnhub.class-separator` | `.` | How share classes are sent to Finnhub (`BRK.B`); `-` sends `BRK-B`. |
| `app.live.simulated.seed` | random | Dev profile: a fixed seed repeats the same made-up prices. |

### Deploying on Render

1. Create a free account at finnhub.io and copy the API key.
2. In Render, open the **backend** web service → Environment → add `FINNHUB_API_KEY`. Do not add it
   to the frontend; it must not start with `VITE_`.
3. Deploy. The log should say `Live prices from source 'finnhub'`, and once a page shows prices,
   `Connected to Finnhub for live prices (N tickers)`.
4. Nothing else changes: no database migration, and the frontend keeps using `VITE_API_URL`.

To switch live prices off quickly, set `APP_LIVE_ENABLED=false` and redeploy. Run one backend
instance per key: each instance opens its own Finnhub connection and keeps its own prices in memory.
The browser must be allowed by `app.cors.allowed-origin`, since the stream sends an Authorization
header.

## Development

Under the `dev` profile the backend simulates prices and ignores any Finnhub key. With the dev
profile's `application-dev.properties` in place, run it as usual with that profile. Without it, this
starts the backend on port 8093 with an in-memory H2 database (H2 is test-scoped in `pom.xml`, hence
the test classpath):

```sh
cd skeleton
./mvnw spring-boot:run -Dspring-boot.run.useTestClasspath=true -Dspring-boot.run.profiles=dev \
  "-Dspring-boot.run.arguments=--server.port=8093 --spring.datasource.url=jdbc:h2:mem:dev;DB_CLOSE_DELAY=-1 --spring.datasource.username=sa --spring.datasource.password= --app.jwt.secret=any-local-secret-at-least-32-bytes-long"
```

Then sign up for a token and watch the stream:

```sh
curl -s -X POST -H "Content-Type: application/json" \
  -d '{"email":"dev@example.com","password":"dev-password-123"}' http://localhost:8093/auth/signup
curl -N -H "Authorization: Bearer <token>" "http://localhost:8093/prices/live/stream?symbols=AAPL,MSFT"
```

It prints `event:snapshot`, then `event:quotes` about once a second. Without stored closes the
simulated prices start from a made-up level and have no change; with closes in `daily_prices` they
start at the latest close. `LivePriceDevStreamTest` runs the same check on a random port.

Tests never reach Finnhub: `skeleton/src/test/resources/config/application.properties` turns live
prices off for every test and points the Finnhub URLs at a closed local port, even if
`skeleton/.env` or the environment holds a real key. A test that needs the feed sets
`app.live.enabled=true` in its own properties.

## Using live prices in a page

Wrap the signed-in app once (for example in `App.jsx`, inside `AuthProvider`). With no token there
is no connection, and a rejected token calls `onUnauthorized`:

```jsx
import { LiveQuotesProvider } from './live/index.js';

const { token, signOut } = useAuth();
<LiveQuotesProvider token={token} onUnauthorized={signOut}>
  {/* header, pages */}
</LiveQuotesProvider>
```

Show prices anywhere below it. All components share one stream per tab:

```jsx
import { LiveBadge, LivePrice, LiveTicker } from '../live/index.js';

<LiveBadge />                                   {/* ● LIVE, PRE-MARKET, AFTER HOURS, CLOSED, DELAYED */}
<LivePrice ticker="AAPL" showChange showPercent />  {/* $232.10 ▲ +1.60 (+0.69%) */}
<LivePrice ticker="AAPL" placeholder={formatPrice(storedClose)} />
<LiveTicker ticker="NVDA" />                    {/* compact chip */}
```

Month-to-date points that move with the market, from the rows of `GET /leagues/{id}/live`.
`livePoints` uses the backend's exact formula, so it matches the server to the last digit:

```jsx
import { livePoints, useLiveQuotes } from '../live/index.js';

const quotes = useLiveQuotes(rows.map((row) => row.ticker));
const { rows: liveRows, total } = livePoints(rows, quotes);
// each row: { ...row, livePrice, returnPct, points, live }; show with fmtPts(total)
```

For your own display, `useLiveQuote('AAPL')` gives `{ price, prevClose, change, changePct, at, live }`
(or `undefined` before there is a price), `useLiveQuotes([...])` gives `{ AAPL: quote, ... }`, and
`useLiveStatus()` gives `{ connected, source, session, lastUpdate, transport }`. A component
re-renders only when its own tickers change.

The client registers the tickers on screen, replaces its stream at most twice a second when they
change, backs off after failures, polls `GET /prices/live` once a second after three failures in a
row (trying the stream again every 30 s), and pauses while the tab is hidden. Prices flash briefly
when they move, except with reduced motion; arrows and signs carry the same meaning as the colours,
and ticks are not announced to screen readers.

## Not verified against the real Finnhub

The Finnhub client was written from Finnhub's documented protocol and tested against fakes; it has
not talked to the real service. Worth checking on the first real deploy:

- whether Finnhub wants share classes as `BRK.B` or `BRK-B` (switch with
  `app.live.finnhub.class-separator`);
- the wording of the "too many symbols" error (matched loosely);
- whether the free plan streams pre-market and after-hours trades;
- how many WebSocket connections one free key may hold (keep local runs on the dev profile);
- that the REST quote accepts the `X-Finnhub-Token` header (used so the key never appears in URLs).
