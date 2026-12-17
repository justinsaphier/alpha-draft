import { act, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { RETRY_DELAYS_MS, SLOW_AFTER_MS, call } from '../../services/api.js';
import ServerStatusBanner from './ServerStatusBanner.jsx';

const ok = () => new Response('{}', { status: 200, headers: { 'Content-Type': 'application/json' } });

beforeEach(() => {
  vi.useFakeTimers();
});

afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
});

it('stays quiet for a quick answer', async () => {
  vi.spyOn(globalThis, 'fetch').mockImplementation(async () => ok());
  render(<ServerStatusBanner />);

  await act(() => call('/leagues'));

  // The live region is always there, so screen readers hear the message when it appears.
  expect(screen.getByRole('status')).toBeEmptyDOMElement();
});

it('says the server is waking up while a request waits more than a few seconds', async () => {
  let answer;
  vi.spyOn(globalThis, 'fetch').mockImplementation(() => new Promise((resolve) => (answer = () => resolve(ok()))));
  render(<ServerStatusBanner />);

  const request = call('/leagues');
  await act(() => vi.advanceTimersByTimeAsync(SLOW_AFTER_MS - 100));
  expect(screen.getByRole('status')).toBeEmptyDOMElement();

  await act(() => vi.advanceTimersByTimeAsync(100));
  expect(screen.getByRole('status')).toHaveTextContent('Waking up the server — this can take up to a minute');

  await act(async () => {
    answer();
    await request;
  });
  expect(screen.getByRole('status')).toBeEmptyDOMElement();
});

it('says so at once while a request is being retried', async () => {
  const fetchSpy = vi.spyOn(globalThis, 'fetch');
  fetchSpy.mockRejectedValueOnce(new TypeError('Failed to fetch')).mockImplementation(async () => ok());
  render(<ServerStatusBanner />);

  const request = call('/leagues');
  await act(() => vi.advanceTimersByTimeAsync(0));
  expect(screen.getByRole('status')).toHaveTextContent('Waking up the server');

  await act(async () => {
    await vi.advanceTimersByTimeAsync(RETRY_DELAYS_MS[0]);
    await request;
  });
  expect(screen.getByRole('status')).toBeEmptyDOMElement();
});

it('says when the device is offline', () => {
  const onLine = vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false);
  render(<ServerStatusBanner />);

  act(() => {
    window.dispatchEvent(new Event('offline'));
  });
  expect(screen.getByRole('status')).toHaveTextContent('You’re offline. Check your connection.');

  onLine.mockReturnValue(true);
  act(() => {
    window.dispatchEvent(new Event('online'));
  });
  expect(screen.getByRole('status')).toBeEmptyDOMElement();
});
