import { fireEvent, screen } from '@testing-library/react';
import { useState } from 'react';
import { beforeEach, expect, test, vi } from 'vitest';
import StockInsight from './StockInsight.jsx';
import { forgetStockCards } from '../../hooks/useStockCard.js';
import * as research from '../../services/stockResearchService.js';
import { renderWithRouter } from '../../test/renderWithRouter.jsx';
import { APPLE_CARD, STORY } from '../../test/stockFixtures.js';

vi.mock('../../services/stockResearchService.js');

beforeEach(() => {
  vi.resetAllMocks();
  forgetStockCards();
  research.getStockCard.mockResolvedValue(APPLE_CARD);
});

const show = (props) => renderWithRouter(<StockInsight ticker="AAPL" token="t" {...props} />);

test('shows who the company is, how it has moved and a chart, from one request', async () => {
  show({ name: 'Apple Inc.', compact: true });
  expect(screen.getByRole('status')).toHaveTextContent('Loading the stock card');
  expect(screen.getByText('Apple Inc.')).toBeInTheDocument();

  expect(await screen.findByText('Apple Inc. makes the iPhone.')).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'From Wikipedia' })).toHaveAttribute('href', APPLE_CARD.profile.blurbSourceUrl);
  expect(screen.getByRole('link', { name: 'CC BY-SA 4.0' })).toBeInTheDocument();
  expect(screen.getByText(APPLE_CARD.recentAction.summary)).toBeInTheDocument();
  expect(screen.getByText('+6.2%')).toHaveClass('pos');
  expect(screen.getByText('-6.3%')).toHaveClass('neg');
  expect(screen.getByRole('img', { name: 'Past 3 months: from $220.00 to $225.64, +2.6%' })).toBeInTheDocument();
  expect(screen.getByText('$225.64')).toBeInTheDocument();
  expect(research.getStockCard).toHaveBeenCalledTimes(1);
  expect(research.getStockNews).not.toHaveBeenCalled();
});

test('without a news source it links out and shows no headlines', async () => {
  show();
  expect(await screen.findByRole('link', { name: /AAPL news on Yahoo Finance/ })).toHaveAttribute('href', APPLE_CARD.moreNewsUrl);
  expect(screen.queryByText('Headlines')).not.toBeInTheDocument();
});

test('headlines that were still being fetched appear when they land', async () => {
  research.getStockCard.mockResolvedValue({ ...APPLE_CARD, newsAvailable: true, newsPending: true });
  let land;
  research.getStockNews.mockReturnValue(new Promise((resolve) => (land = resolve)));
  show();
  expect(await screen.findByText('Loading headlines…')).toBeInTheDocument();

  land({ headlines: [STORY], newsAvailable: true, newsPending: false });
  const story = await screen.findByRole('link', { name: 'Apple ships a thing' });
  expect(story).toHaveAttribute('rel', 'noreferrer');
  expect(screen.getByText(/Reuters/)).toBeInTheDocument();
  expect(screen.queryByText('Loading headlines…')).not.toBeInTheDocument();
});

test('in a league it names the owner, or says the stock is available', async () => {
  const league = { leagueId: 3, available: false, owner: { teamId: 12, name: 'Bulls', color: '#123456', mine: true } };
  research.getStockCard.mockResolvedValue({ ...APPLE_CARD, league });
  const { unmount } = show({ leagueId: 3 });
  const owner = await screen.findByRole('link', { name: /Bulls/ });
  expect(owner).toHaveAttribute('href', '/leagues/3/teams/12');
  expect(research.getStockCard).toHaveBeenCalledWith('AAPL', 3, 't');
  expect(screen.getByRole('link', { name: 'Open the AAPL page' })).toHaveAttribute('href', '/leagues/3/stocks/AAPL');
  unmount();

  forgetStockCards();
  research.getStockCard.mockResolvedValue({ ...APPLE_CARD, league: { leagueId: 3, available: true, owner: null } });
  show({ leagueId: 3 });
  expect(await screen.findByText('Available')).toBeInTheDocument();
});

test('a company without a blurb or prices still has a card', async () => {
  research.getStockCard.mockResolvedValue({
    ...APPLE_CARD,
    profile: { blurb: null },
    sparkline: [],
    recentAction: { lastClose: null, week: null, month: null, threeMonth: null, days: 0, upDays: 0, summary: 'No closing prices yet.' },
  });
  show();
  expect(await screen.findByText('No description of Apple Inc. yet.')).toBeInTheDocument();
  expect(screen.getByText('No closing prices yet.')).toBeInTheDocument();
  expect(screen.getAllByText('—').length).toBeGreaterThanOrEqual(3);
});

test('a failed load can be tried again', async () => {
  research.getStockCard.mockRejectedValueOnce(new Error('The server is busy.'));
  show();
  expect(await screen.findByText('The server is busy.')).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Try again' }));
  expect(await screen.findByText('Apple Inc. makes the iPhone.')).toBeInTheDocument();
});

// Stands in for the draft room's drawer: the same card, pointed at one stock after another.
function Drawer() {
  const [ticker, setTicker] = useState('AAPL');
  return (
    <>
      <button type="button" onClick={() => setTicker(ticker === 'AAPL' ? 'MSFT' : 'AAPL')}>
        Switch
      </button>
      <StockInsight ticker={ticker} token="t" compact />
    </>
  );
}

test('moving to another stock never shows the last one under the new name, and going back is instant', async () => {
  renderWithRouter(<Drawer />);
  await screen.findByText('Apple Inc. makes the iPhone.');

  research.getStockCard.mockReturnValue(new Promise(() => {}));
  fireEvent.click(screen.getByRole('button', { name: 'Switch' }));
  expect(screen.getByRole('region', { name: 'MSFT details' })).toHaveTextContent('Loading the stock card');
  expect(screen.queryByText('Apple Inc. makes the iPhone.')).not.toBeInTheDocument();

  fireEvent.click(screen.getByRole('button', { name: 'Switch' }));
  expect(screen.getByText('Apple Inc. makes the iPhone.')).toBeInTheDocument();
});
