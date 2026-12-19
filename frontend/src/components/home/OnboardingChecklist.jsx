import { useState } from 'react';
import { Link } from 'react-router';
import { paths } from '../../routes/paths.js';
import { checklistClosedKey, recall, remember } from '../../utils/remembered.js';
import Icon from '../layout/Icon.jsx';

// A new player's first steps. steps come from checklistSteps(), which gives null when there is nothing
// to show. Closing it is remembered for this league on this browser.
function OnboardingChecklist({ leagueId, steps }) {
  const key = checklistClosedKey(leagueId);
  const [closed, setClosed] = useState(() => recall(key) !== null);
  if (!steps || closed) return null;
  const done = steps.filter((step) => step.done).length;
  const next = steps.find((step) => !step.done);

  return (
    <section className="panel home-checklist" aria-labelledby="home-checklist-title">
      <div className="panel__head">
        <h2 id="home-checklist-title">Getting started</h2>
        <span className="muted small">
          {done} of {steps.length} done
        </span>
        <button
          type="button"
          className="home-close"
          aria-label="Close the getting started list"
          onClick={() => {
            remember(key);
            setClosed(true);
          }}
        >
          <Icon name="close" size={16} />
        </button>
      </div>
      <ol className="home-checklist__steps">
        {steps.map((step) => (
          <li key={step.id} className={step.done ? 'is-done' : step === next ? 'is-next' : ''}>
            <span className="home-checklist__tick" aria-hidden="true">
              {step.done && <Icon name="check" size={14} />}
            </span>
            {step.done || !step.to ? <span>{step.label}</span> : <Link to={step.to}>{step.label}</Link>}
            {step.done && <span className="sr-only">&nbsp;(done)</span>}
          </li>
        ))}
      </ol>
      <Link className="text-link small" to={paths.howToPlay()}>
        How it works
      </Link>
    </section>
  );
}

export default OnboardingChecklist;
