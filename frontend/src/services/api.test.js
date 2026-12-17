import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { API_BASE_URL, RETRY_DELAYS_MS, SLOW_AFTER_MS, call, requestStatus, setUnauthorizedHandler, wakeServer } from './api.js';

const json = (status, body) =>
  new Response(body === undefined ? null : JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });

const networkError = () => new TypeError('Failed to fetch');

// Answers each fetch with the next item: a Response, or an Error to reject with.
function answer(...replies) {
  const queue = [...replies];
  return vi.spyOn(globalThis, 'fetch').mockImplementation(async () => {
    const next = queue.length > 1 ? queue.shift() : queue[0];
    if (next instanceof Error) throw next;
    return next.clone();
  });
}

const totalRetryTime = RETRY_DELAYS_MS.reduce((sum, ms) => sum + ms, 0);

beforeEach(() => {
  vi.useFakeTimers();
});

afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
});

describe('retrying a GET through a cold start', () => {
  it('tries again after a network error and returns the answer', async () => {
    const fetchSpy = answer(networkError(), json(200, [{ id: 1 }]));

    const result = call('/leagues', { token: 't' });
    await vi.advanceTimersByTimeAsync(RETRY_DELAYS_MS[0]);

    await expect(result).resolves.toEqual([{ id: 1 }]);
    expect(fetchSpy).toHaveBeenCalledTimes(2);
    expect(fetchSpy).toHaveBeenLastCalledWith(`${API_BASE_URL}/leagues`, {
      method: 'GET',
      headers: { Authorization: 'Bearer t' },
    });
  });

  it('tries again after a 502, 503 or 504', async () => {
    const fetchSpy = answer(json(503), json(502), json(504), json(200, { ok: true }));

    const result = call('/health');
    await vi.advanceTimersByTimeAsync(RETRY_DELAYS_MS[0] + RETRY_DELAYS_MS[1] + RETRY_DELAYS_MS[2]);

    await expect(result).resolves.toEqual({ ok: true });
    expect(fetchSpy).toHaveBeenCalledTimes(4);
  });

  it('waits longer before each try, about a minute in all', async () => {
    const fetchSpy = answer(networkError(), json(200, {}));

    const result = call('/leagues');
    await vi.advanceTimersByTimeAsync(RETRY_DELAYS_MS[0] - 1);
    expect(fetchSpy).toHaveBeenCalledTimes(1);
    await vi.advanceTimersByTimeAsync(1);
    expect(fetchSpy).toHaveBeenCalledTimes(2);
    await result;

    expect(RETRY_DELAYS_MS).toEqual([...RETRY_DELAYS_MS].sort((a, b) => a - b));
    expect(totalRetryTime).toBeGreaterThanOrEqual(55_000);
    expect(totalRetryTime).toBeLessThanOrEqual(65_000);
  });

  it('gives up with a plain message when the server never answers', async () => {
    const fetchSpy = answer(networkError());

    const result = call('/leagues');
    const outcome = expect(result).rejects.toMatchObject({ status: 0, message: expect.stringMatching(/Can’t reach the server/) });
    await vi.advanceTimersByTimeAsync(totalRetryTime);

    await outcome;
    expect(fetchSpy).toHaveBeenCalledTimes(RETRY_DELAYS_MS.length + 1);
  });

  it('gives up with a "waking up" message when the server keeps answering 503', async () => {
    answer(json(503));

    const result = call('/leagues');
    const outcome = expect(result).rejects.toMatchObject({ status: 503, message: expect.stringMatching(/waking up/) });
    await vi.advanceTimersByTimeAsync(totalRetryTime);

    await outcome;
  });

  it('does not retry other errors', async () => {
    const fetchSpy = answer(json(404, { message: 'There is no such league.' }));

    await expect(call('/leagues/99')).rejects.toMatchObject({ status: 404, message: 'There is no such league.' });
    expect(fetchSpy).toHaveBeenCalledTimes(1);
  });

  it('stops waiting when the request is cancelled', async () => {
    const fetchSpy = answer(networkError(), json(200, {}));
    const controller = new AbortController();

    const result = call('/leagues', { signal: controller.signal });
    const outcome = expect(result).rejects.toMatchObject({ name: 'AbortError' });
    await vi.advanceTimersByTimeAsync(10);
    controller.abort();

    await outcome;
    await vi.advanceTimersByTimeAsync(totalRetryTime);
    expect(fetchSpy).toHaveBeenCalledTimes(1);
  });
});

describe('never retrying other methods', () => {
  it('does not send a POST twice after a network error', async () => {
    const fetchSpy = answer(networkError(), json(200, {}));

    await expect(call('/leagues/1/draft/picks', { method: 'POST', token: 't', body: { ticker: 'AAPL' } })).rejects.toMatchObject({ status: 0 });
    expect(fetchSpy).toHaveBeenCalledTimes(1);
  });

  it('does not send a PUT twice after a 503', async () => {
    const fetchSpy = answer(json(503), json(200, {}));

    await expect(call('/profile', { method: 'PUT', token: 't', body: {} })).rejects.toMatchObject({ status: 503 });
    expect(fetchSpy).toHaveBeenCalledTimes(1);
  });
});

describe('request status (for the "waking up" banner)', () => {
  it('counts a request as slow after a few seconds', async () => {
    let finish;
    vi.spyOn(globalThis, 'fetch').mockImplementation(
      () =>
        new Promise((resolve) => {
          finish = () => resolve(json(200, {}));
        }),
    );

    const result = call('/leagues');
    expect(requestStatus.getSnapshot()).toEqual({ pending: 1, retrying: 0, slow: false });
    await vi.advanceTimersByTimeAsync(SLOW_AFTER_MS);
    expect(requestStatus.getSnapshot()).toEqual({ pending: 1, retrying: 0, slow: true });

    finish();
    await result;
    expect(requestStatus.getSnapshot()).toEqual({ pending: 0, retrying: 0, slow: false });
  });

  it('counts a request being retried as slow straight away, and tells subscribers', async () => {
    answer(networkError(), json(200, {}));
    const listener = vi.fn();
    const unsubscribe = requestStatus.subscribe(listener);

    const result = call('/leagues');
    await vi.advanceTimersByTimeAsync(0);
    expect(requestStatus.getSnapshot()).toEqual({ pending: 1, retrying: 1, slow: true });
    expect(listener).toHaveBeenCalled();

    await vi.advanceTimersByTimeAsync(RETRY_DELAYS_MS[0]);
    await result;
    expect(requestStatus.getSnapshot()).toEqual({ pending: 0, retrying: 0, slow: false });
    unsubscribe();
  });

  it('keeps the same snapshot object while nothing changes', () => {
    expect(requestStatus.getSnapshot()).toBe(requestStatus.getSnapshot());
  });
});

describe('401 answers', () => {
  it('reports the refused token to the registered handler', async () => {
    answer(json(401, { message: 'Unauthorized' }));
    const handler = vi.fn();
    const unregister = setUnauthorizedHandler(handler);

    await expect(call('/leagues', { token: 'old-token' })).rejects.toMatchObject({ status: 401 });

    expect(handler).toHaveBeenCalledWith('old-token');
    unregister();
  });

  it('ignores a 401 for a request without a token, such as a wrong password', async () => {
    answer(json(401, { message: 'Email or password is incorrect.' }));
    const handler = vi.fn();
    const unregister = setUnauthorizedHandler(handler);

    await expect(call('/auth/signin', { method: 'POST', body: {} })).rejects.toMatchObject({ status: 401 });

    expect(handler).not.toHaveBeenCalled();
    unregister();
  });

  it('stops reporting once the handler is unregistered', async () => {
    answer(json(401, {}));
    const handler = vi.fn();
    setUnauthorizedHandler(handler)();

    await expect(call('/leagues', { token: 't' })).rejects.toMatchObject({ status: 401 });

    expect(handler).not.toHaveBeenCalled();
  });
});

describe('wakeServer', () => {
  it('knocks on /health and says whether the server answered', async () => {
    const fetchSpy = answer(json(200, { status: 'UP' }));

    await expect(wakeServer()).resolves.toBe(true);
    expect(fetchSpy).toHaveBeenCalledWith(`${API_BASE_URL}/health`, {});
  });

  it('never rejects, even when the server stays asleep', async () => {
    answer(networkError());

    const result = wakeServer();
    await vi.advanceTimersByTimeAsync(totalRetryTime);

    await expect(result).resolves.toBe(false);
  });
});
