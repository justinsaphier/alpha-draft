# R&D Part 2: more features "like that", tested and ranked

Researched 2026-12-18 by the R&D agent (branch `polish/rnd`).

**Scope.** Excluded are areas already assigned to the phase-2 agents: leagues and commissioner tools, the draft room, home (activity feed, chat, scoreboard), teams, stocks (research table, stock card), trades and waivers, and accounts (email, sign-up, profile). Where an idea touches their screens, it is flagged as an **overlap**.

**Ranking.** Ideas are ranked by *value to a fantasy-style player ÷ effort*. Value means fit with the game plus how often a player would see or use it.
- Effort: **S** ≤ 1 day, **M** 2–4 days, **L** ≥ 1 week of agent work.
- "New data/keys" flags anything that needs an outside service or account.

## Ranked table

| # | Idea | Value | Effort | New data / keys? | Overlap | Verdict |
|---|---|---|---|---|---|---|
| 1 | **Monthly recap page ("The Alpha Draft Monthly")**: headlines, awards, call of the month, market ghost, draft steals and busts | High; every month, the moment everyone checks | S–M | None (tested) | Can also post into the activity feed or chat (home agent) | **BUILD NOW** |
| 2 | **Power rankings**: all-play record, last month, season, movement arrows | High; monthly | S | None (tested) | Next to standings (home agent owns standings) | **BUILD NOW** |
| 3 | **What-if calls simulator and call report card**: perfect month, "just go all long", best single fix, flip calls and re-score | High; after every month | S | None (tested) | A section on the team page (teams agent) | **BUILD NOW** |
| 4 | **S&P 500 index changes admin task and delisting safety** | High; correctness. It stops leagues getting stuck | S–M | Wikipedia list page: keyless, 1 request, needs a contact User-Agent | Admin page | **BUILD NOW** |
| 5 | **How to play page and first-run onboarding checklist** | High for new players; once each | S | None | Landing and league home (light touch) | **BUILD NOW** |
| 6 | **Practice (mock) draft against bots** | High before draft day | M | None | Reuses the draft room (draft agent); build **after** it merges | **BUILD NOW** (after the draft merge) |
| 7 | **Achievements and badges** | Medium-high; monthly and collectible | S–M | None (tested) | Shown on team and profile pages (teams and accounts agents) | **BUILD NOW** (after the teams merge) |
| 8 | **"Add to calendar" (ICS)**: draft day, call deadlines, month scored | Medium; set once, then a reminder every month | S | None (tested) | League home button | **BUILD NOW** (quick win) |
| 9 | **PWA install**: manifest, icons, iOS meta tags | Medium; phone users get a home-screen icon and fullscreen | S | None | `index.html` and `public/` only | **BUILD NOW** (quick win) |
| 10 | **Light-theme contrast fixes** (WCAG AA) | Medium; readability of gains and losses for everyone | XS | None (measured) | `index.css` tokens (shared; tiny diff) | **BUILD NOW** (quick win) |
| 11 | Shareable result cards (a client-side PNG, then share or download) | Medium; bragging rights | M | None | Recap and team pages | LATER |
| 12 | Earnings-date badges ("reports Jan 28") on stocks and calls | High for calls, but gated | M | **Yes: a free Alpha Vantage key** (1 call/day covers every stock), or Finnhub `/calendar/earnings` (free status unverified) | Stock card (stocks agent) | LATER, gated on the owner getting a key |
| 13 | Web push notifications | Medium | M | Self-generated VAPID keys only; iOS needs the PWA installed | Notification bell (home agent) | LATER (after email and PWA) |
| 14 | Renew league / keeper seasons ("run it back") | High at season end | M | None | Leagues agent | LATER, but before the first season ends |
| 15 | Head-to-head monthly matchups (optional mode) with playoffs | Medium-high in fantasy, but changes the format | L | None | Standings, scoreboard, scoring | LATER. The all-play record in #2 gives most of the H2H feel for free. |
| 16 | Keyboard shortcuts (`/` search, `q` queue, `Enter` draft; `L`/`S`/`2` on calls; `?` help) | Low-medium (mostly phones) | S | None | Draft room, calls | LATER. Make them acceptance criteria for the draft and calls agents. |
| 17 | Draft grades at draft time | Low; no projections exist, so any grade would be made up | M | Needs price-history backfill for a "style" report | Draft | **NO** as grades. The post-hoc "steals and busts" go in #1. |
| 18 | League record book and history | Medium, once there are several seasons | M | None | Home | LATER (after #14) |
| 19 | Chat polls and reactions | Medium | S–M | None | Chat (home agent) | LATER (after chat lands) |
| 20 | Email digest | Medium | S | Needs the Brevo setup | Email agent | Skip here. Feed #1's recap into it later. |
| 21 | Separate stock watchlist | Low | S | None | The draft queue and free-agent list already cover it | **NO** |
| 22 | Bundle and performance work | Low | – | – | – | **NO** (measured; see below) |
| 23 | Server-rendered OG images per team | Medium | L | Needs SSR or an edge function | – | **NO** on this stack (see #11) |

## What I tested and how

| Test | How | Result |
|---|---|---|
| Recap, power rankings, what-if, market ghost and badges are computable from data we already store | `docs/research/spikes/league-insights.mjs`: pure functions on a seeded 8-team, 4-month synthetic league, using `Scoring.java`'s formula. Run with `node docs/research/spikes/league-insights.mjs`. | Everything works from call picks plus month returns. 4 months × 8 teams computes in **under 5 ms**. Running it found 2 copy bugs to avoid (see #1). Sample output is below. |
| Calendar export is valid | `docs/research/spikes/league-calendar.mjs`: builds a 12-month league `.ics` in plain JS and checks it against RFC 5545 rules | 8/8 checks pass (CRLF endings, folding at 75 octets measured in UTF-8, escaping, UID/DTSTAMP, year rollover). About 9.6 KB for 25 events. The first version of the checks had a bug of its own (`/END:/` also matches `DTEND:`), now fixed. |
| Index drift | Parsed Wikipedia's current S&P 500 list, the one request from the Part 1 spike, against `starter-stocks.txt` (fetched 2026-11-17) | **4 changes in a month.** AES and TECH have left the index; RKT (Rocket Companies) and SN (SharkNinja) have joined. |
| What happens when a drafted stock stops getting prices | Read `SeasonService.finalizeIfDue` and `finalizeMonth` | `finalizeIfDue` **returns false forever**, logging "month not closed automatically", if any rostered stock has no close in the last 3 days of the month. `finalizeMonth` then throws 409 "No closing price yet". One acquired or delisted stock **freezes the whole league** until an admin types a price in. |
| Light-theme contrast | Computed WCAG ratios for the `index.css` tokens | Light theme: `--positive` (#1f8a5a) is 3.91 on `--bg` and 3.65 on `--surface-3`; `--muted` is 3.80–4.45; `--accent` is 4.10–4.79; `--danger` is 4.17–4.87. **These fail AA 4.5:1 for small text.** Dark theme fails only `--muted` (4.08) and `--danger` (3.74) on `--surface-3`. AA-passing values are under #10. Focus rings are fine: `:focus-visible` swaps the outline for a box-shadow. |
| Frontend weight | `npm ci && npm run build` in the worktree | Main JS is 269 KB (**83 KB gzip**), CSS 9.7 KB gzip, and the chart chunk (lightweight-charts) is 55 KB gzip, lazy-loaded. Font subsets load by unicode-range. Nothing worth optimising: cold starts dominate, and that work is in flight. |
| Free data for earnings dates | Docs check | Alpha Vantage's free tier is **25 requests/day** (https://www.alphavantage.co/premium/). `EARNINGS_CALENDAR` with no symbol returns **all** US companies for the next 3 months as CSV, so 1 call/day is enough. Finnhub's earnings calendar free status is unverified. |

### Sample output from the insights spike (synthetic data)
```
=== Mar recap ===
 - YOLO Capital won Mar with +71.2 points; Short Kings brought up the rear at -24.1.
 - The market ghost (S&P 500, all long) scored +6.0: 5 of 8 teams beat it.
 - Call of the month: YOLO Capital went long SCHW with the 2x (+23.5%) for +47.1.
 - Ouch: Short Kings' short on GS (2x!) cost -20.2.
 - Shorts went 9 for 15.
 - YOLO Capital climbed 3 places to #1.
 Power rankings: 1. YOLO Capital (16-5 ▲1), 2. Bull Moose (14-7 ▲1), 3. Index Huggers (13-8 ▲2), 4. Short Kings (10-11 ▼3), ...
 What-if for Bull Moose: actual +37.2, perfect +73.3, all-long +14.3, call skill +22.9, best fix: calling NEE short (+22.1)
 Badges: Bull Moose: Bear hunter; Bull Moose: Big swing; Short Kings: Faceplant; YOLO Capital: Big swing
```

---

## Per-idea notes

### 1. Monthly recap page — BUILD NOW
- **Why it fits.** Yahoo drops a "Weekly League Recap" into league chat every Tuesday, and members react and reply (https://www.aol.com/sports/relive-fantasy-action-weekly-league-125545010.html). Ours is monthly, which suits a month-long scoring period: one "issue" per scored month.
- **What the spike showed.**
  - Template sentences from real numbers read well. No LLM is needed, so there's no cost and nothing can go wrong in generation.
  - Two learnings: cap the "regret" lines at **one per recap** (the first run printed one per team, a wall of shame), and handle possessives (*Short Kings'* rather than *Short Kings's*).
- **Market ghost.** Score "S&P 500 equal weight, all long" with the same 6 + 2x structure, which is 7 × the average monthly return of every pool stock, taken from `daily_prices`. It answers "did anyone beat just buying the market?"
- **Draft steals and busts.** Realised return against draft round. This replaces pre-draft grades (see #17).

### 2. Power rankings — BUILD NOW
- **All-play record.** Each month, every team is compared against every other team, which takes out schedule luck. It's a standard fantasy metric (https://www.footballguys.com/article/HarstadFiT7, https://waaronmorris.github.io/sleeper-dashboard/allplay).
- **Weighting tested:** 50% season-total percentile, 25% last month, 25% all-play win%. In the spike it differed from plain standings in an interesting but explainable way. For example, a team ranked 4th on points sat 3rd on power because of consistency.
- **Movement arrows** (▲/▼) compare against the previous month's rankings.
- **The market ghost** can appear as a greyed row.

### 3. What-if calls simulator — BUILD NOW
- **Report card per team-month:**
  - actual;
  - **perfect** (every sign right, plus 2x on the biggest absolute move);
  - **autopilot** (all long, 2x kept);
  - **call skill** = actual − autopilot (how many points your long/short calls added);
  - **best single fix** (flip one call, or move the 2x).
- This is the fantasy "points left on the bench" stat translated to our game.
- **Interactive simulator:** toggle L/S and the 2x on a *scored* month and watch the total change. It is client-side only, using the returns already on the page.

### 4. Index changes and delisting safety — BUILD NOW
- **Two problems:**
  - the pool drifts (4 changes in a month);
  - a rostered stock that stops trading, through acquisition or delisting, freezes month-close for its league.
- **Fix:** an admin "Check index changes" button that diffs the pool against Wikipedia's list (one request).
  - Additions are inserted.
  - Removals are **marked out of the pool** (`in_pool=false`), not deleted, so drafted copies keep getting prices and history.
  - A delisted stock gets a **final price**, and month-close uses it.

### 5. How to play and onboarding — BUILD NOW
- The rules are novel: spots, snake draft, long/short, 2x and month lock. Every competitor app front-loads a tutorial.
- Build a static "How to play" page (about 6 cards with tiny diagrams) and a dismissible **checklist** on the league home: join → draft → set calls → check standings.
- No coach-mark library: they're fragile, especially with 7 agents changing the DOM.

### 6. Practice draft against bots — BUILD NOW (after the draft agent merges)
- ESPN and Yahoo mock-draft lobbies are a staple before draft day.
- `DraftService.advanceBots()` already makes bots pick instantly, so a practice draft is a throwaway league with 1 human and N−1 bots, with `practice=true`, no season and auto-delete after 24 h.

### 7. Achievements and badges — BUILD NOW (after the teams/accounts merge)
- Computed on the fly from call picks; no table is needed at first.
- Spike set: *Clean sweep* (6/6 right), *Bear hunter* (a short on a stock that fell 10%+), *Big swing* (2x worth +20 or more), *Contrarian* (4+ shorts), *Faceplant* (2x lost 20+, a badge of honour).
- In the spike, about 1–2 badges fired per team-month: often enough to be fun, rare enough to matter.

### 8. Calendar export — BUILD NOW (quick win)
- Client-side `.ics` download (spike passes). No backend, no calendar-token table, and nothing that breaks when the backend is asleep.
- Events: the draft (with a 15-minute alarm), "set your <Month> calls" all-day on the day before each lock (alarm at 9 AM), and "<Month> scored".
- Calls lock at the first close check after the calendar month ends (`finalizeIfDue`), not at a fixed minute, so events are all-day.

### 9. PWA install — BUILD NOW (quick win)
- Chrome's install criteria: a manifest with `name`/`short_name`, 192 px and 512 px icons, `start_url`, `display: standalone`, served over HTTPS (https://web.dev/articles/install-criteria). A service worker isn't required to install (https://developer.mozilla.org/en-US/docs/Web/Progressive_web_apps/Guides/Making_PWAs_Installable).
- Add `apple-touch-icon` and `apple-mobile-web-app-*` meta tags for iOS.
- This is also the prerequisite for iOS web push: iOS 16.4+ allows push **only** for web apps added to the Home Screen (https://webkit.org/blog/13878/web-push-for-web-apps-on-ios-and-ipados/).

### 10. Contrast fixes — BUILD NOW (quick win)
- AA-passing replacements (≥ 4.6:1 on `--bg`, `--surface` and `--surface-3`), with the same hue and slightly darker or lighter:

| Theme | Token | Now | Proposed |
|---|---|---|---|
| light | `--muted` | `#6b7a70` | `#5f6c64` |
| light | `--accent` / `--gold` | `#8a6d2f` | `#80652c` |
| light | `--positive` | `#1f8a5a` | `#1b774e` |
| light | `--danger` | `#c4443a` | `#b84037` |
| dark | `--muted` | `#7f9488` | `#8c9e94` |
| dark | `--danger` | `#e0604f` | `#e57b6d` |

### 11. Shareable result cards — LATER
- **Server-rendered OG images aren't possible on this stack.**
  - The frontend is a static SPA, so every URL serves the same `index.html`.
  - Link-preview crawlers (Slack, X, LinkedIn, WhatsApp, Facebook) don't run JavaScript (https://developer.mastercard.com/blog/social-sharing-for-a-single-page-application/, https://blog.logrocket.com/adding-dynamic-meta-tags-react-app-without-ssr/).
  - The free backend sleeps and takes about 1 minute to wake (https://render.com/docs/free), far longer than crawlers wait.
- **The viable version:** draw a card on a `<canvas>` (team, month points, rank, best call) and `navigator.share({files})` it where supported, otherwise download the PNG. File sharing isn't supported in Firefox desktop (https://caniuse.com/mdn-api_navigator_canshare_data_files_parameter, https://web.dev/patterns/files/share-files).
- It's an M of work and nice to have after #1–#3 exist to share.

### 12. Earnings-date badges — LATER (gated)
- High value for monthly calls: "XOM reports on the 30th" changes a call.
- **Needs a key.** Alpha Vantage free (25 requests/day; one `EARNINGS_CALENDAR` call returns every US company for 3 months: https://www.macroption.com/alpha-vantage-earnings-calendar/), or Finnhub `/calendar/earnings` (in the public spec; free status unverified).
- Store as `stock_earnings(ticker, report_date, fetched_at)`, refreshed by a daily job.
- Owner action: get an Alpha Vantage key (free, email signup) and check its terms for display. Same caveat as Finnhub.

### 13. Web push — LATER
- No third-party account is needed: the server signs with a self-generated VAPID key pair, and browsers' push services are free.
- Java libraries: `com.zerodeplibs:zerodep-web-push-java` (active, Java 11+) or `dev.blanke.webpush` (Java 17+) (https://github.com/st-user/zerodep-web-push-java).
- Outbound HTTPS works on Render free.
- **Costs:** a service worker, a `push_subscriptions` table, and handling expired subscriptions. iOS needs #9 first.
- Email (Brevo) covers the critical messages first.

### 14. Renew league / keepers — LATER
- "Run it back" clones members and settings into a new season, optionally keeping 1–2 stocks.
- High retention value, but only needed when the first season ends. Hand it to the leagues agent's backlog.

### 15. H2H matchups — LATER
- A real H2H mode needs a schedule, W-L standings, playoffs and a minimum season length (6 or more months for a 6-team round robin). It changes the core format.
- #2's all-play record and a "Matchup of the month" spotlight inside #1 (the two closest teams) give the feel for S effort.
- Some fantasy stock apps on the App Store (for example TickerClash, per its store listing) do offer H2H, so revisit after launch.

### 16. Keyboard shortcuts — LATER
- Most fantasy use is on phones.
- Recommend that the draft and calls agents treat `/` (focus search), `Enter` (draft the selected stock) and `L`/`S`/`2` on calls as acceptance criteria, with a `?` help sheet.

### 17. Draft grades — NO (as grades)
- Yahoo's grades come from projections, and even Yahoo says they're only loosely tied to outcomes (https://ca.sports.yahoo.com/news/fantasy-football-sorry-but-your-draft-grades-might-be-more-accurate-than-you-think-202229430.html).
- We have no projections, so a letter grade would be made up.
- **Do instead:** post-hoc "steals and busts" in #1. Later, a *style* report (momentum, volatility, big names) once price history is backfilled.

### 18–23
- **18, record book:** needs #14 first. The single-season records can live in #1.
- **19, polls and reactions:** do after the chat lands.
- **20, email digest:** reuse #1's text as the email body once Brevo is live.
- **21, watchlist:** redundant with the draft queue and free-agent lists.
- **22, performance:** measured; nothing worth doing.
- **23, server OG:** see #11.

---

## Implementation briefs (top BUILD NOW items)

All of them are additive. Integrate after the phase-2 merges, because several touch pages other agents own.

### Brief A — League insights engine plus the Monthly recap page (#1), with the market ghost

**Scope.** A backend service computes per-month insights from stored data. A new page shows one "issue" per scored month, and the newest issue is linked from league home.

**Backend**
- New `league/LeagueInsightsService.java`, with pure helpers in `league/insights/`: `WhatIf`, `AllPlay`, `Recap` and `Badges`. Port them from `docs/research/spikes/league-insights.mjs` and keep them pure so they are unit-testable.
- Inputs:
  - `CallPickRepository.findByTeamIdAndMonthIndex`;
  - month returns from `PriceSnapshot` (month M−1 close against month M close; reuse `SeasonService`'s existing return calculation and don't duplicate it);
  - teams;
  - `StandingRow` for movement.
- Market ghost: the mean monthly return over all stocks with `daily_prices` at both month boundaries (the last close on or before the end of month M−1, and the last close in month M), × 7 × 100.
  - Compute it at `finalizeMonth` and store it (below). History mustn't change if a price is corrected later, unless an admin re-finalizes.
- `GET /leagues/{id}/recaps` → `[{month, label, scoredAt}]`.
- `GET /leagues/{id}/recaps/{month}` returns 404 if the month isn't scored:
  ```json
  {"month":2,"label":"March 2027",
   "headlines":[{"kind":"WINNER","text":"YOLO Capital won March with +71.2 points","teamId":8}],
   "awards":{"callOfMonth":{"teamId":8,"ticker":"SCHW","direction":"LONG","levered":true,"returnPct":23.5,"points":47.1},
             "ouch":{...},"cleanSweeps":[8],"biggestClimber":{"teamId":8,"from":4,"to":1}},
   "ghost":{"points":6.0,"beatenBy":5,"teams":8},
   "matchupOfMonth":{"a":2,"b":5,"aPoints":12.1,"bPoints":11.8},
   "draft":{"steal":{"teamId":3,"ticker":"GE","round":6,"seasonReturnPct":18.2},"bust":{...}}}
  ```
- Schema (additive): `league_month_insights(league_id, month_index, ghost_points DOUBLE, computed_at)`, unique on `(league_id, month_index)`. The headlines are computed on read, which is cheap (under 5 ms in the spike).
- Optional: at `finalizeMonth`, log one activity line, "The March recap is out", through `league.log(...)`. That way it appears in the home agent's feed without touching their code.

**Frontend**
- Add `paths.recap(leagueId, month?)`, a route `/leagues/:id/recap/:month?` (lazy page `RecapPage.jsx`), and a link in the league nav "More" sheet.
- The page has:
  - a masthead ("The Alpha Draft Monthly · March 2027");
  - a headline list;
  - award cards (Call of the month, Ouch, Clean sweep, Biggest climber, Steal of the draft);
  - a ghost bar ("5 of 8 beat the market");
  - prev/next month arrows.
- Use the existing `fmtPts`/`fmtPct`, `EmptyState` (with no scored months: "The first recap arrives when <Month> is scored") and `Skeleton`.

**Edge cases**
- No scored months.
- A month with missing manual prices: show the recap only after a successful finalize.
- Ties: the same points share an award; list them both.
- Bots: name them normally, with the existing bot tag.
- Possessives ending in "s".
- At most one "regret" line.
- Fewer than 2 shorts: skip the shorts line.
- A one-team league isn't possible (6–10).

**Tests**
- JUnit for each pure helper. Fixed fixtures, including all-play ties and a perfect-month calculation with a short and the 2x on a negative move.
- A controller test (H2 in-memory) for 404 before scoring and 200 after `finalizeMonth`.
- A Vitest page test with a mocked service: renders the headlines, the empty state and month navigation.

**Touches:** new files, plus a hook in `SeasonService.finalizeMonth` (one call), `routes/paths.js`, `AppRoutes.jsx`, `lazyPages.js` and a `LeagueNav` More item.

### Brief B — Power rankings (#2)

**Scope.** A rankings card or tab beside standings.

**Backend**
- `GET /leagues/{id}/power-rankings?month=N` (default: latest scored):
  ```json
  {"month":2,"rows":[{"rank":1,"teamId":8,"name":"YOLO Capital","score":0.91,"seasonPoints":64.3,
    "lastMonthPoints":71.2,"allPlay":{"w":16,"l":5,"t":0},"move":1}],
   "ghost":{"seasonPoints":13.9}}
  ```
- Weights: 0.5 season percentile, 0.25 last month, 0.25 all-play win%. Ties go to season points, then team id.
- `move` = previous month's power rank − this rank, with 0 in the first month.
- Reuses `AllPlay` from Brief A. No schema.

**Frontend**
- `PowerRankingsPage.jsx` at `/leagues/:id/power`, or a "Power" toggle on the standings page if the home agent agrees.
- Each row: rank, ▲/▼ movement, team colour chip, all-play W-L, season and last-month points, plus a greyed market-ghost row.
- A short "How it's computed" disclosure.

**Edge cases:** before the first scored month, show an empty state ("Power rankings start after <first month> is scored"); one scored month (move = 0); teams joining or leaving don't happen mid-season.

**Tests:** unit tests for the weights and tie-breaks; a page render test.

**Touches:** new files, plus routes and paths, and the standings page link (home agent).

### Brief C — What-if report card and calls simulator (#3)

**Scope.** For any *scored* month of any team (calls are public after lock): a report card plus an interactive "flip it" simulator.

**Backend**
- `GET /leagues/{id}/teams/{teamId}/whatif/{month}`. The month must be scored or live; for the live month, use the latest closes and label it provisional.
  ```json
  {"month":2,"provisional":false,
   "picks":[{"ticker":"NEE","direction":"LONG","levered":false,"returnPct":-11.0,"points":-11.0}],
   "actual":37.2,"perfect":73.3,"autopilot":14.3,"callSkill":22.9,
   "bestFix":{"kind":"FLIP","ticker":"NEE","gain":22.1,"text":"calling NEE short"}}
  ```
- No schema. Visibility follows the rules in `CallService.viewFor`: own team always, others only after lock.

**Frontend**
- A `WhatIfCard.jsx` component on the team page (teams agent) and on the calls page for past months.
- It shows four numbers as a small bar: actual against perfect, plus autopilot.
- The simulator has per-row L/S toggles and a 2x radio, recalculates locally with `points()`, and has a "reset to my calls" button.

**Edge cases:**
- the levered stock missing;
- months before the stock was on the roster (after trades, use that month's call picks, never the current roster);
- a zero return;
- a perfect month (bestFix = null: "Nothing to fix. Perfect calls.").

**Tests:** pure-function unit tests mirroring the spike's (perfect, autopilot, flip against moving the 2x); a component test for toggling and re-scoring.

**Touches:** new endpoint in `LeagueController` (or a new `InsightsController`) and new component(s). The team-page mount point needs coordination with the teams agent.

### Brief D — Index changes and delisting safety (#4)

**Scope.** Keep the stock pool in line with the S&P 500 without breaking running leagues.

**Schema (additive)**
- `stocks.in_pool BOOLEAN DEFAULT TRUE`.
- `stocks.final_price NUMERIC NULL` and `stocks.final_price_date DATE NULL`.
- A new `stock_index_changes(id, ticker, name, kind ADD|REMOVE, detected_at, applied_at NULL, source)`.

**Backend**
- `IndexChangeService.check()`:
  - fetches `action=parse&page=List_of_S%26P_500_companies&prop=wikitext` (1 request);
  - parses the first table, reusing the regex from `docs/research/spikes/wikipedia_blurbs_spike.py` including the `{{BZX link|…}}` variant;
  - diffs against `stocks` where `in_pool=true`;
  - stores pending changes.
  - The UA must include a contact URL; this is the owner's choice of `app.wikipedia.user-agent`.
- Endpoints:
  - `POST /admin/index-changes/check` → `{added:[{ticker,name,sector}], removed:[{ticker,name,rosteredIn:[leagueIds]}]}`;
  - `POST /admin/index-changes/{id}/apply`: ADD inserts the stock via `StockService`, so validation rules still apply, and maps the GICS sector; REMOVE sets `in_pool=false`.
  - `PUT /admin/stocks/{ticker}/final-price {price, date}` for acquired or delisted stocks.
- Change these behaviours:
  - Draft and free-agent pools filter `in_pool=true`.
  - `EndOfDayPriceJob` still refreshes `in_pool=false` stocks while they are rostered in any active league.
  - `finalizeIfDue` and `finalizeMonth` treat a stock with a `final_price` as priced at that price for every later month boundary, instead of blocking.
  - Log a league activity line: "XYZ was delisted at $N; it scores 0% from here".

**Frontend:** an Admin page panel, "Index changes": a Check button, a list of pending changes with Apply, a "rostered in N leagues" warning on removals, and a final-price form.

**Edge cases:** ticker renames (show them as remove + add, and let the admin link them later); share-class tickers with dots (BRK.B, BF.B); the Wikipedia fetch failing (keep the old pool and show the error); sector mapping for new tickers (reuse the GICS names in `AllowedSectorRule`).

**Tests:**
- Parser unit test against a saved wikitext fixture: add a trimmed copy under `src/test/resources`, with no network in tests.
- Service tests for diff, apply and the `in_pool` filter.
- A regression test: `finalizeIfDue` closes the month when a rostered stock has `final_price` and no fresh close.

**Touches:** `model/Stock.java`, `StockService`, `EndOfDayPriceJob`, `SeasonService.finalizeIfDue`/`finalizeMonth`, `AdminPage.jsx`, and a new service and controller.

### Brief E — How to play and onboarding checklist (#5)

**Scope:** a static rules page plus a per-league "getting started" checklist.

**Backend:** none for v1. The checklist state is derived from data the league summary already has: joined? drafted? calls submitted for the open month? Dismissal is stored in `localStorage` (`ad.onboarding.dismissed.<leagueId>`).

**Frontend**
- `paths.howToPlay()` → `/how-to-play`, a public lazy page with 6 short sections:
  1. Leagues and bots
  2. The 6 spots
  3. Snake draft
  4. Monthly calls (long/short)
  5. The 2x pick
  6. Scoring, with a worked example: AAPL long +4% = +4, XOM short −6% with the 2x = +12.
- Link it from the landing page, the account menu and the empty states.
- `OnboardingChecklist.jsx` on league home: 4 steps with ticks and deep links (draft room, calls, standings), auto-hidden when complete, dismissible.

**Edge cases:** a league with no draft scheduled; a spectating non-member; a complete season (hide).

**Tests:** checklist states from mocked summaries; the page renders with all headings.

**Touches:** new files, plus `Landing.jsx`, `AccountMenu.jsx` (a link) and the league home mount (home agent).

### Brief F — Practice draft against bots (#6)

**Scope:** "Practice draft" creates a private throwaway league with you plus bots, drafts instantly or with a short clock, then shows a recap. It never starts a season.

**Schema (additive)**
- `leagues.practice BOOLEAN DEFAULT FALSE`.
- `leagues.expires_at TIMESTAMP NULL`.

**Backend**
- `POST /leagues/practice {size:6..10, pickSeconds:0|30|60}`: create the league (owner = the user, `practice=true`, `expires_at = now + 24h`), fill bots, start the draft immediately (`DraftService.startDraft`) and return `{leagueId}`.
- Exclude practice leagues from:
  - league lists (unless `?practice=true`);
  - trophies, career stats and profile counts;
  - `LeagueScheduler` season jobs (draft only);
  - email notifications.
- A scheduled job deletes expired practice leagues through `LeagueDeletionService`.
- Limit to 1 live practice draft per user.

**Frontend**
- A "Practice draft" button on the leagues page and on league home before draft day.
- It reuses the draft room page with a "Practice" banner and a "Start over" action.
- At the end it shows the drafted roster and a "Draft for real" link back.

**Edge cases:**
- the pick clock at 0 (bots pick instantly, the human has no clock);
- leaving mid-draft (it's resumable until it expires);
- stock uniqueness is per league, so it is fine;
- never send emails.

**Tests:** service tests (creation, bots filling seats, exclusion from lists and trophies, expiry cleanup); a frontend banner test.

**Touches:** `League.java`, `LeagueService`, `DraftService` (no logic change), `LeagueScheduler`, `LeagueDeletionService`, `LeaguesPage.jsx` and the draft page (draft agent). **Build after the draft room merges.**

### Mini-briefs (quick wins)

- **G. Achievements (#7).**
  - Add `Badges` to Brief A's helpers and `GET /leagues/{id}/teams/{teamId}/badges` → `[{id,label,desc,month}]`, plus career totals on the profile later.
  - Start with the five spike badges.
  - Show chips on the team page and in recap awards.
- **H. Calendar export (#8).**
  - Port `docs/research/spikes/league-calendar.mjs` to `frontend/src/utils/leagueCalendar.js`, keeping its checks as Vitest tests.
  - Add an "Add to calendar" button on league home that makes a Blob download `alpha-draft-<league>.ics`.
  - It needs `draftAt`, `firstMonth` and `seasonMonths` from the league summary. No backend.
- **I. PWA (#9).**
  - Add `frontend/public/manifest.webmanifest`: `name`, `short_name` "Alpha Draft", `start_url "/"`, `display "standalone"`, `background_color` `#0c1a14`, `theme_color` `#0f2018`, icons at 192/512 plus a maskable 512.
  - Add `apple-touch-icon` (180), plus `<link rel="manifest">` and `<meta name="apple-mobile-web-app-capable">` in `index.html`.
  - No service worker in v1, which avoids cache-staleness bugs.
- **J. Contrast (#10).** Swap the six token values in the table under #10 in `frontend/src/index.css`.
