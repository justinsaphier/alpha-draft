import { paths } from '../routes/paths.js';

// The whole story as plain text, for a group chat.
export function recapText(recap, leagueName, origin, leagueId) {
  return [
    `${leagueName}: ${recap.label} recap`,
    '',
    ...recap.headlines.map((headline) => `• ${headline.line.text}`),
    '',
    `${origin}${paths.recap(leagueId, recap.month + 1)}`,
  ].join('\n');
}

// The month's table with the market in its place among the teams: [{ row }] and one { market }.
export function finishWithMarket(recap) {
  const items = recap.table.map((row) => ({ row }));
  if (recap.market) items.splice(recap.market.beatenBy, 0, { market: recap.market });
  return items;
}

// The rankings with the market's grey row in its place.
export function rankingsWithMarket(rankings) {
  const items = rankings.rows.map((row) => ({ row }));
  if (rankings.market) items.splice(rankings.market.after, 0, { market: rankings.market });
  return items;
}

// "2027-01" -> "Jan 2027", as the backend labels months.
export function monthLabel(yearMonth) {
  const match = /^(\d{4})-(\d{2})$/.exec(yearMonth ?? '');
  if (!match) return 'the first month';
  return new Intl.DateTimeFormat('en-US', { month: 'short', year: 'numeric', timeZone: 'UTC' }).format(
    new Date(Date.UTC(Number(match[1]), Number(match[2]) - 1, 1)),
  );
}

export const allPlayText = ({ wins, losses, ties }) => `${wins}-${losses}${ties ? `-${ties}` : ''}`;
