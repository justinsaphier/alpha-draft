import { useState } from 'react';
import { Link } from 'react-router';
import { paths } from '../../../routes/paths.js';
import {
  clearClosePrice,
  finalizeMonth,
  setClosePrice,
  startDraftNow,
  startSeason,
} from '../../../services/leagueService.js';
import { formatPrice } from '../../../utils/format.js';
import { useToast } from '../../toast/useToast.js';
import ConfirmDialog from '../ConfirmDialog.jsx';
import { draftTime, monthName } from '../schedule.js';

// Moving the league along (start the draft, start the season, close a month) and correcting a price.
function SeasonSection({ view, token, onChange }) {
  return (
    <div className="lg-stack">
      <StagePanel view={view} token={token} onChange={onChange} />
      {(view.status === 'IN_SEASON' || view.status === 'COMPLETE') && (
        <PricesPanel view={view} token={token} onChange={onChange} />
      )}
    </div>
  );
}

// The day after the live month ends, in New York, where the market is.
function monthIsOver(view, now = new Date()) {
  const [year, month] = view.firstMonth.split('-').map(Number);
  const next = new Date(Date.UTC(year, month + view.currentMonth, 1)).toISOString().slice(0, 10);
  return now.toLocaleDateString('en-CA', { timeZone: 'America/New_York' }) >= next;
}

// Where the league is and the one step that comes next.
function stageOf(view) {
  switch (view.status) {
    case 'REGISTRATION': {
      const players = view.players.length;
      const bots = view.leagueSize - players;
      return {
        text: view.draftAt
          ? `The draft starts by itself ${draftTime(view.draftAt)}. You can also start it now.`
          : 'Start the draft when everyone is in.',
        blocked: players === 0 ? 'At least one player has to join first.' : null,
        button: 'Start the draft',
        title: 'Start the draft now?',
        warning: `${players} ${players === 1 ? 'player' : 'players'} and ${bots} bot ${bots === 1 ? 'team' : 'teams'} will draft. Nobody can join or leave after this, and the league’s settings are fixed.`,
        done: 'The draft has started.',
        run: startDraftNow,
      };
    }
    case 'DRAFTING':
      return { text: 'The draft is on. Bots pick on their own, and a player who runs out of time gets a pick made for them.' };
    case 'PRESEASON':
      return {
        text: `The draft is done. The season starts by itself when ${view.monthLabels[0]} begins, at least a day after the draft, so you only need this to start early.`,
        blocked: view.firstMonth ? null : 'Set the season’s first month first, under League.',
        button: 'Start the season',
        title: 'Start the season?',
        warning: `${view.monthLabels[0]} calls lock now and points start counting from the latest closing prices. The season was set to begin in ${monthName(view.firstMonth)}.`,
        done: 'The season has started.',
        run: startSeason,
      };
    case 'IN_SEASON': {
      const live = view.monthLabels[view.currentMonth];
      const next = view.monthLabels[view.currentMonth + 1];
      const early = !monthIsOver(view);
      // Neither a close from the feed nor one entered by hand for this month.
      const missing = view.missingPrices.filter(
        (ticker) => view.prices.find((row) => row.ticker === ticker)?.months?.[view.currentMonth]?.price == null,
      );
      return {
        text: `${live} is live. It closes by itself once the month is over and its last prices are in, so you rarely need this.`,
        blocked:
          missing.length > 0
            ? `No closing price yet for ${missing.join(', ')}. Enter them below or wait for the next price update.`
            : null,
        button: `Close ${live}`,
        title: `Close ${live} now?`,
        warning: `${early ? `${live} isn’t over yet. ` : ''}It is scored on the latest closing prices${next ? `, and calls for ${next} lock` : ', and the season ends'}. This can’t be undone.`,
        danger: early,
        done: `${live} is final.`,
        run: finalizeMonth,
      };
    }
    default:
      return { text: `All ${view.seasonMonths} months are scored. The season is over.` };
  }
}

function StagePanel({ view, token, onChange }) {
  const [asking, setAsking] = useState(false);
  const stage = stageOf(view);

  const run = () =>
    onChange(async () => {
      await stage.run(view.id, token);
      setAsking(false);
    }, stage.done);

  return (
    <section className="panel" aria-labelledby="stage-title">
      <h2 id="stage-title">Draft and season</h2>
      <p>{stage.text}</p>
      {stage.blocked && <p className="notice">{stage.blocked}</p>}
      <div className="actions">
        {stage.button && (
          <button
            type="button"
            className="button button--primary"
            disabled={Boolean(stage.blocked)}
            onClick={() => setAsking(true)}
          >
            {stage.button}
          </button>
        )}
        {(view.status === 'REGISTRATION' || view.status === 'DRAFTING') && (
          <Link className="button" to={paths.draft(view.id)}>
            Open the draft room
          </Link>
        )}
        {view.status === 'COMPLETE' && (
          <Link className="button" to={paths.standings(view.id)}>
            See the final table
          </Link>
        )}
      </div>
      {asking && stage.button && (
        <ConfirmDialog
          title={stage.title}
          confirmLabel={stage.button}
          danger={stage.danger}
          onConfirm={run}
          onCancel={() => setAsking(false)}
        >
          <p>{stage.warning}</p>
        </ConfirmDialog>
      )}
    </section>
  );
}

const START = -1;

// Every drafted stock's month-end prices, the ones scoring uses, and a way to correct one.
function PricesPanel({ view, token, onChange }) {
  const toast = useToast();
  const [entry, setEntry] = useState({ ticker: '', month: START, close: '' });
  const [problem, setProblem] = useState(null);
  const [busy, setBusy] = useState(false);
  const lastMonth = view.status === 'COMPLETE' ? view.seasonMonths - 1 : view.currentMonth;
  // Only the season's start and the months that have begun can hold a price.
  const months = [
    { index: START, label: 'Season start' },
    ...view.monthLabels.slice(0, lastMonth + 1).map((label, index) => ({ index, label: `End of ${label}`, short: label })),
  ];

  async function save(event) {
    event.preventDefault();
    const close = Number(entry.close);
    if (!entry.ticker || !(close > 0)) {
      setProblem('Choose a stock and enter a price above zero.');
      return;
    }
    setBusy(true);
    setProblem(null);
    try {
      await onChange(() => setClosePrice(view.id, entry.ticker, entry.month, close, token), `${entry.ticker} price saved.`);
      setEntry({ ...entry, ticker: '', close: '' });
    } catch (err) {
      setProblem(err.message);
    } finally {
      setBusy(false);
    }
  }

  async function reset(ticker, month) {
    setBusy(true);
    try {
      await onChange(() => clearClosePrice(view.id, ticker, month, token), `${ticker} is back to the market price.`);
    } catch (err) {
      toast.error(err.message);
    } finally {
      setBusy(false);
    }
  }

  function edit(patch) {
    setEntry((current) => ({ ...current, ...patch }));
    setProblem(null);
  }

  return (
    <section className="panel" aria-labelledby="prices-title">
      <h2 id="prices-title">Price corrections</h2>
      <p className="muted">
        If a closing price is wrong, enter the right one. It counts for this league only, changes the scores at once,
        and shows in the league’s log.
      </p>
      <form className="lg-form" onSubmit={save} noValidate>
        <div className="field-row">
          <label className="lg-field">
            <span className="lg-field__label">Stock</span>
            <select value={entry.ticker} onChange={(event) => edit({ ticker: event.target.value })}>
              <option value="">Choose…</option>
              {view.prices.map(({ ticker, name }) => (
                <option key={ticker} value={ticker}>
                  {ticker} – {name}
                </option>
              ))}
            </select>
          </label>
          <label className="lg-field">
            <span className="lg-field__label">When</span>
            <select value={entry.month} onChange={(event) => edit({ month: Number(event.target.value) })}>
              {months.map(({ index, label }) => (
                <option key={index} value={index}>
                  {label}
                </option>
              ))}
            </select>
          </label>
          <label className="lg-field">
            <span className="lg-field__label">Closing price ($)</span>
            <input
              type="number"
              inputMode="decimal"
              min="0"
              step="0.01"
              placeholder="0.00"
              value={entry.close}
              onChange={(event) => edit({ close: event.target.value })}
            />
          </label>
        </div>
        {problem && (
          <p className="field-error" role="alert">
            {problem}
          </p>
        )}
        <div className="actions">
          <button type="submit" className="button button--primary" disabled={busy}>
            Save price
          </button>
        </div>
      </form>

      <div className="table-wrap" role="region" aria-label="Prices used for scoring" tabIndex={0}>
        <table className="standings">
          <thead>
            <tr>
              <th>Stock</th>
              <th className="num">Last close</th>
              {months.map(({ index, label, short }) => (
                <th key={index} className="num">
                  {short ?? label}
                </th>
              ))}
            </tr>
          </thead>
          <tbody>
            {view.prices.map((row) => (
              <tr key={row.ticker}>
                <td className="mono strong">
                  <Link className="ticker-link" to={paths.stock(view.id, row.ticker)} title={row.name}>
                    {row.ticker}
                  </Link>
                </td>
                <td className="num">{formatPrice(row.livePrice) || '–'}</td>
                {months.map(({ index, label }) => {
                  const cell = row.months?.[index];
                  return (
                    <td key={index} className={`num${cell?.manual ? ' is-manual' : ''}`}>
                      {formatPrice(cell?.price) || '–'}
                      {cell?.manual && (
                        <button
                          type="button"
                          className="text-link lg-reset"
                          disabled={busy}
                          onClick={() => reset(row.ticker, index)}
                        >
                          Undo{' '}<span className="sr-only">the {row.ticker} correction, {label}</span>
                        </button>
                      )}
                    </td>
                  );
                })}
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  );
}

export default SeasonSection;
