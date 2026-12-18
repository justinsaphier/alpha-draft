import { useContext, useEffect, useMemo, useSyncExternalStore } from 'react';
import { LiveQuotesContext } from './context.js';
import { NO_QUOTES, OFF_STATUS } from './quoteStore.js';
import { normalizeTickers } from './tickers.js';

const NO_TICKERS = Object.freeze([]);
const watchNothing = () => () => {};
const NO_VIEW = Object.freeze({ subscribe: watchNothing, getSnapshot: () => NO_QUOTES });
const offStatus = () => OFF_STATUS;

// Live quotes for these tickers, as { AAPL: quote, ... }. Tickers without any price yet are left
// out. A quote is { ticker, price, prevClose, change, changePct, at, live }: change and changePct
// (in percent) are against the previous close, at is a time in ms, and live is false when the
// price is a stored close rather than a trade. The component re-renders only when one of its own
// tickers changes. Outside a LiveQuotesProvider it returns {}.
export function useLiveQuotes(tickers) {
  const live = useContext(LiveQuotesContext);
  const key = normalizeTickers(tickers).join(',');
  const view = useMemo(() => (live && key ? live.store.view(key.split(',')) : NO_VIEW), [live, key]);

  useEffect(() => {
    if (!live || !key) {
      return undefined;
    }
    return live.client.retain(key.split(','));
  }, [live, key]);

  return useSyncExternalStore(view.subscribe, view.getSnapshot, view.getSnapshot);
}

// The live quote for one ticker, or undefined until there is a price.
export function useLiveQuote(ticker) {
  const quotes = useLiveQuotes(ticker ? [ticker] : NO_TICKERS);
  const [normalized] = normalizeTickers(ticker ? [ticker] : NO_TICKERS);
  return normalized ? quotes[normalized] : undefined;
}

// { connected, source, session, lastUpdate, transport }:
//   connected   true while prices arrive from a live source (a stream or the polling fallback)
//   source      'finnhub', 'simulated' (dev profile only) or 'none'; null before the first answer
//   session     'PRE', 'REGULAR', 'POST' or 'CLOSED' (New York time); null before the first answer
//   lastUpdate  ms time of the last snapshot or batch of quotes
//   transport   'stream', 'poll', 'connecting', 'paused' (tab hidden) or 'off'
export function useLiveStatus() {
  const live = useContext(LiveQuotesContext);
  const subscribe = live ? live.store.subscribeStatus : watchNothing;
  const getSnapshot = live ? live.store.getStatus : offStatus;
  return useSyncExternalStore(subscribe, getSnapshot, getSnapshot);
}
