import { useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import AddToCalendarButton from '../components/insights/AddToCalendarButton.jsx';
import CallControls from '../components/teams/CallControls.jsx';
import CallPill from '../components/teams/CallPill.jsx';
import CallResults from '../components/teams/CallResults.jsx';
import LockCountdown from '../components/teams/LockCountdown.jsx';
import MonthStrip from '../components/teams/MonthStrip.jsx';
import WhatIfCard from '../components/teams/WhatIfCard.jsx';
import { useToast } from '../components/toast/useToast.js';
import { Return } from '../components/trades/pieces.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import ErrorState from '../components/ui/ErrorState.jsx';
import { PageSkeleton, SkeletonText } from '../components/ui/Skeleton.jsx';
import useCallSheet from '../hooks/useCallSheet.js';
import useLeague from '../hooks/useLeague.js';
import { LiveBadge, LivePrice, useLiveQuotes } from '../live/index.js';
import { paths } from '../routes/paths.js';
import { defaultCallsMonth, monthFromParam, monthItems, pointsTone, scoreSheet } from '../utils/calls.js';
import { formatPrice } from '../utils/format.js';
import { fmtPts } from '../utils/points.js';
import '../styles/teams.css';
import '../styles/trades.css';

const NO_TICKERS = [];

// Your calls, month by month (/leagues/:id/calls?month=3). The open month saves as you change it;
// months that have started show how each call is doing or did.
function CallsPage({ leagueId, token, onUnauthorized }) {
  const { summary, standings, error, isLoading, refresh } = useLeague(leagueId, token, onUnauthorized);
  const [params, setParams] = useSearchParams();

  if (isLoading && !summary) {
    return <PageSkeleton label="Loading your calls…" />;
  }
  if (!summary) {
    return <ErrorState as="h1" title="Could not load your calls" message={error} onRetry={refresh} />;
  }
  if (!summary.myTeam) {
    return (
      <EmptyState
        as="h1"
        title="Calls are for league members"
        action={
          <Link className="button" to={paths.leagueHome(leagueId)}>
            Go to the league
          </Link>
        }
      >
        {summary.myRequest === 'PENDING' ? 'Your request to join is waiting for an answer.' : 'You don’t have a team in this league.'}
      </EmptyState>
    );
  }
  if (summary.status === 'REGISTRATION' || summary.status === 'DRAFTING') {
    return (
      <EmptyState
        as="h1"
        title="Calls open after the draft"
        action={
          <Link className="button button--primary" to={paths.draft(leagueId)}>
            Go to the draft room
          </Link>
        }
      >
        Draft your six stocks first. Then call each one long or short for {summary.monthLabels[0]}, and put 2x on one of them.
      </EmptyState>
    );
  }

  const month = monthFromParam(params.get('month'), summary.monthLabels.length) ?? defaultCallsMonth(summary);
  const row = standings.find((r) => r.teamId === summary.myTeam.id);
  const chooseMonth = (index) =>
    setParams(
      (current) => {
        const next = new URLSearchParams(current);
        next.set('month', String(index + 1));
        return next;
      },
      { replace: true },
    );
  return (
    <div className="calls">
      <div className="team-page__title">
        <div>
          <h1>My calls</h1>
          <p className="muted">
            Long if you think a stock will rise, short if it will fall. The 2x stock counts double.{' '}
            <Link className="text-link" to={paths.team(leagueId, summary.myTeam.id)}>
              See your team page
            </Link>
          </p>
        </div>
        <div className="calls__tools">
          <AddToCalendarButton league={summary} team={summary.myTeam} events={['calls']} label="Add deadlines to calendar" />
          <LiveBadge />
        </div>
      </div>
      <MonthStrip items={monthItems(summary, row)} value={month} onChange={chooseMonth} />
      <MonthCalls key={month} leagueId={leagueId} summary={summary} month={month} token={token} />
    </div>
  );
}

function MonthCalls({ leagueId, summary, month, token }) {
  const calls = useCallSheet(leagueId, month, token);
  const { sheet, error, isLoading, reload } = calls;
  if (error) {
    return <ErrorState title="Could not load these calls" message={error} onRetry={reload} />;
  }
  if (isLoading || !sheet) {
    return (
      <section className="panel" role="status">
        <span className="sr-only">Loading {summary.monthLabels[month]} calls…</span>
        <SkeletonText lines={6} />
      </section>
    );
  }
  if (sheet.state === 'LOCKED') {
    return <LockedMonth leagueId={leagueId} summary={summary} sheet={sheet} token={token} />;
  }
  if (!sheet.editable) {
    return <LaterMonth leagueId={leagueId} summary={summary} sheet={sheet} />;
  }
  return <OpenMonth leagueId={leagueId} summary={summary} calls={calls} />;
}

// The banner over the open month: where the calls stand, in one line, and what that means.
function openStatus(calls, summary) {
  const { sheet, saving } = calls;
  const previous = sheet.month > 0 ? summary.monthLabels[sheet.month - 1] : null;
  if (saving === 'failed') {
    return { tone: 'bad', title: 'Not saved', text: calls.saveError };
  }
  if (sheet.state === 'SUBMITTED') {
    return { tone: 'good', title: 'Submitted', text: 'You’re set. You can still change these until they lock.' };
  }
  if (sheet.state === 'DRAFT' || saving !== 'idle') {
    return {
      tone: 'open',
      title: 'Draft',
      text: calls.levered
        ? 'Saved as you go. Submit when you’re happy; if you forget, the saved calls count.'
        : 'Pick a 2x stock, then submit.',
    };
  }
  return previous
    ? { tone: 'open', title: `Carried over from ${previous}`, text: 'Change what you like and submit. If you do nothing, these calls count again.' }
    : { tone: 'open', title: 'Not set yet', text: 'Call each stock long or short, pick your 2x, and submit.' };
}

const SAVING_TEXT = { idle: '', waiting: 'Unsaved changes…', saving: 'Saving…', saved: 'Saved', failed: 'Not saved' };

function OpenMonth({ leagueId, summary, calls }) {
  const toast = useToast();
  const [busy, setBusy] = useState(null);
  const [error, setError] = useState(null);
  const { sheet, directions, levered, saving, notice } = calls;
  const status = openStatus(calls, summary);
  const shorts = sheet.picks.filter((pick) => directions[pick.ticker] === 'SHORT').length;
  const submitted = sheet.state === 'SUBMITTED';

  async function run(name, action) {
    setBusy(name);
    setError(null);
    try {
      await action();
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(null);
    }
  }

  const submit = () =>
    run('submit', async () => {
      if (await calls.submit()) toast.success(`${sheet.label} calls submitted. Good luck!`);
    });
  const copy = () =>
    run('copy', async () => {
      const before = await calls.copyPrevious();
      toast.info(`Copied your ${summary.monthLabels[sheet.month - 1]} calls.`, {
        action: { label: 'Undo', onClick: () => calls.setCalls(before.directions, before.levered) },
      });
    });

  return (
    <section className="panel call-sheet" aria-label={`${sheet.label} calls`}>
      <div className={`call-status call-status--${status.tone}`}>
        <div className="call-status__text">
          <h2 className="call-status__title">
            {sheet.label}: {status.title}
          </h2>
          <p>{status.text}</p>
        </div>
        <LockCountdown locksAt={sheet.locksAt} preseason={summary.status === 'PRESEASON'} />
      </div>
      {notice && (
        <p className="notice" role="alert">
          {notice}
        </p>
      )}
      <ul className="call-list">
        {sheet.picks.map((pick) => (
          <li key={pick.ticker} className={`call-row ${levered === pick.ticker ? 'is-levered' : ''}`}>
            <div className="call-row__stock">
              <p className="call-row__name">
                <Link className="ticker-link mono strong" to={paths.stock(leagueId, pick.ticker)}>
                  {pick.ticker}
                </Link>{' '}
                <span>{pick.name}</span>
              </p>
              <p className="call-row__facts">
                <LivePrice ticker={pick.ticker} showPercent placeholder={formatPrice(pick.price) || 'No price yet'} />
                {pick.return1m != null && <Return value={pick.return1m} label="1M" />}
                <span className="muted small">{pick.sector}</span>
              </p>
              {pick.replaces && (
                <p className="call-row__new">
                  New for {sheet.label}, replacing {pick.replaces}
                </p>
              )}
            </div>
            <CallControls
              ticker={pick.ticker}
              name={`levered-${sheet.month}`}
              direction={directions[pick.ticker]}
              levered={levered === pick.ticker}
              onDirection={calls.setDirection}
              onLever={calls.setLevered}
            />
          </li>
        ))}
      </ul>
      {error && (
        <p className="notice notice--error" role="alert">
          {error}
        </p>
      )}
      <div className="call-bar">
        <p className="call-bar__summary">
          <span>
            {sheet.picks.length - shorts} long · {shorts} short · {levered ? `2x ${levered}` : 'no 2x yet'}
          </span>
          <span className={`call-bar__saved ${saving === 'failed' ? 'neg' : 'muted'}`} role="status">
            {SAVING_TEXT[saving]}
          </span>
        </p>
        <div className="call-bar__buttons">
          {sheet.month > 0 && (
            <button type="button" className="button button--quiet" disabled={busy !== null} onClick={copy}>
              Copy last month
            </button>
          )}
          {saving === 'failed' ? (
            <button type="button" className="button button--primary" onClick={calls.retrySave}>
              Try saving again
            </button>
          ) : (
            <button type="button" className="button button--primary" disabled={busy !== null || !levered || submitted} onClick={submit}>
              {busy === 'submit' ? 'Submitting…' : submitted ? 'Submitted ✓' : 'Submit calls'}
            </button>
          )}
        </div>
      </div>
    </section>
  );
}

function LockedMonth({ leagueId, summary, sheet, token }) {
  const quotes = useLiveQuotes(sheet.finished ? NO_TICKERS : sheet.picks.map((pick) => pick.ticker));
  const { rows, total } = scoreSheet(sheet, quotes);
  const previous = sheet.month > 0 ? summary.monthLabels[sheet.month - 1] : null;
  return (
    <>
      <section className="panel">
        <div className={`call-status ${sheet.finished ? '' : 'call-status--good'}`}>
          <div className="call-status__text">
            <h2 className="call-status__title">
              {sheet.label}: {sheet.finished ? 'Final' : 'Live'}
            </h2>
            <p>
              {sheet.carriedOver
                ? previous
                  ? `You didn’t submit calls for this month, so your ${previous} calls carried over.`
                  : 'You didn’t submit calls for this month, so every stock went long.'
                : sheet.finished
                  ? 'These calls are locked and scored.'
                  : 'These calls are locked. Points move with the market until the month ends.'}
            </p>
          </div>
          <span className={`call-status__points mono ${pointsTone(total)}`}>{fmtPts(total)}</span>
        </div>
        <CallResults leagueId={leagueId} sheet={sheet} rows={rows} total={total} />
      </section>
      {sheet.finished && (
        <WhatIfCard leagueId={leagueId} teamId={summary.myTeam.id} month={sheet.month} token={token} mine />
      )}
    </>
  );
}

function LaterMonth({ leagueId, summary, sheet }) {
  return (
    <section className="panel">
      <div className="call-status">
        <div className="call-status__text">
          <h2 className="call-status__title">{sheet.label}: Not open yet</h2>
          <p>Calls for {sheet.label} open when {summary.monthLabels[sheet.month - 1]} starts. This is the roster you will have.</p>
        </div>
      </div>
      <ul className="call-list">
        {sheet.picks.map((pick) => (
          <li key={pick.ticker} className="call-row">
            <p className="call-row__name">
              <Link className="ticker-link mono strong" to={paths.stock(leagueId, pick.ticker)}>
                {pick.ticker}
              </Link>{' '}
              <span>{pick.name}</span>
            </p>
            {pick.direction ? <CallPill direction={pick.direction} levered={pick.levered} /> : null}
          </li>
        ))}
      </ul>
    </section>
  );
}

export default CallsPage;
