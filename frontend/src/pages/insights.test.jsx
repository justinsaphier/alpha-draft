import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { Outlet, Route, Routes } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import PowerRankingsCard from '../components/insights/PowerRankingsCard.jsx';
import RecapCard from '../components/insights/RecapCard.jsx';
import { ApiError } from '../services/apiError.js';
import { getPowerRankings, getRecap, getRecaps } from '../services/insightsService.js';
import { currentLocation, renderWithRouter } from '../test/renderWithRouter.jsx';
import PowerRankingsPage from './PowerRankingsPage.jsx';
import RecapPage from './RecapPage.jsx';

vi.mock('../services/insightsService.js', () => ({ getRecaps: vi.fn(), getRecap: vi.fn(), getPowerRankings: vi.fn() }));

const ALEX = { id: 1, name: 'Alex United', color: '#111111', bot: false, ownerId: 4, ownerName: 'Alex Rivera' };
const BLAKE = { id: 2, name: 'Blake Capital', color: '#222222', bot: false, ownerId: 5, ownerName: 'Blake Chen' };
const ROBO = { id: 9, name: 'Robo Picks', color: '#333333', bot: true, ownerId: null, ownerName: null };
const text = (value) => ({ text: value });
const line = (...parts) => ({ text: parts.map((part) => part.text).join(''), parts });
const call = (teamId, ticker, points, changes = {}) => ({
  teamId, ticker, name: `${ticker} Inc.`, direction: 'LONG', levered: false, returnPct: points, points, ...changes,
});
const row = (rank, teamId, points, changes = {}) => ({
  rank, teamId, points, beatMarket: points > 5, right: 4, calls: 6, seasonRank: rank, seasonPoints: points, move: 0, best: null, worst: null, ...changes,
});

const issues = [
  { month: 1, label: 'Feb 2027', scoredAt: '2027-03-02T01:00:00Z', winners: [ALEX], points: 20 },
  { month: 0, label: 'Jan 2027', scoredAt: null, winners: [BLAKE, ROBO], points: 8 },
];
const recap = (changes = {}) => ({
  month: 1,
  label: 'Feb 2027',
  seasonMonths: 6,
  scoredAt: '2027-03-02T01:00:00Z',
  myTeamId: 1,
  teams: [ALEX, BLAKE, ROBO],
  headlines: [
    { kind: 'WINNER', line: line({ text: 'Alex United', teamId: 1 }, text(' won Feb 2027 with +20.0.')) },
    { kind: 'MARKET', line: line(text('1 of 3 teams beat the market.')) },
    { kind: 'BEST_CALL', line: line(text('Call of the month: '), { text: 'AAPL', ticker: 'AAPL' }) },
  ],
  table: [row(1, 1, 20, { move: 2, best: call(1, 'AAPL', 24, { levered: true }), worst: call(1, 'XOM', -4) }), row(2, 2, 3), row(3, 9, -6)],
  best: [call(1, 'AAPL', 24, { levered: true, returnPct: 12 })],
  worst: [call(9, 'T', -9, { direction: 'SHORT', returnPct: 9 })],
  awards: [{ title: 'Best short', teamId: 2, line: line({ text: 'CVX', ticker: 'CVX' }, text(' fell 6.0%.')) }],
  market: { points: 5, averageReturnPct: 0.7, beatenBy: 1, teams: 3 },
  matchup: { winner: { teamId: 2, points: 3, bestCall: call(2, 'CVX', 6) }, loser: { teamId: 9, points: -6, bestCall: null }, gap: 9 },
  draft: { steal: { teamId: 1, ticker: 'AAPL', name: 'AAPL Inc.', round: 5, overall: 14, points: 30 }, bust: null },
  ...changes,
});

const power = (changes = {}) => ({
  month: 1,
  label: 'Feb 2027',
  months: [{ month: 0, label: 'Jan 2027' }, { month: 1, label: 'Feb 2027' }],
  myTeamId: 9,
  rows: [ALEX, BLAKE, ROBO].map((team, i) => ({
    rank: i + 1, team, score: 100 - i * 45, seasonPoints: 20 - i * 10, monthPoints: 5, allPlay: { wins: 4 - i, losses: i, ties: i }, move: 1 - i, standing: i + 1,
    blurb: line({ text: 'NVDA', ticker: 'NVDA' }, text(` line ${i + 1}.`)),
  })),
  market: { score: 60, seasonPoints: 12, monthPoints: 4, allPlay: { wins: 2, losses: 4, ties: 0 }, after: 1 },
  ...changes,
});

const league = { id: 3, name: 'Test League', status: 'IN_SEASON', firstMonth: '2027-01', seasonMonths: 6, draftAt: null };

function open(route, card = league) {
  const props = { leagueId: 3, token: 't' };
  return renderWithRouter(
    <Routes>
      <Route path="/leagues/:leagueId" element={<Outlet context={{ ...props, league: card }} />}>
        <Route path="recap" element={<RecapPage {...props} />} />
        <Route path="recap/:month" element={<RecapPage {...props} />} />
        <Route path="power-rankings" element={<PowerRankingsPage {...props} />} />
        <Route path="*" element={null} />
      </Route>
    </Routes>,
    { route },
  );
}

beforeEach(() => {
  vi.clearAllMocks();
  getRecaps.mockResolvedValue(issues);
  getRecap.mockImplementation(async (id, month) => recap(month === 1 ? {} : { month: 0, label: 'Jan 2027' }));
  getPowerRankings.mockResolvedValue(power());
});

describe('RecapPage', () => {
  it('opens the latest month, with every name linked', async () => {
    open('/leagues/3/recap');
    expect(await screen.findByRole('heading', { level: 1, name: 'Feb 2027 recap' })).toBeInTheDocument();
    expect(getRecap).toHaveBeenCalledWith(3, 1, 't');
    expect(screen.getByText(/Month 2 of 6, scored March 1|Month 2 of 6, scored March 2/)).toBeInTheDocument();
    for (const link of screen.getAllByRole('link', { name: 'Alex United' })) expect(link).toHaveAttribute('href', '/leagues/3/teams/1');
    for (const link of screen.getAllByRole('link', { name: 'AAPL' })) expect(link).toHaveAttribute('href', '/leagues/3/stocks/AAPL');
    expect(screen.getAllByRole('link', { name: 'Alex Rivera' })[0]).toHaveAttribute('href', '/users/4');
    expect(screen.getByRole('link', { name: 'Compare the teams' })).toHaveAttribute('href', '/leagues/3/compare?a=2&b=9');
  });

  it('shows my month and puts the market in its place in the table', async () => {
    open('/leagues/3/recap/2');
    const mine = (await screen.findByRole('heading', { name: 'Your month' })).closest('section');
    expect(mine).toHaveTextContent('#1 of 3');
    expect(mine).toHaveTextContent('4 of 6');
    expect(within(mine).getByRole('link', { name: 'See your what-if card' })).toHaveAttribute('href', '/leagues/3/teams/1?month=2');
    const rows = screen.getAllByRole('row').slice(1);
    expect(rows.map((r) => r.textContent.match(/Alex United|The market|Blake Capital|Robo Picks/)[0])).toEqual([
      'Alex United', 'The market', 'Blake Capital', 'Robo Picks',
    ]);
    // Told by its own section, so it is not in the story as well.
    expect(screen.queryByText(/Call of the month/)).not.toBeInTheDocument();
  });

  it('switches months by address', async () => {
    open('/leagues/3/recap');
    const months = await screen.findByRole('navigation', { name: 'Recaps by month' });
    expect(within(months).getAllByRole('link').map((link) => link.textContent)).toEqual(['Jan 20272 winners', 'Feb 2027Alex United']);
    expect(within(months).getByRole('link', { name: /Feb 2027/ })).toHaveAttribute('aria-current', 'page');
    fireEvent.click(within(months).getByRole('link', { name: /Jan 2027/ }));
    expect(await screen.findByRole('heading', { level: 1, name: 'Jan 2027 recap' })).toBeInTheDocument();
    expect(currentLocation()).toBe('/leagues/3/recap/1');
  });

  it('copies the whole story for the group chat', async () => {
    const writeText = vi.fn().mockResolvedValue();
    vi.stubGlobal('navigator', { ...window.navigator, clipboard: { writeText } });
    open('/leagues/3/recap');
    fireEvent.click(await screen.findByRole('button', { name: 'Share recap' }));
    expect(await screen.findByText(/Recap copied/)).toBeInTheDocument();
    expect(writeText.mock.calls[0][0]).toBe(
      `Test League: Feb 2027 recap\n\n• Alex United won Feb 2027 with +20.0.\n• 1 of 3 teams beat the market.\n• Call of the month: AAPL\n\n${window.location.origin}/leagues/3/recap/2`,
    );
    vi.unstubAllGlobals();
  });

  it('works without the market, my team or any stand-out pick', async () => {
    getRecap.mockResolvedValue(recap({ market: null, myTeamId: null, awards: [], best: [], matchup: null, draft: { steal: null, bust: null } }));
    open('/leagues/3/recap');
    expect(await screen.findByText('Nobody made points this month.')).toBeInTheDocument();
    expect(screen.getByText('No pick stands out yet.')).toBeInTheDocument();
    expect(screen.queryByText('The market')).not.toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Your month' })).not.toBeInTheDocument();
  });

  it('says when the first recap comes, and what a wrong month means', async () => {
    getRecaps.mockResolvedValueOnce([]);
    const { unmount } = open('/leagues/3/recap');
    expect(await screen.findByText(/arrives when Jan 2027 is scored/)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Set your calls' })).toHaveAttribute('href', '/leagues/3/calls');
    unmount();
    open('/leagues/3/recap/9');
    expect(await screen.findByRole('link', { name: 'Read the latest recap' })).toHaveAttribute('href', '/leagues/3/recap');
    expect(getRecap).not.toHaveBeenCalled();
  });

  it('explains a closed door and lets a failed load try again', async () => {
    getRecaps.mockRejectedValueOnce(new ApiError(403, 'Only league members can read the recap and the power rankings.'));
    const { unmount } = open('/leagues/3/recap');
    expect(await screen.findByRole('heading', { name: 'For league members' })).toBeInTheDocument();
    unmount();
    getRecap.mockRejectedValueOnce(new ApiError(500, 'The server had a problem.'));
    open('/leagues/3/recap');
    expect(await screen.findByText('The server had a problem.')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByRole('heading', { level: 1, name: 'Feb 2027 recap' })).toBeInTheDocument();
  });
});

describe('PowerRankingsPage', () => {
  it('ranks the teams with the market in between', async () => {
    open('/leagues/3/power-rankings');
    await screen.findByRole('heading', { level: 1, name: 'Power rankings' });
    const rows = screen.getAllByRole('listitem');
    expect(rows).toHaveLength(4);
    expect(rows[0]).toHaveTextContent(/1▲1Up 1Alex UnitedAlex RiveraNVDA line 1\./);
    expect(rows[1]).toHaveTextContent('The market');
    expect(rows[2]).toHaveTextContent('3-1-1');
    expect(rows[3]).toHaveTextContent(/Down 1Robo PicksYouBot/);
    expect(within(rows[0]).getByRole('link', { name: 'NVDA' })).toHaveAttribute('href', '/leagues/3/stocks/NVDA');
    expect(getPowerRankings).toHaveBeenCalledWith(3, null, 't');
  });

  it('opens the month in the address', async () => {
    open('/leagues/3/power-rankings?month=1');
    const months = await screen.findByRole('navigation', { name: 'Rankings by month' });
    expect(getPowerRankings).toHaveBeenCalledWith(3, 0, 't');
    fireEvent.click(within(months).getByRole('link', { name: 'Feb 2027' }));
    await waitFor(() => expect(getPowerRankings).toHaveBeenLastCalledWith(3, 1, 't'));
  });

  it('waits kindly for the first scored month and turns down one that is not scored', async () => {
    getPowerRankings.mockResolvedValueOnce({ month: null, label: null, months: [], myTeamId: 1, rows: [], market: null });
    const { unmount } = open('/leagues/3/power-rankings');
    expect(await screen.findByText('They start once Jan 2027 is scored.')).toBeInTheDocument();
    unmount();
    getPowerRankings.mockRejectedValueOnce(new ApiError(404, 'Jun 2027 has not been scored yet.'));
    open('/leagues/3/power-rankings?month=6');
    expect(await screen.findByRole('link', { name: 'See the latest rankings' })).toBeInTheDocument();
  });
});

describe('cards for other pages', () => {
  it('RecapCard announces the latest recap, and is silent without one', async () => {
    const { unmount } = renderWithRouter(<RecapCard leagueId={3} token="t" />);
    expect(await screen.findByRole('heading', { name: 'The Feb 2027 recap is out' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Read the recap' })).toHaveAttribute('href', '/leagues/3/recap/2');
    unmount();
    getRecaps.mockRejectedValueOnce(new ApiError(403, 'No.'));
    renderWithRouter(<RecapCard leagueId={3} token="t" />);
    await waitFor(() => expect(getRecaps).toHaveBeenCalledTimes(2));
    expect(screen.queryByRole('heading')).not.toBeInTheDocument();
  });

  it('PowerRankingsCard shows the top three and my team', async () => {
    getPowerRankings.mockResolvedValue(
      power({ rows: [ALEX, BLAKE, { ...ALEX, id: 7, name: 'Third' }, { ...ALEX, id: 8, name: 'Fourth' }, ROBO].map((team, i) => ({ ...power().rows[0], team, rank: i + 1 })) }),
    );
    renderWithRouter(<PowerRankingsCard leagueId={3} token="t" />);
    await screen.findByRole('heading', { name: 'Power rankings' });
    expect(screen.getAllByRole('listitem')).toHaveLength(4);
    expect(screen.getByText('Robo Picks')).toBeInTheDocument();
    expect(screen.queryByText('Fourth')).not.toBeInTheDocument();
  });
});
