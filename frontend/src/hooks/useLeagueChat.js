import { useState } from 'react';
import { deleteMessage, getMessages, postMessage } from '../services/homeService.js';
import usePolling from './usePolling.js';

const POLL_MS = 10_000;
// Every few polls the latest page is read whole, which is how a message someone deleted goes away.
const FULL_EVERY = 6;

// Adds messages (oldest first) to the ones on screen, without repeats.
export function addMessages(shown, more) {
  const byId = new Map([...shown, ...more].map((message) => [message.id, message]));
  return [...byId.values()].sort((a, b) => a.id - b.id);
}

// Puts a fresh copy of the latest page in place: anything on screen as new as that page but missing
// from it has been deleted. Earlier pages stay.
export function replaceLatest(shown, latest) {
  if (latest.length === 0) return [];
  return addMessages(shown.filter((message) => message.id < latest[0].id), latest);
}

// A league's message board: { messages (null while loading), hasEarlier, canPost, error, send, remove,
// loadEarlier }. send, remove and loadEarlier reject with the error to show.
export default function useLeagueChat(leagueId, token) {
  const [chat, setChat] = useState({ messages: null, hasEarlier: false, canPost: false });
  const [error, setError] = useState(null);
  const [polls, setPolls] = useState(0);

  async function poll() {
    const shown = chat.messages;
    const full = shown === null || shown.length === 0 || polls % FULL_EVERY === 0;
    setPolls((n) => n + 1);
    try {
      const page = await getMessages(leagueId, full ? {} : { after: shown.at(-1).id }, token);
      setChat((old) => {
        if (!full) return { ...old, messages: addMessages(old.messages ?? [], page.messages) };
        const messages = replaceLatest(old.messages ?? [], page.messages);
        // With earlier pages open, the flag belongs to the oldest of them.
        const openedEarlier = page.messages.length > 0 && messages[0].id < page.messages[0].id;
        return { messages, hasEarlier: openedEarlier ? old.hasEarlier : page.hasMore, canPost: page.canPost };
      });
      setError(null);
    } catch (err) {
      setError(err.message);
    }
  }
  usePolling(poll, POLL_MS, { key: leagueId });

  async function send(body) {
    const message = await postMessage(leagueId, body, token);
    setChat((old) => ({ ...old, messages: addMessages(old.messages ?? [], [message]) }));
  }

  async function remove(id) {
    try {
      await deleteMessage(leagueId, id, token);
    } catch (err) {
      if (err.status !== 404) throw err; // already gone, which is what was asked for
    }
    setChat((old) => ({ ...old, messages: old.messages.filter((message) => message.id !== id) }));
  }

  async function loadEarlier() {
    const page = await getMessages(leagueId, { before: chat.messages[0].id }, token);
    setChat((old) => ({ ...old, messages: addMessages(page.messages, old.messages), hasEarlier: page.hasMore }));
  }

  return { ...chat, error, retry: poll, send, remove, loadEarlier };
}
