import { useMemo, useState } from 'react';
import { useSearchParams } from 'react-router';
import {
  AVAILABILITY_STRATEGIES,
  DEFAULT_FILTER,
  DEFAULT_SORT,
  FILTER_STRATEGIES,
  SORT_STRATEGIES,
  applyStrategies,
  nextSort,
  searchStocks,
  sortDirection,
} from '../strategies/stockListStrategies.js';
import StockListControls from './StockListControls.jsx';
import StockRow from './stock/StockRow.jsx';
import EmptyState from './ui/EmptyState.jsx';
import '../styles/stocks.css';

// Only the rows on screen ask for live prices, and the live feed follows about 50 stocks at once, so
// a page is kept to half of that.
const PAGE_SIZE = 25;

const has = (strategies, key) => key != null && Object.hasOwn(strategies, key);

// The stock pool as a research table. rows are stocks with their stored stats and, in a league, their
// owner: { id, ticker, name, sector, lastClose, month, threeMonth, ytd, owner }. Search, filters, sort
// and page live in the address, so a view can be shared and survives Back. Sorting uses the stored
// closes, so rows hold still while the live prices tick.
//   showOwners         the league has rosters: owners, the availability filter and its sorts
//   canAdd             available stocks get an Add link to the add/drop page
//   onUpdate/onDelete  the admin's edit tools, only passed while "Manage pool" is open
function StockList({ rows, leagueId = null, token, showOwners = false, canAdd = false, onUpdate, onDelete }) {
  const [params, setParams] = useSearchParams();
  const [openId, setOpenId] = useState(null);

  const query = params.get('q') ?? '';
  const filterKey = has(FILTER_STRATEGIES, params.get('sector')) ? params.get('sector') : DEFAULT_FILTER;
  const availability = showOwners && has(AVAILABILITY_STRATEGIES, params.get('show')) ? params.get('show') : 'all';
  const wanted = params.get('sort');
  const sortKey = has(SORT_STRATEGIES, wanted) && (showOwners || !SORT_STRATEGIES[wanted].leagueOnly) ? wanted : DEFAULT_SORT;

  const matching = useMemo(
    () =>
      applyStrategies(
        searchStocks(rows, query).filter(AVAILABILITY_STRATEGIES[availability].matches),
        FILTER_STRATEGIES[filterKey],
        SORT_STRATEGIES[sortKey],
      ),
    [rows, query, availability, filterKey, sortKey],
  );

  const pages = Math.max(1, Math.ceil(matching.length / PAGE_SIZE));
  const page = Math.min(pages, Math.max(1, Number.parseInt(params.get('page'), 10) || 1));
  const first = (page - 1) * PAGE_SIZE;

  // Writes one choice to the address, leaving defaults out. Anything but turning the page goes back
  // to page 1. It replaces the entry, so Back leaves the pool instead of undoing each letter typed.
  function choose(name, value, fallback) {
    setParams(
      (current) => {
        const next = new URLSearchParams(current);
        if (name !== 'page') next.delete('page');
        if (value === fallback) next.delete(name);
        else next.set(name, value);
        return next;
      },
      { replace: true, preventScrollReset: true },
    );
  }

  if (rows.length === 0) {
    return <EmptyState title="No stocks in the pool yet">An admin can add them under “Manage pool”.</EmptyState>;
  }

  const heading = (column, label, className) => (
    <SortHeading
      label={label}
      className={className}
      direction={sortDirection(column, sortKey)}
      onSort={() => choose('sort', nextSort(column, sortKey), DEFAULT_SORT)}
    />
  );

  return (
    <section className="stock-list-section" aria-label="Stock pool">
      <StockListControls
        query={query}
        sortKey={sortKey}
        filterKey={filterKey}
        availability={showOwners ? availability : null}
        onQueryChange={(value) => choose('q', value, '')}
        onSortChange={(value) => choose('sort', value, DEFAULT_SORT)}
        onFilterChange={(value) => choose('sector', value, DEFAULT_FILTER)}
        onAvailabilityChange={(value) => choose('show', value, 'all')}
      />

      <p className="result-count" aria-live="polite">
        Showing {matching.length} of {rows.length} stocks
      </p>

      {matching.length === 0 ? (
        <EmptyState
          title="No stocks match your search"
          action={
            <button type="button" className="button" onClick={() => setParams({}, { replace: true })}>
              Clear the filters
            </button>
          }
        >
          Try a ticker such as AAPL, or part of a company’s name.
        </EmptyState>
      ) : (
        <div className="stock-table-wrap">
          <table className={`stock-table${showOwners ? ' stock-table--league' : ''}`}>
            <thead>
              <tr>
                {heading('ticker', 'Ticker')}
                {heading('name', 'Company')}
                {heading('sector', 'Sector')}
                {heading('price', 'Price', 'num')}
                {heading('month', '1M', 'num')}
                {heading('threeMonth', '3M', 'num')}
                {heading('ytd', 'YTD', 'num')}
                {showOwners && heading('owner', 'Owner')}
                <th scope="col">
                  <span className="sr-only">Actions</span>
                </th>
              </tr>
            </thead>
            <tbody>
              {matching.slice(first, first + PAGE_SIZE).map((stock) => (
                <StockRow
                  key={stock.id}
                  stock={stock}
                  columns={showOwners ? 9 : 8}
                  leagueId={leagueId}
                  token={token}
                  showOwner={showOwners}
                  canAdd={canAdd}
                  isOpen={openId === stock.id}
                  onToggle={() => setOpenId(openId === stock.id ? null : stock.id)}
                  onUpdate={onUpdate}
                  onDelete={onDelete}
                />
              ))}
            </tbody>
          </table>
        </div>
      )}

      {pages > 1 && (
        <nav className="pager" aria-label="Pages of stocks">
          <button type="button" className="button" disabled={page === 1} onClick={() => choose('page', String(page - 1), '1')}>
            Previous
          </button>
          <span className="pager__where">
            {first + 1}–{Math.min(first + PAGE_SIZE, matching.length)} of {matching.length}
          </span>
          <button type="button" className="button" disabled={page === pages} onClick={() => choose('page', String(page + 1), '1')}>
            Next
          </button>
        </nav>
      )}
    </section>
  );
}

function SortHeading({ label, className, direction, onSort }) {
  return (
    <th scope="col" className={className} aria-sort={direction === 'none' ? undefined : direction}>
      <button type="button" className="sort-heading" onClick={onSort}>
        {label}
        <span className="sort-heading__arrow" aria-hidden="true">
          {{ ascending: '▲', descending: '▼' }[direction] ?? ''}
        </span>
      </button>
    </th>
  );
}

export default StockList;
