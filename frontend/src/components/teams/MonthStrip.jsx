import { useEffect, useRef } from 'react';

// The season's months in a row that scrolls sideways on a phone, each with its points or "Live" /
// "Open". items come from monthItems().
function MonthStrip({ items, value, onChange, label = 'Month' }) {
  const strip = useRef(null);
  useEffect(() => {
    const box = strip.current;
    const chosen = box?.querySelector('[aria-pressed="true"]');
    if (chosen) box.scrollLeft = chosen.offsetLeft - (box.clientWidth - chosen.offsetWidth) / 2;
  }, [value]);

  return (
    <div className="month-strip" role="group" aria-label={label} ref={strip}>
      {items.map((item) => (
        <button
          key={item.index}
          type="button"
          className="month-strip__month"
          aria-pressed={item.index === value}
          onClick={() => onChange(item.index)}
        >
          <span className="month-strip__label">{item.label}</span>
          <span className={`month-strip__note is-${item.tone || 'later'}`}>{item.note}</span>
        </button>
      ))}
    </div>
  );
}

export default MonthStrip;
