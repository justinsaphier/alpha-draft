import { ApiError } from './apiError.js';

export const API_BASE_URL = import.meta.env.VITE_API_URL || 'http://localhost:8080';

// The free Render backend sleeps when idle and takes 30-60 s to wake. Until then requests fail with
// a network error or a 502/503/504, so a GET is tried again after each of these pauses (about a
// minute in all). Other methods are never retried: sending a POST twice could make a pick twice.
export const RETRY_DELAYS_MS = [1000, 2000, 4000, 8000, 10000, 10000, 10000, 15000];
const RETRY_STATUSES = new Set([502, 503, 504]);

// A request still waiting after this long counts as slow, and the "waking up" banner shows.
export const SLOW_AFTER_MS = 3000;

const UNREACHABLE = 'Can’t reach the server right now. It may be waking up, so try again in a minute.';
const NOT_RESPONDING = 'The server isn’t responding yet. It may be waking up, so try again in a minute.';

// ---- Request status: a tiny store that the server-status banner subscribes to ----------------

const listeners = new Set();
let pendingCount = 0;
let slowCount = 0;
let retryingCount = 0;
let snapshot = { pending: 0, retrying: 0, slow: false };

function publish() {
  const next = { pending: pendingCount, retrying: retryingCount, slow: slowCount > 0 || retryingCount > 0 };
  if (next.pending === snapshot.pending && next.retrying === snapshot.retrying && next.slow === snapshot.slow) {
    return;
  }
  snapshot = next;
  listeners.forEach((listener) => listener());
}

// Shaped for useSyncExternalStore. The snapshot is { pending, retrying, slow }: how many requests
// are waiting, how many are being retried, and whether any has waited longer than SLOW_AFTER_MS or
// is being retried.
export const requestStatus = {
  subscribe(listener) {
    listeners.add(listener);
    return () => listeners.delete(listener);
  },
  getSnapshot() {
    return snapshot;
  },
};

// Counts one request from its first attempt to its answer.
function track() {
  let finished = false;
  let isSlow = false;
  let isRetrying = false;
  pendingCount += 1;
  const timer = setTimeout(() => {
    if (finished) return;
    isSlow = true;
    slowCount += 1;
    publish();
  }, SLOW_AFTER_MS);
  publish();
  return {
    retrying() {
      if (isRetrying || finished) return;
      isRetrying = true;
      retryingCount += 1;
      publish();
    },
    done() {
      if (finished) return;
      finished = true;
      clearTimeout(timer);
      pendingCount -= 1;
      if (isSlow) slowCount -= 1;
      if (isRetrying) retryingCount -= 1;
      publish();
    },
  };
}

// ---- 401s: one place to hear that the session no longer works -------------------------------

let unauthorizedHandler = null;

// The AuthProvider registers here, so a 401 on any request that carried a token signs the player
// out, whichever page sent it. The handler gets the refused token, so a late answer for an old
// session cannot sign out a newer one. Returns a function that unregisters the handler.
export function setUnauthorizedHandler(handler) {
  unauthorizedHandler = handler;
  return () => {
    if (unauthorizedHandler === handler) unauthorizedHandler = null;
  };
}

function reportUnauthorized(options) {
  const header = options.headers?.Authorization;
  if (typeof header === 'string' && header.startsWith('Bearer ')) {
    unauthorizedHandler?.(header.slice('Bearer '.length));
  }
}

// ---- Sending --------------------------------------------------------------------------------

function abortError(signal) {
  return signal?.reason ?? new DOMException('The request was aborted.', 'AbortError');
}

// Waits before the next try; an aborted request stops waiting at once.
function pause(ms, signal) {
  return new Promise((resolve, reject) => {
    if (signal?.aborted) {
      reject(abortError(signal));
      return;
    }
    const onAbort = () => {
      clearTimeout(timer);
      reject(abortError(signal));
    };
    const timer = setTimeout(() => {
      signal?.removeEventListener('abort', onAbort);
      resolve();
    }, ms);
    signal?.addEventListener('abort', onAbort, { once: true });
  });
}

// Sends one request to the API with fetch's own options, passed through unchanged, and resolves to
// the Response whatever its status. A GET is retried through a cold start (see RETRY_DELAYS_MS).
// Rejects with an ApiError of status 0 when the server cannot be reached at all.
export async function send(path, options = {}) {
  const canRetry = (options.method ?? 'GET').toUpperCase() === 'GET';
  const request = track();
  try {
    for (let attempt = 0; ; attempt += 1) {
      const mayRetry = canRetry && attempt < RETRY_DELAYS_MS.length;
      let response = null;
      try {
        response = await fetch(`${API_BASE_URL}${path}`, options);
      } catch (err) {
        if (err?.name === 'AbortError') throw err;
        if (!mayRetry) throw new ApiError(0, UNREACHABLE);
      }
      if (response && !(mayRetry && RETRY_STATUSES.has(response.status))) {
        if (response.status === 401) reportUnauthorized(options);
        return response;
      }
      request.retrying();
      await pause(RETRY_DELAYS_MS[attempt], options.signal);
    }
  } finally {
    request.done();
  }
}

// The backend's { "message" } (for example "It is not your pick."), else its first field error,
// so the page can show it as is.
async function errorFrom(response) {
  let data = null;
  try {
    data = await response.json();
  } catch {
    // No JSON body; a generic message is used.
  }
  const fieldErrors = data && data.errors && typeof data.errors === 'object' ? data.errors : {};
  const fallback = RETRY_STATUSES.has(response.status) ? NOT_RESPONDING : `Request failed: ${response.status}`;
  const message = (data && data.message) || Object.values(fieldErrors)[0] || fallback;
  return new ApiError(response.status, message, fieldErrors);
}

// Sends one JSON request and resolves to the parsed body (null for 204 No Content). A failure
// becomes an ApiError whose message is ready to show. Pass a signal to cancel, retries included.
export async function call(path, { method = 'GET', token, body, signal } = {}) {
  const headers = token ? { Authorization: `Bearer ${token}` } : {};
  const options = { method, headers };
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json';
    options.body = JSON.stringify(body);
  }
  if (signal) {
    options.signal = signal;
  }
  const response = await send(path, options);
  if (!response.ok) {
    throw await errorFrom(response);
  }
  if (response.status === 204) {
    return null;
  }
  return response.json();
}

// Sent once when the app loads, so a sleeping backend starts waking before the player needs it.
// Resolves to whether the server answered; it never rejects.
export function wakeServer() {
  return send('/health').then(
    (response) => response.ok,
    () => false,
  );
}
