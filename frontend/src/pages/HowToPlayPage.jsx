import { Link } from 'react-router';
import { useAuth } from '../auth/useAuth.js';
import { paths } from '../routes/paths.js';
import '../styles/account.css';

const SECTIONS = [
  ['draft', 'The draft'],
  ['spots', 'Roster spots'],
  ['calls', 'Monthly calls'],
  ['double', 'The 2x pick'],
  ['scoring', 'Scoring'],
  ['moves', 'Trades and pickups'],
];

const SPOTS = [
  'Technology',
  'Financials / Real Estate',
  'Healthcare / Consumer Staples',
  'Energy / Materials',
  'Industrials / Consumer Discretionary',
  'Utilities / Communication Services',
];

// One team's month, worked through. Each return times 1, -1 for a short, and 2 for the 2x pick.
const EXAMPLE = [
  { stock: 'AAPL', call: 'Long', move: '+4.0%', points: '+4.0' },
  { stock: 'XOM', call: 'Short, 2x', move: '−6.0%', points: '+12.0' },
  { stock: 'JPM', call: 'Long', move: '−1.5%', points: '−1.5' },
  { stock: 'COST', call: 'Long', move: '+2.0%', points: '+2.0' },
  { stock: 'TSLA', call: 'Short', move: '+3.0%', points: '−3.0' },
  { stock: 'NFLX', call: 'Long', move: '+1.5%', points: '+1.5' },
];

const FAQ = [
  ['What if I forget to set my calls?', 'Your calls from last month are used again. In the first month, every stock counts as long. Unless you turn it off, we email you the day before the calls lock.'],
  ['What if I miss my draft pick?', 'When your timer runs out, the app picks a stock that fits the spot and the draft moves on.'],
  ['What if we do not have enough players?', 'Computer teams fill the empty seats, so a league can start with fewer friends than places. Their calls are random. If one finishes first, no trophy is awarded.'],
  ['Can two teams own the same stock?', 'Not in the same league. Once a stock is drafted, it is off the board for everyone else there.'],
  ['Which prices count?', 'Official daily closes. A month is scored from the last close before it starts to the last close in it. The live prices you see during the day are only a preview.'],
  ['How are ties broken?', 'Teams level on points are ordered by their best single month.'],
  ['Who runs a league?', 'Its league manager. They accept players, set the draft time and the length of the season, and start things off.'],
  ['Is real money involved?', 'No. Points are the only thing at stake, and nothing here is investment advice.'],
];

// /how-to-play: the rules in six short sections, a worked example and the usual questions. Open to
// everyone, signed in or not.
function HowToPlayPage() {
  const { isSignedIn } = useAuth();
  const startPath = isSignedIn ? paths.newLeague() : `${paths.home()}?signup=start`;
  const joinPath = isSignedIn ? paths.leagues() : `${paths.home()}?signup=join`;

  return (
    <article className="guide">
      <header>
        <h1>How to play</h1>
        <p className="guide__lead">
          Draft six stocks. Every month, call each one long or short, and put 2x on your best idea. The team with the
          most points at the end of the season wins.
        </p>
      </header>

      <nav className="guide__toc" aria-label="On this page">
        <ol>
          {[...SECTIONS, ['faq', 'Questions']].map(([id, title]) => (
            <li key={id}>
              <a href={`#${id}`}>{title}</a>
            </li>
          ))}
        </ol>
      </nav>

      <Section index={0}>
        <p>
          A league has 6 to 10 teams, and computer teams fill any empty seats. On draft day, teams take turns over{' '}
          <strong>six rounds</strong>. The order is random and turns around each round (a snake draft), so whoever picks last in round one picks first in round two.
        </p>
        <ul>
          <li>You have a set time for each pick. If it runs out, a pick is made for you.</li>
          <li>Each stock can be owned by only one team in the league.</li>
        </ul>
      </Section>

      <Section index={1}>
        <p>
          Every roster holds six S&amp;P 500 stocks, one from each group, so nobody can load up on six tech names. Each
          round of the draft fills one spot.
        </p>
        <ol className="guide__spots">
          {SPOTS.map((spot) => (
            <li key={spot}>{spot}</li>
          ))}
        </ol>
      </Section>

      <Section index={2}>
        <p>Before each month starts, make a call on every stock you own:</p>
        <ul>
          <li>
            <strong>Long</strong> if you think it will rise. You score when it goes up.
          </li>
          <li>
            <strong>Short</strong> if you think it will fall. You score when it goes down.
          </li>
        </ul>
        <p>Change your mind as often as you like until the month starts. Then calls lock and everyone’s are revealed.</p>
      </Section>

      <Section index={3}>
        <p>
          Each month, choose <strong>one</strong> stock to count double. A 5% win becomes 10 points, and a 5% loss costs
          you 10, so save it for the call you trust most.
        </p>
      </Section>

      <Section index={4}>
        <p>
          One percent is one point. A stock that moves the way you called it adds points, and one that moves the other way takes them
          off. Here is one team’s month:
        </p>
        <table className="guide__example">
          <caption className="sr-only">A worked example of one month’s points</caption>
          <thead>
            <tr>
              <th scope="col">Stock</th>
              <th scope="col">Call</th>
              <th scope="col" className="num">
                Month
              </th>
              <th scope="col" className="num">
                Points
              </th>
            </tr>
          </thead>
          <tbody>
            {EXAMPLE.map(({ stock, call, move, points }) => (
              <tr key={stock}>
                <th scope="row" className="mono">
                  {stock}
                </th>
                <td>{call}</td>
                <td className="num">{move}</td>
                <td className={`num ${points.startsWith('+') ? 'pos' : 'neg'}`}>{points}</td>
              </tr>
            ))}
          </tbody>
          <tfoot>
            <tr>
              <th scope="row" colSpan={3}>
                Month total
              </th>
              <td className="num strong">+15.0</td>
            </tr>
          </tfoot>
        </table>
        <p>
          XOM fell 6%, the short call was right, and it was the 2x pick: 6 × 2 = 12 points. Your season score is the sum
          of your months, and the winner takes a trophy for their profile.
        </p>
      </Section>

      <Section index={5}>
        <p>
          You are not stuck with your draft. Where your league allows it, offer another team a trade, or drop a stock
          and pick up one nobody owns.
        </p>
        <ul>
          <li>Swaps stay within a roster spot, so every team keeps one stock from each group.</li>
          <li>Moves count from a month that has not started yet. A month in progress never changes.</li>
        </ul>
      </Section>

      <section className="panel faq" id="faq" aria-labelledby="faq-title">
        <h2 id="faq-title">Questions</h2>
        <div>
          {FAQ.map(([question, answer]) => (
            <details key={question}>
              <summary>{question}</summary>
              <p>{answer}</p>
            </details>
          ))}
        </div>
      </section>

      <div className="actions">
        <Link className="button button--primary" to={startPath}>
          Start a league
        </Link>
        <Link className="button" to={joinPath}>
          Join a league
        </Link>
      </div>
    </article>
  );
}

function Section({ index, children }) {
  const [id, title] = SECTIONS[index];
  return (
    <section className="panel" id={id} aria-labelledby={`${id}-title`}>
      <h2 id={`${id}-title`}>
        <span className="guide__step" aria-hidden="true">
          {index + 1}
        </span>
        {title}
      </h2>
      {children}
    </section>
  );
}

export default HowToPlayPage;
