import { AVAILABILITY_STRATEGIES, FILTER_STRATEGIES, SORT_STRATEGIES } from '../strategies/stockListStrategies.js';

// One labelled dropdown built from a strategy map ({ key: { label } }).
function StrategySelect({ id, label, strategies, value, onChange }) {
  return (
    <div className="field">
      <label htmlFor={id}>{label}</label>
      <select id={id} value={value} onChange={(e) => onChange(e.target.value)}>
        {Object.entries(strategies).map(([key, strategy]) => (
          <option key={key} value={key}>
            {strategy.label}
          </option>
        ))}
      </select>
    </div>
  );
}

const OUTSIDE_LEAGUE_SORTS = Object.fromEntries(Object.entries(SORT_STRATEGIES).filter(([, sort]) => !sort.leagueOnly));

// Search box, filters and the sort dropdown above the stock list. StockList owns the chosen values;
// this component only renders them and reports changes. availability is null where nobody owns
// stocks; its filter and the owner sorts are then left out.
function StockListControls({
  query,
  sortKey,
  filterKey,
  availability = null,
  onQueryChange,
  onSortChange,
  onFilterChange,
  onAvailabilityChange,
}) {
  return (
    <div className={`stock-list-controls${availability ? ' stock-list-controls--league' : ''}`}>
      <div className="field field--search">
        <label htmlFor="stock-search">Search</label>
        <input
          id="stock-search"
          type="search"
          placeholder="Ticker or company"
          autoComplete="off"
          value={query}
          onChange={(e) => onQueryChange(e.target.value)}
        />
      </div>
      {availability && (
        <StrategySelect
          id="stock-availability"
          label="Show"
          strategies={AVAILABILITY_STRATEGIES}
          value={availability}
          onChange={onAvailabilityChange}
        />
      )}
      <StrategySelect
        id="stock-filter"
        label="Sector"
        strategies={FILTER_STRATEGIES}
        value={filterKey}
        onChange={onFilterChange}
      />
      <StrategySelect
        id="stock-sort"
        label="Sort by"
        strategies={availability ? SORT_STRATEGIES : OUTSIDE_LEAGUE_SORTS}
        value={sortKey}
        onChange={onSortChange}
      />
    </div>
  );
}

export default StockListControls;
