import { useEffect, useRef } from 'react';
import { Link, useSearchParams } from 'react-router';
import { paths } from '../../routes/paths.js';
import { isInvitePath, peekReturnTo } from '../../routes/returnTo.js';
import AuthPanel from '../auth/AuthPanel.jsx';
import SessionNotice from '../auth/SessionNotice.jsx';
import '../../styles/account.css';

const FEATURES = [
  { title: 'Sector snake draft', text: 'Six rounds, one sector group per round, no duplicate tickers across the league.' },
  { title: 'Monthly long / short calls', text: 'Re-commit every month, and put 2x leverage on the one call you trust most.' },
  { title: 'Scored on real closes', text: 'Points come from S&P 500 closing prices, stored after every trading session.' },
];

// The signed-out home page: what Alpha Draft is, beside the sign-in card. "Join a league" and "Start a
// league" open the sign-up form with that choice made; ?signup=join|start does the same from a link. It
// sits inside the app shell's <main>, so it is a plain div.
function Landing() {
  const [params, setParams] = useSearchParams();
  const signup = ['join', 'start'].includes(params.get('signup')) ? params.get('signup') : null;
  const hasInvite = isInvitePath(peekReturnTo());
  const card = useRef(null);

  // On a phone the card is below the pitch, so bring it into view and start on its first field.
  useEffect(() => {
    if (!signup) return;
    card.current?.scrollIntoView?.({ block: 'nearest' });
    card.current?.querySelector('input[type="email"]')?.focus({ preventScroll: true });
  }, [signup]);

  const choose = (intent) => setParams({ signup: intent }, { replace: true });

  // Phones only, where the sign-in card is a long scroll away.
  const goToSignIn = () => {
    setParams({}, { replace: true });
    card.current?.scrollIntoView?.({ block: 'start' });
    card.current?.querySelector('input[type="email"]')?.focus({ preventScroll: true });
  };

  return (
    <div className="landing">
      <section className="landing__pitch">
        <p className="landing__kicker">S&amp;P 500 &middot; Season-long league</p>
        <h1 className="landing__title">The fantasy league for people who pick stocks.</h1>
        <p className="landing__lead">
          Draft a sector-balanced roster of S&amp;P 500 stocks, go long or short every month, and climb a
          season-long leaderboard against your friends.
        </p>
        <div className="landing__actions">
          <button type="button" className="button button--primary" onClick={() => choose('start')}>
            Start a league
          </button>
          <button type="button" className="button" onClick={() => choose('join')}>
            Join a league
          </button>
          <button type="button" className="button landing__signin" onClick={goToSignIn}>
            I have an account
          </button>
          <Link className="text-link" to={paths.howToPlay()}>
            How to play
          </Link>
        </div>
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
      <section className="landing__auth" ref={card}>
        <div className="auth-card">
          <h2 className="auth-card__title">{signup ? 'Create your account' : 'Welcome'}</h2>
          <p className="muted small auth-card__lead">
            {signup === 'start'
              ? 'You’ll be the league manager. Next, name your league and invite your friends.'
              : signup === 'join'
                ? 'Next, pick a league to join. If a friend sent you an invite link, open it instead.'
                : 'Sign in to your league, or create a free account to join or start one.'}
          </p>
          <SessionNotice />
          {/* Keyed, so the buttons above reopen the form with the new choice. An invite already
              decides where a new player goes, so then it asks nothing. */}
          <AuthPanel
            key={signup ?? 'signIn'}
            initialMode={signup ? 'signUp' : 'signIn'}
            initialIntent={hasInvite && signup !== 'start' ? null : (signup ?? 'join')}
          />
          <p className="auth-card__foot muted small">Free to play. No real money and no brokerage account.</p>
        </div>
      </section>
    </div>
  );
}

export default Landing;
