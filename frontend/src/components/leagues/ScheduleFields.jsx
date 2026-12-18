import { useId } from 'react';
import '../../styles/leagues.css';
import {
  LEAGUE_SIZES,
  MAX_LEAGUE_NAME,
  PICK_TIMERS,
  SEASON_LENGTHS,
  monthCount,
  monthName,
  pickTimerLabel,
  toLocalInput,
  upcomingMonths,
} from './schedule.js';

// The league's name and size. values: { name, leagueSize }. Sizes below minimumSize (the players
// already in) can't be chosen.
export function LeagueFields({ values, errors = {}, onChange, minimumSize = 0 }) {
  const errorId = useId();
  const group = useId();
  return (
    <>
      <label className="lg-field">
        <span className="lg-field__label">League name</span>
        <input
          value={values.name}
          maxLength={MAX_LEAGUE_NAME}
          placeholder="The Sunday Traders"
          autoComplete="off"
          aria-invalid={errors.name ? 'true' : undefined}
          aria-describedby={errors.name ? errorId : undefined}
          onChange={(event) => onChange({ name: event.target.value })}
        />
      </label>
      {errors.name && (
        <p id={errorId} className="field-error" role="alert">
          {errors.name}
        </p>
      )}
      <fieldset className="lg-fieldset">
        <legend className="lg-field__label">Number of teams</legend>
        <div className="lg-choices">
          {LEAGUE_SIZES.map((size) => (
            <label key={size} className="lg-choice">
              <input
                type="radio"
                className="sr-only"
                name={group}
                value={size}
                disabled={size < minimumSize}
                checked={Number(values.leagueSize) === size}
                onChange={() => onChange({ leagueSize: size })}
              />
              <span>{size}</span>
            </label>
          ))}
        </div>
        <p className="muted small">Bot teams fill any seats still empty when the draft starts.</p>
      </fieldset>
    </>
  );
}

// When the season and the draft happen. values:
// { firstMonth, seasonMonths, pickSeconds, scheduleDraft, draftAt (datetime-local text) }.
export function ScheduleFields({ values, errors = {}, onChange }) {
  const errorId = useId();
  const group = useId();
  const pick = Number(values.pickSeconds);
  // A league may have a pick timer that is not in the list; keep it selectable.
  const timers = PICK_TIMERS.includes(pick) ? PICK_TIMERS : [...PICK_TIMERS, pick].sort((a, b) => a - b);
  const seasonOpens = new Date(`${values.firstMonth}-01T00:00`).getTime();
  const draftIsLate =
    values.scheduleDraft && Boolean(values.draftAt) && new Date(values.draftAt).getTime() >= seasonOpens;
  return (
    <>
      <div className="field-row">
        <label className="lg-field">
          <span className="lg-field__label">First month</span>
          <select value={values.firstMonth} onChange={(event) => onChange({ firstMonth: event.target.value })}>
            {upcomingMonths(new Date(), 12, values.firstMonth).map((month) => (
              <option key={month} value={month}>
                {monthName(month)}
              </option>
            ))}
          </select>
        </label>
        <label className="lg-field">
          <span className="lg-field__label">Season length</span>
          <select
            value={values.seasonMonths}
            onChange={(event) => onChange({ seasonMonths: Number(event.target.value) })}
          >
            {SEASON_LENGTHS.map((months) => (
              <option key={months} value={months}>
                {monthCount(months)}
              </option>
            ))}
          </select>
        </label>
        <label className="lg-field">
          <span className="lg-field__label">Time per pick</span>
          <select value={pick} onChange={(event) => onChange({ pickSeconds: Number(event.target.value) })}>
            {timers.map((seconds) => (
              <option key={seconds} value={seconds}>
                {pickTimerLabel(seconds)}
              </option>
            ))}
          </select>
        </label>
      </div>
      <fieldset className="lg-fieldset">
        <legend className="lg-field__label">Draft day</legend>
        <label className="lg-radio">
          <input
            type="radio"
            name={group}
            checked={!values.scheduleDraft}
            onChange={() => onChange({ scheduleDraft: false })}
          />
          <span>The commissioner starts it when everyone is in</span>
        </label>
        <label className="lg-radio">
          <input
            type="radio"
            name={group}
            checked={values.scheduleDraft}
            onChange={() => onChange({ scheduleDraft: true })}
          />
          <span>It starts by itself at a set time</span>
        </label>
        {values.scheduleDraft && (
          <>
            <label className="lg-field">
              <span className="lg-field__label">Draft date and time (your time zone)</span>
              <input
                type="datetime-local"
                value={values.draftAt}
                min={toLocalInput(new Date().toISOString())}
                aria-invalid={errors.draftAt ? 'true' : undefined}
                aria-describedby={errors.draftAt ? errorId : undefined}
                onChange={(event) => onChange({ draftAt: event.target.value })}
              />
            </label>
            {errors.draftAt && (
              <p id={errorId} className="field-error" role="alert">
                {errors.draftAt}
              </p>
            )}
          </>
        )}
        {draftIsLate && !errors.draftAt && (
          <p className="notice">
            That is after {monthName(values.firstMonth)} begins. Draft before the first month, so everyone has time to
            make their calls.
          </p>
        )}
      </fieldset>
    </>
  );
}
