import { expect, test, vi } from 'vitest';
import { createQuoteStore, OFF_STATUS } from './quoteStore.js';

const AAPL = {
  ticker: 'AAPL',
  price: 232.1,
  prevClose: 230.5,
  change: 1.6,
  changePct: 0.6941,
  at: '2026-12-17T15:59:59.123456789Z',
  live: true,
};

test('stores quotes and tells only the listeners of tickers that changed', () => {
  const store = createQuoteStore();
  const apple = vi.fn();
  const microsoft = vi.fn();
  store.subscribe('AAPL', apple);
  store.subscribe('MSFT', microsoft);

  expect(store.applyQuotes([AAPL])).toBe(1);

  expect(apple).toHaveBeenCalledTimes(1);
  expect(microsoft).not.toHaveBeenCalled();
  expect(store.get('AAPL')).toEqual({
    ...AAPL,
    at: Date.parse('2026-12-17T15:59:59.123Z'),
    seq: 1,
    direction: 0,
  });
  expect(Object.isFrozen(store.get('AAPL'))).toBe(true);
});

test('the same quote again is not a change; a move up or down is recorded', () => {
  const store = createQuoteStore();
  const listener = vi.fn();
  store.subscribe('AAPL', listener);
  store.applyQuotes([AAPL]);

  expect(store.applyQuotes([{ ...AAPL }])).toBe(0);
  store.applyQuotes([{ ...AAPL, price: 232.4, at: '2026-12-17T16:00:00Z' }]);
  expect(store.get('AAPL')).toMatchObject({ price: 232.4, direction: 1, seq: 2 });
  store.applyQuotes([{ ...AAPL, price: 232.3, at: '2026-12-17T16:00:01Z' }]);
  expect(store.get('AAPL')).toMatchObject({ price: 232.3, direction: -1, seq: 3 });

  expect(listener).toHaveBeenCalledTimes(3);
});

test('a late answer older than the quote held is ignored, unless it changes live to close', () => {
  const store = createQuoteStore();
  store.applyQuotes([{ ...AAPL, at: '2026-12-17T16:00:05Z', price: 233 }]);

  store.applyQuotes([{ ...AAPL, at: '2026-12-17T16:00:01Z', price: 232 }]);
  expect(store.get('AAPL').price).toBe(233);

  // The server stopped streaming AAPL and answers with the stored close again.
  store.applyQuotes([{ ...AAPL, at: '2026-12-16T21:00:00Z', price: 230.5, live: false }]);
  expect(store.get('AAPL')).toMatchObject({ price: 230.5, live: false });
});

test('numbers may come as strings; a quote without a usable price or ticker is skipped', () => {
  const store = createQuoteStore();

  store.applyQuotes([
    { ...AAPL, price: '232.1000', prevClose: null, change: null, changePct: null },
    { ...AAPL, ticker: 'MSFT', price: null },
    { ...AAPL, ticker: 'NVDA', price: 'abc' },
    { price: 10 },
    null,
  ]);

  expect(store.get('AAPL')).toMatchObject({ price: 232.1, prevClose: null, change: null, changePct: null });
  expect(store.get('MSFT')).toBeUndefined();
  expect(store.get('NVDA')).toBeUndefined();
  expect(store.applyQuotes('not a list')).toBe(0);
});

test('unsubscribing stops the calls', () => {
  const store = createQuoteStore();
  const listener = vi.fn();
  const stop = store.subscribe('AAPL', listener);

  stop();
  store.applyQuotes([AAPL]);

  expect(listener).not.toHaveBeenCalled();
});

test('a view gives the same object until one of its own tickers changes', () => {
  const store = createQuoteStore();
  const view = store.view(['AAPL', 'MSFT']);
  const changes = vi.fn();
  view.subscribe(changes);

  const empty = view.getSnapshot();
  expect(empty).toEqual({});
  expect(view.getSnapshot()).toBe(empty);

  store.applyQuotes([AAPL]);
  const withApple = view.getSnapshot();
  expect(Object.keys(withApple)).toEqual(['AAPL']);
  expect(view.getSnapshot()).toBe(withApple);

  store.applyQuotes([{ ...AAPL, ticker: 'XOM' }]);
  expect(view.getSnapshot()).toBe(withApple);
  expect(changes).toHaveBeenCalledTimes(1);
});

test('status patches notify only when something changed', () => {
  const store = createQuoteStore();
  const listener = vi.fn();
  store.subscribeStatus(listener);
  expect(store.getStatus()).toBe(OFF_STATUS);

  store.setStatus({ connected: true, source: 'finnhub' });
  const status = store.getStatus();
  store.setStatus({ connected: true });

  expect(listener).toHaveBeenCalledTimes(1);
  expect(store.getStatus()).toBe(status);
  expect(status).toEqual({ ...OFF_STATUS, connected: true, source: 'finnhub' });
});
