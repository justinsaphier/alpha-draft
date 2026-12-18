import { useState } from 'react';
import { deleteLeague, setFirstMonth, setSeasonLength, updateLeagueSettings } from '../../../services/leagueService.js';
import ConfirmDialog from '../ConfirmDialog.jsx';
import { LeagueFields, ScheduleFields } from '../ScheduleFields.jsx';
import {
  SEASON_LENGTHS,
  draftTime,
  fromLocalInput,
  leagueErrors,
  monthCount,
  monthName,
  pickTimerLabel,
  scheduleErrors,
  seasonSpan,
  toLocalInput,
  upcomingMonths,
} from '../schedule.js';

// The league's name, size and schedule. Everything can change before the draft; after it only the
// season's dates can, as far as the season allows. And at the bottom, deleting the league.
function SettingsSection({ view, token, onChange, onGone }) {
  return (
    <div className="lg-stack">
      {view.status === 'REGISTRATION' ? (
        <SettingsForm view={view} token={token} onChange={onChange} />
      ) : (
        <>
          <section className="panel" aria-labelledby="settings-title">
            <h2 id="settings-title">League settings</h2>
            <dl className="lg-facts">
              <div>
                <dt>Name</dt>
                <dd>{view.name}</dd>
              </div>
              <div>
                <dt>Teams</dt>
                <dd>{view.leagueSize}</dd>
              </div>
              <div>
                <dt>Time per pick</dt>
                <dd>{pickTimerLabel(view.pickSeconds)}</dd>
              </div>
            </dl>
            <p className="muted small">These are fixed once the draft starts.</p>
          </section>
          <SeasonSchedule view={view} token={token} onChange={onChange} />
        </>
      )}
      <DeletePanel view={view} token={token} onGone={onGone} />
    </div>
  );
}

function SettingsForm({ view, token, onChange }) {
  const [form, setForm] = useState({
    name: view.name,
    leagueSize: view.leagueSize,
    firstMonth: view.firstMonth ?? upcomingMonths()[0],
    seasonMonths: view.seasonMonths,
    pickSeconds: view.pickSeconds,
    scheduleDraft: Boolean(view.draftAt),
    draftAt: toLocalInput(view.draftAt),
  });
  const [errors, setErrors] = useState({});
  const [problem, setProblem] = useState(null);
  const [busy, setBusy] = useState(false);

  function change(patch) {
    setForm((current) => ({ ...current, ...patch }));
    setErrors({});
    setProblem(null);
  }

  async function save(event) {
    event.preventDefault();
    const found = { ...leagueErrors(form), ...scheduleErrors(form) };
    setErrors(found);
    if (Object.keys(found).length > 0) return;
    setBusy(true);
    setProblem(null);
    const draftAt = form.scheduleDraft ? fromLocalInput(form.draftAt) : null;
    try {
      await onChange(
        () =>
          updateLeagueSettings(
            view.id,
            {
              name: form.name.trim(),
              leagueSize: Number(form.leagueSize),
              firstMonth: form.firstMonth,
              seasonMonths: Number(form.seasonMonths),
              pickSeconds: Number(form.pickSeconds),
              draftAt,
            },
            token,
          ),
        draftAt ? `Settings saved. The draft starts ${draftTime(draftAt)}.` : 'Settings saved.',
      );
    } catch (err) {
      setProblem(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="panel" aria-labelledby="settings-title">
      <h2 id="settings-title">League settings</h2>
      <form className="lg-form" onSubmit={save} noValidate>
        <LeagueFields values={form} errors={errors} onChange={change} minimumSize={view.players.length} />
        <ScheduleFields values={form} errors={errors} onChange={change} />
        {problem && (
          <p className="notice notice--error" role="alert">
            {problem}
          </p>
        )}
        <div className="actions">
          <button type="submit" className="button button--primary" disabled={busy}>
            {busy ? 'Saving…' : 'Save settings'}
          </button>
        </div>
      </form>
    </section>
  );
}

// After the draft: the first month until the season starts, and the length until it is over (never
// shorter than the months already begun).
function SeasonSchedule({ view, token, onChange }) {
  const [firstMonth, setMonth] = useState(view.firstMonth ?? upcomingMonths()[0]);
  const [months, setMonths] = useState(view.seasonMonths);
  const [problem, setProblem] = useState(null);
  const [busy, setBusy] = useState(false);
  const started = view.status === 'IN_SEASON';
  const finished = view.status === 'COMPLETE';
  const shortest = started ? view.currentMonth + 1 : 1;
  const changed = firstMonth !== view.firstMonth || months !== view.seasonMonths;

  async function save(event) {
    event.preventDefault();
    setBusy(true);
    setProblem(null);
    try {
      await onChange(async () => {
        if (!started && firstMonth !== view.firstMonth) await setFirstMonth(view.id, firstMonth, token);
        if (months !== view.seasonMonths) await setSeasonLength(view.id, months, token);
      }, `The season now runs ${seasonSpan(firstMonth, months)}.`);
    } catch (err) {
      setProblem(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section className="panel" aria-labelledby="schedule-title">
      <h2 id="schedule-title">Season schedule</h2>
      {finished ? (
        <p className="muted">
          The season ran {seasonSpan(view.firstMonth, view.seasonMonths)} and is over.
        </p>
      ) : (
        <form className="lg-form" onSubmit={save}>
          <div className="field-row">
            {started ? (
              <div className="lg-field">
                <span className="lg-field__label">First month</span>
                <p className="lg-fixed">{monthName(view.firstMonth)}</p>
              </div>
            ) : (
              <label className="lg-field">
                <span className="lg-field__label">First month</span>
                <select value={firstMonth} onChange={(event) => setMonth(event.target.value)}>
                  {upcomingMonths(new Date(), 12, firstMonth).map((month) => (
                    <option key={month} value={month}>
                      {monthName(month)}
                    </option>
                  ))}
                </select>
              </label>
            )}
            <label className="lg-field">
              <span className="lg-field__label">Season length</span>
              <select value={months} onChange={(event) => setMonths(Number(event.target.value))}>
                {SEASON_LENGTHS.filter((length) => length >= shortest).map((length) => (
                  <option key={length} value={length}>
                    {monthCount(length)}
                  </option>
                ))}
              </select>
            </label>
          </div>
          <p className="muted small">The season runs {seasonSpan(firstMonth, months)}.</p>
          {problem && (
            <p className="notice notice--error" role="alert">
              {problem}
            </p>
          )}
          <div className="actions">
            <button type="submit" className="button button--primary" disabled={busy || !changed}>
              {busy ? 'Saving…' : 'Save schedule'}
            </button>
          </div>
        </form>
      )}
    </section>
  );
}

function DeletePanel({ view, token, onGone }) {
  const [asking, setAsking] = useState(false);

  async function remove(typedName) {
    await deleteLeague(view.id, typedName, token);
    await onGone(`${view.name} was deleted.`);
  }

  return (
    <section className="panel danger" aria-labelledby="delete-title">
      <h2 id="delete-title">Delete the league</h2>
      <p className="muted">Removes every team, pick, call and score, for everyone. Trophies already won stay.</p>
      <div className="actions">
        <button type="button" className="button button--danger" onClick={() => setAsking(true)}>
          Delete the league
        </button>
      </div>
      {asking && (
        <ConfirmDialog
          title={`Delete ${view.name}?`}
          confirmLabel="Delete for good"
          danger
          typeToConfirm={view.name}
          onConfirm={remove}
          onCancel={() => setAsking(false)}
        >
          <p>This can’t be undone, and nobody in the league is asked first.</p>
        </ConfirmDialog>
      )}
    </section>
  );
}

export default SettingsSection;
