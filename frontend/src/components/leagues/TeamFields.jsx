import { useId } from 'react';
import { TEAM_COLORS } from '../../constants/teamColors.js';
import '../../styles/leagues.css';
import { MAX_TEAM_NAME } from './schedule.js';

// A team's name and color, for starting a league, joining one, and renaming a team later. onChange
// gets { teamName } or { teamColor }. taken lists the colors other teams use: they can still be
// chosen, and are marked.
function TeamFields({ name, color, onChange, error, taken = [] }) {
  const errorId = useId();
  const group = useId();
  // A team may have a color from outside today's palette; offer it too, so it can be kept.
  const colors =
    !color || TEAM_COLORS.some(({ value }) => value === color)
      ? TEAM_COLORS
      : [{ value: color, label: 'Current color' }, ...TEAM_COLORS];
  return (
    <>
      <label className="lg-field">
        <span className="lg-field__label">Team name</span>
        <input
          value={name}
          maxLength={MAX_TEAM_NAME}
          placeholder="Diamond Hands Club"
          autoComplete="off"
          aria-invalid={error ? 'true' : undefined}
          aria-describedby={error ? errorId : undefined}
          onChange={(event) => onChange({ teamName: event.target.value })}
        />
      </label>
      {error && (
        <p id={errorId} className="field-error" role="alert">
          {error}
        </p>
      )}
      <fieldset className="lg-fieldset">
        <legend className="lg-field__label">Team color</legend>
        <div className="lg-swatches">
          {colors.map(({ value, label }) => {
            const isTaken = taken.includes(value) && value !== color;
            return (
              <label key={value} className="lg-swatch" title={isTaken ? `${label} (another team has it)` : label}>
                <input
                  type="radio"
                  name={group}
                  className="sr-only"
                  value={value}
                  checked={color === value}
                  onChange={() => onChange({ teamColor: value })}
                />
                <span
                  className={`lg-swatch__dot${isTaken ? ' is-taken' : ''}`}
                  style={{ '--swatch': value }}
                  aria-hidden="true"
                />
                <span className="sr-only">
                  {label}
                  {isTaken && ', used by another team'}
                </span>
              </label>
            );
          })}
        </div>
      </fieldset>
    </>
  );
}

export default TeamFields;
