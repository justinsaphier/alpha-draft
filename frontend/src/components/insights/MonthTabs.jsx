import { useEffect, useRef } from 'react';
import { Link } from 'react-router';

// The scored months as links in a row that scrolls sideways on a phone, oldest first.
// items: [{ month, label, note }]; to(month) is each one's address.
function MonthTabs({ items, value, to, label }) {
  const strip = useRef(null);
  useEffect(() => {
    const chosen = strip.current?.querySelector('[aria-current]');
    if (chosen) strip.current.scrollLeft = chosen.offsetLeft - (strip.current.clientWidth - chosen.offsetWidth) / 2;
  }, [value]);
  return (
    <nav className="month-tabs" aria-label={label} ref={strip}>
      {items.map((item) => (
        <Link key={item.month} className="month-tabs__month" to={to(item.month)} aria-current={item.month === value ? 'page' : undefined}>
          <span className="month-tabs__label">{item.label}</span>
          {item.note && <span className="month-tabs__note">{item.note}</span>}
        </Link>
      ))}
    </nav>
  );
}

export default MonthTabs;
