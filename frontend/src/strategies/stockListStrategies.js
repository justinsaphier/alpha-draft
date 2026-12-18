import { SECTORS } from '../constants/sectors.js';

// Strategy pattern: every sort strategy has the same shape ({ label, compare })
// and every filter strategy has the same shape ({ label, matches }), so
// StockList can swap them at runtime without knowing how any of them work.
// To add a new sort or filter, add an entry here. A row is a stock with its stored stats
// (lastClose, month, threeMonth, ytd) and, in a league, its owner ({ teamId, name, color } or null).

const byTicker = (a, b) => a.ticker.localeCompare(b.ticker);

// Orders by a number, with stocks that have none always last and ties in ticker order.
function byNumber(field, direction) {
  return (a, b) => {
    const left = a[field] == null ? null : Number(a[field]);
    const right = b[field] == null ? null : Number(b[field]);
    if (left === null || right === null) {
      return (left === null) - (right === null) || byTicker(a, b);
    }
    return direction * (left - right) || byTicker(a, b);
  };
}

// Owned stocks grouped by team, then the available ones (or the other way round).
function byOwner(direction) {
  return (a, b) => {
    if (!a.owner || !b.owner) {
      return direction * (!a.owner - !b.owner) || byTicker(a, b);
    }
    return direction * a.owner.name.localeCompare(b.owner.name) || byTicker(a, b);
  };
}

export const SORT_STRATEGIES = {
  added: { label: 'Date added', compare: () => 0 },
  tickerAsc: { label: 'Ticker (A–Z)', compare: (a, b) => a.ticker.localeCompare(b.ticker) },
  tickerDesc: { label: 'Ticker (Z–A)', compare: (a, b) => b.ticker.localeCompare(a.ticker) },
  name: { label: 'Company name (A–Z)', compare: (a, b) => a.name.localeCompare(b.name) },
  sector: {
    label: 'Sector',
    compare: (a, b) => a.sector.localeCompare(b.sector) || byTicker(a, b),
  },
  nameDesc: { label: 'Company name (Z–A)', compare: (a, b) => b.name.localeCompare(a.name) },
  sectorDesc: { label: 'Sector (Z–A)', compare: (a, b) => b.sector.localeCompare(a.sector) || byTicker(a, b) },
  priceDesc: { label: 'Price (high to low)', compare: byNumber('lastClose', -1) },
  priceAsc: { label: 'Price (low to high)', compare: byNumber('lastClose', 1) },
  monthDesc: { label: 'Best month', compare: byNumber('month', -1) },
  monthAsc: { label: 'Worst month', compare: byNumber('month', 1) },
  threeMonthDesc: { label: 'Best 3 months', compare: byNumber('threeMonth', -1) },
  threeMonthAsc: { label: 'Worst 3 months', compare: byNumber('threeMonth', 1) },
  ytdDesc: { label: 'Best this year', compare: byNumber('ytd', -1) },
  ytdAsc: { label: 'Worst this year', compare: byNumber('ytd', 1) },
  ownerAsc: { label: 'Owner', compare: byOwner(1), leagueOnly: true },
  ownerDesc: { label: 'Available first', compare: byOwner(-1), leagueOnly: true },
};

// The table's column headings: the first press sorts by first, the next by second. Numbers start
// with the biggest, names with A.
export const COLUMN_SORTS = {
  ticker: { first: 'tickerAsc', second: 'tickerDesc' },
  name: { first: 'name', second: 'nameDesc' },
  sector: { first: 'sector', second: 'sectorDesc' },
  price: { first: 'priceDesc', second: 'priceAsc' },
  month: { first: 'monthDesc', second: 'monthAsc' },
  threeMonth: { first: 'threeMonthDesc', second: 'threeMonthAsc' },
  ytd: { first: 'ytdDesc', second: 'ytdAsc' },
  owner: { first: 'ownerAsc', second: 'ownerDesc' },
};
const STARTS_HIGH = ['price', 'month', 'threeMonth', 'ytd'];

export function nextSort(column, currentKey) {
  const { first, second } = COLUMN_SORTS[column];
  return currentKey === first ? second : first;
}

// 'ascending', 'descending' or 'none', for a column heading's aria-sort.
export function sortDirection(column, currentKey) {
  const { first, second } = COLUMN_SORTS[column];
  if (currentKey !== first && currentKey !== second) {
    return 'none';
  }
  return (currentKey === first) === STARTS_HIGH.includes(column) ? 'descending' : 'ascending';
}

function sectorFilter(sector) {
  return { label: sector, matches: (stock) => stock.sector === sector };
}

export const FILTER_STRATEGIES = {
  all: { label: 'All sectors', matches: () => true },
  ...Object.fromEntries(SECTORS.map((sector) => [sector, sectorFilter(sector)])),
};

// Who has the stock, in a league.
export const AVAILABILITY_STRATEGIES = {
  all: { label: 'All stocks', matches: () => true },
  available: { label: 'Available', matches: (stock) => !stock.owner },
  owned: { label: 'Owned', matches: (stock) => Boolean(stock.owner) },
};

export const DEFAULT_SORT = 'tickerAsc';
export const DEFAULT_FILTER = 'all';

// Applies one filter strategy and one sort strategy without changing the input list.
export function applyStrategies(stocks, filterStrategy, sortStrategy) {
  return stocks.filter(filterStrategy.matches).sort(sortStrategy.compare);
}

// Keeps stocks whose ticker or company name contains the search text (case-insensitive).
// A blank search keeps everything.
export function searchStocks(stocks, query) {
  const needle = query.trim().toLowerCase();
  if (!needle) {
    return stocks;
  }
  return stocks.filter(
    (stock) => stock.ticker.toLowerCase().includes(needle) || stock.name.toLowerCase().includes(needle),
  );
}
