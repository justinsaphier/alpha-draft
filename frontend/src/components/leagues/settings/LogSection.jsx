import { formatDateTime } from '../../../utils/format.js';

// The last fifty things that happened in the league, newest first.
function LogSection({ view }) {
  return (
    <section className="panel" aria-labelledby="log-title">
      <h2 id="log-title">League log</h2>
      {view.audit.length === 0 ? (
        <p className="muted">Nothing has happened yet.</p>
      ) : (
        <ol className="lg-log">
          {view.audit.map((entry, index) => (
            <li key={`${entry.at}-${index}`}>
              <time className="muted small" dateTime={entry.at}>
                {formatDateTime(entry.at)}
              </time>
              <span className="lg-break">{entry.detail}</span>
            </li>
          ))}
        </ol>
      )}
    </section>
  );
}

export default LogSection;
