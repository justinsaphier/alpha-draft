import { useId } from 'react';

// Autodraft on or off, and what it does. The page decides whether to ask first.
function AutodraftSwitch({ on, isSaving, onChange }) {
  const id = useId();
  return (
    <div className={`dr-auto${on ? ' is-on' : ''}`}>
      <div>
        <p id={`${id}-label`} className="strong">
          Autodraft
        </p>
        <p id={`${id}-help`} className="muted small">
          {on
            ? 'On: your picks are made the moment you come up, from your queue first, then a random stock that fits.'
            : 'Can’t stay? Turn this on and your picks are made the moment you come up, from your queue first.'}
        </p>
      </div>
      <button
        type="button"
        role="switch"
        className="dr-switch"
        aria-checked={on}
        aria-labelledby={`${id}-label`}
        aria-describedby={`${id}-help`}
        disabled={isSaving}
        onClick={() => onChange(!on)}
      >
        <span aria-hidden="true" />
      </button>
    </div>
  );
}

export default AutodraftSwitch;
