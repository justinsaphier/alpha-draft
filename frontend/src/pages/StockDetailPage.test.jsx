import { act, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { beforeEach, describe, expect, test, vi } from 'vitest';
import StockDetailPage from './StockDetailPage.jsx';
import { forgetStockCards } from '../hooks/useStockCard.js';
import { LiveQuotesContext } from '../live/context.js';
import { createQuoteStore } from '../live/quoteStore.js';
import * as research from '../services/stockResearchService.js';
import { renderWithRouter } from '../test/renderWithRouter.jsx';
import { APPLE_CARD } from '../test/stockFixtures.js';

vi.mock('../services/stockResearchService.js');
// The chart library needs a real canvas; what it is given is what matters here.
vi.mock('../components/stock/PriceChart.jsx', () => ({
  default: ({ points, rangeLabel }) => <div data-testid="chart">{`${rangeLabel}: ${points.map((p) => p.value).join(' ')}`}</div>,
}));

const PLAYER = { token: 't', email: 'player@example.com', role: 'PLAYER' };
const ADMIN = { ...PLAYER, role: 'ADMIN' };
const OWNER = { teamId: 12, name: 'Bulls', color: '#123456', bot: false, mine: false };

const LEAGUE_STOCK = {
  ticker: 'AAPL',
  leagueStatus: 'IN_SEASON',
  ownership: { leagueId: 3, available: false, owner: OWNER, drafted: { round: 1, pick: 4, teamId: 12, teamName: 'Bulls' }, spot: 'TECH', canAdd: false },
  months: [
    {
      month: '2026-11', label: 'Nov 2026', state: 'FINAL', startPrice: 100, endPrice: 95, returnPct: -5,
      call: { teamId: 12, teamName: 'Bulls', teamColor: '#123456', direction: 'SHORT', levered: true, points: 10 },
    },
    {
      month: '2026-12', label: 'Dec 2026', state: 'LIVE', startPrice: 200, endPrice: 210, returnPct: 5,
      call: { teamId: 12, teamName: 'Bulls', teamColor: '#123456', direction: 'LONG', levered: false, points: 5 },
    },
  ],
};

let store;

beforeEach(() => {
  vi.resetAllMocks();
  window.localStorage.clear();
  forgetStockCards();
  store = createQuoteStore();
  research.getStockCard.mockResolvedValue(APPLE_CARD);
  research.getStockHistory.mockResolvedValue({ closes: APPLE_CARD.sparkline });
  research.getLeagueStock.mockResolvedValue(LEAGUE_STOCK);
});

function show({ leagueId = null, session = PLAYER, ticker = 'AAPL' } = {}) {
  const page = (
    <LiveQuotesContext value={{ store, client: { retain: () => () => {} } }}>
      <StockDetailPage leagueId={leagueId} />
    </LiveQuotesContext>
  );
  const path = leagueId == null ? '/stocks/:ticker' : '/leagues/:leagueId/stocks/:ticker';
  const route = leagueId == null ? `/stocks/${ticker}` : `/leagues/${leagueId}/stocks/${ticker}`;
  return renderWithRouter(page, { path, route, session });
}

const tick = (price, at = '2026-12-18T16:00:00Z') =>
  act(() => store.applyQuotes([{ ticker: 'AAPL', price, prevClose: 200, change: price - 200, changePct: (price / 200 - 1) * 100, at: Date.parse(at), live: true }]));

test('shows the company, its price record and its chart, without any league', async () => {
  show({ ticker: 'aapl' });
  expect(await screen.findByRole('heading', { level: 1, name: 'AAPL Apple Inc.' })).toBeInTheDocument();
  expect(screen.getByText('Cupertino, California')).toBeInTheDocument();
  expect(screen.getByText('52-week high')).toBeInTheDocument();
  expect(await screen.findByTestId('chart')).toHaveTextContent('Past 3 months: 220 222 225.64');
  expect(research.getLeagueStock).not.toHaveBeenCalled();
  expect(screen.queryByText('In this league')).not.toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Back to the stock pool' })).toHaveAttribute('href', '/stocks');
});

test('changing the range keeps the old line up until the new one is there', async () => {
  show();
  await screen.findByTestId('chart');
  let answer;
  research.getStockHistory.mockReturnValue(new Promise((resolve) => (answer = resolve)));
  const year = screen.getByRole('button', { name: '1Y' });
  fireEvent.click(year);
  expect(year).toHaveAttribute('aria-pressed', 'true');
  expect(screen.getByTestId('chart')).toHaveTextContent('Past 3 months');
  expect(research.getStockHistory).toHaveBeenLastCalledWith('AAPL', '1Y', 't', expect.any(AbortSignal));
  await act(async () => answer({ closes: [{ date: '2025-12-18', close: 180 }, { date: '2026-12-17', close: 225 }] }));
  expect(screen.getByTestId('chart')).toHaveTextContent('Past year: 180 225');
});

test('a live price moves the header, the last point of the chart and the live month together', async () => {
  show({ leagueId: 3 });
  await screen.findByTestId('chart');
  await screen.findByText('Dec 2026');
  tick(220);
  expect(screen.getByText('$220.00')).toBeInTheDocument();
  expect(screen.getByTestId('chart')).toHaveTextContent('222 225.64 220');
  const live = screen.getByText('Dec 2026').closest('tr');
  expect(live).toHaveTextContent('+10.00%');
  expect(live).toHaveTextContent('+10.0');
  tick(190);
  expect(screen.getByTestId('chart')).toHaveTextContent('222 225.64 190');
  expect(live).toHaveTextContent('-5.00%');
});

describe('in a league', () => {
  test('lists the months, newest first, with the calls made', async () => {
    show({ leagueId: 3 });
    expect(await screen.findByText('Drafted by Bulls in round 1, pick 4 overall.')).toBeInTheDocument();
    const rows = within(screen.getByRole('table')).getAllByRole('row').slice(1);
    expect(rows[0]).toHaveTextContent('Dec 2026');
    expect(rows[1]).toHaveTextContent(/Nov 2026-5.00%Short 2xBulls\+10.0/);
  });

  test('an available stock can be added', async () => {
    research.getStockCard.mockResolvedValue({ ...APPLE_CARD, league: { leagueId: 3, available: true, owner: null, canAdd: true } });
    show({ leagueId: 3 });
    expect(await screen.findByRole('link', { name: 'Add AAPL' })).toHaveAttribute('href', '/leagues/3/moves?add=AAPL');
    expect(screen.getByText('Available')).toBeInTheDocument();
  });

  test('someone outside the league still sees the stock, and why the league part is missing', async () => {
    research.getLeagueStock.mockRejectedValue(Object.assign(new Error('Only members of this league can see this.'), { status: 403 }));
    show({ leagueId: 3 });
    expect(await screen.findByText('Only members of this league can see this.')).toBeInTheDocument();
    expect(await screen.findByTestId('chart')).toBeInTheDocument();
  });
});

test('an unknown ticker says so and links back', async () => {
  const missing = Object.assign(new Error('No stock ZZZZ.'), { status: 404 });
  research.getStockCard.mockRejectedValue(missing);
  research.getStockHistory.mockRejectedValue(missing);
  show({ ticker: 'zzzz' });
  expect(await screen.findByRole('heading', { level: 1, name: 'No stock called ZZZZ' })).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'See every stock' })).toHaveAttribute('href', '/stocks');
});

test('a chart that fails to load can be tried again without losing the page', async () => {
  research.getStockHistory.mockRejectedValueOnce(new Error('Timed out'));
  show();
  expect(await screen.findByText('Could not load the chart')).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Try again' }));
  expect(await screen.findByTestId('chart')).toBeInTheDocument();
});

describe('the description', () => {
  test('an admin can rewrite it', async () => {
    research.saveBlurb.mockResolvedValue({});
    show({ session: ADMIN });
    fireEvent.click(await screen.findByRole('button', { name: 'Edit description' }));
    fireEvent.change(screen.getByLabelText('What AAPL does'), { target: { value: 'Makes phones.' } });
    research.getStockCard.mockResolvedValue({ ...APPLE_CARD, profile: { ...APPLE_CARD.profile, blurb: 'Makes phones.', blurbSource: 'admin', blurbSourceUrl: null } });
    fireEvent.click(screen.getByRole('button', { name: 'Save' }));
    await waitFor(() => expect(research.saveBlurb).toHaveBeenCalledWith('AAPL', 'Makes phones.', 't'));
    expect(await screen.findByText('Makes phones.')).toBeInTheDocument();
    expect(screen.queryByText('From Wikipedia')).not.toBeInTheDocument();

    research.restoreBlurb.mockResolvedValue({});
    fireEvent.click(screen.getByRole('button', { name: 'Edit description' }));
    fireEvent.click(screen.getByRole('button', { name: 'Use the original' }));
    await waitFor(() => expect(research.restoreBlurb).toHaveBeenCalledWith('AAPL', 't'));
  });

  test('a refused save keeps the text and says why; players never see the button', async () => {
    research.saveBlurb.mockRejectedValue(new Error('Too long.'));
    const { unmount } = show({ session: ADMIN });
    fireEvent.click(await screen.findByRole('button', { name: 'Edit description' }));
    fireEvent.click(screen.getByRole('button', { name: 'Save' }));
    expect(await screen.findByText('Too long.')).toBeInTheDocument();
    expect(screen.getByLabelText('What AAPL does')).toHaveValue(APPLE_CARD.profile.blurb);
    unmount();

    show();
    await screen.findByText('About the company');
    expect(screen.queryByRole('button', { name: 'Edit description' })).not.toBeInTheDocument();
  });
});
