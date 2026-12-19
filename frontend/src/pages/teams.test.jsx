import { act, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { API_BASE_URL } from '../services/api.js';
import { currentLocation, renderWithRouter } from '../test/renderWithRouter.jsx';
import CallsPage from './CallsPage.jsx';
import ComparePage from './ComparePage.jsx';
import TeamPage from './TeamPage.jsx';

vi.mock('../components/charts/SeasonChart.jsx', () => ({ default: () => <p>Season chart</p> }));

const SESSION = { token: 't', email: 'alex@example.com', role: 'PLAYER', userId: 4 };
const soon = (hours) => new Date(Date.now() + hours * 3600000 + 30000).toISOString();

// Three months: Jan is final, Feb is live and Mar is open. Alex traded AAPL for NVDA from March on,
// so this month's roster (what the league summary shows) is not the one March's calls are for.
const summary = (changes = {}) => ({
  id: 3,
  name: 'Test League',
  status: 'IN_SEASON',
  currentMonth: 1,
  monthLabels: ['Jan 2027', 'Feb 2027', 'Mar 2027', 'Apr 2027'],
  teams: [
    { id: 1, name: 'Alex United', color: '#111111', bot: false, ownerId: 4 },
    { id: 2, name: 'Blake Capital', color: '#222222', bot: false, ownerId: 5 },
    { id: 9, name: 'Robo Picks', color: '#333333', bot: true, ownerId: null },
  ],
  myTeam: { id: 1, name: 'Alex United', roster: [{ ticker: 'AAPL', name: 'Apple', spot: 1 }, { ticker: 'XOM', name: 'Exxon', spot: 4 }] },
  myRequest: null,
  ...changes,
});

const standings = [
  { rank: 1, teamId: 2, name: 'Blake Capital', color: '#222222', bot: false, monthly: [12.5], live: 4, total: 12.5, best: 12.5 },
  { rank: 2, teamId: 1, name: 'Alex United', color: '#111111', bot: false, monthly: [6], live: 3, total: 6, best: 6 },
  { rank: 3, teamId: 9, name: 'Robo Picks', color: '#333333', bot: true, monthly: [-2], live: 1, total: -2, best: -2 },
];

const pick = (ticker, spot, changes = {}) => ({
  ticker,
  name: `${ticker} Inc.`,
  sector: 'Any',
  direction: 'LONG',
  levered: false,
  price: 110,
  startPrice: null,
  endPrice: null,
  spot,
  spotLabel: spot === 1 ? 'Tech' : 'Energy',
  returnPct: null,
  points: null,
  return1m: 2.5,
  replaces: null,
  ...changes,
});

const sheet = (month, changes = {}) => ({
  month,
  label: summary().monthLabels[month],
  editable: true,
  submitted: false,
  note: null,
  levered: 'XOM',
  locked: false,
  state: 'UNTOUCHED',
  carriedOver: false,
  savedAt: null,
  locksAt: soon(76),
  finished: false,
  picks: [pick('NVDA', 1, { replaces: 'AAPL' }), pick('XOM', 4, { direction: 'SHORT', levered: true })],
  ...changes,
});

const finishedJan = (changes = {}) =>
  sheet(0, {
    editable: false,
    submitted: true,
    locked: true,
    state: 'LOCKED',
    finished: true,
    picks: [
      pick('AAPL', 1, { startPrice: 100, endPrice: 110, return1m: null }),
      pick('XOM', 4, { startPrice: 100, endPrice: 102, direction: 'SHORT', levered: true, return1m: null }),
    ],
    ...changes,
  });

const liveFeb = () =>
  sheet(1, {
    editable: false,
    submitted: true,
    locked: true,
    state: 'LOCKED',
    picks: [
      pick('AAPL', 1, { startPrice: 100, price: 105, return1m: null }),
      pick('XOM', 4, { startPrice: 100, price: 101, direction: 'SHORT', levered: true, return1m: null }),
    ],
  });

const whatIf = (changes = {}) => ({
  month: 0,
  label: 'Jan 2027',
  provisional: false,
  picks: [
    { ticker: 'AAPL', name: 'Apple', direction: 'LONG', levered: false, startPrice: 100, endPrice: 110, returnPct: 10, points: 10 },
    { ticker: 'XOM', name: 'Exxon', direction: 'SHORT', levered: true, startPrice: 100, endPrice: 102, returnPct: 2, points: -4 },
  ],
  actual: 6,
  perfect: 22,
  allLong: 14,
  callSkill: -8,
  bestFix: { kind: 'MOVE_2X', ticker: 'AAPL', gain: 12, text: 'putting the 2x on AAPL' },
  ...changes,
});

const month = (index, changes = {}) => ({
  month: index,
  label: summary().monthLabels[index],
  points: null,
  live: false,
  finished: false,
  callsVisible: false,
  ...changes,
});

const team = (changes = {}) => ({
  id: 2,
  name: 'Blake Capital',
  color: '#222222',
  bot: false,
  status: 'ACCEPTED',
  mine: false,
  owner: { userId: 5, name: 'Blake Chen' },
  leagueStatus: 'IN_SEASON',
  currentMonth: 1,
  rank: 1,
  teamCount: 3,
  seasonPoints: 12.5,
  livePoints: 4,
  months: [
    month(0, { points: 12.5, finished: true, callsVisible: true }),
    month(1, { points: 4, live: true, callsVisible: true }),
    month(2),
    month(3),
  ],
  rosterMonth: 1,
  rosterLabel: 'Feb 2027',
  roster: [
    { spot: 1, spotLabel: 'Tech', ticker: 'NVDA', name: 'Nvidia', sector: 'Technology', price: 100, draftRound: 1, draftOverall: 3, source: 'DRAFT', sinceLabel: null },
  ],
  moves: [{ month: 2, label: 'Mar 2027', spot: 1, spotLabel: 'Tech', out: 'NVDA', outName: 'Nvidia', in: 'AAPL', inName: 'Apple' }],
  ...changes,
});

// A pretend backend, as in trades.test.jsx: routes maps "METHOD /path" to a body, a Response, or a
// function of the request body.
let routes;
let sent;
const json = (status, body) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

beforeEach(() => {
  window.localStorage.clear();
  sent = [];
  routes = {
    'GET /leagues/3': summary(),
    'GET /leagues/3/standings': standings,
    'GET /leagues/3/calls/0': finishedJan(),
    'GET /leagues/3/calls/1': liveFeb(),
    'GET /leagues/3/calls/2': sheet(2),
    'GET /leagues/3/teams/1/whatif/0': whatIf(),
    'GET /leagues/3/teams/2/whatif/0': whatIf(),
    'GET /leagues/3/teams/1/calls/0': finishedJan(),
    'GET /leagues/3/teams/2/calls/0': finishedJan(),
    'GET /leagues/3/teams/1/calls/1': liveFeb(),
    'GET /leagues/3/teams/2/calls/1': liveFeb(),
    'GET /leagues/3/teams/2': team(),
    'PUT /leagues/3/calls/2/draft': (body) =>
      sheet(2, {
        state: 'DRAFT',
        levered: body.levered,
        picks: sheet(2).picks.map((p) => ({ ...p, direction: body.directions[p.ticker], levered: body.levered === p.ticker })),
      }),
    'POST /leagues/3/calls/2/submit': sheet(2, { state: 'SUBMITTED', submitted: true }),
  };
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, options = {}) => {
    const key = `${options.method ?? 'GET'} ${String(url).slice(API_BASE_URL.length)}`;
    const body = options.body ? JSON.parse(options.body) : null;
    sent.push({ key, body });
    const found = typeof routes[key] === 'function' ? routes[key](body) : routes[key];
    if (found instanceof Response) return found.clone();
    return found === undefined ? json(404, { message: `No ${key}` }) : json(200, found);
  });
});

afterEach(() => {
  vi.restoreAllMocks();
  vi.useRealTimers();
});

const sentTo = (key) => sent.filter((request) => request.key === key);
const calls = (route = '/') => renderWithRouter(<CallsPage leagueId={3} token="t" />, { route, session: SESSION });
const teamPage = (query = '', id = 2) =>
  renderWithRouter(<TeamPage leagueId={3} token="t" />, {
    route: `/leagues/3/teams/${id}${query}`,
    path: '/leagues/:leagueId/teams/:teamId',
    session: SESSION,
  });
const compare = (query = '') => renderWithRouter(<ComparePage leagueId={3} token="t" />, { route: `/${query}`, session: SESSION });
const pressed = (group, name) => within(group).getByRole('button', { name }).getAttribute('aria-pressed');

describe('My calls', () => {
  it("lists the open month's own roster after a trade, not this month's", async () => {
    calls();
    const nvda = await screen.findByRole('group', { name: 'Call for NVDA' });
    expect(pressed(nvda, /Long/)).toBe('true');
    expect(screen.getByRole('link', { name: 'NVDA' })).toHaveAttribute('href', '/leagues/3/stocks/NVDA');
    expect(screen.getByText(/replacing AAPL/)).toBeInTheDocument();
    expect(screen.queryByRole('group', { name: 'Call for AAPL' })).toBeNull();
    expect(screen.getByRole('radio', { name: '2x on XOM' })).toBeChecked();
    expect(screen.getByRole('heading', { name: 'Mar 2027: Carried over from Feb 2027' })).toBeInTheDocument();
    expect(screen.getByText(/Locks in 3d 4h/)).toBeInTheDocument();
  });

  it('shows a past month with the stock held then, its points and the report card', async () => {
    calls('/?month=1');
    const table = await screen.findByRole('table', { name: 'Jan 2027 calls and points' });
    expect(within(table).getByRole('link', { name: 'AAPL' })).toBeInTheDocument();
    expect(within(table).queryByText('NVDA')).toBeNull();
    expect(within(table).getByRole('row', { name: /Total/ })).toHaveTextContent('+6.0');
    expect(screen.queryByRole('button', { name: /Submit/ })).toBeNull();
    expect(await screen.findByText('putting the 2x on AAPL')).toBeInTheDocument();
  });

  it('keeps the chosen month in the address', async () => {
    calls();
    fireEvent.click(await screen.findByRole('button', { name: /Feb 2027/ }));
    expect(currentLocation()).toBe('/?month=2');
    const table = await screen.findByRole('table', { name: 'Feb 2027 calls and points' });
    expect(within(table).getByRole('row', { name: /Total so far/ })).toHaveTextContent('+3.0');
  });

  it('saves changes once the player pauses, then submits them', async () => {
    calls();
    const nvda = await screen.findByRole('group', { name: 'Call for NVDA' });
    vi.useFakeTimers();
    fireEvent.click(within(nvda).getByRole('button', { name: /Short/ }));
    fireEvent.click(screen.getByRole('radio', { name: '2x on NVDA' }));
    expect(pressed(nvda, /Short/)).toBe('true');
    expect(screen.getByText('Unsaved changes…')).toBeInTheDocument();
    expect(sentTo('PUT /leagues/3/calls/2/draft')).toHaveLength(0);
    await act(() => vi.advanceTimersByTimeAsync(800));
    vi.useRealTimers();
    expect(await screen.findByText('Saved')).toBeInTheDocument();
    expect(sentTo('PUT /leagues/3/calls/2/draft')).toEqual([
      { key: 'PUT /leagues/3/calls/2/draft', body: { directions: { NVDA: 'SHORT', XOM: 'SHORT' }, levered: 'NVDA' } },
    ]);
    expect(screen.getByRole('heading', { name: 'Mar 2027: Draft' })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Submit calls' }));
    expect(await screen.findByRole('heading', { name: 'Mar 2027: Submitted' })).toBeInTheDocument();
    expect(screen.getByText('Mar 2027 calls submitted. Good luck!')).toBeInTheDocument();
  });

  it('saves a waiting change before submitting it', async () => {
    calls();
    const xom = await screen.findByRole('group', { name: 'Call for XOM' });
    fireEvent.click(within(xom).getByRole('button', { name: /Long/ }));
    fireEvent.click(screen.getByRole('button', { name: 'Submit calls' }));
    await screen.findByRole('heading', { name: 'Mar 2027: Submitted' });
    expect(sent.filter((request) => !request.key.startsWith('GET')).map((request) => request.key)).toEqual([
      'PUT /leagues/3/calls/2/draft',
      'POST /leagues/3/calls/2/submit',
    ]);
  });

  it('reloads the roster when a trade changed it meanwhile', async () => {
    calls();
    const nvda = await screen.findByRole('group', { name: 'Call for NVDA' });
    routes['PUT /leagues/3/calls/2/draft'] = json(409, { message: 'Your Mar 2027 roster has changed.' });
    routes['GET /leagues/3/calls/2'] = sheet(2, { picks: [pick('ORCL', 1), pick('XOM', 4, { levered: true })] });
    fireEvent.click(within(nvda).getByRole('button', { name: /Short/ }));
    fireEvent.click(screen.getByRole('button', { name: 'Submit calls' }));
    expect(await screen.findByRole('group', { name: 'Call for ORCL' })).toBeInTheDocument();
    expect(screen.getByRole('alert')).toHaveTextContent('Your Mar 2027 roster has changed.');
    expect(sentTo('POST /leagues/3/calls/2/submit')).toHaveLength(0);
  });

  it('says when a change could not be saved and tries again', async () => {
    calls();
    const nvda = await screen.findByRole('group', { name: 'Call for NVDA' });
    const working = routes['PUT /leagues/3/calls/2/draft'];
    routes['PUT /leagues/3/calls/2/draft'] = json(500, { message: 'The server had a problem.' });
    fireEvent.click(within(nvda).getByRole('button', { name: /Short/ }));
    fireEvent.click(screen.getByRole('button', { name: 'Submit calls' }));
    expect(await screen.findByRole('heading', { name: 'Mar 2027: Not saved' })).toBeInTheDocument();
    expect(pressed(nvda, /Short/)).toBe('true');
    routes['PUT /leagues/3/calls/2/draft'] = working;
    fireEvent.click(screen.getByRole('button', { name: 'Try saving again' }));
    expect(await screen.findByText('Saved')).toBeInTheDocument();
  });

  it('copies last month, with an undo', async () => {
    calls();
    const xom = await screen.findByRole('group', { name: 'Call for XOM' });
    routes['POST /leagues/3/calls/2/copy-previous'] = sheet(2, {
      state: 'DRAFT',
      levered: 'NVDA',
      picks: [pick('NVDA', 1, { levered: true }), pick('XOM', 4)],
    });
    fireEvent.click(screen.getByRole('button', { name: 'Copy last month' }));
    await waitFor(() => expect(pressed(xom, /Long/)).toBe('true'));
    expect(screen.getByRole('radio', { name: '2x on NVDA' })).toBeChecked();
    fireEvent.click(await screen.findByRole('button', { name: 'Undo' }));
    expect(pressed(xom, /Short/)).toBe('true');
    expect(screen.getByRole('radio', { name: '2x on XOM' })).toBeChecked();
  });

  it('needs a 2x before submitting, and explains months that are not open', async () => {
    routes['GET /leagues/3/calls/2'] = sheet(2, { levered: null });
    routes['GET /leagues/3/calls/3'] = sheet(3, { editable: false, state: 'NOT_OPEN', levered: null });
    calls();
    expect(await screen.findByRole('button', { name: 'Submit calls' })).toBeDisabled();
    expect(screen.getByText(/no 2x yet/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Apr 2027/ }));
    expect(await screen.findByRole('heading', { name: 'Apr 2027: Not open yet' })).toBeInTheDocument();
    expect(screen.queryByRole('radio')).toBeNull();
  });

  it('sends visitors and drafting teams somewhere useful', async () => {
    routes['GET /leagues/3'] = summary({ status: 'DRAFTING', currentMonth: -1 });
    calls();
    expect(await screen.findByRole('link', { name: 'Go to the draft room' })).toHaveAttribute('href', '/leagues/3/draft');
  });
});

describe('The what-if card', () => {
  it('re-scores other calls in the browser', async () => {
    calls('/?month=1');
    fireEvent.click(await screen.findByRole('button', { name: 'Try other calls' }));
    fireEvent.click(screen.getByRole('radio', { name: '2x on AAPL' }));
    const total = () => screen.getByText(/These calls:/);
    expect(total()).toHaveTextContent('These calls: +18.0 (+12.0 against the real +6.0)');
    fireEvent.click(screen.getByRole('button', { name: 'Show perfect calls' }));
    expect(total()).toHaveTextContent('These calls: +22.0');
    fireEvent.click(screen.getByRole('button', { name: 'Back to the real calls' }));
    expect(total()).toHaveTextContent(/^These calls: \+6\.0$/);
  });

  it('has nothing to fix after a perfect month', async () => {
    routes['GET /leagues/3/teams/1/whatif/0'] = whatIf({ bestFix: null });
    calls('/?month=1');
    expect(await screen.findByText(/Nothing to fix/)).toBeInTheDocument();
  });
});

describe('A team page', () => {
  it('shows another team with its live calls, coming changes and what to do', async () => {
    teamPage();
    expect(await screen.findByRole('heading', { level: 1, name: 'Blake Capital' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Blake Chen' })).toHaveAttribute('href', '/users/5');
    expect(screen.getByRole('link', { name: 'Propose trade' })).toHaveAttribute('href', '/leagues/3/trades/new?with=2');
    expect(screen.getByRole('link', { name: 'Compare with my team' })).toHaveAttribute('href', '/leagues/3/compare?a=1&b=2');
    expect(await screen.findByRole('table', { name: 'Feb 2027 calls and points' })).toBeInTheDocument();
    expect(screen.getByText('Coming changes').closest('section')).toHaveTextContent('Mar 2027Out NVDAIn AAPL');
    expect(await screen.findByText('Season chart')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Edit team' })).toBeNull();
  });

  it("keeps another team's open month hidden and shows the roster it will have", async () => {
    routes['GET /leagues/3/teams/2?month=2'] = team({
      rosterMonth: 2,
      rosterLabel: 'Mar 2027',
      roster: [{ ...team().roster[0], ticker: 'AAPL', name: 'Apple', source: 'TRADE', sinceLabel: 'Mar 2027' }],
    });
    teamPage('?month=3');
    const roster = await screen.findByRole('table', { name: 'Mar 2027 roster' });
    expect(within(roster).getByRole('link', { name: 'AAPL' })).toBeInTheDocument();
    expect(within(roster).getByText('By trade, Mar 2027')).toBeInTheDocument();
    expect(screen.getByText(/stay hidden until the month starts/)).toBeInTheDocument();
    expect(sentTo('GET /leagues/3/teams/2/calls/2')).toHaveLength(0);
  });

  it('opens a finished month with its report card', async () => {
    routes['GET /leagues/3/teams/2?month=0'] = team({ rosterMonth: 0, rosterLabel: 'Jan 2027' });
    teamPage();
    fireEvent.click(await screen.findByRole('button', { name: /Jan 2027/ }));
    expect(await screen.findByRole('table', { name: 'Jan 2027 calls and points' })).toBeInTheDocument();
    expect(await screen.findByRole('heading', { name: 'What if? · Jan 2027' })).toBeInTheDocument();
    expect(currentLocation()).toBe('/leagues/3/teams/2?month=1');
  });

  it('gives my own team its controls', async () => {
    routes['GET /leagues/3/teams/1'] = team({ id: 1, name: 'Alex United', mine: true, owner: { userId: 4, name: 'Alex' } });
    teamPage('', 1);
    expect(await screen.findByRole('link', { name: 'Edit team' })).toHaveAttribute('href', '/leagues/3/settings');
    expect(screen.getByRole('link', { name: 'Add / drop' })).toHaveAttribute('href', '/leagues/3/moves');
    expect(screen.queryByRole('link', { name: 'Propose trade' })).toBeNull();
  });

  it('says so when there is no such team', async () => {
    teamPage('', 77);
    expect(await screen.findByRole('heading', { name: 'Team not found' })).toBeInTheDocument();
  });
});

describe('Compare', () => {
  it('starts with my team against the leader', async () => {
    compare();
    expect(await screen.findByRole('combobox', { name: 'First team' })).toHaveValue('1');
    expect(screen.getByRole('combobox', { name: 'Second team' })).toHaveValue('2');
    expect(screen.getByText('Blake Capital won 1 of 1 month.')).toBeInTheDocument();
  });

  it('reads the teams and the month from the address and keeps them there', async () => {
    compare('?a=2&b=9&month=1');
    expect(await screen.findByRole('combobox', { name: 'Second team' })).toHaveValue('9');
    routes['GET /leagues/3/teams/9/calls/0'] = finishedJan();
    fireEvent.change(screen.getByRole('combobox', { name: 'Second team' }), { target: { value: '1' } });
    expect(currentLocation()).toBe('/?a=2&b=1&month=1');
    const mine = await screen.findAllByRole('group', { name: 'Alex United' });
    expect(mine[0]).toHaveTextContent('AAPL');
    fireEvent.click(screen.getByRole('button', { name: 'Swap sides' }));
    expect(currentLocation()).toBe('/?a=1&b=2&month=1');
  });
});
