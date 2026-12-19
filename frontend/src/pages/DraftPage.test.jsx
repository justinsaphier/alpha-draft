import { act, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest';
import DraftPage from './DraftPage.jsx';
import { forgetStockCards } from '../hooks/useStockCard.js';
import { LiveQuotesContext } from '../live/context.js';
import { createQuoteStore } from '../live/quoteStore.js';
import * as draftService from '../services/draftService.js';
import * as leagueService from '../services/leagueService.js';
import * as research from '../services/stockResearchService.js';
import { currentLocation, renderWithRouter } from '../test/renderWithRouter.jsx';
import { APPLE_CARD } from '../test/stockFixtures.js';

vi.mock('../services/draftService.js');
vi.mock('../services/leagueService.js');
vi.mock('../services/stockResearchService.js');

const ROUNDS = [
  { round: 1, spot: 1, label: 'Technology', sectors: ['Technology'] },
  { round: 2, spot: 2, label: 'Financials / Real Estate', sectors: ['Financials', 'Real Estate'] },
];
const stock = (ticker, name, sector, lastClose, month = null) => ({ ticker, name, sector, lastClose, month });
const POOL = [
  stock('NVDA', 'Nvidia', 'Technology', 180, 4.2),
  stock('AAPL', 'Apple Inc.', 'Technology', 225),
  stock('MSFT', 'Microsoft', 'Technology', 430),
  stock('JPM', 'JPMorgan Chase', 'Financials', 240),
  stock('PLD', 'Prologis', 'Real Estate', 110),
];
const TEAMS = [
  { id: 11, name: 'Bulls', color: '#aa0000' },
  { id: 12, name: 'Bears', color: '#00aa00' },
];
// Snake order for two teams and two rounds: Bulls, Bears, Bears, Bulls.
const ORDER = [[1, 1, 0], [2, 1, 1], [3, 2, 1], [4, 2, 0]];

// The board after `tickers` were drafted in order, as Bulls (team 11) sees it.
function board(tickers = [], patch = {}) {
  const picks = ORDER.map(([overall, round, team], i) => ({
    overall,
    round,
    spot: round,
    spotLabel: ROUNDS[round - 1].label,
    teamId: TEAMS[team].id,
    teamName: TEAMS[team].name,
    teamColor: TEAMS[team].color,
    ticker: tickers[i] ?? null,
  }));
  const turn = picks[tickers.length] ?? null;
  const next = picks.find((p) => !p.ticker && p.teamId === 11) ?? null;
  return {
    status: turn ? 'DRAFTING' : 'PRESEASON',
    currentOverall: turn?.overall ?? null,
    myTurn: turn?.teamId === 11,
    onTheClock: turn?.teamName ?? null,
    onTheClockUntil: turn ? new Date(Date.now() + 60_000).toISOString() : null,
    picks,
    eligible: [],
    myTeamId: 11,
    myNextOverall: next?.overall ?? null,
    picksUntilMyTurn: next ? next.overall - turn.overall : null,
    myAutodraft: false,
    pickSeconds: 90,
    draftAt: null,
    serverTime: new Date().toISOString(),
    rounds: ROUNDS,
    teamsInRoom: [11],
    ...patch,
  };
}
const watching = { myTeamId: null, myTurn: false, myNextOverall: null, picksUntilMyTurn: null };
const lobby = (patch = {}) =>
  board([], {
    status: 'REGISTRATION', picks: [], currentOverall: null, myTurn: false, onTheClock: null, onTheClockUntil: null,
    myNextOverall: null, picksUntilMyTurn: null, ...patch,
  });
const SUMMARY = {
  id: 3, name: 'Friends', leagueSize: 6, canManage: false, inviteCode: null, myRequest: null,
  teams: TEAMS.map((t) => ({ ...t, bot: false, ownerId: 1 })),
};

beforeEach(() => {
  vi.resetAllMocks();
  vi.useFakeTimers({ shouldAdvanceTime: true });
  window.localStorage.clear();
  document.title = 'Draft room · Friends · Alpha Draft';
  forgetStockCards();
  research.getStockStats.mockResolvedValue(POOL);
  research.getStockCard.mockResolvedValue(APPLE_CARD);
  leagueService.getLeague.mockResolvedValue(SUMMARY);
  leagueService.getStandings.mockResolvedValue([]);
  draftService.getQueue.mockResolvedValue({ tickers: [], dropped: [] });
  draftService.saveQueue.mockImplementation(async (id, tickers) => ({ tickers, dropped: [] }));
});
afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  Object.defineProperty(document, 'hidden', { configurable: true, value: false });
});

const render = () =>
  renderWithRouter(
    <LiveQuotesContext value={{ store: createQuoteStore(), client: { retain: () => () => {} } }}>
      <DraftPage leagueId={3} token="t" onUnauthorized={() => {}} />
    </LiveQuotesContext>,
    { route: '/leagues/3/draft' },
  );

async function show(draft) {
  draftService.getDraft.mockResolvedValue(draft);
  const view = render();
  await screen.findByRole('heading', { level: 1 });
  return view;
}

async function nextBoard(draft, ms = 4000) {
  draftService.getDraft.mockResolvedValue(draft);
  await act(() => vi.advanceTimersByTimeAsync(ms));
}

const heading = () => screen.getByRole('heading', { level: 1 });
const queueOrder = () =>
  screen.queryAllByRole('button', { name: /^Take .* out of your queue$/ }).map((b) => b.getAttribute('aria-label').split(' ')[1]);

describe('on your turn', () => {
  test('picking asks first, then fills the roster', async () => {
    await show(board());
    expect(heading()).toHaveTextContent('It’s your pick!');
    fireEvent.click(await screen.findByRole('button', { name: 'Draft AAPL' }));
    const dialog = screen.getByRole('alertdialog');
    expect(dialog).toHaveTextContent('Apple Inc. fills your Technology spot');
    expect(draftService.makePick).not.toHaveBeenCalled();

    draftService.makePick.mockResolvedValue(board(['AAPL']));
    fireEvent.click(within(dialog).getByRole('button', { name: 'Draft AAPL' }));
    expect(await screen.findByText('AAPL is yours.')).toBeInTheDocument();
    expect(draftService.makePick).toHaveBeenCalledWith(3, 'AAPL', 't');
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
    expect(heading()).toHaveTextContent('On the clock: Bears');
    expect(screen.getByText('Your next pick: #4 (in 2 picks)')).toBeInTheDocument();
    expect(screen.getByText('1 of 2 filled')).toBeInTheDocument();
  });

  test('a refused pick says why and shows the latest board', async () => {
    await show(board());
    fireEvent.click(await screen.findByRole('button', { name: 'Draft AAPL' }));
    draftService.makePick.mockRejectedValue(new Error('It is not your pick.'));
    draftService.getDraft.mockResolvedValue(board(['NVDA']));
    fireEvent.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Draft AAPL' }));
    expect(await screen.findByText('It is not your pick.')).toBeInTheDocument();
    await waitFor(() => expect(heading()).toHaveTextContent('Bears'));
  });

  test('the question goes away when time runs out', async () => {
    await show(board());
    fireEvent.click(await screen.findByRole('button', { name: 'Draft AAPL' }));
    await nextBoard(board(['NVDA']));
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
  });

  test('offers the queued stocks that fit the round', async () => {
    draftService.getQueue.mockResolvedValue({ tickers: ['JPM', 'MSFT'], dropped: [] });
    await show(board());
    const banner = screen.getByRole('region', { name: 'Your pick' });
    expect(await within(banner).findByRole('button', { name: 'Draft MSFT' })).toBeInTheDocument();
    expect(within(banner).queryByRole('button', { name: 'Draft JPM' })).not.toBeInTheDocument();
  });

  test('the tab title flashes and then goes back', async () => {
    vi.useFakeTimers(); // A clock that stands still: on a slow machine a flash passes while the page renders.
    draftService.getDraft.mockResolvedValue(board());
    const { unmount } = render();
    await act(() => vi.advanceTimersByTimeAsync(0));
    const usual = 'Draft room · Friends · Alpha Draft';
    expect(document.title).toBe(`Your pick! · ${usual}`);
    await act(() => vi.advanceTimersByTimeAsync(1000));
    expect(document.title).toBe(usual);
    await act(() => vi.advanceTimersByTimeAsync(1000));
    expect(document.title).toBe(`Your pick! · ${usual}`);
    unmount();
    expect(document.title).toBe(usual);
  });
});

describe('the list of stocks', () => {
  test('opens on your next round, and search finds stocks in the others', async () => {
    await show(board(['AAPL'])); // Round 1 is done for Bulls, so round 2 is next.
    const round = screen.getByLabelText('Round');
    expect(round).toHaveValue('2');
    expect(await screen.findByRole('button', { name: 'Add JPM to your queue' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /^Draft / })).not.toBeInTheDocument();
    fireEvent.change(screen.getByLabelText('Search stocks'), { target: { value: 'nvid' } });
    fireEvent.click(screen.getByRole('button', { name: 'See 1 in other rounds' }));
    expect(round).toHaveValue('all');
    expect(screen.getByText('Nvidia')).toBeInTheDocument();
    // Their technology spot is filled, so it can't be queued.
    expect(screen.queryByRole('button', { name: /NVDA to your queue/ })).not.toBeInTheDocument();
  });

  test('sorts by the stored close, leaves out drafted stocks, and has no queue for a spectator', async () => {
    await show(board(['AAPL'], watching));
    await screen.findByText('Nvidia');
    fireEvent.change(screen.getByLabelText('Sort by'), { target: { value: 'closeHigh' } });
    const names = within(screen.getByText('Nvidia').closest('ul')).getAllByRole('link').map((l) => l.textContent);
    expect(names).toHaveLength(2);
    expect(names[0]).toContain('MSFT');
    expect(screen.queryByText('My queue')).not.toBeInTheDocument();
  });
});

describe('the queue', () => {
  test('adds, reorders by button and keyboard, and removes, saving each time', async () => {
    draftService.getQueue.mockResolvedValue({ tickers: ['AAPL', 'MSFT'], dropped: [] });
    await show(board());
    await screen.findByText('2 queued');
    fireEvent.click(await screen.findByRole('button', { name: 'Add NVDA to your queue' }));
    expect(queueOrder()).toEqual(['AAPL', 'MSFT', 'NVDA']);
    fireEvent.click(screen.getByRole('button', { name: 'Move NVDA up' }));
    expect(queueOrder()).toEqual(['AAPL', 'NVDA', 'MSFT']);
    expect(screen.getByRole('button', { name: 'Move NVDA up' })).toHaveFocus();
    fireEvent.keyDown(document.activeElement, { key: 'ArrowUp', altKey: true });
    expect(queueOrder()).toEqual(['NVDA', 'AAPL', 'MSFT']);
    expect(screen.getByRole('button', { name: 'Move NVDA down' })).toHaveFocus();
    fireEvent.click(screen.getByRole('button', { name: 'Take AAPL out of your queue' }));
    await waitFor(() => expect(draftService.saveQueue).toHaveBeenLastCalledWith(3, ['NVDA', 'MSFT'], 't'));
    expect(queueOrder()).toEqual(['NVDA', 'MSFT']);
  });

  test('quick changes are saved one at a time, the last one last', async () => {
    const answers = [];
    draftService.saveQueue.mockImplementation(
      (id, tickers) => new Promise((resolve) => answers.push(() => resolve({ tickers, dropped: [] }))),
    );
    await show(board());
    fireEvent.click(await screen.findByRole('button', { name: 'Add NVDA to your queue' }));
    fireEvent.click(screen.getByRole('button', { name: 'Add AAPL to your queue' }));
    fireEvent.click(screen.getByRole('button', { name: 'Add MSFT to your queue' }));
    expect(draftService.saveQueue).toHaveBeenCalledTimes(1);
    await act(async () => answers.shift()());
    expect(draftService.saveQueue).toHaveBeenCalledTimes(2);
    expect(draftService.saveQueue).toHaveBeenLastCalledWith(3, ['NVDA', 'AAPL', 'MSFT'], 't');
    expect(queueOrder()).toEqual(['NVDA', 'AAPL', 'MSFT']);
    await act(async () => answers.shift()());
    expect(draftService.saveQueue).toHaveBeenCalledTimes(2);
  });

  test('a failed save puts the old queue back and says so', async () => {
    draftService.getQueue.mockResolvedValue({ tickers: ['AAPL'], dropped: [] });
    draftService.saveQueue.mockRejectedValue(new Error('Server busy.'));
    await show(board());
    await screen.findByText('1 queued');
    fireEvent.click(await screen.findByRole('button', { name: 'Add NVDA to your queue' }));
    expect(await screen.findByText('Your queue was not saved. Server busy.')).toBeInTheDocument();
    expect(queueOrder()).toEqual(['AAPL']);
  });

  test('a stock someone else takes leaves the queue, with a note', async () => {
    draftService.getQueue.mockResolvedValue({ tickers: ['JPM', 'PLD'], dropped: [] });
    await show(board(['AAPL', 'MSFT']));
    await screen.findByText('2 queued');
    await nextBoard(board(['AAPL', 'MSFT', 'JPM']));
    expect(screen.getByText('Bears took JPM from your queue.')).toBeInTheDocument();
    expect(queueOrder()).toEqual(['PLD']);
  });
});

describe('autodraft', () => {
  test('turns on at once while waiting', async () => {
    await show(board(['AAPL']));
    draftService.setAutodraft.mockResolvedValue({ enabled: true });
    draftService.getDraft.mockResolvedValue(board(['AAPL'], { myAutodraft: true }));
    fireEvent.click(screen.getByRole('switch', { name: 'Autodraft' }));
    await waitFor(() => expect(screen.getByRole('switch', { name: 'Autodraft' })).toBeChecked());
    expect(draftService.setAutodraft).toHaveBeenCalledWith(3, true, 't');
  });

  test('asks first when it would pick right now', async () => {
    await show(board());
    fireEvent.click(screen.getByRole('switch', { name: 'Autodraft' }));
    expect(screen.getByRole('alertdialog')).toHaveTextContent('your pick is made right away');
    expect(draftService.setAutodraft).not.toHaveBeenCalled();
    draftService.setAutodraft.mockResolvedValue({ enabled: true });
    draftService.getDraft.mockResolvedValue(board(['MSFT'], { myAutodraft: true }));
    fireEvent.click(screen.getByRole('button', { name: 'Turn it on' }));
    await waitFor(() => expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument());
    expect(draftService.setAutodraft).toHaveBeenCalledTimes(1);
  });
});

describe('the stock drawer', () => {
  test('opens from the list, drafts after asking, and gives the focus back on Escape', async () => {
    await show(board());
    const link = (await screen.findByText('Apple Inc.')).closest('a');
    link.focus();
    fireEvent.click(link);
    expect(currentLocation()).toBe('/leagues/3/draft');
    const drawer = screen.getByRole('dialog', { name: 'AAPL, round 1' });
    expect(await within(drawer).findByText('Apple Inc. makes the iPhone.')).toBeInTheDocument();
    fireEvent.keyDown(document, { key: 'Escape' });
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(link).toHaveFocus();

    fireEvent.click(link);
    const again = within(screen.getByRole('dialog'));
    fireEvent.click(again.getByRole('button', { name: 'Queue +' }));
    expect(queueOrder()).toEqual(['AAPL']);
    fireEvent.click(again.getByRole('button', { name: 'Draft AAPL' }));
    draftService.makePick.mockRejectedValueOnce(new Error('Try that again.'));
    fireEvent.click(again.getByRole('button', { name: 'Yes, draft AAPL' }));
    expect(await again.findByText('Try that again.')).toBeInTheDocument();
    draftService.makePick.mockResolvedValue(board(['AAPL']));
    fireEvent.click(again.getByRole('button', { name: 'Draft AAPL' }));
    fireEvent.click(again.getByRole('button', { name: 'Yes, draft AAPL' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(draftService.makePick).toHaveBeenCalledTimes(2);
  });

  test('a drafted stock on the board says who has it; a Ctrl click is left to the browser', async () => {
    await show(board(['AAPL', 'MSFT']));
    const cell = within(screen.getByRole('table')).getByRole('link', { name: 'MSFT' });
    expect(cell).toHaveAttribute('href', '/leagues/3/stocks/MSFT');
    fireEvent.click(cell, { ctrlKey: true });
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    fireEvent.click(cell);
    const drawer = screen.getByRole('dialog');
    expect(drawer).toHaveTextContent('Drafted by Bears at #2.');
    expect(within(drawer).queryByRole('button', { name: 'Queue +' })).not.toBeInTheDocument();
  });
});

describe('staying up to date', () => {
  test('the countdown follows the server’s clock, not this device’s', async () => {
    const server = Date.now() + 3_600_000; // This device is an hour behind.
    await show(board([], { serverTime: new Date(server).toISOString(), onTheClockUntil: new Date(server + 29_000).toISOString() }));
    const timer = screen.getByRole('timer');
    expect(timer).toHaveTextContent(/0:2[89]/);
    expect(timer).toHaveClass('is-low');
    draftService.getDraft.mockReturnValue(new Promise(() => {}));
    await act(() => vi.advanceTimersByTimeAsync(20_000));
    expect(timer).toHaveClass('is-urgent');
    await act(() => vi.advanceTimersByTimeAsync(12_000));
    expect(timer).toHaveTextContent('0:00picking for you…');
  });

  test('the first load can be tried again, and a failed poll keeps the board', async () => {
    draftService.getDraft.mockRejectedValueOnce(new Error('No answer.'));
    render();
    expect(await screen.findByText('No answer.')).toBeInTheDocument();
    draftService.getDraft.mockResolvedValue(board(['AAPL']));
    fireEvent.click(screen.getByRole('button', { name: 'Try again' }));
    await waitFor(() => expect(heading()).toHaveTextContent('Bears'));
    draftService.getDraft.mockRejectedValueOnce(new Error('Blip.'));
    await act(() => vi.advanceTimersByTimeAsync(4000));
    expect(heading()).toHaveTextContent('Bears');
    await nextBoard(board(['AAPL', 'MSFT', 'JPM']));
    expect(heading()).toHaveTextContent('It’s your pick!');
  });

  test('tells an opted-in player in another tab that they are up, once', async () => {
    const notes = vi.fn();
    class FakeNotification {
      static permission = 'default';
      static requestPermission = vi.fn(async () => {
        FakeNotification.permission = 'granted';
        return 'granted';
      });
      constructor(title, options) {
        notes(title, options.body);
      }
    }
    vi.stubGlobal('Notification', FakeNotification);
    await show(board(['AAPL', 'MSFT']));
    const button = screen.getByRole('button', { name: 'Notify me when I’m up' });
    expect(FakeNotification.requestPermission).not.toHaveBeenCalled();
    fireEvent.click(button);
    await waitFor(() => expect(button).toHaveAttribute('aria-pressed', 'true'));
    Object.defineProperty(document, 'hidden', { configurable: true, value: true });
    fireEvent(document, new Event('visibilitychange'));
    await nextBoard(board(['AAPL', 'MSFT', 'JPM']), 10_000);
    await act(() => vi.advanceTimersByTimeAsync(20_000));
    expect(notes).toHaveBeenCalledTimes(1);
    expect(notes).toHaveBeenCalledWith('It’s your pick!', 'Round 2: draft a Financials / Real Estate stock in Friends.');
  });

  test('blocked notifications are explained, and sound is remembered', async () => {
    vi.stubGlobal('Notification', { permission: 'denied' });
    const { unmount } = await show(board());
    expect(screen.getByText(/Notifications are blocked/)).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Sound when I’m up' }));
    unmount();
    await show(board());
    expect(screen.getByRole('button', { name: 'Sound when I’m up' })).toHaveAttribute('aria-pressed', 'true');
  });
});

describe('before and after', () => {
  test('the lobby counts down, shows who is there, and turns into the draft', async () => {
    await show(lobby({ draftAt: new Date(Date.now() + 10_000).toISOString() }));
    expect(screen.getByRole('timer')).toHaveTextContent(/00hours00min(10|09)sec/);
    expect((await screen.findByText('Bears')).closest('li')).toHaveTextContent('Away');
    expect(screen.getByText('Bulls').closest('li')).toHaveTextContent('In the room');
    expect(screen.getByText(/4 seats are open/)).toBeInTheDocument();
    fireEvent.click(await screen.findByRole('button', { name: 'Add AAPL to your queue' }));
    expect(draftService.saveQueue).toHaveBeenCalledWith(3, ['AAPL'], 't');
    await nextBoard(board(['NVDA']), 12_000);
    expect(screen.getByText('The draft has started!')).toBeInTheDocument();
    expect(heading()).toHaveTextContent('Bears');
  });

  test('someone without a team can look around but not queue', async () => {
    await show(lobby({ myTeamId: null }));
    expect(screen.getByText(/You don’t have a team here yet/)).toBeInTheDocument();
    await screen.findByText('Nvidia');
    expect(screen.queryByRole('button', { name: /your queue/ })).not.toBeInTheDocument();
    expect(draftService.getQueue).not.toHaveBeenCalled();
  });

  test('the results list every roster, yours first, and lead to the first calls', async () => {
    await show(board(['AAPL', 'MSFT', 'JPM', 'PLD']));
    expect(screen.getByRole('link', { name: 'Set your first calls' })).toHaveAttribute('href', '/leagues/3/calls');
    const teams = screen.getAllByRole('heading', { level: 3 });
    expect(teams.map((h) => h.textContent)).toEqual(['Bullsyou', 'Bears']);
    expect(teams[0].closest('li')).toHaveTextContent('PLD');
    draftService.getDraft.mockClear();
    await act(() => vi.advanceTimersByTimeAsync(60_000));
    expect(draftService.getDraft).not.toHaveBeenCalled();
  });

  test('the results are for the league’s players', async () => {
    await show(board(['AAPL', 'MSFT', 'JPM', 'PLD'], watching));
    expect(await screen.findByText(/Only players in this league/)).toBeInTheDocument();
  });
});
