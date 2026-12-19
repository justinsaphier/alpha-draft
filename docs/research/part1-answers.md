# R&D Part 1: answers the team needs now

Researched 2026-12-18 by the R&D agent (branch `polish/rnd`). Each answer starts with a recommendation, followed by the evidence and links. Nothing here touched Supabase, the live site, Twelve Data or Finnhub with a key, and no email was sent.

---

## a. Password-reset email in production

**Recommendation.** Send email over an HTTPS email API, not SMTP. Use **Brevo's transactional API** as the primary path, because it is free, allows 300 emails a day, and needs no domain. Use **Resend plus a cheap domain** as the fallback and upgrade path. The current `EmailNotifier` sends through Spring's `JavaMailSender` over SMTP, which **will time out on Render's free plan**, so it needs an HTTP sender for production.

### Findings
- **Render free blocks SMTP.** Render's changelog of 2025-09-16 says free web services block outbound traffic to ports 25, 465 and 587, enforced in all regions by 2025-09-26. The outbound-connections docs say port 25 is blocked on every plan, 465 and 587 are blocked on free web services, and free services "must use a provider's REST API". HTTPS on port 443 is fine. A blocked connection *times out* rather than failing fast, which looks like a credentials problem.
  - https://render.com/changelog/free-web-services-will-no-longer-allow-outbound-traffic-to-smtp-ports
  - https://render.com/docs/outbound-connections
- That rules out **Gmail SMTP with an app password** on Render free, although it still works for local development. Gmail allows about 500 a day on personal accounts (https://developer.nylas.com/docs/cookbook/email/gmail-smtp-settings/).

| Provider | Free tier | Send to anyone without owning a domain? | HTTP API | Notes |
|---|---|---|---|---|
| **Brevo** | 300/day, forever | **Yes, in practice.** You verify a single sender (for example the owner's Gmail). Brevo can't authenticate free-mail domains, so it rewrites the From to `…@<id>.brevosend.com` and signs it itself. Brevo calls this a stopgap, but mail is delivered. | `POST https://api.brevo.com/v3/smtp/email`, header `api-key` | Some new accounts must ask support to activate transactional sending (1–2 business days), and some guides say a verified domain is needed for that. **This is the main risk.** |
| **Resend** | 3,000/month, 100/day, 3 domains | **No.** `onboarding@resend.dev` can only send to the account owner's own address. | Yes, the simplest one | The best developer experience once there is a domain. |
| **Mailjet** | 6,000/month, 200/day | Yes, with a single verified address. A `@gmail.com` From is not DMARC-aligned; gmail.com's DMARC policy is `p=none` (checked by DNS lookup), so it is delivered but may land in spam. | `POST https://api.mailjet.com/v3.1/send` | A workable no-domain fallback. |
| **SendGrid** | **No free plan since 2025.** Only a 60-day trial. | n/a | Yes | Not suitable. |
| **Postmark** | 100/month | **No.** Public domains such as Gmail are refused as senders. | Yes | Too small anyway. |

Sources:
- Brevo: https://www.brevo.com/free-smtp-server/, https://developers.brevo.com/docs/send-a-transactional-email, https://help.brevo.com/hc/en-us/articles/16045394674066 (the brevosend.com replacement), https://help.brevo.com/hc/en-us/articles/115000188150 (activation)
- Resend: https://resend.com/docs/knowledge-base/what-is-resend-pricing, https://resend.com/docs/knowledge-base/403-error-resend-dev-domain
- Mailjet: https://www.mailjet.com/pricing/
- SendGrid: https://www.twilio.com/en-us/changelog/sendgrid-free-plan
- Postmark: https://postmarkapp.com/blog/why-cant-i-use-gmail-address

### What the owner must do (Brevo)
1. Create a free Brevo account, then go to **Senders, domains & dedicated IPs → Senders → Add sender**, using their own address, and confirm the code sent to it.
2. Go to **SMTP & API → API keys → Generate**.
3. In Render's environment settings, set `BREVO_API_KEY`, `MAIL_FROM` (the verified address), `MAIL_FROM_NAME=Alpha Draft` and `APP_BASE_URL`, the frontend URL that reset links point to.
4. Send a test reset to two outside addresses, for example Gmail and Outlook. If the dashboard says transactional sending isn't activated, open a support ticket.

### What the code needs (for the email agent)
- Split the sender behind the existing `Notifier` interface into three:
  - `LogNotifier` when nothing is configured;
  - `SmtpNotifier` for local Gmail or Mailpit;
  - `HttpApiNotifier` using a Spring `RestClient` against the Brevo endpoint, with a 10-second timeout.
- Choose between them with `app.mail.provider=log|smtp|brevo`.
- Send **asynchronously** (`@Async` or a small executor) so the forgot-password request returns immediately, and keep the existing always-200 response.
- Rate-limit reset requests, for example at most 3 per email per hour, so the 300/day quota can't be drained.

### Fallback and upgrade
- A domain costs about $10 a year. Add Resend (3,000/month), or authenticate the domain inside Brevo so there is no brevosend rewrite.
- With no domain at all, Mailjet's API with a single verified sender also works, with weaker deliverability.

---

## b. Company blurbs for ~503 S&P 500 stocks

**Recommendation.** Build a **dataset at build time** from Wikipedia and commit it as `skeleton/src/main/resources/stock-blurbs.json`, containing ticker, Wikipedia title, short description and a 2-sentence blurb. Load it into new nullable columns on `stocks`, or read it from the classpath.
- **Map ticker to article** using the links on Wikipedia's **"List of S&P 500 companies"** page. That is one request for all 503, and it is what our `starter-stocks.txt` was derived from. Fall back to the search API for the few misses.
- **Fetch the text** with the action API in **batches of 20** (`prop=extracts|description`), which is 26 requests in total.
- **Show** the Wikidata `description` as a tagline (CC0, so no attribution is needed) and the extract as the blurb, with a "From Wikipedia" link and a CC BY-SA 4.0 notice.
- **Refresh** by re-running the script each quarter, or when the index changes.

### What I tested (spike: `docs/research/spikes/wikipedia_blurbs_spike.py`, 67 requests, run 2026-12-18)
- **20 tricky tickers**: share classes, one-letter tickers, "(The)" names and ambiguous names. Each mapping method was scored on how many of the 20 it got right.

| Mapping method | Correct | Failures |
|---|---|---|
| Our `starter-stocks.txt` name used as the title (naive) | **11/20 (55%)** | `Alphabet Inc. (Class A)`, `Fox Corporation (Class A)`, `News Corp (Class A)`, `Cooper Companies (The)`, `Home Depot (The)` and `Mosaic Company (The)` all 404. `Amazon` lands on a disambiguation page. |
| Search API, top hit for "<name> company" | **18/20 (90%)** | `T` (AT&T) → *T-Series (company)*; `ON` (ON Semiconductor) → *TSMC*. Plausible-looking wrong answers are the worst kind. |
| **Link in the ticker's row on "List of S&P 500 companies"** | **20/20 (100%)** | none |
| Wikidata, ticker property P249 qualifying P414 (NYSE/Nasdaq), one SPARQL query | 20/20 include the right item, but **ambiguous** | GOOGL returns *Alphabet* **and** *Google*; FOXA returns *Fox Corp* **and** *21st Century Fox*; NWSA returns *News Corp* **and** *News Corporation*. Old tickers stay on historical items, so it needs end-date filtering. |

- **Full run over all 503 stocks** using the list-page mapping:
  - **500/503 were mapped** from the list page.
  - After fixing two bugs the spike surfaced, **499 returned a real company extract**, a hit rate of about 99%. The bugs were a `{{BZX link|CBOE}}` template variant the parser missed, and two tickers that redirect to the same article (FDXF and FDX → *FedEx*).
  - The misses:
    - **AES** and **TECH** are no longer on Wikipedia's current constituents list. Our list was fetched on 2026-11-17, so **the stock pool goes stale as the index changes**, and an admin "index changes" task is needed.
    - **PODD**: the list links to *Insulet Corporation*, a red link. The search fallback fixes it.
  - Only 1 of 498 extracts didn't read like a company description: Reddit's is *"social news and discussion site"*. It is still correct.
  - Extract length: median 351 characters, 90th percentile 532, maximum 1,049. Use the first 2 sentences, capped at about 280 characters, and the description (for example *"American chemical company"*) as the tagline.
- **Rate limits (learned the hard way).** Wikimedia now allows only **10 requests/min for clients whose User-Agent has no contact info**, and 200/min with a compliant UA that includes an email or URL. The first run got an HTTP 429 at once. The production script or backend must send a UA with the project's contact URL, which is the owner's choice. A batched build-time fetch at 10/min still takes only about 3 minutes.
  - https://www.mediawiki.org/wiki/Wikimedia_APIs/Rate_limits
  - https://foundation.wikimedia.org/wiki/Policy:User-Agent_policy

### Other sources compared
- **Finnhub `/stock/profile2`** has **no description field**; see (c). It is useful for logo, industry and market cap only.
- **Wikidata.** It has a ticker property (P249, used as a qualifier on P414) and short CC0 descriptions, but no paragraph-length blurb, and historical items make the mapping ambiguous (see above). https://www.wikidata.org/wiki/Property:P249
- **A hand-curated static dataset.** It would have the best tone, but writing 503 blurbs is a lot of work. Use it only as an override for the handful we want to rewrite.

### Licence
- Wikipedia text is **CC BY-SA 4.0**. Attribute it with a hyperlink to the article, include a licence notice or link, and if we edit the text (truncating is fine; rewording counts as an adaptation), say so and keep that text under CC BY-SA. https://en.wikipedia.org/wiki/Wikipedia:Reusing_Wikipedia_content
- The Wikidata `description` is CC0.
- **Don't use the REST API's `thumbnail`.** Many company logos are non-free on English Wikipedia.
- On the card, show: *"From Wikipedia · CC BY-SA 4.0"*, linking to `https://en.wikipedia.org/wiki/{title}`.

### Why build time rather than runtime fetch plus cache
- **It matches the README rule** that the live app never calls outside APIs on the critical path.
- **It works offline,** in demo mode and in H2 tests.
- **No cold-start fetch,** and no User-Agent or rate-limit concerns on Render.
- **The text barely changes.**
- **It's small:** about 200 KB of JSON.
- A runtime fallback (fetch plus DB cache for a ticker the dataset lacks, using the REST summary endpoint) is optional.

---

## c. Recent headlines (Finnhub `/company-news`)

**Recommendation.** Fetch news **lazily, per stock, when a card opens**, cache it in the database for 6 hours, and store and show only the *headline, source, time and link*. Always show a "More news" link-out. **Flag Finnhub's terms to the owner before launch** (see below).

### Findings
- **Endpoint.** `GET /api/v1/company-news?symbol=AAPL&from=YYYY-MM-DD&to=YYYY-MM-DD`. It returns an array of `{category, datetime (unix seconds), headline, id, image, related, source, summary, url}`, and covers **North American companies only**. This is from Finnhub's public OpenAPI spec, https://finnhub.io/static/swagger.json, downloaded and inspected.
- **Free plan.** Finnhub's pricing page lists Company News as "1 year and real-time updates" on free, against 20 years on paid. The free plan has 60 calls/min, a global cap of 30 calls/second, and 50 WebSocket symbols.
  - https://finnhub.io/pricing (JS-rendered; the figures are corroborated by https://nexusfi.com/d/data-providers/finnhub/)
  - The 30/s cap is in the terms: https://finnhub.io/terms-of-service
  - **Not verified with a key.** The owner should make one test call with the real key.
- **`/stock/profile2`**, the free version of the profile, returns `country, currency, exchange, name, ticker, ipo, marketCapitalization, shareOutstanding, logo, phone, weburl, finnhubIndustry`. It has **no description text**, so it can't supply blurbs. It is useful for logo, industry, market cap and website.
- **Terms (important).** Finnhub's terms say: *"You hereby agree to not redistribute or share access to data or derived results from the data obtained from Finnhub with anyone or any 3rd party without written approval from Finnhub. All plan listed on Finnhub website is strictly for personal use unless explicitly stated otherwise."* They also say data must be deleted when a subscription ends.
  - A multi-user app showing Finnhub news, or live prices, to other league members is technically sharing.
  - Low risk for a private class project, but the owner should know. Options: email Finnhub for written approval for a non-commercial student project, or keep news as a link-out only.
  - The same applies to the live-price WebSocket work already in flight.

### Caching strategy for a tiny app
- Add table `stock_news(ticker PK, fetched_at, items_json)`, holding at most 5 items from the last 7 days with `headline, source, url, datetime`. Don't store `summary` or `image`, which keeps the redistributed content to a minimum.
- `GET /api/stocks/{ticker}/news`:
  - if the cached copy is less than 6 hours old, serve it;
  - otherwise fetch from Finnhub, store and serve, with one in-flight fetch per ticker;
  - on error or a 429, serve the stale copy marked `stale:true`;
  - with no key configured, return `[]` with `linkOut` only.
- Use a token bucket of 30 calls/min for all REST calls, half the free limit.
- **Never prefetch all 503 stocks.** In the draft room, prefetch only the stock under the cursor and the top 5 in the queue.
- Worst case is about 503 × 4 refreshes a day ≈ 2,000 calls a day, far under 60/min. Realistically it is tens a day.
- The link-out fallback is `https://finance.yahoo.com/quote/{ticker}/news` and needs no data at all.

---

## d. Trades and roster moves: what ESPN, Yahoo and Sleeper do, and what Alpha Draft should do

### How the big three handle it
- **ESPN.**
  - Trade review options are 1 day (the default), 2 days, 3 days or none.
  - The review is either a **league vote**, where 4 of 10 managers veto it and if too few vote it goes through, or a **League Manager veto** inside the review window.
  - The commissioner can push a trade through early, and vetoes must happen before the trade deadline.
  - Waivers are standard rolling priority or FAB. Unclaimed players become first-come free agents after the waiver period, which defaults to 1 day.
  - Sources: https://support.espn.com/hc/en-us/articles/360000071412-Trade-Review, https://support.espn.com/hc/en-us/articles/115003850331-Trade-Deadline, https://support.espn.com/hc/en-us/articles/360000041152-Waivers-Overview, https://support.espn.com/hc/en-us/articles/360000066231-Free-Agent-Budget-FAB
- **Yahoo.**
  - Public and private leagues default to league-vote vetoes.
  - Private leagues can switch to **Commissioner Trade Review**, where only the commissioner can overturn a trade.
  - Waivers default to a continual rolling list with a 1–2 day waiver time, optionally FAB with rolling-list tiebreaks.
  - Sources: https://help.yahoo.com/kb/SLN6613.html, https://help.yahoo.com/kb/fantasy-football/sln7223.html, https://help.yahoo.com/kb/SLN6785.html
- **Sleeper.**
  - **No league-vote veto at all.** Only the commissioner can cancel, inside a review period set in league settings, and can also process a trade immediately.
  - Trades process at midnight PT after the review period.
  - Players who already played that week stay with the old team until next week, which is the same idea as our month lock.
  - Waivers are rolling (the default), reverse standings, or FAAB with a $100 default budget.
  - Sources: https://support.sleeper.com/en/articles/4702096-trading-details, https://support.sleeper.com/en/articles/9656662-what-types-of-waivers-do-you-support
- **On league votes.** Commentary from FantasyAlarm and FanGraphs argues that league votes cause drama, and that a commissioner decision is cleaner. With bots filling seats, a league vote doesn't work for us anyway.

### Verdict on the manager's draft

| Draft rule | Keep or change | Why |
|---|---|---|
| Same-spot swaps | **Keep**, and allow multi-stock trades later (for example 2-for-2) as long as each side gives the same set of spots | This keeps every roster sector-balanced. 1-for-1 is enough for v1. |
| Effective from the next unlocked month | **Keep**, and fix the timing: work out the effective month **when the trade is accepted**, and show it on the offer ("takes effect in February") | If the review window would end after next month's lock, the trade lands a month later. Showing this up front avoids surprise. |
| *(new)* Calls follow the spot | **Add** | When stocks swap in spot S, the incoming stock takes the outgoing stock's call for the next month, direction and 2x, on both sides. No sheet becomes invalid, and a traded-away levered pick can't leave a team without a 2x. Owners can still edit until the lock. |
| Optional 24 h commissioner veto | **Keep. Default off for friend leagues; no league vote.** | Matches Sleeper and Yahoo-private. Bots can't vote. The commissioner can't review their *own* trades: those auto-approve after 24 h and show in the activity feed. Offers expire at the next lock or after 72 h, and accepting one offer cancels other pending offers involving the same stocks. |
| Deadline before the last month | **Keep**: no trade may take effect in the final month, and trades are off for seasons of 2 months or fewer | This stops "dump" trades once the race is decided, and short seasons have no room. |
| First-come free-agent adds, drop a same-spot stock, effective next month | **Change slightly**: undrafted stocks stay first-come, but **a dropped stock goes on 48 h waivers**, where claims resolve to the worst-ranked claimant | First-come only rewards whoever is online first. Waivers on drops stop a friend from dropping a stock exactly when a buddy is ready to grab it, the classic reason ESPN and Yahoo use waivers, and give trailing teams a catch-up edge. With about 440 undrafted stocks, true contention is rare, so full FAAB is overkill. |
| Monthly move limit | **Keep: 1 add per team per month by default, commissioner setting 0–3. Trades don't count.** | Keeps calls the main skill. |
| Bots auto-respond | **Keep**, using a *transparent* rule | Accept a same-spot 1-for-1 only if the incoming stock's trailing 3-month return is at least the outgoing one's ("momentum bot"), and answer instantly. Allow at most 1 offer per human per bot per month, so humans can't probe. Bots never initiate in v1. Add a commissioner toggle, "Bots don't trade". |

### Data-model warning for the trades agent (from reading the code)
- `SeasonService.rosterStocks()` takes "every stock drafted in the league" from `league_draft_picks`, and `finalizeMonth` and `startSeason` save `PriceSnapshot`s **only for those stocks**.
  - A free-agent add would never get a month-start or month-end price, so it couldn't be scored.
  - Rewriting `DraftPick.teamId` on a trade would also rewrite the draft board's history.
- Recommendation: **keep `league_draft_picks` as the immutable draft record.** Add a new table `league_roster_slots(team_id, spot_id, stock_id, ticker, from_month, to_month NULL)`, seeded from the draft when the season starts, together with `league_transactions`.
  - Have `rosterStocks(leagueId, month)` read the slots that are active in that month.
  - Have the snapshot capture include stocks that are active in month M **or pending for M+1**.
  - Scoring already reads `league_call_picks` by `(teamId, monthIndex, ticker)`, so past months stay correct.
