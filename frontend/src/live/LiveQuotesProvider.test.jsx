import { StrictMode } from 'react';
import { render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, expect, test, vi } from 'vitest';
import { createFakeServer, sse } from './fakeLiveServer.js';
import { LiveBadge, LivePrice, LiveQuotesProvider, useLiveQuotes, livePoints } from './index.js';

const SNAPSHOT = {
  asOf: '2026-12-17T16:00:00Z',
  session: 'REGULAR',
  source: 'finnhub',
  connected: true,
  quotes: [
    { ticker: 'AAPL', price: 232.1, prevClose: 230.5, change: 1.6, changePct: 0.6941, at: '2026-12-17T15:59:59Z', live: true },
    { ticker: 'NVDA', price: 176.42, prevClose: 181, change: -4.58, changePct: -2.5304, at: '2026-12-17T15:59:58Z', live: true },
  ],
  unknown: [],
};

let server;

beforeEach(() => {
  server = createFakeServer();
  vi.stubGlobal('fetch', server.fetch);
});

afterEach(() => {
  vi.unstubAllGlobals();
});

function MonthToDate({ rows }) {
  const { total } = livePoints(rows, useLiveQuotes(rows.map((row) => row.ticker)));
  return <p>{`Month to date ${total.toFixed(2)}`}</p>;
}

test('one stream feeds every live price on the page', async () => {
  render(
    <StrictMode>
      <LiveQuotesProvider token="secret-token" baseUrl="http://api.test">
        <LiveBadge />
        <LivePrice ticker="AAPL" showPercent />
        <LivePrice ticker="AAPL" />
        <MonthToDate
          rows={[
            { ticker: 'AAPL', direction: 'LONG', levered: false, startPrice: 230.5 },
            { ticker: 'NVDA', direction: 'SHORT', levered: true, startPrice: 181 },
          ]}
        />
      </LiveQuotesProvider>
    </StrictMode>,
  );

  await waitFor(() => expect(server.calls.filter((call) => !call.aborted)).toHaveLength(1));
  const stream = server.calls.find((call) => !call.aborted);
  expect(stream.url.searchParams.get('symbols')).toBe('AAPL,NVDA');
  expect(stream.init.headers.Authorization).toBe('Bearer secret-token');

  server.openStream(stream).write(sse('snapshot', SNAPSHOT));

  expect(await screen.findByText('LIVE')).toBeInTheDocument();
  expect(screen.getAllByText('$232.10')).toHaveLength(2);
  expect(screen.getByText('+0.69%')).toBeInTheDocument();
  expect(screen.getByText('Month to date 5.75')).toBeInTheDocument();
});

test('signed out there is no connection', async () => {
  render(
    <LiveQuotesProvider token={null}>
      <LivePrice ticker="AAPL" />
      <LiveBadge />
    </LiveQuotesProvider>,
  );

  await new Promise((resolve) => setTimeout(resolve, 20));
  expect(server.fetch).not.toHaveBeenCalled();
  expect(screen.getByText('—')).toBeInTheDocument();
});

test('a rejected token is reported through onUnauthorized', async () => {
  const onUnauthorized = vi.fn();
  render(
    <LiveQuotesProvider token="expired-token" onUnauthorized={onUnauthorized}>
      <LivePrice ticker="AAPL" />
    </LiveQuotesProvider>,
  );

  await waitFor(() => expect(server.calls).toHaveLength(1));
  server.respondStatus(server.calls[0], 401);

  await waitFor(() => expect(onUnauthorized).toHaveBeenCalledTimes(1));
});

test('leaving the page closes the stream', async () => {
  const { unmount } = render(
    <LiveQuotesProvider token="secret-token">
      <LivePrice ticker="AAPL" />
    </LiveQuotesProvider>,
  );
  await waitFor(() => expect(server.calls).toHaveLength(1));

  unmount();

  expect(server.calls[0].aborted).toBe(true);
});
