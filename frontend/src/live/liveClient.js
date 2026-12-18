import { createSseParser } from './sseParser.js';
import { normalizeTickers, parseTime } from './tickers.js';

// Same default as services/api.js.
export const API_BASE_URL = import.meta.env.VITE_API_URL || 'http://localhost:8080';

const MAX_SYMBOLS = 60; // the server's limit per request
const DEBOUNCE_MS = 500; // a stream is replaced at most twice a second while pages mount and unmount
const POLL_MS = 1000; // the fallback asks for a snapshot once a second
const IDLE_MS = 45000; // the server writes at least every 15 s; 45 s of silence means a dead stream
const FAILURES_BEFORE_POLLING = 3;
const STREAM_RETRY_MS = 30000; // while polling, the stream is tried again this often
const BACKOFF_BASE_MS = 1000;
const BACKOFF_MAX_MS = 30000;

class HttpError extends Error {
  constructor(status, retryAfterMs = 0) {
    super(`HTTP ${status}`);
    this.status = status;
    this.retryAfterMs = retryAfterMs;
  }
}

// Waits of about 1 s, 2 s, 4 s ... up to 30 s, each somewhere in the upper half of its range, so
// tabs that lost the server at the same moment do not all come back at the same moment.
export function backoffDelay(failures, random = Math.random) {
  const ceiling = Math.min(BACKOFF_MAX_MS, BACKOFF_BASE_MS * 2 ** Math.max(0, failures - 1));
  return Math.round(ceiling / 2 + random() * (ceiling / 2));
}

function newClientId() {
  return globalThis.crypto?.randomUUID?.() ?? `${Date.now().toString(36)}${Math.random().toString(36).slice(2, 10)}`;
}

function retryAfterMs(response) {
  const seconds = Number(response.headers?.get?.('Retry-After'));
  return Number.isFinite(seconds) && seconds > 0 ? seconds * 1000 : 0;
}

// One connection to the server's live prices for the whole page. Components register the tickers
// they show with retain(); the client keeps one stream for all of them:
//   - GET /prices/live/stream as Server-Sent Events, read with fetch so the token can go in the
//     Authorization header (EventSource cannot send headers; tokens never go in the URL);
//   - after a failure it reconnects with backoff; after three in a row it polls GET /prices/live
//     once a second instead and tries the stream again every 30 s (at once if the server is busy);
//   - while the tab is hidden it disconnects; when the tab is shown it reconnects, which starts
//     with a fresh snapshot;
//   - a 401 stops everything and calls onUnauthorized, until a new token is set.
// The client id names this tab, so a reconnecting tab replaces its own stream on the server.
export function createLiveClient({ store, baseUrl = API_BASE_URL, onUnauthorized: onUnauthorizedAtStart,
  random = Math.random, clientId = newClientId() }) {
  let onUnauthorized = onUnauthorizedAtStart;
  const counts = new Map(); // ticker -> how many registrations show it
  let token = null;
  let running = false; // between start() and stop()
  let refused = false; // the server answered 401 to this token
  let mode = 'stream';
  let failures = 0;
  let generation = 0; // bumped whenever the current connection is dropped
  let current = null; // { kind: 'stream' | 'poll', key, cancel }
  let timer = null; // the next connect
  let streamRetry = null; // while polling: the next try of the stream
  let lastConnectAt = -Infinity;

  const hidden = () => globalThis.document?.visibilityState === 'hidden';
  const wanted = () => [...counts.keys()].sort().slice(0, MAX_SYMBOLS);
  const canRun = () => running && Boolean(token) && !refused && !hidden() && counts.size > 0;

  function url(path, tickers) {
    return `${baseUrl}${path}?${new URLSearchParams({ symbols: tickers.join(','), client: clientId })}`;
  }

  function cancelTimers() {
    clearTimeout(timer);
    clearTimeout(streamRetry);
    timer = null;
    streamRetry = null;
  }

  function drop() {
    generation += 1;
    current?.cancel();
    current = null;
  }

  function connect() {
    clearTimeout(timer);
    timer = null;
    drop();
    if (!canRun()) {
      store.setStatus({ connected: false, transport: running && hidden() ? 'paused' : 'off' });
      return;
    }
    lastConnectAt = Date.now();
    if (mode === 'poll') {
      poll();
    } else {
      stream();
    }
  }

  function connectIn(ms) {
    clearTimeout(timer);
    timer = setTimeout(connect, Math.max(0, ms));
  }

  // The registered tickers changed. The first connect waits only for the rest of the current
  // render to register; replacing an open stream waits DEBOUNCE_MS so a burst becomes one reconnect.
  function tickersChanged() {
    if (!running || timer || current?.kind === 'poll') {
      return; // a connect is already coming, or the next poll asks for the new tickers anyway
    }
    const wait = Math.max(current ? DEBOUNCE_MS : 0, lastConnectAt + DEBOUNCE_MS - Date.now());
    timer = setTimeout(() => {
      timer = null;
      if (current?.kind === 'stream' && current.key === wanted().join(',') && canRun()) {
        return; // back to the tickers that are already streaming
      }
      connect();
    }, wait);
  }

  function failed(error) {
    failures += 1;
    store.setStatus({ connected: false, transport: 'connecting' });
    const busy = error instanceof HttpError && (error.status === 429 || error.status === 503);
    if (busy || failures >= FAILURES_BEFORE_POLLING) {
      mode = 'poll';
      connect();
      clearTimeout(streamRetry);
      streamRetry = setTimeout(retryStream, Math.max(STREAM_RETRY_MS, busy ? error.retryAfterMs : 0));
      return;
    }
    connectIn(backoffDelay(failures, random));
  }

  function retryStream() {
    streamRetry = null;
    mode = 'stream';
    failures = FAILURES_BEFORE_POLLING - 1; // one more failure and it is back to polling
    connect();
  }

  function unauthorized() {
    refused = true;
    cancelTimers();
    drop();
    store.setStatus({ connected: false, transport: 'off' });
    onUnauthorized?.();
  }

  function handle(event, data, transport) {
    let body = data;
    if (typeof data === 'string') {
      try {
        body = JSON.parse(data);
      } catch {
        return;
      }
    }
    if (!body || typeof body !== 'object') {
      return;
    }
    if (event === 'snapshot') {
      store.applyQuotes(body.quotes);
      store.setStatus({
        connected: Boolean(body.connected),
        source: body.source ?? null,
        session: body.session ?? null,
        lastUpdate: parseTime(body.asOf) ?? Date.now(),
        transport,
      });
    } else if (event === 'quotes') {
      store.applyQuotes(body.quotes);
      store.setStatus({
        session: body.session ?? store.getStatus().session,
        lastUpdate: parseTime(body.asOf) ?? Date.now(),
      });
    } else if (event === 'status') {
      store.setStatus({
        connected: Boolean(body.connected),
        source: body.source ?? null,
        session: body.session ?? null,
      });
    }
  }

  async function stream() {
    const gen = generation;
    const tickers = wanted();
    const controller = new AbortController();
    let idle = null;
    const watchIdle = () => {
      clearTimeout(idle);
      idle = setTimeout(() => controller.abort(), IDLE_MS);
    };
    current = {
      kind: 'stream',
      key: tickers.join(','),
      cancel: () => {
        clearTimeout(idle);
        controller.abort();
      },
    };
    store.setStatus({ transport: 'connecting' });
    let opened = false;
    try {
      watchIdle();
      const response = await globalThis.fetch(url('/prices/live/stream', tickers), {
        headers: { Authorization: `Bearer ${token}`, Accept: 'text/event-stream' },
        cache: 'no-store',
        signal: controller.signal,
      });
      if (gen !== generation) {
        return;
      }
      if (response.status === 401) {
        unauthorized();
        return;
      }
      if (!response.ok || !response.body) {
        throw new HttpError(response.status, retryAfterMs(response));
      }
      const reader = response.body.getReader();
      const decoder = new TextDecoder();
      const parser = createSseParser(({ event, data }) => {
        if (event === 'snapshot') {
          opened = true;
          failures = 0;
        }
        handle(event, data, 'stream');
      });
      for (;;) {
        const { done, value } = await reader.read();
        if (gen !== generation) {
          return;
        }
        if (done) {
          break;
        }
        watchIdle();
        parser.push(decoder.decode(value, { stream: true }));
      }
      clearTimeout(idle);
      current = null;
      if (opened) {
        connectIn(0); // the server ends every stream after a while (15 minutes): reconnect at once
      } else {
        failed(new Error('The live price stream ended before it started.'));
      }
    } catch (error) {
      clearTimeout(idle);
      if (gen !== generation) {
        return; // dropped on purpose
      }
      current = null;
      failed(error);
    }
  }

  function poll() {
    const gen = generation;
    let controller = null;
    let next = null;
    current = {
      kind: 'poll',
      key: null,
      cancel: () => {
        clearTimeout(next);
        controller?.abort();
      },
    };
    store.setStatus({ transport: 'poll' });
    const once = async () => {
      if (gen !== generation) {
        return;
      }
      if (!canRun()) {
        drop();
        store.setStatus({ connected: false, transport: 'off' });
        return;
      }
      controller = new AbortController();
      try {
        const response = await globalThis.fetch(url('/prices/live', wanted()), {
          headers: { Authorization: `Bearer ${token}` },
          cache: 'no-store',
          signal: controller.signal,
        });
        if (gen !== generation) {
          return;
        }
        if (response.status === 401) {
          unauthorized();
          return;
        }
        if (!response.ok) {
          throw new HttpError(response.status);
        }
        const snapshot = await response.json();
        if (gen !== generation) {
          return;
        }
        handle('snapshot', snapshot, 'poll');
      } catch {
        if (gen !== generation) {
          return;
        }
        store.setStatus({ connected: false });
      }
      next = setTimeout(once, POLL_MS);
    };
    once();
  }

  function onVisibility() {
    if (!running) {
      return;
    }
    if (hidden()) {
      cancelTimers();
      drop();
      store.setStatus({ connected: false, transport: 'paused' });
    } else {
      mode = 'stream';
      failures = 0;
      connect();
    }
  }

  return {
    clientId,

    // Shows these tickers until the returned function is called.
    retain(tickers) {
      const list = normalizeTickers(tickers);
      let added = false;
      for (const ticker of list) {
        const count = counts.get(ticker) ?? 0;
        counts.set(ticker, count + 1);
        added = added || count === 0;
      }
      if (added) {
        tickersChanged();
      }
      let released = false;
      return () => {
        if (released) {
          return;
        }
        released = true;
        let removed = false;
        for (const ticker of list) {
          const count = counts.get(ticker) ?? 0;
          if (count <= 1) {
            counts.delete(ticker);
            removed = true;
          } else {
            counts.set(ticker, count - 1);
          }
        }
        if (removed) {
          tickersChanged();
        }
      };
    },

    tickers: wanted,

    setOnUnauthorized(callback) {
      onUnauthorized = callback;
    },

    setToken(next) {
      const value = next || null;
      if (value === token) {
        return;
      }
      token = value;
      refused = false;
      mode = 'stream';
      failures = 0;
      cancelTimers();
      if (running) {
        connect();
      }
    },

    start() {
      if (running) {
        return;
      }
      running = true;
      globalThis.document?.addEventListener('visibilitychange', onVisibility);
      connect();
    },

    stop() {
      if (!running) {
        return;
      }
      running = false;
      globalThis.document?.removeEventListener('visibilitychange', onVisibility);
      cancelTimers();
      drop();
      store.setStatus({ connected: false, transport: 'off' });
    },
  };
}
