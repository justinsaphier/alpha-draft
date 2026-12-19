import { useId } from 'react';
import '../../styles/account.css';

const CHOICES = [
  { value: 'join', title: 'Join a league', text: 'Play in a league someone else runs.' },
  { value: 'start', title: 'Start a league', text: 'Be the league manager: invite friends, set the draft.' },
];

// The question that decides where a new player lands after signing up.
function IntentPicker({ value, onChange }) {
  const name = useId();
  return (
    <fieldset className="intent">
      <legend>I want to</legend>
      {CHOICES.map((choice) => (
        <label key={choice.value} className={`intent__choice${value === choice.value ? ' is-on' : ''}`}>
          <input
            type="radio"
            name={name}
            value={choice.value}
            checked={value === choice.value}
            onChange={() => onChange(choice.value)}
            aria-describedby={`${name}-${choice.value}`}
            aria-label={choice.title}
          />
          <span>
            <span className="intent__title">{choice.title}</span>
            <span id={`${name}-${choice.value}`} className="intent__text">
              {choice.text}
            </span>
          </span>
        </label>
      ))}
    </fieldset>
  );
}

export default IntentPicker;
