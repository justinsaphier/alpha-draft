import { render, screen } from '@testing-library/react';
import { afterEach, expect, test, vi } from 'vitest';
import { badgeState } from './badgeState.js';
import { LiveQuotesContext } from './context.js';
import LiveBadge from './LiveBadge.jsx';
import { createQuoteStore } from './quoteStore.js';

const WEEKDAY_MORNING = new Date('2026-12-17T15:00:00Z'); // 10:00 AM in New York, a Thursday
const SATURDAY = new Date('2026-12-19T15:00:00Z');

afterEach(() => {
  vi.useRealTimers();
});

test('LIVE only while connected in regular hours', () => {
  expect(badgeState({ connected: true, source: 'finnhub', session: 'REGULAR' })).toMatchObject({ state: 'live', label: 'LIVE' });
  expect(badgeState({ connected: false, source: 'finnhub', session: 'REGULAR' })).toMatchObject({
    state: 'delayed',
    label: 'DELAYED',
    title: 'Reconnecting. Prices may be a little old.',
  });
  expect(badgeState({ connected: false, source: 'none', session: 'REGULAR' }).title).toBe(
    'Live prices are off. Prices are the last close.',
  );
});

test('no badge in regular hours while no price is on the page', () => {
  expect(badgeState({ connected: false, source: null, session: null, transport: 'off' }, WEEKDAY_MORNING)).toBeNull();
  expect(badgeState({ connected: false, source: 'finnhub', session: 'REGULAR', transport: 'off' })).toBeNull();
  // A feed that is trying to connect, or a site without one, still says so.
  expect(badgeState({ connected: false, source: 'finnhub', session: 'REGULAR', transport: 'connecting' }).label).toBe('DELAYED');
  expect(badgeState({ connected: false, source: 'none', session: 'REGULAR', transport: 'off' }).label).toBe('DELAYED');
});

test('outside regular hours the badge names the session', () => {
  expect(badgeState({ connected: true, source: 'finnhub', session: 'PRE' }).label).toBe('PRE-MARKET');
  expect(badgeState({ connected: true, source: 'finnhub', session: 'POST' }).label).toBe('AFTER HOURS');
  expect(badgeState({ connected: false, source: 'none', session: 'CLOSED' }).label).toBe('CLOSED');
});

test('simulated prices always say so', () => {
  expect(badgeState({ connected: true, source: 'simulated', session: 'CLOSED' })).toMatchObject({
    state: 'simulated',
    label: 'SIMULATED',
  });
});

test('before the server answers, the session comes from the clock', () => {
  expect(badgeState({ connected: false, source: null, session: null }, WEEKDAY_MORNING).label).toBe('DELAYED');
  expect(badgeState(null, SATURDAY).label).toBe('CLOSED');
});

test('LiveBadge shows the label, with the reason as a tooltip', () => {
  const store = createQuoteStore();
  store.setStatus({ connected: true, source: 'finnhub', session: 'REGULAR', transport: 'stream' });

  render(
    <LiveQuotesContext value={{ store, client: { retain: () => () => {} } }}>
      <LiveBadge />
    </LiveQuotesContext>,
  );

  const badge = screen.getByText('LIVE').closest('.live-badge');
  expect(badge).toHaveClass('live-badge', 'live-badge--live');
  expect(badge).toHaveAttribute('title', 'Prices update every second.');
  expect(badge.querySelector('.live-badge__dot')).toHaveAttribute('aria-hidden', 'true');
});

test('LiveBadge works without a provider, from the clock', () => {
  vi.useFakeTimers({ now: SATURDAY });

  render(<LiveBadge />);

  expect(screen.getByText('CLOSED').closest('.live-badge')).toHaveClass('live-badge--closed');
});
