import { act, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import LeagueNav from '../components/layout/LeagueNav.jsx';
import MobileTabBar from '../components/layout/MobileTabBar.jsx';
import TradeSettingsPanel from '../components/trades/TradeSettingsPanel.jsx';
import { API_BASE_URL } from '../services/api.js';
import { currentLocation, renderWithRouter } from '../test/renderWithRouter.jsx';
import MovesPage from './MovesPage.jsx';
import ProposeTradePage from './ProposeTradePage.jsx';
import TradesPage from './TradesPage.jsx';
import TransactionsPage from './TransactionsPage.jsx';

const SESSION = { token: 't', email: 'alex@example.com', role: 'PLAYER', userId: 4 };
const soon = (hours) => new Date(Date.now() + hours * 3600000 + 30000).toISOString();

const ALEX = { id: 1, name: 'Alex United', color: '#111111', bot: false };
const BLAKE = { id: 2, name: 'Blake Capital', color: '#222222', bot: false };
const BOT = { id: 3, name: 'Robo Picks', color: '#333333', bot: true };
const WINDOW = { open: true, reason: null, month: 2, label: 'Feb 2027', locksAt: soon(400), deadline: soon(900) };
const CLOSED = { open: false, reason: 'Trades closed on Apr 1.', month: null, label: null, locksAt: null, deadline: soon(-9) };

const stock = (ticker, spot, return3m = 5) => ({
  ticker,
  name: `${ticker} Inc.`,
  price: 100,
  return1m: 2.5,
  return3m,
  spot,
  spotLabel: spot === 1 ? 'Tech' : 'Energy',
  sector: 'Any',
  arrivesLabel: null,
  inReview: false,
});

const trade = (changes = {}) => ({
  id: 9,
  status: 'PROPOSED',
  from: BLAKE,
  to: ALEX,
  swaps: [{ spot: 1, spotLabel: 'Tech', give: stock('NVDA', 1), get: stock('AAPL', 1) }],
  message: 'Good for both of us',
  reason: null,
  createdAt: soon(-5),
  expiresAt: soon(50),
  decidedAt: null,
  reviewEndsAt: null,
  effectiveMonth: 2,
  effectiveLabel: 'Feb 2027',
  canAnswer: true,
  canCancel: false,
  canVeto: false,
  ...changes,
});

const center = (changes = {}) => ({
  myTeamId: 1,
  canManage: false,
  window: WINDOW,
  incoming: [],
  outgoing: [],
  inReview: [],
  history: [],
  league: [],
  ...changes,
});

const desk = (changes = {}) => ({
  window: WINDOW,
  reviewEnabled: false,
  myTeamId: 1,
  teams: [
    { team: ALEX, mine: true, canOffer: false, whyNot: null, stocks: [stock('AAPL', 1), stock('XOM', 2, 9)] },
    { team: BLAKE, mine: false, canOffer: true, whyNot: null, stocks: [stock('NVDA', 1), stock('CVX', 2)] },
    { team: BOT, mine: false, canOffer: true, whyNot: null, stocks: [stock('MSFT', 1, 12), stock('COP', 2, 1)] },
  ],
  ...changes,
});

const freeAgents = (changes = {}) => ({
  window: WINDOW,
  addsPerMonth: 1,
  addsUsed: 0,
  addsLeft: 1,
  spots: [
    { spot: 1, label: 'Tech' },
    { spot: 2, label: 'Energy' },
  ],
  roster: [stock('AAPL', 1), stock('XOM', 2)],
  stocks: [
    { ...stock('ORCL', 1), waiversUntil: null },
    { ...stock('SLB', 2), waiversUntil: soon(20) },
  ],
  claims: [],
  ...changes,
});

// A pretend backend: routes maps "METHOD /path" to a body, or to a function of the request body that
// returns one. Return a Response to fail.
let routes;
let sent;
const json = (status, body) =>
  new Response(body === undefined ? null : JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

beforeEach(() => {
  window.localStorage.clear();
  routes = {};
  sent = [];
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, options = {}) => {
    const key = `${options.method ?? 'GET'} ${String(url).slice(API_BASE_URL.length)}`;
    const body = options.body ? JSON.parse(options.body) : null;
    if ((options.method ?? 'GET') !== 'GET') sent.push([key, body]);
    if (!(key in routes)) return json(404, { message: `No route ${key}` });
    const answer = typeof routes[key] === 'function' ? routes[key](body) : routes[key];
    return answer instanceof Response ? answer : json(200, answer);
  });
});

afterEach(() => {
  window.localStorage.clear();
  vi.restoreAllMocks();
});

const show = (page, route) => renderWithRouter(page, { route, session: SESSION });
const PROPS = { leagueId: 3, token: 't', onUnauthorized: () => {} };
const click = (element) => fireEvent.click(element);
const button = (name) => screen.getByRole('button', { name });

describe('TradesPage', () => {
  it('shows an offer from your side, with its message and time left', async () => {
    routes['GET /leagues/3/trades'] = center({ incoming: [trade()] });
    show(<TradesPage {...PROPS} />, '/leagues/3/trades');

    const card = await screen.findByRole('article', { name: 'Offer from Blake Capital' });
    expect(screen.getByRole('tab', { name: /Incoming/ })).toHaveTextContent('Incoming1');
    // Blake offers NVDA for AAPL, so Alex gives AAPL: it comes first.
    expect(within(card).getAllByRole('link').map((link) => link.textContent)).toEqual(['Blake Capital', 'AAPL', 'NVDA', 'Counter']);
    expect(card).toHaveTextContent('Good for both of us');
    expect(card).toHaveTextContent('Expires in 2d 2h');
    expect(card).toHaveTextContent('Counts from Feb 2027');
    expect(within(card).getByRole('link', { name: 'Counter' })).toHaveAttribute('href', '/leagues/3/trades/new?with=2&counter=9');
  });

  it('accepts an offer after a question, then shows the new state', async () => {
    let done = false;
    routes['GET /leagues/3/trades'] = () => (done ? center() : center({ incoming: [trade()] }));
    routes['POST /leagues/3/trades/9/accept'] = () => {
      done = true;
      return trade({ status: 'EXECUTED', canAnswer: false });
    };
    show(<TradesPage {...PROPS} />, '/leagues/3/trades');

    click(await screen.findByRole('button', { name: 'Accept' }));
    const dialog = screen.getByRole('dialog', { name: "Accept Blake Capital's offer?" });
    expect(dialog).toHaveFocus();
    expect(dialog).toHaveTextContent('You give AAPL and get NVDA, counting from Feb 2027');
    expect(sent).toEqual([]);
    click(within(dialog).getByRole('button', { name: 'Accept trade' }));

    expect(await screen.findByText('Trade complete. Your new roster counts from Feb 2027.')).toBeInTheDocument();
    expect(await screen.findByText('No offers waiting')).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('keeps the dialog open with the reason when the offer is gone', async () => {
    routes['GET /leagues/3/trades'] = center({ incoming: [trade()] });
    routes['POST /leagues/3/trades/9/reject'] = () => json(409, { message: 'This offer has expired.' });
    show(<TradesPage {...PROPS} />, '/leagues/3/trades');

    click(await screen.findByRole('button', { name: 'Reject' }));
    click(button('Reject offer'));

    expect(await within(screen.getByRole('dialog')).findByRole('alert')).toHaveTextContent('This offer has expired.');
    fireEvent.keyDown(document, { key: 'Escape' });
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('lets a manager veto a trade in review, with a reason', async () => {
    const inReview = trade({ status: 'ACCEPTED', to: BOT, canAnswer: false, canVeto: true, reviewEndsAt: soon(10) });
    routes['GET /leagues/3/trades'] = center({ canManage: true, inReview: [inReview] });
    routes['POST /leagues/3/trades/9/veto'] = trade({ status: 'VETOED' });
    show(<TradesPage {...PROPS} />, '/leagues/3/trades?tab=inReview');

    click(await screen.findByRole('button', { name: 'Veto' }));
    fireEvent.change(screen.getByLabelText('Reason (optional)'), { target: { value: ' One-sided ' } });
    click(button('Veto trade'));

    await waitFor(() => expect(sent).toEqual([['POST /leagues/3/trades/9/veto', { reason: 'One-sided' }]]));
    expect(await screen.findByText('Trade vetoed. Both teams keep their stocks.')).toBeInTheDocument();
  });

  it('moves through the tabs with the arrow keys', async () => {
    routes['GET /leagues/3/trades'] = center({ history: [trade({ status: 'REJECTED', canAnswer: false, reason: 'Declined: too weak.' })] });
    show(<TradesPage {...PROPS} />, '/leagues/3/trades');

    fireEvent.keyDown(await screen.findByRole('tab', { name: 'Incoming' }), { key: 'End' });

    expect(screen.getByRole('tab', { name: 'My history' })).toHaveFocus();
    expect(screen.getByRole('tab', { name: 'My history' })).toHaveAttribute('aria-selected', 'true');
    expect(screen.getByText('Declined: too weak.')).toBeInTheDocument();
  });

  it('says why trading is closed and offers a retry when loading fails', async () => {
    routes['GET /leagues/3/trades'] = () => json(500, { message: 'Only league members can see this.' });
    show(<TradesPage {...PROPS} />, '/leagues/3/trades');
    expect(await screen.findByText('Only league members can see this.')).toBeInTheDocument();

    routes['GET /leagues/3/trades'] = center({ window: CLOSED });
    click(button('Try again'));
    expect(await screen.findByText('Trades closed on Apr 1.')).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Propose a trade' })).not.toBeInTheDocument();
  });
});

describe('ProposeTradePage', () => {
  it('picks both sides of a spot together, reviews the roster and sends', async () => {
    routes['GET /leagues/3/trades/rosters'] = desk();
    routes['POST /leagues/3/trades'] = trade({ from: ALEX, to: BLAKE });
    show(<ProposeTradePage {...PROPS} />, '/leagues/3/trades/new?with=2');

    expect(await screen.findByLabelText('Trade with')).toHaveValue('2');
    expect(button('Review offer')).toBeDisabled();
    click(screen.getByRole('checkbox', { name: 'Tech: give AAPL, get NVDA' }));
    expect(screen.getByText('1 for 1')).toBeInTheDocument();
    click(button('Review offer'));

    expect(screen.getByRole('heading', { level: 1, name: 'Your roster after the trade' })).toHaveFocus();
    expect(screen.getByRole('row', { name: /Tech/ })).toHaveTextContent('AAPLNVDA');
    expect(screen.getByRole('row', { name: /Energy/ })).toHaveTextContent('no change');
    fireEvent.change(screen.getByLabelText('Message to Blake Capital (optional)'), { target: { value: 'Deal?' } });
    click(button('Send offer'));

    await waitFor(() => expect(currentLocation()).toBe('/leagues/3/trades?tab=outgoing'));
    expect(sent).toEqual([
      ['POST /leagues/3/trades', { toTeamId: 2, give: ['AAPL'], get: ['NVDA'], message: 'Deal?', counterTo: null }],
    ]);
    expect(screen.getByText('Offer sent to Blake Capital.')).toBeInTheDocument();
  });

  it('starts a counter-offer from the offer it answers', async () => {
    routes['GET /leagues/3/trades/rosters'] = desk();
    routes['GET /leagues/3/trades'] = center({ incoming: [trade()] });
    routes['POST /leagues/3/trades'] = trade({ id: 10, from: ALEX, to: BLAKE });
    show(<ProposeTradePage {...PROPS} />, '/leagues/3/trades/new?with=2&counter=9');

    expect(await screen.findByRole('heading', { level: 1, name: 'Counter Blake Capital’s offer' })).toBeInTheDocument();
    expect(screen.getByRole('checkbox', { name: /^Tech/ })).toBeChecked();
    click(screen.getByRole('checkbox', { name: /^Energy/ }));
    click(button('Review offer'));
    expect(screen.getByText(/turns down Blake Capital/)).toBeInTheDocument();
    click(button('Send offer'));

    await waitFor(() => expect(sent[0]?.[1]).toMatchObject({ give: ['AAPL', 'XOM'], get: ['NVDA', 'CVX'], counterTo: 9 }));
  });

  it("guesses a bot's answer, then shows the one it gives", async () => {
    routes['GET /leagues/3/trades/rosters'] = desk();
    routes['POST /leagues/3/trades'] = trade({ status: 'REJECTED', reason: 'Declined: MSFT has done better.' });
    show(<ProposeTradePage {...PROPS} />, '/leagues/3/trades/new');

    fireEvent.change(await screen.findByLabelText('Trade with'), { target: { value: '3' } });
    click(screen.getByRole('checkbox', { name: /^Energy/ }));
    expect(screen.getByText(/probably accept/)).toHaveTextContent('+9.0% over 3 months for +1.0%');
    click(screen.getByRole('checkbox', { name: /^Energy/ }));
    click(screen.getByRole('checkbox', { name: /^Tech/ }));
    expect(screen.getByText(/probably decline/)).toBeInTheDocument();
    click(button('Review offer'));
    expect(screen.queryByLabelText(/Message/)).not.toBeInTheDocument();
    click(button('Send offer'));

    expect(await screen.findByText('Declined: MSFT has done better.')).toBeInTheDocument();
    expect(currentLocation()).toBe('/leagues/3/trades?tab=history');
  });

  it('shows why a team cannot be asked, why an offer failed, and when trading is closed', async () => {
    const teams = desk().teams;
    routes['GET /leagues/3/trades/rosters'] = desk({ teams: [teams[0], teams[1], { ...teams[2], canOffer: false, whyNot: "Bots don't trade in this league." }] });
    routes['POST /leagues/3/trades'] = () => json(409, { message: "NVDA isn't on Blake Capital's roster." });
    const { unmount } = show(<ProposeTradePage {...PROPS} />, '/leagues/3/trades/new?with=3');
    expect(await screen.findByText(/Bots don't trade in this league/)).toBeInTheDocument();
    expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Trade with'), { target: { value: '2' } });
    click(screen.getByRole('checkbox', { name: /^Tech/ }));
    click(button('Review offer'));
    click(button('Send offer'));
    expect(await screen.findByRole('alert')).toHaveTextContent("NVDA isn't on Blake Capital's roster.");
    unmount();

    routes['GET /leagues/3/trades/rosters'] = desk({ window: CLOSED });
    show(<ProposeTradePage {...PROPS} />, '/leagues/3/trades/new');
    expect(await screen.findByRole('heading', { level: 1, name: 'Trading is closed' })).toBeInTheDocument();
  });
});

describe('MovesPage', () => {
  it('adds the stock in the address for the one in the same spot', async () => {
    routes['GET /leagues/3/free-agents'] = freeAgents();
    routes['POST /leagues/3/moves'] = { added: true, add: 'ORCL', drop: 'AAPL', effectiveLabel: 'Feb 2027', claim: null };
    show(<MovesPage {...PROPS} />, '/leagues/3/moves?add=orcl');

    const move = await screen.findByRole('region', { name: 'Your move' });
    expect(move).toHaveTextContent('Your Tech stock');
    expect(move).toHaveTextContent('Takes effect for Feb 2027');
    click(within(move).getByRole('button', { name: 'Add ORCL, drop AAPL' }));
    expect(sent).toEqual([]);
    click(button('Confirm move'));

    expect(await screen.findByText('ORCL is yours from Feb 2027. AAPL was dropped.')).toBeInTheDocument();
    expect(sent).toEqual([['POST /leagues/3/moves', { add: 'ORCL', drop: 'AAPL' }]]);
    await waitFor(() => expect(currentLocation()).toBe('/leagues/3/moves'));
  });

  it('claims a stock on waivers and lets the claim be withdrawn', async () => {
    const claim = { id: 5, add: 'SLB', drop: 'XOM', spot: 2, placedAt: soon(-1), settlesAt: soon(20), status: 'PENDING', reason: null };
    let claims = [];
    routes['GET /leagues/3/free-agents'] = () => freeAgents({ claims });
    routes['POST /leagues/3/moves'] = () => {
      claims = [claim];
      return { added: false, add: 'SLB', drop: 'XOM', effectiveLabel: null, claim };
    };
    routes['POST /leagues/3/moves/claims/5/cancel'] = () => {
      claims = [];
      return json(204);
    };
    show(<MovesPage {...PROPS} />, '/leagues/3/moves');

    click(await screen.findByRole('button', { name: 'Claim SLB' }));
    expect(screen.getByRole('region', { name: 'Your move' })).toHaveTextContent('lowest in the standings');
    click(button('Place claim'));
    click(button('Confirm claim'));
    click(await screen.findByRole('button', { name: 'Withdraw claim for SLB' }));
    click(button('Withdraw claim'));

    expect(await screen.findByText('Your claim for SLB was withdrawn.')).toBeInTheDocument();
    await waitFor(() => expect(screen.queryByText('Your waiver claims')).not.toBeInTheDocument());
    expect(sent[0]).toEqual(['POST /leagues/3/moves', { add: 'SLB', drop: 'XOM', claim: true }]);
  });

  it('filters the list, and stops adds once they are used up', async () => {
    routes['GET /leagues/3/free-agents'] = freeAgents({ addsLeft: 0, addsUsed: 1 });
    show(<MovesPage {...PROPS} />, '/leagues/3/moves?add=NVDA');

    expect(await screen.findByText('0 of 1 add left for Feb 2027')).toBeInTheDocument();
    expect(screen.getByText(/NVDA isn’t a free agent/)).toBeInTheDocument();
    expect(button('Add ORCL')).toBeDisabled();
    fireEvent.change(screen.getByLabelText('Roster spot'), { target: { value: '2' } });
    expect(screen.queryByText('ORCL')).not.toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Search'), { target: { value: 'zzz' } });
    expect(screen.getByText(/No free agents match/)).toBeInTheDocument();
  });
});

describe('TransactionsPage', () => {
  it('lists trades and pickups with links, a page at a time', async () => {
    const entry = { at: soon(-9), team: ALEX, otherTeam: null, effectiveMonth: 2, effectiveLabel: 'Feb 2027', spotLabel: null, add: null, drop: null, viaWaivers: false, swaps: [], reason: null };
    const first = { ...entry, id: 2, type: 'TRADE', otherTeam: BLAKE, swaps: [{ spot: 1, spotLabel: 'Tech', give: stock('AAPL', 1), get: stock('NVDA', 1) }] };
    const second = { ...entry, id: 1, type: 'PICKUP', add: 'SLB', drop: 'XOM', viaWaivers: true };
    routes['GET /leagues/3/transactions?page=0'] = { entries: [first], page: 0, size: 1, total: 2, hasMore: true };
    routes['GET /leagues/3/transactions?page=1'] = { entries: [second], page: 1, size: 1, total: 2, hasMore: false };
    show(<TransactionsPage {...PROPS} />, '/leagues/3/transactions');

    expect(await screen.findByRole('listitem')).toHaveTextContent('Alex United traded AAPL to Blake Capital for NVDA');
    expect(screen.getByRole('link', { name: 'Blake Capital' })).toHaveAttribute('href', '/leagues/3/teams/2');
    expect(screen.getByRole('link', { name: 'NVDA' })).toHaveAttribute('href', '/leagues/3/stocks/NVDA');
    click(button('Older'));

    expect(await screen.findByText('Page 2 of 2')).toBeInTheDocument();
    expect(screen.getByRole('listitem')).toHaveTextContent('Alex United added SLB off waivers and dropped XOM');
    expect(button('Older')).toBeDisabled();
  });

  it('is kind when nothing has happened', async () => {
    routes['GET /leagues/3/transactions?page=0'] = { entries: [], page: 0, size: 25, total: 0, hasMore: false };
    show(<TransactionsPage {...PROPS} />, '/leagues/3/transactions');
    expect(await screen.findByText('No moves yet')).toBeInTheDocument();
  });
});

describe('TradeSettingsPanel', () => {
  const RULES = { reviewEnabled: false, botsTrade: true, addsPerMonth: 1, maxAddsPerMonth: 3, tradeDeadline: soon(900), tradingAllowed: true, canEdit: true };

  it('saves changed rules', async () => {
    let rules = RULES;
    routes['GET /leagues/3/trades/settings'] = () => rules;
    routes['PUT /leagues/3/trades/settings'] = (body) => {
      rules = { ...rules, ...body };
      return rules;
    };
    show(<TradeSettingsPanel {...PROPS} />, '/');

    click(await screen.findByRole('checkbox', { name: /Review trades/ }));
    fireEvent.change(screen.getByLabelText(/Free-agent adds/), { target: { value: '2' } });
    click(button('Save trade rules'));

    expect(await screen.findByText('Trade rules saved.')).toBeInTheDocument();
    expect(sent[0][1]).toEqual({ reviewEnabled: true, botsTrade: true, addsPerMonth: 2 });
    expect(button('Save trade rules')).toBeDisabled();
  });

  it('is read-only for players', async () => {
    routes['GET /leagues/3/trades/settings'] = { ...RULES, canEdit: false };
    show(<TradeSettingsPanel {...PROPS} />, '/');
    expect(await screen.findByRole('checkbox', { name: /Bots trade/ })).toBeDisabled();
    expect(screen.getByText('Only the commissioner can change these.')).toBeInTheDocument();
  });
});

describe('the Trades badge', () => {
  it('counts waiting offers on the tab and in the phone menu', async () => {
    routes['GET /leagues/31/trades/pending-count'] = { incoming: 2 };
    show(
      <>
        <LeagueNav leagueId={31} canManage={false} />
        <MobileTabBar leagueId={31} leagueName="Club" canManage={false} theme="dark" onToggleTheme={() => {}} />
      </>,
      '/leagues/31',
    );

    expect(await screen.findByRole('link', { name: /^Trades\s?, 2 offers to answer$/ })).toBeInTheDocument();
    // Both bars share one request.
    expect(globalThis.fetch.mock.calls.filter(([url]) => String(url).endsWith('pending-count'))).toHaveLength(1);
    click(button(/^More/));
    expect(within(screen.getByRole('dialog', { name: 'More' })).getByRole('link', { name: /^Trades\s?, 2/ })).toBeInTheDocument();
  });

  it('shows nothing when there are none', async () => {
    routes['GET /leagues/32/trades/pending-count'] = { incoming: 0 };
    show(<LeagueNav leagueId={32} canManage={false} />, '/leagues/32');
    await act(async () => {});
    expect(screen.getByRole('link', { name: 'Trades' })).toBeInTheDocument();
  });
});
