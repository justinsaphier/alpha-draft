import AuthPanel from '../auth/AuthPanel.jsx';
import SessionNotice from '../auth/SessionNotice.jsx';

const FEATURES = [
  { title: 'Sector snake draft', text: 'Six rounds, one sector group per round, no duplicate tickers across the league.' },
  { title: 'Monthly long / short calls', text: 'Re-commit every month, and put 2x leverage on the one call you trust most.' },
  { title: 'Scored on real closes', text: 'Points come from S&P 500 closing prices, stored after every trading session.' },
];

// The signed-out home page: what Alpha Draft is, beside the sign-in card. It sits inside the app
// shell's <main>, so it is a plain div.
function Landing() {
  return (
    <div className="landing">
      <section className="landing__pitch">
        <p className="landing__kicker">S&amp;P 500 &middot; Season-long league</p>
        <h1 className="landing__title">The fantasy league for people who pick stocks.</h1>
        <p className="landing__lead">
          Draft a sector-balanced roster of S&amp;P 500 stocks, go long or short every month, and climb a
          season-long leaderboard against your friends.
        </p>
        <ul className="landing__features">
          {FEATURES.map(({ title, text }, index) => (
            <li key={title}>
              <span className="landing__index" aria-hidden="true">
                {String(index + 1).padStart(2, '0')}
              </span>
              <div>
                <p className="strong">{title}</p>
                <p className="muted small">{text}</p>
              </div>
            </li>
          ))}
        </ul>
      </section>
      <section className="landing__auth">
        <div className="auth-card">
          <h2 className="auth-card__title">Account access</h2>
          <p className="muted small auth-card__lead">Sign in to your league, or open an account to join one.</p>
          <SessionNotice />
          <AuthPanel />
          <p className="auth-card__foot muted small">Passwords are hashed with BCrypt. Sessions use signed tokens.</p>
        </div>
      </section>
    </div>
  );
}

export default Landing;
