import { render, screen, within } from '@testing-library/react';
import TickerTape from './TickerTape.jsx';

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
