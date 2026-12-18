import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { createFakeServer, sse } from './fakeLiveServer.js';
import { backoffDelay, createLiveClient } from './liveClient.js';
import { createQuoteStore } from './quoteStore.js';

const AAPL = { ticker: 'AAPL', price: 232.1, prevClose: 230.5, change: 1.6, changePct: 0.6941, at: '2026-12-17T15:59:59Z', live: true };
const SNAPSHOT = {
  asOf: '2026-12-17T16:00:00.123456789Z',
  session: 'REGULAR',
  source: 'finnhub',
  connected: true,
  quotes: [AAPL],
  unknown: [],
};

let server;
let store;
let client;
let visibility;

beforeEach(() => {
  vi.useFakeTimers();
  server = createFakeServer();
  vi.stubGlobal('fetch', server.fetch);
  store = createQuoteStore();
  visibility = 'visible';
  Object.defineProperty(document, 'visibilityState', { configurable: true, get: () => visibility });
});

afterEach(() => {
  client?.stop();
  client = null;
  delete document.visibilityState;
  vi.unstubAllGlobals();
  vi.useRealTimers();
});

// random 0.5 makes each backoff wait 75% of its ceiling: 750 ms, 1500 ms, ...
function startClient({ token = 'secret-token', tickers = ['AAPL'], ...options } = {}) {
  client = createLiveClient({ store, baseUrl: 'http://api.test', random: () => 0.5, clientId: 'tab-1', ...options });
  client.setToken(token);
  client.start();
  return tickers ? client.retain(tickers) : null;
}

const flush = () => vi.advanceTimersByTimeAsync(0);
const pathOf = (call) => call.url.pathname;

test('opens one stream for every ticker registered in the same render, with the token in a header', async () => {
  startClient({ tickers: ['msft', 'AAPL'] });
  client.retain(['AAPL', 'NVDA', 'not a ticker!']);
  await flush();

  expect(server.calls).toHaveLength(1);
  const [call] = server.calls;
  expect(`${call.url.origin}${pathOf(call)}`).toBe('http://api.test/prices/live/stream');
  expect(call.url.searchParams.get('symbols')).toBe('AAPL,MSFT,NVDA');
  expect(call.url.searchParams.get('client')).toBe('tab-1');
  expect(call.url.href).not.toContain('secret-token');
  expect(call.init.headers).toEqual({ Authorization: 'Bearer secret-token', Accept: 'text/event-stream' });
  expect(store.getStatus().transport).toBe('connecting');
});

test('puts the snapshot and each batch of quotes in the store and keeps the status current', async () => {
  startClient();
  await flush();
  const body = server.openStream(server.calls[0]);

  body.write(sse('snapshot', SNAPSHOT));
  await flush();
  expect(store.get('AAPL').price).toBe(232.1);
  expect(store.getStatus()).toEqual({
    connected: true,
    source: 'finnhub',
    session: 'REGULAR',
    lastUpdate: Date.parse('2026-12-17T16:00:00.123Z'),
    transport: 'stream',
  });

  body.write(sse('quotes', { asOf: '2026-12-17T16:00:01Z', session: 'REGULAR', quotes: [{ ...AAPL, price: 232.5, at: '2026-12-17T16:00:00.900Z' }] }));
  body.write(':hb\n\n');
  await flush();
  expect(store.get('AAPL')).toMatchObject({ price: 232.5, direction: 1 });
  expect(store.getStatus().lastUpdate).toBe(Date.parse('2026-12-17T16:00:01Z'));

  body.write(sse('status', { asOf: '2026-12-17T16:00:02Z', session: 'REGULAR', source: 'finnhub', connected: false }));
  body.write('event:quotes\ndata:{not json\n\n');
  await flush();
  expect(store.getStatus()).toMatchObject({ connected: false, transport: 'stream' });
});

test('new tickers replace the stream at most once per half second', async () => {
  startClient();
  await flush();
  server.openStream(server.calls[0]).write(sse('snapshot', SNAPSHOT));
  await flush();

  client.retain(['MSFT']);
  await vi.advanceTimersByTimeAsync(100);
  client.retain(['NVDA']);
  await vi.advanceTimersByTimeAsync(399);
  expect(server.calls).toHaveLength(1);

  await vi.advanceTimersByTimeAsync(1);
  expect(server.calls).toHaveLength(2);
  expect(server.calls[0].aborted).toBe(true);
  expect(server.calls[1].url.searchParams.get('symbols')).toBe('AAPL,MSFT,NVDA');
});

test('tickers that come straight back keep the stream; when none are left it closes', async () => {
  const release = startClient();
  await flush();
  server.openStream(server.calls[0]).write(sse('snapshot', SNAPSHOT));
  await flush();

  release();
  const again = client.retain(['AAPL']); // a page re-rendering
  await vi.advanceTimersByTimeAsync(600);
  expect(server.calls).toHaveLength(1);
  expect(server.calls[0].aborted).toBe(false);

  again();
  await vi.advanceTimersByTimeAsync(600);
  expect(server.calls[0].aborted).toBe(true);
  expect(server.calls).toHaveLength(1);
  expect(store.getStatus().transport).toBe('off');
});

test('a rejected token calls onUnauthorized once and nothing more is tried until a new token', async () => {
  const onUnauthorized = vi.fn();
  startClient({ onUnauthorized });
  await flush();

  server.respondStatus(server.calls[0], 401);
  await flush();
  await vi.advanceTimersByTimeAsync(120000);

  expect(onUnauthorized).toHaveBeenCalledTimes(1);
  expect(server.calls).toHaveLength(1);
  expect(store.getStatus()).toMatchObject({ connected: false, transport: 'off' });

  client.setToken('fresh-token');
  await flush();
  expect(server.calls).toHaveLength(2);
  expect(server.calls[1].init.headers.Authorization).toBe('Bearer fresh-token');
});

test('retries with growing waits, polls every second after three failures, and later tries the stream again', async () => {
  startClient();
  await flush();

  server.calls[0].reject(new TypeError('Failed to fetch'));
  await flush();
  expect(store.getStatus()).toMatchObject({ connected: false, transport: 'connecting' });
  await vi.advanceTimersByTimeAsync(749);
  expect(server.calls).toHaveLength(1);
  await vi.advanceTimersByTimeAsync(1);
  expect(server.calls).toHaveLength(2);

  server.respondStatus(server.calls[1], 502);
  await vi.advanceTimersByTimeAsync(1500);
  expect(server.calls).toHaveLength(3);

  // Opens, but ends before its first event: the third failure in a row.
  server.openStream(server.calls[2]).end();
  await flush();
  expect(server.calls).toHaveLength(4);
  expect(pathOf(server.calls[3])).toBe('/prices/live');
  expect(server.calls[3].url.searchParams.get('symbols')).toBe('AAPL');
  expect(server.calls[3].init.headers).toEqual({ Authorization: 'Bearer secret-token' });
  expect(store.getStatus().transport).toBe('poll');

  // Each answer is followed by the next request a second later.
  for (let second = 0; second < 5; second += 1) {
    server.respondJson(server.last(), { ...SNAPSHOT, quotes: [{ ...AAPL, price: 233 + second, at: `2026-12-17T16:00:0${second}Z` }] });
    await flush();
    await vi.advanceTimersByTimeAsync(1000);
  }
  expect(server.calls.filter((call) => pathOf(call) === '/prices/live')).toHaveLength(6);
  expect(store.get('AAPL').price).toBe(237);
  expect(store.getStatus()).toMatchObject({ connected: true, transport: 'poll' });

  // 30 s after polling began, the stream is tried again; once it works, polling stops.
  server.respondJson(server.last(), SNAPSHOT);
  await vi.advanceTimersByTimeAsync(30000 - 5000);
  const retry = server.last();
  expect(pathOf(retry)).toBe('/prices/live/stream');
  server.openStream(retry).write(sse('snapshot', SNAPSHOT));
  await flush();
  const count = server.calls.length;
  await vi.advanceTimersByTimeAsync(5000);
  expect(server.calls).toHaveLength(count);
  expect(store.getStatus().transport).toBe('stream');
});

test('a busy server (429) means polling straight away', async () => {
  startClient();
  await flush();

  server.respondStatus(server.calls[0], 429, { 'Retry-After': '5' });
  await flush();

  expect(server.calls).toHaveLength(2);
  expect(pathOf(server.calls[1])).toBe('/prices/live');
});

test('while polling, a newly shown ticker is in the next request without reconnecting', async () => {
  startClient();
  await flush();
  server.respondStatus(server.calls[0], 503);
  await flush();
  client.retain(['MSFT']);
  server.respondJson(server.calls[1], SNAPSHOT);
  await vi.advanceTimersByTimeAsync(1000);

  expect(server.calls).toHaveLength(3);
  expect(server.calls[2].url.searchParams.get('symbols')).toBe('AAPL,MSFT');
});

test('the server ending a stream is followed by a new one at once', async () => {
  startClient();
  await flush();
  const body = server.openStream(server.calls[0]);
  body.write(sse('snapshot', SNAPSHOT));
  await flush();

  body.end();
  await flush();

  expect(server.calls).toHaveLength(2);
  expect(pathOf(server.calls[1])).toBe('/prices/live/stream');
});

test('a stream that drops after working retries quickly, and one silent for 45 s is replaced', async () => {
  startClient();
  await flush();
  server.openStream(server.calls[0]).write(sse('snapshot', SNAPSHOT));
  await flush();

  server.calls[0].body.fail(new TypeError('network error'));
  await vi.advanceTimersByTimeAsync(750);
  expect(server.calls).toHaveLength(2);

  server.openStream(server.calls[1]).write(sse('snapshot', SNAPSHOT));
  await vi.advanceTimersByTimeAsync(44999);
  expect(server.calls[1].aborted).toBe(false);
  await vi.advanceTimersByTimeAsync(1);
  expect(server.calls[1].aborted).toBe(true);
  await vi.advanceTimersByTimeAsync(750);
  expect(server.calls).toHaveLength(3);
});

test('a hidden tab disconnects, and showing it again starts over with a fresh snapshot', async () => {
  startClient();
  await flush();
  server.openStream(server.calls[0]).write(sse('snapshot', SNAPSHOT));
  await flush();

  visibility = 'hidden';
  document.dispatchEvent(new Event('visibilitychange'));
  await flush();
  expect(server.calls[0].aborted).toBe(true);
  expect(store.getStatus()).toMatchObject({ connected: false, transport: 'paused' });
  await vi.advanceTimersByTimeAsync(60000);
  expect(server.calls).toHaveLength(1);

  visibility = 'visible';
  document.dispatchEvent(new Event('visibilitychange'));
  await flush();
  expect(server.calls).toHaveLength(2);
  expect(pathOf(server.calls[1])).toBe('/prices/live/stream');
});

test('nothing connects without a token or tickers, and stop ends the stream', async () => {
  startClient({ token: null });
  await vi.advanceTimersByTimeAsync(5000);
  expect(server.calls).toHaveLength(0);

  client.setToken('secret-token');
  await flush();
  expect(server.calls).toHaveLength(1);

  client.stop();
  expect(server.calls[0].aborted).toBe(true);
  expect(store.getStatus()).toMatchObject({ connected: false, transport: 'off' });
  client.retain(['MSFT']);
  await vi.advanceTimersByTimeAsync(5000);
  expect(server.calls).toHaveLength(1);
});

test('signing out ends the stream', async () => {
  startClient();
  await flush();

  client.setToken(null);

  expect(server.calls[0].aborted).toBe(true);
  expect(store.getStatus().transport).toBe('off');
});

test('waits grow from about a second to at most 30 s, with jitter in the upper half', () => {
  expect(backoffDelay(1, () => 0)).toBe(500);
  expect(backoffDelay(1, () => 1)).toBe(1000);
  expect(backoffDelay(2, () => 0)).toBe(1000);
  expect(backoffDelay(3, () => 0.5)).toBe(3000);
  expect(backoffDelay(6, () => 1)).toBe(30000);
  expect(backoffDelay(40, () => 0)).toBe(15000);
});
