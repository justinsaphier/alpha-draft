import { parseTime } from './tickers.js';

export const NO_QUOTES = Object.freeze({});

// Before anything is known: not connected, nothing received.
export const OFF_STATUS = Object.freeze({
  connected: false,
  source: null,
  session: null,
  lastUpdate: null,
  transport: 'off',
});

function toNumber(value) {
  if (value === null || value === undefined || value === '') {
    return null;
  }
  const number = Number(value);
  return Number.isFinite(number) ? number : null;
}

// The latest quote of every ticker the page has received, plus the connection status. Listeners
// subscribe per ticker, so a tick for AAPL re-renders only what shows AAPL.
//
// A quote is frozen and replaced on every change:
//   { ticker, price, prevClose, change, changePct, at (ms), live, seq, direction }
// seq counts updates across the store; direction is 1, -1 or 0 against the quote it replaced.
export function createQuoteStore() {
  const quotes = new Map();
  const listeners = new Map();
  const statusListeners = new Set();
  let status = OFF_STATUS;
  let seq = 0;

  function put(raw) {
    const ticker = typeof raw?.ticker === 'string' ? raw.ticker.toUpperCase() : null;
    const price = toNumber(raw?.price);
    if (!ticker || price === null) {
      return null;
    }
    const old = quotes.get(ticker);
    const next = {
      ticker,
      price,
      prevClose: toNumber(raw.prevClose),
      change: toNumber(raw.change),
      changePct: toNumber(raw.changePct),
      at: parseTime(raw.at),
      live: Boolean(raw.live),
    };
    if (old && old.price === next.price && old.at === next.at && old.live === next.live
        && old.prevClose === next.prevClose) {
      return null;
    }
    // A slow poll answer can arrive after a newer one: keep the newer price.
    if (old && old.live === next.live && old.at !== null && next.at !== null && next.at < old.at) {
      return null;
    }
    seq += 1;
    quotes.set(ticker, Object.freeze({ ...next, seq, direction: old ? Math.sign(next.price - old.price) : 0 }));
    return ticker;
  }

  function get(ticker) {
    return quotes.get(ticker);
  }

  function subscribe(ticker, listener) {
    let set = listeners.get(ticker);
    if (!set) {
      set = new Set();
      listeners.set(ticker, set);
    }
    set.add(listener);
    return () => {
      set.delete(listener);
      if (set.size === 0 && listeners.get(ticker) === set) {
        listeners.delete(ticker);
      }
    };
  }

  return {
    get,
    subscribe,

    // Several tickers for useSyncExternalStore: getSnapshot returns { AAPL: quote, ... } (tickers
    // with no price left out) and keeps returning the same object until one of them changes.
    view(tickers) {
      let last = NO_QUOTES;
      return {
        subscribe(onChange) {
          const stops = tickers.map((ticker) => subscribe(ticker, onChange));
          return () => stops.forEach((stop) => stop());
        },
        getSnapshot() {
          const next = {};
          let same = true;
          let count = 0;
          for (const ticker of tickers) {
            const quote = quotes.get(ticker);
            if (quote) {
              next[ticker] = quote;
              count += 1;
            }
            if (quote !== last[ticker]) {
              same = false;
            }
          }
          if (!same) {
            last = count > 0 ? Object.freeze(next) : NO_QUOTES;
          }
          return last;
        },
      };
    },

    // Stores a list of server quotes; returns how many changed.
    applyQuotes(list) {
      if (!Array.isArray(list)) {
        return 0;
      }
      const changed = new Set(list.map(put).filter(Boolean));
      changed.forEach((ticker) => listeners.get(ticker)?.forEach((listener) => listener()));
      return changed.size;
    },

    getStatus() {
      return status;
    },

    setStatus(patch) {
      const next = { ...status, ...patch };
      if (Object.keys(next).every((key) => next[key] === status[key])) {
        return;
      }
      status = Object.freeze(next);
      statusListeners.forEach((listener) => listener());
    },

    subscribeStatus(listener) {
      statusListeners.add(listener);
      return () => {
        statusListeners.delete(listener);
      };
    },
  };
}
