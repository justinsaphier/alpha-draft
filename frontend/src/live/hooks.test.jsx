import { act, render, renderHook } from '@testing-library/react';
import { expect, test, vi } from 'vitest';
import { LiveQuotesContext } from './context.js';
import { useLiveQuote, useLiveQuotes, useLiveStatus } from './hooks.js';
import { createQuoteStore, OFF_STATUS } from './quoteStore.js';

const AAPL = { ticker: 'AAPL', price: 232.1, prevClose: 230.5, change: 1.6, changePct: 0.6941, at: '2026-12-17T15:59:59Z', live: true };

function setup() {
  const store = createQuoteStore();
  const release = vi.fn();
  const client = { retain: vi.fn(() => release) };
  const live = { store, client }; // stable, as LiveQuotesProvider keeps it
  const wrapper = ({ children }) => <LiveQuotesContext value={live}>{children}</LiveQuotesContext>;
  return { store, client, release, wrapper };
}

function Watch({ tickers, onRender }) {
  onRender(useLiveQuotes(tickers));
  return null;
}

test('registers its tickers once, cleaned up, and releases them when it goes away', () => {
  const { client, release, wrapper } = setup();

  const { rerender, unmount } = renderHook(({ tickers }) => useLiveQuotes(tickers), {
    wrapper,
    initialProps: { tickers: ['msft', 'AAPL', 'AAPL'] },
  });
  rerender({ tickers: ['AAPL', 'MSFT'] }); // a new array with the same tickers changes nothing

  expect(client.retain).toHaveBeenCalledTimes(1);
  expect(client.retain).toHaveBeenCalledWith(['AAPL', 'MSFT']);
  unmount();
  expect(release).toHaveBeenCalledTimes(1);
});

test('re-renders only when one of its own tickers changes', () => {
  const { store, wrapper } = setup();
  const onRender = vi.fn();
  render(<Watch tickers={['AAPL', 'MSFT']} onRender={onRender} />, { wrapper });
  expect(onRender).toHaveBeenCalledTimes(1);
  expect(onRender).toHaveBeenLastCalledWith({});

  act(() => store.applyQuotes([{ ...AAPL, ticker: 'XOM' }]));
  expect(onRender).toHaveBeenCalledTimes(1);

  act(() => store.applyQuotes([AAPL]));
  expect(onRender).toHaveBeenCalledTimes(2);
  expect(onRender.mock.lastCall[0].AAPL).toMatchObject({ price: 232.1, live: true });
  expect(Object.keys(onRender.mock.lastCall[0])).toEqual(['AAPL']);
});

test('useLiveQuote gives one ticker\'s quote, or undefined before it has a price', () => {
  const { store, wrapper } = setup();
  const { result } = renderHook(() => useLiveQuote('aapl'), { wrapper });
  expect(result.current).toBeUndefined();

  act(() => store.applyQuotes([AAPL]));

  expect(result.current).toMatchObject({ ticker: 'AAPL', price: 232.1 });
});

test('useLiveStatus follows the connection status', () => {
  const { store, wrapper } = setup();
  const { result } = renderHook(() => useLiveStatus(), { wrapper });
  expect(result.current).toBe(OFF_STATUS);

  act(() => store.setStatus({ connected: true, source: 'finnhub', session: 'REGULAR', transport: 'stream' }));

  expect(result.current).toMatchObject({ connected: true, source: 'finnhub', session: 'REGULAR' });
});

test('outside a provider the hooks show nothing and never fail', () => {
  expect(renderHook(() => useLiveQuotes(['AAPL'])).result.current).toEqual({});
  expect(renderHook(() => useLiveQuote('AAPL')).result.current).toBeUndefined();
  expect(renderHook(() => useLiveQuote(undefined)).result.current).toBeUndefined();
  expect(renderHook(() => useLiveStatus()).result.current).toBe(OFF_STATUS);
});
