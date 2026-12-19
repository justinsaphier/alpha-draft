import { render as renderPlain, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router';
import TickerTape from './TickerTape.jsx';

const render = (ui) => renderPlain(ui, { wrapper: MemoryRouter });

test('shows each holding with its price and signed return', () => {
  render(
    <TickerTape
      items={[
        { ticker: 'NVDA', price: 181.2, returnPct: 4.256 },
        { ticker: 'XOM', price: '110.5', returnPct: -1.5 },
      ]}
    />,
  );
  const tape = screen.getByRole('region', { name: 'Your holdings, month to date' });
  const visible = within(tape).getAllByRole('list')[0];
  expect(within(visible).getByText('NVDA')).toBeInTheDocument();
  expect(within(visible).getByText('$181.20')).toBeInTheDocument();
  expect(within(visible).getByText('+4.26%')).toHaveClass('pos');
  expect(within(visible).getByText('-1.50%')).toHaveClass('neg');
});

test('draws nothing without holdings, and a dash for a missing price', () => {
  const { container } = render(<TickerTape items={[]} />);
  expect(container).toBeEmptyDOMElement();

  render(<TickerTape items={[{ ticker: 'AAPL', price: null, returnPct: null }]} />);
  expect(screen.getAllByText('—')[0]).toBeInTheDocument();
  expect(screen.queryByText(/%$/)).not.toBeInTheDocument();
});

test('each symbol opens the stock page once, in the league when there is one', () => {
  const { unmount } = render(<TickerTape leagueId={3} items={[{ ticker: 'NVDA', price: 181.2, returnPct: 1 }]} />);
  // The copy that fills the loop is hidden from screen readers and skipped by the Tab key.
  expect(screen.getByRole('link', { name: 'NVDA' })).toHaveAttribute('href', '/leagues/3/stocks/NVDA');
  expect(screen.getAllByText('NVDA')[1]).toHaveAttribute('tabindex', '-1');
  unmount();

  render(<TickerTape items={[{ ticker: 'NVDA', price: 181.2, returnPct: 1 }]} />);
  expect(screen.getByRole('link', { name: 'NVDA' })).toHaveAttribute('href', '/stocks/NVDA');
});
