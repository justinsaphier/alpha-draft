import { CalendarClock, Layers, LineChart, ShieldCheck } from 'lucide-react';
import AuthPanel from '../auth/AuthPanel.jsx';

const FEATURES = [
  { icon: Layers, title: 'Sector snake draft', text: 'Six rounds, one sector group per round, no duplicate tickers across the league.' },
  { icon: CalendarClock, title: 'Monthly long / short calls', text: 'Re-commit every month, and put 2x leverage on the one call you trust most.' },
  { icon: LineChart, title: 'Scored on real closes', text: 'Points come from split-adjusted S&P 500 closing prices, stored after every session.' },
];

// The signed-out home page: what Alpha Draft is, beside the sign-in card.
function Landing() {
  return (
    <main className="landing">
      <section className="landing__pitch">
        <p className="eyebrow">Fantasy league for stock pickers</p>
        <h1 className="landing__title">
          Draft the market.
          <br />
          <span className="landing__gradient">Make the call.</span>
        </h1>
        <p className="landing__lead">
          Draft a sector-balanced roster of S&amp;P 500 stocks, go long or short every month, and climb a
          season-long leaderboard against your friends.
        </p>
        <ul className="landing__features">
          {FEATURES.map(({ icon: Icon, title, text }) => (
            <li key={title}>
              <span className="landing__icon" aria-hidden="true">
                <Icon size={18} />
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
          <h2 className="auth-card__title">Welcome</h2>
          <p className="muted small auth-card__lead">Sign in to your league, or create an account to join one.</p>
          <AuthPanel />
          <p className="auth-card__foot muted small">
            <ShieldCheck size={14} aria-hidden="true" /> Passwords are hashed with BCrypt; sessions use signed tokens.
          </p>
        </div>
      </section>
    </main>
  );
}

export default Landing;
