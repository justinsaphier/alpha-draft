// Long or short for one stock, and the 2x star. name groups the stars of one set of calls, since
// only one stock can have the 2x.
function CallControls({ ticker, direction, levered, name, onDirection, onLever }) {
  return (
    <div className="call-controls">
      <div className="call-toggle" role="group" aria-label={`Call for ${ticker}`}>
        {['LONG', 'SHORT'].map((option) => (
          <button
            key={option}
            type="button"
            aria-pressed={direction === option}
            className={`call-toggle__option call-toggle__option--${option.toLowerCase()}`}
            onClick={() => direction !== option && onDirection(ticker, option)}
          >
            <span aria-hidden="true">{option === 'LONG' ? '▲' : '▼'}</span>
            {option === 'LONG' ? 'Long' : 'Short'}
          </button>
        ))}
      </div>
      <label className="call-star" title="Counts double this month">
        <input type="radio" name={name} aria-label={`2x on ${ticker}`} checked={levered} onChange={() => onLever(ticker)} />
        <span className="call-star__face" aria-hidden="true">
          {levered ? '★' : '☆'} 2x
        </span>
      </label>
    </div>
  );
}

export default CallControls;
