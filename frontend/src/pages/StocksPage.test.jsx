import { screen, fireEvent, waitFor, waitForElementToBeRemoved, within } from '@testing-library/react';
import { vi } from 'vitest';
import StocksPage from './StocksPage';
import { forgetStockCards } from '../hooks/useStockCard.js';
import { useLeagueContext } from '../routes/useLeagueContext.js';
import { getOwners } from '../services/leagueService.js';
import * as research from '../services/stockResearchService.js';
import * as stockService from '../services/stockService.js';
import { currentLocation, renderWithRouter } from '../test/renderWithRouter.jsx';
import { APPLE_CARD } from '../test/stockFixtures.js';

vi.mock('../services/stockService.js');
vi.mock('../services/stockResearchService.js');
vi.mock('../services/leagueService.js');
vi.mock('../routes/useLeagueContext.js');

const APPLE = { id: 1, ticker: 'AAPL', name: 'Apple Inc.', sector: 'Technology' };

const ADMIN_SESSION = { token: 'admin-token', email: 'admin@example.com', role: 'ADMIN' };
const PLAYER_SESSION = { token: 'player-token', email: 'player@example.com', role: 'PLAYER' };

function renderPage(session = ADMIN_SESSION, props = {}, route = '/stocks') {
  return renderWithRouter(<StocksPage {...props} />, { route, session });
}

// The add form and the rows' Edit and Delete are behind this button.
async function openAdminTools() {
  await screen.findByText('AAPL');
  fireEvent.click(screen.getByRole('button', { name: 'Manage pool' }));
}

afterEach(() => {
  window.localStorage.clear();
});

beforeEach(() => {
  vi.resetAllMocks();
  forgetStockCards();
  stockService.getStocks.mockResolvedValue([APPLE]);
  research.getStockStats.mockResolvedValue([]);
});

test('shows the stocks loaded from the backend', async () => {
  renderPage();
  expect(await screen.findByText('AAPL')).toBeInTheDocument();
});

test('adds a created stock to the list without reloading', async () => {
  stockService.createStock.mockResolvedValue({
    id: 7,
    ticker: 'MSFT',
    name: 'Microsoft Corporation',
    sector: 'Technology',
  });
  renderPage();
  await openAdminTools();
  fireEvent.change(screen.getByLabelText('Ticker'), { target: { value: 'MSFT' } });
  fireEvent.change(screen.getByLabelText('Company name'), {
    target: { value: 'Microsoft Corporation' },
  });

  fireEvent.click(screen.getByText('Add Stock'));

  expect(await screen.findByText('MSFT')).toBeInTheDocument();
  expect(screen.getByText('AAPL')).toBeInTheDocument();
  expect(stockService.getStocks).toHaveBeenCalledTimes(1);
});

test('shows an error when the create request fails', async () => {
  stockService.createStock.mockRejectedValue(new Error('Request failed: 400'));
  renderPage();
  await openAdminTools();
  fireEvent.change(screen.getByLabelText('Ticker'), { target: { value: 'BAD' } });
  fireEvent.change(screen.getByLabelText('Company name'), { target: { value: 'Bad Co' } });

  fireEvent.click(screen.getByText('Add Stock'));

  expect(await screen.findByText(/Could not add BAD/)).toBeInTheDocument();
});

test('edits a stock through PUT and shows the change without reloading', async () => {
  stockService.updateStock.mockResolvedValue({ ...APPLE, name: 'Apple Incorporated' });
  renderPage();
  await openAdminTools();
  fireEvent.click(screen.getByText('Edit'));
  fireEvent.change(screen.getAllByLabelText('Company name')[1], {
    target: { value: 'Apple Incorporated' },
  });

  fireEvent.click(screen.getByText('Save'));

  expect(await screen.findByText('Apple Incorporated')).toBeInTheDocument();
  expect(stockService.updateStock).toHaveBeenCalledWith(1, {
    ticker: 'AAPL',
    name: 'Apple Incorporated',
    sector: 'Technology',
  }, 'admin-token');
  expect(screen.queryByText('Save')).not.toBeInTheDocument();
  expect(stockService.getStocks).toHaveBeenCalledTimes(1);
});

test('cancelling an edit leaves the stock unchanged', async () => {
  renderPage();
  await openAdminTools();
  fireEvent.click(screen.getByText('Edit'));

  fireEvent.click(screen.getByText('Cancel'));

  expect(screen.getByText('Apple Inc.')).toBeInTheDocument();
  expect(stockService.updateStock).not.toHaveBeenCalled();
});

test('deletes a stock through DELETE and removes it without reloading', async () => {
  stockService.deleteStock.mockResolvedValue(undefined);
  renderPage();
  await openAdminTools();

  fireEvent.click(screen.getByText('Delete'));
  expect(stockService.deleteStock).not.toHaveBeenCalled();
  fireEvent.click(screen.getByText('Confirm?'));

  await waitForElementToBeRemoved(() => screen.queryByText('AAPL'));
  expect(stockService.deleteStock).toHaveBeenCalledWith(1, 'admin-token');
  expect(stockService.getStocks).toHaveBeenCalledTimes(1);
});

test('keeps the stock and shows an error when delete fails', async () => {
  stockService.deleteStock.mockRejectedValue(new Error('Request failed: 404'));
  renderPage();
  await openAdminTools();

  fireEvent.click(screen.getByText('Delete'));
  expect(stockService.deleteStock).not.toHaveBeenCalled();
  fireEvent.click(screen.getByText('Confirm?'));

  expect(await screen.findByText(/Could not delete stock/)).toBeInTheDocument();
  expect(screen.getByText('AAPL')).toBeInTheDocument();
});

describe('admin-only controls', () => {
  test('an admin sees the add form and Edit/Delete buttons once Manage pool is open', async () => {
    renderPage(ADMIN_SESSION);

    await screen.findByText('AAPL');
    expect(screen.queryByLabelText('Edit AAPL')).not.toBeInTheDocument();
    await openAdminTools();

    expect(screen.getByText('Add a stock')).toBeInTheDocument();
    expect(screen.getByLabelText('Edit AAPL')).toBeInTheDocument();
    expect(screen.getByLabelText('Delete AAPL')).toBeInTheDocument();
  });

  test('a player sees the stocks but no add form or Edit/Delete buttons', async () => {
    renderPage(PLAYER_SESSION);

    await screen.findByText('AAPL');

    expect(screen.queryByText('Manage pool')).not.toBeInTheDocument();
    expect(screen.queryByText('Add a stock')).not.toBeInTheDocument();
    expect(screen.queryByText('Add Stock')).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Edit AAPL')).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Delete AAPL')).not.toBeInTheDocument();
  });

  test('loads stocks with the signed-in user\'s token', async () => {
    renderPage(PLAYER_SESSION);

    await screen.findByText('AAPL');

    expect(stockService.getStocks).toHaveBeenCalledWith('player-token');
  });

  test('signed out shows a sign-in prompt and loads nothing', () => {
    renderPage(null);

    expect(screen.getByText('Sign in to see the stock pool.')).toBeInTheDocument();
    expect(stockService.getStocks).not.toHaveBeenCalled();
  });
});

test('reloads the stock pool with the new token when a different user signs in', async () => {
  const { unmount } = renderPage(ADMIN_SESSION);
  await screen.findByText('AAPL');
  unmount();
  window.localStorage.clear();

  renderPage(PLAYER_SESSION);
  await screen.findByText('AAPL');

  expect(stockService.getStocks).toHaveBeenLastCalledWith('player-token');
  expect(screen.queryByLabelText('Edit AAPL')).not.toBeInTheDocument();
});

test('an expired session is signed out instead of showing a failed load', async () => {
  stockService.getStocks.mockRejectedValue(
    Object.assign(new Error('Request failed: 401'), { status: 401 }),
  );

  renderPage(PLAYER_SESSION);

  expect(await screen.findByText('Sign in to see the stock pool.')).toBeInTheDocument();
  expect(window.localStorage.getItem('alphaDraft.session')).toBeNull();
});

test('a failed load can be tried again', async () => {
  stockService.getStocks.mockRejectedValueOnce(new Error('Server asleep'));
  renderPage(PLAYER_SESSION);
  fireEvent.click(await screen.findByRole('button', { name: 'Try again' }));
  expect(await screen.findByText('AAPL')).toBeInTheDocument();
});

describe('the research table', () => {
  const POOL = Array.from({ length: 60 }, (_, i) => ({
    id: i + 1,
    ticker: `T${String(i).padStart(2, '0')}`,
    name: `Company ${i}`,
    sector: i % 2 ? 'Energy' : 'Technology',
  }));
  const symbols = () => screen.getAllByRole('rowheader').map((cell) => cell.textContent);

  beforeEach(() => {
    stockService.getStocks.mockResolvedValue(POOL);
    // T59 rose the most; T00 has too little history for a month.
    research.getStockStats.mockResolvedValue(
      POOL.map((stock, i) => ({ stockId: stock.id, lastClose: 10 + i, lastCloseDate: '2026-12-17', month: i ? i - 30 : null })),
    );
  });

  test('shows 25 at a time and turns the page', async () => {
    renderPage(PLAYER_SESSION);
    await screen.findByText('T00');
    expect(symbols()).toHaveLength(25);
    expect(screen.getByText('Showing 60 of 60 stocks')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Previous' })).toBeDisabled();
    fireEvent.click(screen.getByRole('button', { name: 'Next' }));
    expect(symbols()[0]).toBe('T25');
    expect(currentLocation()).toBe('/stocks?page=2');
  });

  test('a heading sorts by its column, and back the other way', async () => {
    renderPage(PLAYER_SESSION, {}, '/stocks?page=2');
    await screen.findByText(/Returns run to the close on/);
    const heading = screen.getByRole('columnheader', { name: '1M' });
    fireEvent.click(within(heading).getByRole('button'));
    expect(symbols()[0]).toBe('T59');
    expect(heading).toHaveAttribute('aria-sort', 'descending');
    expect(currentLocation()).toBe('/stocks?sort=monthDesc');
    expect(screen.getByText('+29.0%')).toHaveClass('pos');
    fireEvent.click(within(heading).getByRole('button'));
    expect(symbols()[0]).toBe('T01');
    expect(heading).toHaveAttribute('aria-sort', 'ascending');
  });

  test('search and filters combine, and can be cleared when nothing is left', async () => {
    renderPage(PLAYER_SESSION, {}, '/stocks?sector=Energy');
    await screen.findByText('Showing 30 of 60 stocks');
    fireEvent.change(screen.getByLabelText('Search'), { target: { value: 'company 10' } });
    expect(screen.getByText('No stocks match your search')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Clear the filters' }));
    expect(screen.getByText('Showing 60 of 60 stocks')).toBeInTheDocument();
  });

  test('an address with made-up choices falls back to the defaults', async () => {
    renderPage(PLAYER_SESSION, {}, '/stocks?sort=toString&sector=nope&page=99');
    await screen.findByText('T59');
    expect(symbols()).toHaveLength(10);
  });

  test('a row opens the stock card underneath, one at a time', async () => {
    research.getStockCard.mockResolvedValue(APPLE_CARD);
    renderPage(PLAYER_SESSION);
    fireEvent.click(await screen.findByRole('button', { name: 'Preview T01' }));
    expect(await screen.findByText('Apple Inc. makes the iPhone.')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Preview T02' }));
    expect(screen.queryByRole('region', { name: 'T01 details' })).not.toBeInTheDocument();
    expect(screen.getByRole('region', { name: 'T02 details' })).toBeInTheDocument();
    await waitFor(() => expect(research.getStockCard).toHaveBeenCalledTimes(2));
  });
});

describe('in a league', () => {
  const MSFT = { id: 2, ticker: 'MSFT', name: 'Microsoft', sector: 'Technology' };
  const inLeague = (league) => useLeagueContext.mockReturnValue({ leagueId: 3, league });

  beforeEach(() => {
    stockService.getStocks.mockResolvedValue([APPLE, MSFT]);
    getOwners.mockResolvedValue([{ ticker: 'AAPL', teamId: 12, teamName: 'Bulls', teamColor: '#123456' }]);
  });

  test('shows who has each stock and lets a member add the rest', async () => {
    inLeague({ status: 'IN_SEASON', myStatus: 'ACCEPTED' });
    renderPage(PLAYER_SESSION, { leagueId: 3 });
    expect(await screen.findByRole('link', { name: 'Bulls' })).toHaveAttribute('href', '/leagues/3/teams/12');
    expect(screen.getByRole('link', { name: 'AAPL' })).toHaveAttribute('href', '/leagues/3/stocks/AAPL');
    expect(screen.getByRole('link', { name: 'Add MSFT' })).toHaveAttribute('href', '/leagues/3/moves?add=MSFT');
    expect(screen.queryByRole('link', { name: 'Add AAPL' })).not.toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Show'), { target: { value: 'owned' } });
    expect(screen.queryByText('MSFT')).not.toBeInTheDocument();
  });

  test('someone outside the league, or a finished league, has nothing to add', async () => {
    inLeague({ status: 'COMPLETE', myStatus: 'ACCEPTED' });
    const { unmount } = renderPage(PLAYER_SESSION, { leagueId: 3 });
    await screen.findByText('Available', { selector: '.owner-chip' });
    expect(screen.queryByRole('link', { name: /^Add/ })).not.toBeInTheDocument();
    unmount();

    inLeague({ status: 'IN_SEASON', myStatus: null });
    renderPage(PLAYER_SESSION, { leagueId: 3 });
    await screen.findByText('Available', { selector: '.owner-chip' });
    expect(screen.queryByRole('link', { name: /^Add/ })).not.toBeInTheDocument();
  });

  test('before the draft there are no owners to show', async () => {
    inLeague({ status: 'REGISTRATION', myStatus: 'ACCEPTED' });
    renderPage(PLAYER_SESSION, { leagueId: 3 });
    await screen.findByText('AAPL');
    expect(getOwners).not.toHaveBeenCalled();
    expect(screen.queryByLabelText('Show')).not.toBeInTheDocument();
  });

  test('when owners cannot be loaded, nothing is called available', async () => {
    inLeague({ status: 'IN_SEASON', myStatus: 'ACCEPTED' });
    getOwners.mockRejectedValue(new Error('Timed out'));
    renderPage(PLAYER_SESSION, { leagueId: 3 });
    expect(await screen.findByText(/Could not load who owns what: Timed out/)).toBeInTheDocument();
    expect(await screen.findByText('AAPL')).toBeInTheDocument();
    expect(screen.queryByText('Available')).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: /^Add/ })).not.toBeInTheDocument();
  });
});
