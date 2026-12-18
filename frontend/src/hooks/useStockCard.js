import { useCallback, useEffect, useState } from 'react';
import { getStockCard, getStockNews } from '../services/stockResearchService.js';

// Cards seen lately, so opening one again (or flicking between two in the draft room) shows it at
// once while a fresh copy loads. Two components asking for the same card share one request.
const MAX_REMEMBERED = 60;
const remembered = new Map();
const loading = new Map();

export function forgetStockCards() {
  remembered.clear();
  loading.clear();
}

function remember(key, card) {
  remembered.delete(key);
  remembered.set(key, card);
  if (remembered.size > MAX_REMEMBERED) {
    remembered.delete(remembered.keys().next().value);
  }
}

function load(key, ticker, leagueId, token) {
  let request = loading.get(key);
  if (!request) {
    request = getStockCard(ticker, leagueId, token)
      .then((card) => {
        remember(key, card);
        return card;
      })
      .finally(() => loading.delete(key));
    loading.set(key, request);
  }
  return request;
}

// Everything the stock card shows: { card, error, errorStatus, isLoading, reload }. card belongs to this ticker or
// is null, never the previous stock's. Headlines that were still on their way are added when they land.
export default function useStockCard(ticker, leagueId, token) {
  const key = `${token}|${leagueId ?? ''}|${ticker}`;
  const [state, setState] = useState({ key: null, card: null, error: null });
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    if (!ticker || !token) {
      return undefined;
    }
    let current = true;
    const show = (next) => current && setState({ key, card: null, error: null, ...next });
    load(key, ticker, leagueId, token).then(
      (card) => {
        show({ card });
        if (!card?.newsPending) return;
        getStockNews(ticker, token).then(
          (news) => {
            const complete = { ...card, ...news, newsPending: false };
            remember(key, complete);
            show({ card: complete });
          },
          () => show({ card: { ...card, newsPending: false } }),
        );
      },
      (err) => show({ card: remembered.get(key) ?? null, error: err.message, errorStatus: err.status }),
    );
    return () => {
      current = false;
    };
  }, [key, ticker, leagueId, token, attempt]);

  const reload = useCallback(() => {
    setState({ key: null, card: null, error: null });
    setAttempt((n) => n + 1);
  }, []);

  const mine = state.key === key;
  const card = (mine ? state.card : null) ?? remembered.get(key) ?? null;
  return { card, error: mine && !card ? state.error : null, errorStatus: mine ? state.errorStatus : undefined, isLoading: !card && !(mine && state.error), reload };
}
