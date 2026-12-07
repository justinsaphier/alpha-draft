import { marketSession } from './market.js';

// Instants in December, when New York is UTC-5.
const nyc = (iso) => new Date(`${iso}-05:00`);

test('is open on a weekday between 9:30 AM and 4 PM New York time', () => {
  expect(marketSession(nyc('2026-12-07T09:30:00'))).toEqual({ open: true, phase: 'open', label: 'Market open' });
  expect(marketSession(nyc('2026-12-07T15:59:00')).open).toBe(true);
});

test('names pre-market, after hours and closed', () => {
  expect(marketSession(nyc('2026-12-07T08:00:00')).phase).toBe('pre');
  expect(marketSession(nyc('2026-12-07T16:00:00')).phase).toBe('after');
  expect(marketSession(nyc('2026-12-07T22:00:00')).phase).toBe('closed');
  expect(marketSession(nyc('2026-12-07T00:30:00')).phase).toBe('closed');
});

test('is closed all weekend', () => {
  expect(marketSession(nyc('2026-12-05T12:00:00'))).toEqual({ open: false, phase: 'closed', label: 'Market closed' });
  expect(marketSession(nyc('2026-12-06T12:00:00')).open).toBe(false);
});
