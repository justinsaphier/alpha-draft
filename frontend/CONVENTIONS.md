# Frontend conventions

How the Alpha Draft frontend fits together, so a new page looks and behaves like the rest.
It uses React 19 function components and hooks, plain JavaScript (no TypeScript), react-router v7 and Vite.

## Where things live

| Folder | What goes there |
| --- | --- |
| `src/routes/` | The route table (`AppRoutes.jsx`), `paths.js`, guards, the league layout and page titles |
| `src/pages/` | One component per screen. Heavy ones load lazily through `routes/lazyPages.js` |
| `src/components/layout/` | The shell: header, league switcher, account menu, league tabs and the phone tab bar |
| `src/components/ui/` | Shared states: `Skeleton`, `EmptyState`, `ErrorState`, `ComingSoon` and `ErrorBoundary` |
| `src/services/` | Backend calls. Only `api.js` calls `fetch` |
| `src/auth/`, `src/leagues/` | The session (`useAuth()`) and the player's league list (`useLeagueList()`) |
| `src/styles/` | One stylesheet per feature. The tokens live in `src/index.css` |
| `src/test/` | Test helpers |

## Routes and links

- Every screen has a URL. Add the route to `AppRoutes.jsx` and a builder to `paths.js`, then link only
  through `paths`, for example `<Link to={paths.standings(leagueId)}>` or
  `navigate(paths.team(leagueId, teamId))`. Never write `/leagues/...` by hand.
- Wrap a page in `<Screen title="…">`, or in `<LeagueScreen page={…} title="…">` inside a league. Both
  set the tab title (for example "Standings · Tulane Trading Club · Alpha Draft") and show a skeleton
  while the page's code loads.
- Give each page exactly one `<h1>`. After a navigation, focus moves to it, so screen readers announce
  the new page. Don't add a `<main>`, because the shell already has one.
- Put state someone might share or bookmark in the URL with `useSearchParams`, as Compare does with
  `?a=&b=`.
- Use links to go somewhere and buttons to do something. Mark the current tab with
  `aria-current="page"`.
- Put signed-in routes under `<RequireAuth>`. A visitor who opens one goes to `/` and returns to the
  page after signing in. Admin-only routes go under `<RequireAdmin>`.

## League pages

- `LeagueScreen` gives the page the props `leagueId`, `token` and `onUnauthorized`.
  `useLeagueContext()` also gives `league` (its card from `GET /leagues`), `canManage` and
  `reloadLeagues()`. Call `reloadLeagues()` after anything that changes the list, such as joining,
  creating or renaming a league.
- Hide commissioner-only controls unless `canManage` is true. Today only site admins can manage a
  league. Once the backend sends `canManage` on league cards, commissioners get it too
  (see `canManageLeague` in `routes/leagueSections.js`).

## Talking to the backend

- Add a function to a service that uses `call(path, { method, token, body, signal })`. It returns the
  parsed JSON (`null` for a 204) or throws `ApiError(status, message, fieldErrors)`. The message is
  already written for players, so show it as it is.
- GET requests retry for about a minute while the free server wakes up, and the "Waking up the
  server" banner shows by itself. Other methods never retry, because a POST sent twice could make two
  picks.
- Don't handle a 401 yourself. Any 401 on a request that carries a token signs the player out and
  remembers the page. The sign-in form then says "Your session expired."

## Sessions

- `useAuth()` gives `{ isSignedIn, user, token, userId, isAdmin, signIn, signUp, updateSession }`.
  To sign out, use `useSignOut()` from `routes/`. It also forgets the remembered page and says goodbye.
- When an endpoint returns a new session (`{ token, email, role, userId }`), as a password change does,
  pass the result to `updateSession(result)`. A `null` result, the 204 from an older backend, keeps
  the current session.
- Tokens refresh themselves through `POST /auth/refresh` once fewer than 7 days are left.

## Feedback and states

- When an action finishes, show a toast: `toast.success('Calls saved.')` from `useToast()`, or
  `toast.error(...)`. For an "Undo" button, use `toast.info('Pick saved.', { action: { label, onClick } })`.
  Show an error about a form field next to the field, with `role="alert"`.
- While loading, show `<PageSkeleton/>`, or `<Skeleton/>` and `<SkeletonText/>` for part of a page,
  rather than bare "Loading…" text.
- When there is nothing yet, use `<EmptyState title action>` and say what to do next. When a load
  failed, use `<ErrorState message={error} onRetry={reload}/>`. For a screen with a URL but no
  features yet, use `<ComingSoon>`.
- If one route crashes, it shows a recovery screen and the rest of the app keeps working.

## Styling

- Use the tokens (`var(--surface)`, `--text`, `--muted`, `--accent`, `--border`, `--radius`, …), never
  raw colours, so both themes work. Check every change in light and dark.
- Put new styles in `src/styles/<feature>.css` and import them from the component that uses them. The
  shell is in `shell.css`, the shared states are in `ui.css`, and `App.css` holds the older page styles.
- Phones are `max-width: 720px`. Touch targets must be at least 44px, and nothing may scroll sideways
  at 360px. The bottom tab bar already has space reserved for it.
- Mark visual-only text with `aria-hidden="true"`, and add text for screen readers only with
  `.sr-only`.
- Write short comments that say why, in plain English. Files that export components export only
  components, so fast refresh works. Contexts live in `context.js` and hooks in `useX.js`.
  `npm run lint` must stay free of new warnings.

## Tests

- Tests use Vitest and Testing Library on jsdom (`npx vitest run`). They never call a real backend.
  Mock the service with `vi.mock`, or `globalThis.fetch` with `vi.spyOn`.
- `renderWithRouter(ui, { route, path, session })` renders inside a router with the auth and toast
  providers. `session` starts signed in, `path` makes `useParams` work, and `currentLocation()` gives
  the current address.
- `renderApp({ route, session })` renders the whole app. To test routing on its own, mock
  `routes/lazyPages.js`, as `routes/AppRoutes.test.jsx` does.
- For retries and timeouts, use `vi.useFakeTimers()` and `vi.advanceTimersByTimeAsync`.

## Deploying

Every path must serve `index.html`. On the Render static site, add a rewrite rule: source `/*`,
destination `/index.html`, action Rewrite. Without it, a refresh on `/leagues/3/draft` shows a 404.
