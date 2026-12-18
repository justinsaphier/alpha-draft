import { paths } from '../../routes/paths.js';
import { timeUntil } from './schedule.js';

export function ordinal(n) {
  const tens = n % 100;
  if (tens >= 11 && tens <= 13) return `${n}th`;
  return `${n}${{ 1: 'st', 2: 'nd', 3: 'rd' }[n % 10] ?? 'th'}`;
}

export function rankText(overview) {
  return overview?.rank == null ? null : `Ranked ${ordinal(overview.rank)} of ${overview.teamCount}`;
}

const MONTHS = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'];

// "Jan 2027" -> "January", as people say it.
function monthWord(label) {
  return MONTHS.find((month) => month.startsWith((label ?? '').slice(0, 3))) ?? label;
}

// "2026-12-31" -> "Dec 31". Built from the parts so the time zone cannot shift the day.
function shortDay(isoDay) {
  const [year, month, day] = isoDay.split('-').map(Number);
  return new Date(year, month - 1, day).toLocaleDateString('en-US', { month: 'short', day: 'numeric' });
}

// The one thing to say about a league you play in, and where it leads:
//   { text, detail?, action, to, urgent }
// urgent is for things waiting on you. overview is the league's row from GET /leagues/overview, or
// null while it loads; the card alone still gives a sensible answer.
export function nextStep(league, overview, now = Date.now()) {
  const { id } = league;
  const openLeague = { action: 'Open the league', to: paths.leagueHome(id), urgent: false };
  switch (league.status) {
    case 'REGISTRATION': {
      const waiting = overview?.pendingRequests ?? 0;
      if (waiting > 0) {
        return {
          text: waiting === 1 ? 'A player wants to join' : `${waiting} players want to join`,
          action: waiting === 1 ? 'Answer the request' : 'Answer the requests',
          to: `${paths.leagueSettings(id)}?section=players`,
          urgent: true,
        };
      }
      const open = league.leagueSize - league.acceptedCount;
      const detail = open > 0 ? `${open} ${open === 1 ? 'seat' : 'seats'} open` : 'Every seat is taken';
      if (league.draftAt) {
        const due = new Date(league.draftAt).getTime() <= now;
        return {
          text: due ? 'The draft is about to start' : `Draft starts in ${timeUntil(league.draftAt, now)}`,
          detail,
          action: 'Open the draft room',
          to: paths.draft(id),
          urgent: due,
        };
      }
      return league.isCommissioner
        ? {
            text: 'Start the draft when everyone is in',
            detail,
            action: 'Run the league',
            to: `${paths.leagueSettings(id)}?section=season`,
            urgent: false,
          }
        : { text: 'Waiting for the commissioner to start the draft', detail, ...openLeague };
    }
    case 'DRAFTING':
      if (overview?.myTurn) {
        return { text: 'It’s your pick!', action: 'Make your pick', to: paths.draft(id), urgent: true };
      }
      return {
        text: 'The draft is on',
        detail: overview?.onTheClock ? `${overview.onTheClock} is on the clock` : undefined,
        action: 'Go to the draft room',
        to: paths.draft(id),
        urgent: false,
      };
    case 'PRESEASON':
    case 'IN_SEASON': {
      const rank = rankText(overview);
      if (overview?.callsMonth != null && !overview.callsSubmitted) {
        const due = overview.callsDueBy ? `Due by ${shortDay(overview.callsDueBy)}` : null;
        return {
          text: `Set your ${monthWord(overview.callsLabel)} calls`,
          detail: [due, rank].filter(Boolean).join(' · ') || undefined,
          action: 'Set your calls',
          to: paths.calls(id),
          urgent: true,
        };
      }
      if (rank) {
        return { text: rank, action: 'See the standings', to: paths.standings(id), urgent: false };
      }
      if (league.status === 'PRESEASON') {
        return {
          text: overview?.callsSubmitted ? `Your ${monthWord(overview.callsLabel)} calls are in` : 'The draft is done',
          detail: 'Next, the season starts',
          ...openLeague,
        };
      }
      return { text: 'The season is under way', ...openLeague };
    }
    case 'COMPLETE':
      return {
        text: league.champion ? `Champion: ${league.champion}` : 'The season is over',
        detail: overview?.rank == null ? undefined : `You finished ${ordinal(overview.rank)} of ${overview.teamCount}`,
        action: 'See the final table',
        to: paths.standings(id),
        urgent: false,
      };
    default:
      return { text: '', ...openLeague };
  }
}

// Leagues waiting on you first, then the ones being played, then requests, then finished seasons.
export function sortMyLeagues(leagues, overviewById, now = Date.now()) {
  const weight = (league) => {
    if (league.myStatus === 'PENDING') return 2;
    if (league.status === 'COMPLETE') return 3;
    return nextStep(league, overviewById.get(league.id), now).urgent ? 0 : 1;
  };
  return [...leagues].sort((a, b) => weight(a) - weight(b) || a.id - b.id);
}
