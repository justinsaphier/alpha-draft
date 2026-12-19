import { act, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import NotificationBell from '../components/layout/NotificationBell.jsx';
import { useLiveQuotes } from '../live/index.js';
import { API_BASE_URL } from '../services/api.js';
import { renderWithRouter } from '../test/renderWithRouter.jsx';
import DashboardPage from './DashboardPage.jsx';
import LeaderboardPage from './LeaderboardPage.jsx';

vi.mock('../components/charts/SeasonChart.jsx', () => ({ default: () => <p>Season chart</p> }));
vi.mock('../live/index.js', async (original) => ({ ...(await original()), useLiveQuotes: vi.fn(() => ({})) }));

const SESSION = { token: 't', email: 'alex@example.com', role: 'PLAYER', userId: 4 };
const LEAGUE = {
  id: 3,
  name: 'Test League',
  status: 'IN_SEASON',
  leagueSize: 4,
  seasonMonths: 3,
  firstMonth: '2027-01',
  draftAt: null,
  currentMonth: 1,
  finalizedMonths: 1,
  monthLabels: ['Jan 2027', 'Feb 2027', 'Mar 2027'],
  acceptedCount: 2,
  teams: [
    { id: 1, name: 'Alex United', color: '#111111', bot: false, status: 'ACCEPTED', ownerId: 4 },
    { id: 2, name: 'Blake Capital', color: '#222222', bot: false, status: 'ACCEPTED', ownerId: 5 },
  ],
  myTeam: { id: 1, name: 'Alex United', color: '#111111', roster: [{ ticker: 'AAPL', name: 'Apple', spot: 1, price: 101 }] },
  myRequest: null,
  champion: null,
  canManage: false,
  commissionerTeamName: 'Blake Capital',
  inviteCode: null,
};
const line = (rank, teamId, name, monthly, total) => ({
  rank, teamId, name, color: '#111111', bot: false, monthly, live: 0, total, best: total, bestMonth: 0, previousRank: null, lastMonthPoints: monthly[0],
});
const STANDINGS = [line(1, 2, 'Blake Capital', [5], 5), line(2, 1, 'Alex United', [4], 4)];
const call = (ticker, livePrice) => ({ ticker, name: ticker, direction: 'LONG', levered: false, startPrice: 100, livePrice });
const BOARD = {
  leagueId: 3,
  status: 'IN_SEASON',
  month: 1,
  label: 'Feb 2027',
  locked: true,
  live: true,
  locksAt: null,
  teams: [
    { teamId: 2, name: 'Blake Capital', color: '#222222', monthPoints: 2, seasonPoints: 7, rank: 1, seasonRank: 1, startRank: 1, calls: 'SUBMITTED', positions: [call('XOM', 102)] },
    { teamId: 1, name: 'Alex United', color: '#111111', monthPoints: 1, seasonPoints: 5, rank: 2, seasonRank: 2, startRank: 2, calls: 'CARRIED_OVER', positions: [call('AAPL', 101)] },
  ],
};
const event = (id, changes = {}) => ({
  id, leagueId: 3, leagueName: 'Test League', at: new Date().toISOString(), type: 'JOIN', message: `Event ${id}`, parts: [{ text: `Event ${id}`, teamId: null, ticker: null }], month: null, mine: false, ...changes,
});
const message = (id, changes = {}) => ({
  id, teamId: 2, teamName: 'Blake Capital', teamColor: '#222222', body: `Message ${id}`, at: new Date().toISOString(), mine: false, canDelete: false, ...changes,
});

let routes;
let sent;
const json = (status, body) => new Response(status === 204 ? null : JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

beforeEach(() => {
  window.localStorage.clear();
  sent = [];
  routes = {
    'GET /leagues/3': LEAGUE,
    'GET /leagues/3/standings': STANDINGS,
    'GET /leagues/3/scoreboard': BOARD,
    'GET /leagues/overview': [{ leagueId: 3, callsMonth: 2, callsSubmitted: false, pendingRequests: 0 }],
    'GET /leagues/3/activity?limit=10': { events: [event(9)], hasMore: true },
    'GET /leagues/3/activity?limit=10&before=9': { events: [event(8)], hasMore: false },
    'GET /leagues/activity': [event(9), event(8, { mine: true })],
    'GET /leagues/3/messages': { messages: [message(1)], hasMore: false, canPost: true },
  };
  useLiveQuotes.mockReturnValue({});
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, options = {}) => {
    const key = `${options.method ?? 'GET'} ${String(url).slice(API_BASE_URL.length)}`;
    sent.push({ key, body: options.body ? JSON.parse(options.body) : null });
    const found = routes[key];
    if (found instanceof Response) return found.clone();
    return found === undefined ? json(404, { message: `No ${key}` }) : json(200, found);
  });
});

afterEach(() => {
  vi.restoreAllMocks();
  vi.useRealTimers();
});

const home = () => renderWithRouter(<DashboardPage leagueId={3} token="t" />, { route: '/leagues/3', session: SESSION });
const region = (name) => screen.findByRole('region', { name });
const countOf = (key) => sent.filter((request) => request.key === key).length;

describe('league home', () => {
  it('shows your team, what is waiting, and scores that follow the live prices', async () => {
    useLiveQuotes.mockReturnValue({ AAPL: { price: 109, live: true } });
    home();
    expect(await screen.findByRole('heading', { level: 1, name: 'Alex United' })).toBeInTheDocument();
    const actions = await region('Action needed');
    expect(within(actions).getByRole('link', { name: 'Set your calls' })).toHaveAttribute('href', '/leagues/3/calls');

    const board = await region('Feb 2027 scoreboard');
    const rows = within(board).getAllByRole('listitem');
    expect(rows[0]).toHaveTextContent('Alex United');
    expect(rows[0]).toHaveTextContent('+9.0');
    expect(rows[0]).toHaveTextContent('+13.0');
    expect(rows[0]).toHaveClass('is-mine');
    expect(screen.getByText('1st with this month so far')).toBeInTheDocument();

    fireEvent.click(within(board).getByRole('button', { name: 'Blake Capital’s calls' }));
    expect(within(board).getByRole('link', { name: 'XOM' })).toBeInTheDocument();
    expect(within(board).getByRole('link', { name: 'Compare with your team' })).toHaveAttribute('href', '/leagues/3/compare?a=1&b=2');
  });

  it('announces the scored month until it is closed', async () => {
    const { unmount } = home();
    const recap = await region('January results');
    expect(recap).toHaveTextContent('January was scored: +4.0 points');
    expect(within(recap).getByRole('link')).toHaveAttribute('href', '/leagues/3/recap/1');
    fireEvent.click(within(recap).getByRole('button', { name: 'Hide the January results' }));
    expect(screen.queryByRole('region', { name: 'January results' })).toBeNull();
    unmount();
    home();
    await region('Standings');
    expect(screen.queryByRole('region', { name: 'January results' })).toBeNull();
  });

  it('shows older activity on request', async () => {
    home();
    const feed = await region('League activity');
    expect(await within(feed).findByText('Event 9')).toBeInTheDocument();
    fireEvent.click(within(feed).getByRole('button', { name: 'Show more' }));
    expect(await within(feed).findByText('Event 8')).toBeInTheDocument();
    expect(within(feed).queryByRole('button', { name: 'Show more' })).toBeNull();
  });

  it('keeps the activity and chat from visitors', async () => {
    routes['GET /leagues/3'] = { ...LEAGUE, myTeam: null };
    home();
    expect(await screen.findByText(/looking in from outside/)).toBeInTheDocument();
    expect(screen.queryByRole('region', { name: 'League chat' })).toBeNull();
    expect(sent.some((request) => /messages|3\/activity/.test(request.key))).toBe(false);
  });

  it('welcomes a visitor before the draft and takes their request', async () => {
    routes['GET /leagues/3'] = { ...LEAGUE, status: 'REGISTRATION', currentMonth: -1, finalizedMonths: 0, myTeam: null };
    routes['GET /leagues/3/scoreboard'] = { ...BOARD, status: 'REGISTRATION', live: false, teams: [] };
    routes['POST /leagues/3/join'] = { ok: true };
    home();
    expect(await region('Who’s in')).toHaveTextContent('2 open seats');
    expect(screen.getByRole('link', { name: 'Read the full rules' })).toHaveAttribute('href', '/how-to-play');
    fireEvent.change(screen.getByLabelText('Team name'), { target: { value: 'Casey Co' } });
    routes['GET /leagues/3'] = { ...routes['GET /leagues/3'], myRequest: 'PENDING' };
    fireEvent.click(screen.getByRole('button', { name: 'Ask to join' }));
    expect(await screen.findByRole('heading', { name: 'Request sent' })).toBeInTheDocument();
    expect(sent.find((request) => request.key.startsWith('POST')).body).toEqual({ teamName: 'Casey Co' });
  });

  it('walks a new player through the first steps until they close the list', async () => {
    routes['GET /leagues/3'] = { ...LEAGUE, status: 'PRESEASON', currentMonth: -1, finalizedMonths: 0 };
    routes['GET /leagues/3/scoreboard'] = { ...BOARD, status: 'PRESEASON', live: false, teams: BOARD.teams.map((team) => ({ ...team, calls: 'OPEN', positions: null })) };
    home();
    const list = await region('Getting started');
    expect(list).toHaveTextContent('2 of 4 done');
    expect(within(list).getByRole('link', { name: /Set your calls/ })).toHaveAttribute('href', '/leagues/3/calls');
    fireEvent.click(within(list).getByRole('button', { name: 'Close the getting started list' }));
    expect(screen.queryByRole('region', { name: 'Getting started' })).toBeNull();
    expect(window.localStorage.getItem('ad.onboarding.dismissed.3')).toBe('1');
  });

  it('asks nothing of the server while the tab is hidden', async () => {
    home();
    await region('Feb 2027 scoreboard');
    const before = countOf('GET /leagues/3/scoreboard');
    const visibility = vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('hidden');
    act(() => document.dispatchEvent(new Event('visibilitychange')));
    expect(countOf('GET /leagues/3/scoreboard')).toBe(before);
    visibility.mockReturnValue('visible');
    act(() => document.dispatchEvent(new Event('visibilitychange')));
    await waitFor(() => expect(countOf('GET /leagues/3/scoreboard')).toBe(before + 1));
  });
});

describe('league chat', () => {
  it('shows messages as plain text and sends with Enter', async () => {
    routes['GET /leagues/3/messages'] = { messages: [message(1, { body: '<img src=x onerror=alert(1)>' })], hasMore: false, canPost: true };
    routes['POST /leagues/3/messages'] = message(2, { teamId: 1, teamName: 'Alex United', body: 'Good luck', mine: true, canDelete: true });
    home();
    const chat = await region('League chat');
    expect(await within(chat).findByText('<img src=x onerror=alert(1)>')).toBeInTheDocument();
    expect(chat.querySelector('img')).toBeNull();
    const box = within(chat).getByLabelText('Message to the league');
    fireEvent.change(box, { target: { value: 'Good luck' } });
    fireEvent.keyDown(box, { key: 'Enter' });
    expect(await within(chat).findByText('Good luck', { selector: 'p' })).toBeInTheDocument();
    await waitFor(() => expect(box).toHaveValue(''));
  });

  it('keeps what you typed when sending fails', async () => {
    routes['POST /leagues/3/messages'] = json(429, { message: 'Slow down a little.' });
    home();
    const chat = await region('League chat');
    const box = await within(chat).findByLabelText('Message to the league');
    fireEvent.change(box, { target: { value: 'Hello' } });
    fireEvent.click(within(chat).getByRole('button', { name: 'Send' }));
    expect(await within(chat).findByRole('alert')).toHaveTextContent('Slow down a little.');
    expect(box).toHaveValue('Hello');
  });

  it('asks before deleting, and only offers it where allowed', async () => {
    routes['GET /leagues/3/messages'] = { messages: [message(1), message(2, { canDelete: true })], hasMore: false, canPost: true };
    routes['DELETE /leagues/3/messages/2'] = json(204);
    home();
    const chat = await region('League chat');
    await within(chat).findByText('Message 2');
    const [button, ...others] = within(chat).getAllByRole('button', { name: /Delete/ });
    expect(others).toHaveLength(0);
    fireEvent.click(button);
    expect(countOf('DELETE /leagues/3/messages/2')).toBe(0);
    fireEvent.click(button);
    await waitFor(() => expect(within(chat).queryByText('Message 2')).toBeNull());
    expect(within(chat).getByText('Message 1')).toBeInTheDocument();
  });
});

describe('standings page', () => {
  it('links teams, months, comparisons and power rankings, with the live month ticking', async () => {
    useLiveQuotes.mockReturnValue({ AAPL: { price: 109, live: true } });
    renderWithRouter(<LeaderboardPage leagueId={3} token="t" />, { session: SESSION });
    const table = await screen.findByRole('table', { name: /Season standings/ });
    const mine = within(table).getByRole('row', { name: /Alex United/ });
    expect(within(mine).getByRole('link', { name: 'Alex United' })).toHaveAttribute('href', '/leagues/3/teams/1');
    expect(await within(mine).findByRole('link', { name: '+9.0' })).toHaveAttribute('href', '/leagues/3/teams/1?month=2');
    expect(within(table).getByRole('link', { name: /Compare Blake Capital/ })).toHaveAttribute('href', '/leagues/3/compare?a=1&b=2');
    expect(screen.getByRole('link', { name: 'Power rankings' })).toHaveAttribute('href', '/leagues/3/power-rankings');
    expect(await screen.findByText('Season chart')).toBeInTheDocument();
    expect(window.localStorage.getItem('ad.onboarding.standings.3')).toBe('1');
  });
});

describe('news bell', () => {
  it('counts what is new, and opening it clears the count', async () => {
    renderWithRouter(<NotificationBell />, { session: SESSION });
    const bell = await screen.findByRole('button', { name: 'League news, 1 new' });
    fireEvent.click(bell);
    expect(screen.getByRole('link', { name: /New: Event 9/ })).toHaveAttribute('href', '/leagues/3');
    expect(bell).toHaveAccessibleName('League news');
    fireEvent.keyDown(document, { key: 'Escape' });
    expect(screen.queryByRole('link', { name: /Event 9/ })).toBeNull();
  });
});
