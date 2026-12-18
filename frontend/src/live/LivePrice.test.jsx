import { act, render, screen } from '@testing-library/react';
import { expect, test, vi } from 'vitest';
import { LiveQuotesContext } from './context.js';
import LivePrice from './LivePrice.jsx';
import LiveTicker from './LiveTicker.jsx';
import { createQuoteStore } from './quoteStore.js';

const AAPL = { ticker: 'AAPL', price: 232.1, prevClose: 230.5, change: 1.6, changePct: 0.6941, at: '2026-12-17T15:59:59Z', live: true };

function renderLive(ui, store = createQuoteStore()) {
  const client = { retain: vi.fn(() => () => {}) };
  const view = render(<LiveQuotesContext value={{ store, client }}>{ui}</LiveQuotesContext>);
  return { ...view, store, client };
}

test('shows a placeholder until there is a price, then the price in dollars', () => {
  const { container, store, client } = renderLive(<LivePrice ticker="AAPL" />);
  expect(container).toHaveTextContent('—');
  expect(client.retain).toHaveBeenCalledWith(['AAPL']);

  act(() => store.applyQuotes([AAPL]));

  expect(screen.getByText('$232.10')).toBeInTheDocument();
});

test('the change has an arrow, a sign and a word for screen readers, not just a colour', () => {
  const store = createQuoteStore();
  store.applyQuotes([AAPL, { ...AAPL, ticker: 'NVDA', price: 176.42, prevClose: 181, change: -4.58, changePct: -2.5304 }]);

  renderLive(
    <>
      <LivePrice ticker="AAPL" showChange showPercent />
      <LivePrice ticker="NVDA" showPercent />
    </>,
    store,
  );

  const up = screen.getByText('+1.60 (+0.69%)');
  expect(up).toHaveClass('live-price__change--up');
  expect(up).toHaveTextContent('▲');
  expect(up).toHaveTextContent('up');
  const down = screen.getByText('-2.53%');
  expect(down).toHaveClass('live-price__change--down');
  expect(down).toHaveTextContent('down');
});

test('flashes when the price moves, but not for the price it first showed', () => {
  const store = createQuoteStore();
  store.applyQuotes([AAPL, { ...AAPL, price: 232.4, at: '2026-12-17T16:00:00Z' }]); // last move was up
  renderLive(<LivePrice ticker="AAPL" />, store);
  expect(screen.getByText('$232.40')).toHaveClass('live-price__value');
  expect(screen.getByText('$232.40')).not.toHaveClass('live-price__value--up');

  act(() => store.applyQuotes([{ ...AAPL, price: 232.5, at: '2026-12-17T16:00:01Z' }]));
  expect(screen.getByText('$232.50')).toHaveClass('live-price__value--up');

  act(() => store.applyQuotes([{ ...AAPL, price: 232.2, at: '2026-12-17T16:00:02Z' }]));
  expect(screen.getByText('$232.20')).toHaveClass('live-price__value--down');
});

test('ticks are not announced to screen readers, and the tooltip says what the price is', () => {
  const store = createQuoteStore();
  store.applyQuotes([AAPL, { ...AAPL, ticker: 'MSFT', live: false, at: '2026-12-16T21:00:00Z' }]);

  const { container } = renderLive(
    <>
      <LivePrice ticker="AAPL" />
      <LivePrice ticker="MSFT" />
    </>,
    store,
  );

  expect(container.querySelector('[aria-live]')).toBeNull();
  expect(container.querySelector('[role="status"]')).toBeNull();
  const [apple, microsoft] = container.querySelectorAll('.live-price');
  expect(apple.getAttribute('title')).toMatch(/^Last trade /);
  expect(microsoft.getAttribute('title')).toMatch(/^Last close /);
});

test('LiveTicker is a chip with the ticker, the price and the change in percent', () => {
  const store = createQuoteStore();
  store.applyQuotes([AAPL]);

  const { container } = renderLive(<LiveTicker ticker="AAPL" />, store);

  expect(container.querySelector('.live-ticker')).toHaveTextContent('AAPL$232.10▲up+0.69%');
});
