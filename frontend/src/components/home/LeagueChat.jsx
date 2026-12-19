import { useId, useLayoutEffect, useRef, useState } from 'react';
import { Link } from 'react-router';
import useLeagueChat from '../../hooks/useLeagueChat.js';
import useNow from '../../hooks/useNow.js';
import { paths } from '../../routes/paths.js';
import { formatDateTime } from '../../utils/format.js';
import { timeAgo } from '../../utils/stockMath.js';
import Icon from '../layout/Icon.jsx';
import { useToast } from '../toast/useToast.js';
import { SkeletonText } from '../ui/Skeleton.jsx';

const MAX = 500;
const NEAR_BOTTOM_PX = 40;

// The league's message board. Messages are shown as plain text, never as HTML. The list stays at the
// newest message unless you have scrolled up to read.
function LeagueChat({ leagueId, token }) {
  const toast = useToast();
  const now = useNow();
  const { messages, hasEarlier, canPost, error, retry, send, remove, loadEarlier } = useLeagueChat(leagueId, token);
  const listRef = useRef(null);
  // How far the view is from the bottom, and the first and last messages it was showing.
  const view = useRef({ fromBottom: 0, first: null, last: null });
  const [loadingEarlier, setLoadingEarlier] = useState(false);

  useLayoutEffect(() => {
    const list = listRef.current;
    if (!list || !messages?.length) return;
    const { fromBottom, first, last } = view.current;
    const newest = messages.at(-1);
    const earlierAdded = first !== null && messages[0].id < first;
    const iJustWrote = last !== null && newest.id > last && newest.mine;
    const bottom = list.scrollHeight - list.clientHeight;
    if (fromBottom <= NEAR_BOTTOM_PX || iJustWrote) list.scrollTop = bottom;
    else if (earlierAdded) list.scrollTop = bottom - fromBottom;
    view.current = { fromBottom: bottom - list.scrollTop, first: messages[0].id, last: newest.id };
  }, [messages]);

  function onScroll(event) {
    const { scrollHeight, clientHeight, scrollTop } = event.currentTarget;
    view.current.fromBottom = scrollHeight - clientHeight - scrollTop;
  }

  async function earlier() {
    setLoadingEarlier(true);
    try {
      await loadEarlier();
    } catch (err) {
      toast.error(err.message);
    } finally {
      setLoadingEarlier(false);
    }
  }

  async function drop(message) {
    try {
      await remove(message.id);
      toast.success('Message deleted.');
    } catch (err) {
      toast.error(err.message);
    }
  }

  return (
    <section className="panel" aria-labelledby="home-chat-title">
      <h2 id="home-chat-title">League chat</h2>
      {messages === null && !error && <SkeletonText lines={3} />}
      {messages === null && error && (
        <p className="notice notice--error" role="alert">
          {error}{' '}
          <button type="button" className="text-link" onClick={retry}>
            Try again
          </button>
        </p>
      )}
      {messages?.length === 0 && <p className="muted small">{canPost ? 'No messages yet. Say hello, or talk some trash.' : 'No messages yet.'}</p>}
      {messages?.length > 0 && (
        <div className="home-chat" ref={listRef} onScroll={onScroll} tabIndex={0} role="log" aria-label="Messages">
          {hasEarlier && (
            <button type="button" className="text-link small home-chat__earlier" onClick={earlier} disabled={loadingEarlier}>
              {loadingEarlier ? 'Loading…' : 'Earlier messages'}
            </button>
          )}
          {messages.map((message) => (
            <Message key={message.id} leagueId={leagueId} message={message} now={now} onDelete={() => drop(message)} />
          ))}
        </div>
      )}
      {canPost && <Composer onSend={send} />}
    </section>
  );
}

function Message({ leagueId, message, now, onDelete }) {
  // A second press confirms, so one stray tap deletes nothing.
  const [asking, setAsking] = useState(false);
  return (
    <article className={`home-chat__message${message.mine ? ' is-mine' : ''}`}>
      <header>
        <Link className="home-score__name" to={paths.team(leagueId, message.teamId)}>
          <span className="dot" style={{ background: message.teamColor }} aria-hidden="true" />
          {message.teamName}
        </Link>
        <time className="muted" dateTime={message.at} title={formatDateTime(message.at)}>
          {timeAgo(message.at, now)}
        </time>
        {message.canDelete && (
          <button
            type="button"
            className={`home-chat__delete${asking ? ' is-asking' : ''}`}
            onClick={asking ? onDelete : () => setAsking(true)}
            onBlur={() => setAsking(false)}
          >
            {asking ? 'Delete?' : <Icon name="close" size={14} />}{' '}
            <span className="sr-only">{asking ? 'Press again to delete' : `Delete the message from ${message.teamName}`}</span>
          </button>
        )}
      </header>
      <p className="home-chat__body">{message.body}</p>
    </article>
  );
}

function Composer({ onSend }) {
  const id = useId();
  const [body, setBody] = useState('');
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);
  const left = MAX - body.length;

  async function submit(event) {
    event.preventDefault();
    if (!body.trim() || busy) return;
    setBusy(true);
    setError(null);
    try {
      await onSend(body);
      setBody('');
    } catch (err) {
      // What was typed stays, ready to send again.
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <form className="home-chat__form" onSubmit={submit}>
      <label className="sr-only" htmlFor={id}>
        Message to the league
      </label>
      <textarea
        id={id}
        rows={2}
        maxLength={MAX}
        placeholder="Message the league"
        value={body}
        aria-describedby={error ? `${id}-error` : undefined}
        onChange={(event) => setBody(event.target.value)}
        onKeyDown={(event) => {
          // Enter sends, Shift+Enter starts a new line. Not while an input method is composing a word.
          if (event.key === 'Enter' && !event.shiftKey && !event.nativeEvent.isComposing) submit(event);
        }}
      />
      <button type="submit" className="button button--primary" disabled={busy || !body.trim()}>
        {busy ? 'Sending…' : 'Send'}
      </button>
      {left <= 100 && <p className="muted small home-chat__left">{left} characters left</p>}
      {error && (
        <p className="field-error home-chat__error" id={`${id}-error`} role="alert">
          {error}
        </p>
      )}
    </form>
  );
}

export default LeagueChat;
