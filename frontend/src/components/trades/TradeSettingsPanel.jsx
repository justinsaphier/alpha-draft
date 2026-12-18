import { useCallback, useState } from 'react';
import useTradeData from '../../hooks/useTradeData.js';
import { getTradeSettings, saveTradeSettings } from '../../services/tradeService.js';
import { formatDateTime } from '../../utils/format.js';
import { useToast } from '../toast/useToast.js';
import ErrorState from '../ui/ErrorState.jsx';
import { SkeletonText } from '../ui/Skeleton.jsx';
import '../../styles/trades.css';

// The league's trade and add / drop rules. Loads and saves itself, so a settings page only has to
// render <TradeSettingsPanel leagueId={} token={} onUnauthorized={} />. Read-only for anyone who
// can't manage the league.
function TradeSettingsPanel({ leagueId, token, onUnauthorized }) {
  const load = useCallback(() => getTradeSettings(leagueId, token), [leagueId, token]);
  const { data, error, isLoading, reload } = useTradeData(load, onUnauthorized);
  const [edits, setEdits] = useState({});
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState(null);
  const toast = useToast();

  if (!data && isLoading) {
    return (
      <section className="panel" role="status">
        <span className="sr-only">Loading trade rules…</span>
        <SkeletonText lines={4} />
      </section>
    );
  }
  if (!data) return <ErrorState title="Could not load the trade rules" message={error} onRetry={reload} />;

  const values = { reviewEnabled: data.reviewEnabled, botsTrade: data.botsTrade, addsPerMonth: data.addsPerMonth, ...edits };
  const isDirty = Object.keys(edits).some((key) => edits[key] !== data[key]);
  const set = (key, value) => setEdits((old) => ({ ...old, [key]: value }));

  async function save(event) {
    event.preventDefault();
    setSaving(true);
    setSaveError(null);
    try {
      await saveTradeSettings(leagueId, values, token);
      await reload();
      setEdits({});
      toast.success('Trade rules saved.');
    } catch (err) {
      setSaveError(err.message);
    } finally {
      setSaving(false);
    }
  }

  return (
    <section className="panel" aria-labelledby="trade-rules-title">
      <h2 id="trade-rules-title">Trades and add / drop</h2>
      <form className="trade-rules" onSubmit={save}>
        <fieldset disabled={!data.canEdit || saving}>
          <legend className="sr-only">Trade rules</legend>
          <Toggle
            label="Review trades for 24 hours"
            hint="The commissioner can veto an accepted trade before it goes through, except one of their own."
            checked={values.reviewEnabled}
            onChange={(on) => set('reviewEnabled', on)}
          />
          <Toggle
            label="Bots trade"
            hint="Bots answer offers at once, by comparing 3-month returns. They never make offers."
            checked={values.botsTrade}
            onChange={(on) => set('botsTrade', on)}
          />
          <div className="field">
            <label htmlFor="adds-per-month">Free-agent adds per team each month</label>
            <select
              id="adds-per-month"
              value={values.addsPerMonth}
              onChange={(event) => set('addsPerMonth', Number(event.target.value))}
            >
              {Array.from({ length: data.maxAddsPerMonth + 1 }, (_, n) => (
                <option key={n} value={n}>
                  {n === 0 ? 'None' : n}
                </option>
              ))}
            </select>
          </div>
        </fieldset>
        <p className="muted small">
          {data.tradingAllowed
            ? `Trading closes ${formatDateTime(data.tradeDeadline)}, before the last month.`
            : 'Seasons of two months or fewer have no trading.'}
        </p>
        {saveError && (
          <p role="alert" className="notice notice--error">
            {saveError}
          </p>
        )}
        {data.canEdit ? (
          <button type="submit" className="button button--primary" disabled={!isDirty || saving}>
            {saving ? 'Saving…' : 'Save trade rules'}
          </button>
        ) : (
          <p className="muted small">Only the commissioner can change these.</p>
        )}
      </form>
    </section>
  );
}

function Toggle({ label, hint, checked, onChange }) {
  return (
    <label className="trade-rule">
      <input type="checkbox" checked={checked} onChange={(event) => onChange(event.target.checked)} />
      <span>
        <strong>{label}</strong>
        <span className="muted small">{hint}</span>
      </span>
    </label>
  );
}

export default TradeSettingsPanel;
