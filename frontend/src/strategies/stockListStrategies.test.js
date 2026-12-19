import { describe, expect, it } from 'vitest';
import { SECTORS } from '../constants/sectors.js';
import {
  AVAILABILITY_STRATEGIES,
  COLUMN_SORTS,
  FILTER_STRATEGIES,
  SORT_STRATEGIES,
  applyStrategies,
  nextSort,
  searchStocks,
  sortDirection,
} from './stockListStrategies.js';

const [sectorA, sectorB] = SECTORS;

const stocks = [
  { id: 1, ticker: 'MSFT', name: 'Microsoft', sector: sectorB },
  { id: 2, ticker: 'AAPL', name: 'Zeta Apple Co', sector: sectorA },
  { id: 3, ticker: 'NVDA', name: 'Nvidia', sector: sectorA },
];

const tickers = (list) => list.map((s) => s.ticker);

describe('stock list strategies', () => {
  it('keeps the original order with the default sort', () => {
    const result = applyStrategies(stocks, FILTER_STRATEGIES.all, SORT_STRATEGIES.added);
    expect(tickers(result)).toEqual(['MSFT', 'AAPL', 'NVDA']);
  });

  it('sorts by ticker in both directions', () => {
    expect(tickers(applyStrategies(stocks, FILTER_STRATEGIES.all, SORT_STRATEGIES.tickerAsc))).toEqual([
      'AAPL',
      'MSFT',
      'NVDA',
    ]);
    expect(tickers(applyStrategies(stocks, FILTER_STRATEGIES.all, SORT_STRATEGIES.tickerDesc))).toEqual([
      'NVDA',
      'MSFT',
      'AAPL',
    ]);
  });

  it('sorts by company name', () => {
    const result = applyStrategies(stocks, FILTER_STRATEGIES.all, SORT_STRATEGIES.name);
    expect(tickers(result)).toEqual(['MSFT', 'NVDA', 'AAPL']);
  });

  it('filters to a single sector', () => {
    const result = applyStrategies(stocks, FILTER_STRATEGIES[sectorA], SORT_STRATEGIES.added);
    expect(tickers(result)).toEqual(['AAPL', 'NVDA']);
  });

  it('does not change the original list', () => {
    applyStrategies(stocks, FILTER_STRATEGIES.all, SORT_STRATEGIES.tickerAsc);
    expect(tickers(stocks)).toEqual(['MSFT', 'AAPL', 'NVDA']);
  });
});
describe('searchStocks', () => {
  it('matches ticker or company name, ignoring case', () => {
    expect(tickers(searchStocks(stocks, 'msf'))).toEqual(['MSFT']);
    expect(tickers(searchStocks(stocks, 'ZETA'))).toEqual(['AAPL']);
  });

  it('keeps everything for a blank search and ignores surrounding spaces', () => {
    expect(searchStocks(stocks, '   ')).toBe(stocks);
    expect(tickers(searchStocks(stocks, '  nvda '))).toEqual(['NVDA']);
  });

  it('returns nothing when no stock matches', () => {
    expect(searchStocks(stocks, 'zzz')).toEqual([]);
  });
});

describe('research sorts', () => {
  const rows = [
    { ticker: 'A', month: -2, owner: { name: 'Zebras' } },
    { ticker: 'B', month: null, owner: null },
    { ticker: 'C', month: 7.5, owner: { name: 'Apes' } },
    { ticker: 'D', month: 0, owner: null },
  ];
  const order = (key) => tickers(applyStrategies(rows, FILTER_STRATEGIES.all, SORT_STRATEGIES[key]));

  it('puts stocks without a number last in both directions', () => {
    expect(order('monthDesc')).toEqual(['C', 'D', 'A', 'B']);
    expect(order('monthAsc')).toEqual(['A', 'D', 'C', 'B']);
  });

  it('groups by owner, with the available stocks at one end', () => {
    expect(order('ownerAsc')).toEqual(['C', 'A', 'B', 'D']);
    expect(order('ownerDesc')).toEqual(['B', 'D', 'A', 'C']);
  });

  it('filters by availability', () => {
    expect(tickers(rows.filter(AVAILABILITY_STRATEGIES.available.matches))).toEqual(['B', 'D']);
    expect(tickers(rows.filter(AVAILABILITY_STRATEGIES.owned.matches))).toEqual(['A', 'C']);
  });

  it('a heading sorts one way, then the other, and says which', () => {
    expect(nextSort('month', 'tickerAsc')).toBe('monthDesc');
    expect(nextSort('month', 'monthDesc')).toBe('monthAsc');
    expect(nextSort('month', 'monthAsc')).toBe('monthDesc');
    expect(sortDirection('month', 'monthDesc')).toBe('descending');
    expect(sortDirection('name', 'name')).toBe('ascending');
    expect(sortDirection('name', 'monthDesc')).toBe('none');
    Object.values(COLUMN_SORTS).forEach(({ first, second }) => {
      expect(SORT_STRATEGIES[first]).toBeDefined();
      expect(SORT_STRATEGIES[second]).toBeDefined();
    });
  });
});
