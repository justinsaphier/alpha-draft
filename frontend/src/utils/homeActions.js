import { monthName, timeUntil } from '../components/leagues/schedule.js';
import { paths } from '../routes/paths.js';

// "January" for season month 0 of a league that starts in January 2027.
export function monthWord(summary, month) {
  const [year, first] = (summary.firstMonth ?? '').split('-').map(Number);
  if (!year || !first) return summary.monthLabels?.[month] ?? '';
  const date = new Date(year, first - 1 + month, 1);
  return monthName(`${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}`).split(' ')[0];
}

// What is waiting for you in this league, most pressing first: [{ id, text, detail, action, to, urgent }].
// overview is the league's row from GET /leagues/overview (null while it loads), and locksAt is when the
// open month's calls lock.
export function actionItems({ summary, overview, pendingTrades = 0, locksAt = null, now = Date.now() }) {
  const { id, status } = summary;
  const items = [];
  const playing = Boolean(summary.myTeam);

  if (status === 'DRAFTING' && playing) {
    items.push(
      overview?.myTurn
        ? {
            id: 'pick',
            text: 'It’s your pick!',
            detail: overview.onTheClockUntil ? `${timeUntil(overview.onTheClockUntil, now)} left on the clock` : 'You are on the clock',
            action: 'Make your pick',
            to: paths.draft(id),
            urgent: true,
          }
        : {
            id: 'draft',
            text: 'The draft is on',
            detail: overview?.onTheClock ? `${overview.onTheClock} is on the clock` : null,
            action: 'Go to the draft room',
            to: paths.draft(id),
          },
    );
  }

  if ((overview?.pendingRequests ?? 0) > 0) {
    const count = overview.pendingRequests;
    items.push({
      id: 'requests',
      text: count === 1 ? '1 join request' : `${count} join requests`,
      detail: 'They are waiting for your answer',
      action: count === 1 ? 'Answer it' : 'Answer them',
      to: `${paths.leagueSettings(id)}?section=players`,
      urgent: true,
    });
  }

  if (pendingTrades > 0) {
    items.push({
      id: 'trades',
      text: pendingTrades === 1 ? '1 trade offer' : `${pendingTrades} trade offers`,
      detail: 'Accept, turn down or counter',
      action: 'See the offer',
      to: paths.trades(id),
      urgent: true,
    });
  }

  if (playing && overview?.callsMonth != null) {
    const month = monthWord(summary, overview.callsMonth);
    const lock = locksAt ?? null;
    const left = lock && new Date(lock).getTime() > now ? `Locks in ${timeUntil(lock, now)}` : 'Locks any moment';
    const when = lock ? left : null;
    items.push(
      overview.callsSubmitted
        ? { id: 'calls', text: `Your ${month} calls are in`, detail: [when, 'you can still change them'].filter(Boolean).join(', '), action: 'Review', to: paths.calls(id), done: true }
        : { id: 'calls', text: `Set your ${month} calls`, detail: when, action: 'Set your calls', to: paths.calls(id), urgent: true },
    );
  }

  if (status === 'REGISTRATION' && (playing || summary.canManage)) {
    if (summary.draftAt) {
      const due = new Date(summary.draftAt).getTime() <= now;
      items.push({
        id: 'draft',
        text: due ? 'The draft is about to start' : `Draft starts in ${timeUntil(summary.draftAt, now)}`,
        detail: 'Line up your favourites before the clock starts',
        action: 'Open the draft room',
        to: paths.draft(id),
        urgent: due,
      });
    } else if (summary.canManage) {
      items.push({
        id: 'draft',
        text: 'Start the draft when everyone is in',
        detail: 'Or set a draft time',
        action: 'Run the league',
        to: `${paths.leagueSettings(id)}?section=season`,
      });
    }
  }

  if (status === 'PRESEASON' && summary.canManage) {
    items.push({
      id: 'season',
      text: 'The season is ready',
      detail: 'It starts by itself with the first month. You can also start it now.',
      action: 'Run the league',
      to: `${paths.leagueSettings(id)}?section=season`,
    });
  }
  return items.sort((a, b) => weight(a) - weight(b));
}

const weight = (item) => (item.urgent ? 0 : item.done ? 2 : 1);

// The first-run checklist: [{ id, label, done, to }], or null once it has nothing to teach: for someone
// who does not play here, and after the first month has been scored.
export function checklistSteps({ summary, overview, sawStandings }) {
  if (!summary.myTeam || summary.finalizedMonths > 0 || summary.status === 'COMPLETE') return null;
  const drafted = summary.status === 'PRESEASON' || summary.status === 'IN_SEASON';
  const steps = [
    { id: 'join', label: 'Join the league', done: true, to: null },
    { id: 'draft', label: 'Draft six stocks', done: drafted, to: paths.draft(summary.id) },
    {
      id: 'calls',
      label: 'Set your calls: long or short, and your 2x',
      done: Boolean(overview?.callsSubmitted) || (summary.status === 'IN_SEASON' && overview != null && overview.callsMonth == null),
      to: paths.calls(summary.id),
    },
    { id: 'standings', label: 'Check the standings', done: drafted && sawStandings, to: paths.standings(summary.id) },
  ];
  return steps.every((step) => step.done) ? null : steps;
}
