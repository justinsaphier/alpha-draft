import { Link } from 'react-router';

// What is waiting for you, most pressing first. items come from actionItems().
function ActionStack({ items }) {
  if (items.length === 0) return null;
  const urgent = items.some((item) => item.urgent);
  return (
    <section className="home-actions" aria-labelledby="home-actions-title">
      <h2 id="home-actions-title" className={urgent ? '' : 'sr-only'}>
        {urgent ? 'Action needed' : 'Next up'}
      </h2>
      <ul className="home-actions__list">
        {items.map((item) => (
          <li key={item.id} className={`home-action${item.urgent ? ' is-urgent' : ''}${item.done ? ' is-done' : ''}`}>
            <div className="home-action__text">
              <strong>{item.text}</strong>
              {item.detail && <span className="muted small">{item.detail}</span>}
            </div>
            <Link className={`button${item.urgent ? ' button--primary' : ''}`} to={item.to}>
              {item.action}
            </Link>
          </li>
        ))}
      </ul>
    </section>
  );
}

export default ActionStack;
