import { useId, useState } from 'react';
import { passwordStrength } from '../../utils/password.js';
import '../../styles/account.css';

// A password box with a Show/Hide button and, for a new password, a strength hint. isConfirm is the
// second box of a pair: new to the browser, but with no hint of its own.
//   <PasswordField label="New password" value={…} onChange={setValue} error={…} isNew />
function PasswordField({ label, value, onChange, error, isNew = false, isConfirm = false, inputRef }) {
  const id = useId();
  const [isShown, setIsShown] = useState(false);
  const strength = isNew ? passwordStrength(value) : null;
  const describedBy = [error && `${id}-error`, strength && `${id}-strength`].filter(Boolean).join(' ') || undefined;

  return (
    <div className="form-field">
      <label htmlFor={id}>{label}</label>
      <div className="password-box">
        <input
          id={id}
          ref={inputRef}
          type={isShown ? 'text' : 'password'}
          value={value}
          onChange={(e) => onChange(e.target.value)}
          autoComplete={isNew || isConfirm ? 'new-password' : 'current-password'}
          autoCapitalize="none"
          spellCheck={false}
          aria-invalid={error ? true : undefined}
          aria-describedby={describedBy}
        />
        <button
          type="button"
          className="password-box__toggle"
          onClick={() => setIsShown((shown) => !shown)}
          aria-label={isShown ? 'Hide password' : 'Show password'}
          aria-controls={id}
        >
          {isShown ? 'Hide' : 'Show'}
        </button>
      </div>
      {strength && (
        <p id={`${id}-strength`} className={`strength strength--${strength.level}`} aria-live="polite">
          <span className="strength__bar" aria-hidden="true">
            <span />
          </span>
          {strength.label}
        </p>
      )}
      {error && (
        <p id={`${id}-error`} className="field-error" role="alert">
          {error}
        </p>
      )}
    </div>
  );
}

export default PasswordField;
