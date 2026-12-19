import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { SESSION_KEY } from '../auth/session.js';
import { API_BASE_URL } from '../services/api.js';
import { renderApp } from '../test/renderApp.jsx';
import { currentLocation } from '../test/renderWithRouter.jsx';

// The pages themselves are tested on their own; here each one is a heading saying which page and
// league it was given, so the tests can follow the routing.
vi.mock('./lazyPages.js', async () => {
  const { createElement } = await vi.importActual('react');
  const stub = (title) => {
    const Page = ({ leagueId }) => createElement('h1', null, leagueId == null ? title : `${title} for league ${leagueId}`);
    Page.preload = () => Promise.resolve();
    return Page;
  };
  return {
    DashboardPage: stub('League home'),
    CallsPage: stub('Calls page'),
    LeaderboardPage: stub('Standings page'),
    DraftPage: stub('Draft page'),
    ComparePage: stub('Compare page'),
    StocksPage: stub('Stocks page'),
    StockDetailPage: stub('Stock page'),
    TeamPage: stub('Team page'),
    LeagueSettingsPage: stub('Settings page'),
    TradesPage: stub('Trades page'),
    RecapPage: stub('Recap page'),
    PowerRankingsPage: stub('Power rankings page'),
    HowToPlayPage: stub('How to play page'),
    ProposeTradePage: stub('Propose trade page'),
    MovesPage: stub('Moves page'),
    TransactionsPage: stub('Transactions page'),
    LeaguesPage: stub('All leagues page'),
    CreateLeaguePage: stub('Create league page'),
    TrophiesPage: stub('Trophies page'),
    ProfilePage: stub('Profile page'),
    AdminPage: stub('Admin page'),
  };
});

const PLAYER = { token: 'player-token', email: 'player@example.com', role: 'PLAYER', userId: 4 };
const ADMIN = { token: 'admin-token', email: 'admin@example.com', role: 'ADMIN', userId: 1 };

const card = (id, name, status, myStatus, myTeamName = null) => ({
  id,
  name,
  status,
  leagueSize: 8,
  seasonMonths: 3,
  firstMonth: '2027-01',
  currentMonth: 0,
  acceptedCount: 4,
  myStatus,
  myTeamName,
  champion: null,
});

const LEAGUES = [
  card(5, 'Open League', 'REGISTRATION', null),
  card(3, 'Tulane Trading Club', 'IN_SEASON', 'ACCEPTED', 'Moat Builders'),
  card(8, 'Pending League', 'REGISTRATION', 'PENDING', 'Hopefuls'),
];

const INVITE = {
  leagueId: 12,
  name: 'Night Owls',
  status: 'REGISTRATION',
  leagueSize: 8,
  seatsLeft: 6,
  firstMonth: '2027-01',
  seasonMonths: 3,
  draftAt: null,
  pickSeconds: 90,
  commissionerTeamName: 'Owl Capital',
  teams: [{ name: 'Owl Capital', color: '#0ea5e9' }],
  myStatus: null,
};

const json = (status, body) =>
  new Response(body === undefined ? null : JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

// A pretend backend. api.leagues can be swapped mid-test (an array, or a status code to fail with).
let api;
function mockBackend() {
  api = { leagues: LEAGUES, signIn: PLAYER };
  return vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, options = {}) => {
    const path = String(url).slice(API_BASE_URL.length);
    const method = options.method ?? 'GET';
    if (method === 'GET' && path === '/leagues') {
      return typeof api.leagues === 'number' ? json(api.leagues, { message: 'Nope' }) : json(200, api.leagues);
    }
    if (method === 'GET' && /^\/leagues\/\d+\/live$/.test(path)) return json(200, []);
    if (method === 'GET' && path === '/invites/abc123') return json(200, INVITE);
    if (method === 'POST' && path === '/auth/signin') return json(200, api.signIn);
    return json(404, { message: 'Not found' });
  });
}

async function signInThroughForm() {
  const form = await screen.findByRole('form', { name: 'Sign in' });
  fireEvent.change(within(form).getByLabelText('Email'), { target: { value: 'player@example.com' } });
  fireEvent.change(within(form).getByLabelText('Password'), { target: { value: 'correct horse' } });
  fireEvent.click(within(form).getByRole('button', { name: 'Sign in' }));
}

const heading = (name) => screen.findByRole('heading', { level: 1, name });

// Storage is cleared before each test as well as after: a request still in flight when a test ends
// can land (and remember its league) after the clean-up.
function clearStorage() {
  window.localStorage.clear();
  window.sessionStorage.clear();
}

beforeEach(() => {
  clearStorage();
  mockBackend();
});

afterEach(() => {
  clearStorage();
  vi.restoreAllMocks();
});

describe('home page', () => {
  it('shows the landing page to a visitor', async () => {
    renderApp({ route: '/' });

    expect(await heading('The fantasy league for people who pick stocks.')).toBeInTheDocument();
    expect(screen.getByRole('form', { name: 'Sign in' })).toBeInTheDocument();
    expect(document.title).toBe('Alpha Draft');
  });

  it('takes a signed-in player to the league they last opened', async () => {
    window.localStorage.setItem('alphaDraft.leagueId', '8');
    renderApp({ route: '/', session: PLAYER });

    expect(await heading('League home for league 8')).toBeInTheDocument();
    expect(currentLocation()).toBe('/leagues/8');
  });

  it('otherwise takes them to the first league they play in', async () => {
    renderApp({ route: '/', session: PLAYER });

    expect(await heading('League home for league 3')).toBeInTheDocument();
    expect(currentLocation()).toBe('/leagues/3');
    await waitFor(() => expect(document.title).toBe('Tulane Trading Club · Alpha Draft'));
    // Opening a league remembers it for next time.
    expect(window.localStorage.getItem('alphaDraft.leagueId')).toBe('3');
  });

  it('sends a player in no league to the league list', async () => {
    api.leagues = [card(5, 'Open League', 'REGISTRATION', null)];
    renderApp({ route: '/', session: PLAYER });

    expect(await heading('All leagues page')).toBeInTheDocument();
    expect(currentLocation()).toBe('/leagues');
  });

  it('sends the old reset link (/?reset=) to the reset page', async () => {
    renderApp({ route: '/?reset=abc123' });

    expect(await screen.findByRole('form', { name: 'Set a new password' })).toBeInTheDocument();
    expect(currentLocation()).toBe('/reset-password?token=abc123');
    expect(document.title).toBe('Reset your password · Alpha Draft');
  });
});

describe('league pages', () => {
  it('gives each section its own address and names it in the tab title', async () => {
    renderApp({ route: '/leagues/3/draft', session: PLAYER });

    expect(await heading('Draft page for league 3')).toBeInTheDocument();
    await waitFor(() => expect(document.title).toBe('Draft room · Tulane Trading Club · Alpha Draft'));

    const nav = screen.getByRole('navigation', { name: 'League' });
    expect(within(nav).getByRole('link', { name: 'Draft' })).toHaveAttribute('aria-current', 'page');
    fireEvent.click(within(nav).getByRole('link', { name: 'Standings' }));

    expect(await heading('Standings page for league 3')).toBeInTheDocument();
    expect(currentLocation()).toBe('/leagues/3/standings');
  });

  it('says so kindly when a league does not exist', async () => {
    renderApp({ route: '/leagues/99', session: PLAYER });

    expect(await heading('We couldn’t find that league')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'See all leagues' })).toHaveAttribute('href', '/leagues');
    // The list was loaded once more before giving up, in case the league was just created.
    const listCalls = globalThis.fetch.mock.calls.filter(([url]) => String(url).endsWith('/leagues'));
    expect(listCalls).toHaveLength(2);
  });

  it('shows a not-found page for an unknown section', async () => {
    renderApp({ route: '/leagues/3/nope', session: PLAYER });

    expect(await heading('Page not found')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Back to the league' })).toHaveAttribute('href', '/leagues/3');
  });

  it('shows Settings to the league’s players', async () => {
    renderApp({ route: '/leagues/3', session: PLAYER });
    const nav = await screen.findByRole('navigation', { name: 'League' });
    expect(await within(nav).findByRole('link', { name: 'Settings' })).toHaveAttribute('href', '/leagues/3/settings');
  });

  it('hides Settings from someone without a team there', async () => {
    renderApp({ route: '/leagues/5', session: PLAYER });
    await heading('League home for league 5');
    const nav = await screen.findByRole('navigation', { name: 'League' });
    expect(within(nav).queryByRole('link', { name: 'Settings' })).not.toBeInTheDocument();
  });

  it('shows Settings to the site admin', async () => {
    renderApp({ route: '/leagues/3', session: ADMIN });
    const nav = await screen.findByRole('navigation', { name: 'League' });
    expect(within(nav).getByRole('link', { name: 'Settings' })).toHaveAttribute('href', '/leagues/3/settings');
  });
});

describe('guards', () => {
  it('sends a player who opens /admin to their home page', async () => {
    renderApp({ route: '/admin', session: PLAYER });

    expect(await heading('League home for league 3')).toBeInTheDocument();
    expect(currentLocation()).toBe('/leagues/3');
  });

  it('opens /admin for the site admin', async () => {
    renderApp({ route: '/admin', session: ADMIN });

    expect(await heading('Admin page')).toBeInTheDocument();
    expect(document.title).toBe('Site admin · Alpha Draft');
  });

  it('sends your own player page to your profile', async () => {
    renderApp({ route: '/users/4', session: PLAYER });

    expect(await heading('Profile page')).toBeInTheDocument();
    expect(currentLocation()).toBe('/profile');
  });

  it('shows a not-found page for an unknown address', async () => {
    renderApp({ route: '/no-such-page' });

    expect(await heading('Page not found')).toBeInTheDocument();
    expect(document.title).toBe('Page not found · Alpha Draft');
  });
});

describe('coming back after signing in', () => {
  it('returns a signed-out visitor to the page they opened', async () => {
    renderApp({ route: '/leagues/3/standings' });

    expect(await heading('The fantasy league for people who pick stocks.')).toBeInTheDocument();
    expect(currentLocation()).toBe('/');

    await signInThroughForm();

    expect(await heading('Standings page for league 3')).toBeInTheDocument();
    expect(currentLocation()).toBe('/leagues/3/standings');
  });

  it('explains an expired session and returns to the same page', async () => {
    api.leagues = 401;
    renderApp({ route: '/leagues/3/calls', session: PLAYER });

    expect(await screen.findByText('Your session expired. Sign in to continue.')).toBeInTheDocument();
    expect(currentLocation()).toBe('/');
    expect(window.localStorage.getItem(SESSION_KEY)).toBeNull();

    api.leagues = LEAGUES;
    await signInThroughForm();

    expect(await heading('Calls page for league 3')).toBeInTheDocument();
    expect(currentLocation()).toBe('/leagues/3/calls');
    expect(screen.queryByText('Your session expired. Sign in to continue.')).not.toBeInTheDocument();
  });

  it('shows an invite link to a signed-out visitor, with the sign-up form first', async () => {
    renderApp({ route: '/join/abc123' });

    expect(await heading('You’re invited to Night Owls')).toBeInTheDocument();
    expect(screen.getByRole('form', { name: 'Create account' })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Sign in' }));
    await signInThroughForm();

    expect(await screen.findByRole('button', { name: 'Join the league' })).toBeInTheDocument();
    expect(currentLocation()).toBe('/join/abc123');
  });

  it('returns to an invite link after signing in on the home page', async () => {
    renderApp({ route: '/join/abc123' });
    await heading('You’re invited to Night Owls');

    // The header's sign-in link leads to the landing page, which says why it is asking.
    fireEvent.click(screen.getByRole('link', { name: 'Sign in' }));
    expect(await screen.findByText('Sign in or create an account to accept your league invite.')).toBeInTheDocument();

    await signInThroughForm();

    expect(await screen.findByRole('button', { name: 'Join the league' })).toBeInTheDocument();
    expect(currentLocation()).toBe('/join/abc123');
  });

  it('forgets the page after a sign-out by hand', async () => {
    renderApp({ route: '/leagues/3/calls', session: PLAYER });
    await heading('Calls page for league 3');

    fireEvent.click(screen.getByRole('button', { name: 'Account menu for player@example.com' }));
    fireEvent.click(screen.getByRole('button', { name: 'Sign out' }));

    expect(await heading('The fantasy league for people who pick stocks.')).toBeInTheDocument();
    expect(currentLocation()).toBe('/');
    expect(screen.queryByText('Your session expired. Sign in to continue.')).not.toBeInTheDocument();
    expect(await screen.findByText(/You’re signed out\./)).toBeInTheDocument();

    await signInThroughForm();

    // Back to the league home, not to the calls page the player left.
    expect(await heading('League home for league 3')).toBeInTheDocument();
  });
});
