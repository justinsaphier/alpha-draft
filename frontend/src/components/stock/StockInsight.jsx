// The stock card: who the company is, how the stock has moved lately, a small chart and recent
// headlines. Shown in the draft room's stock drawer, on stock pages and in the stock pool.
//
// Placeholder until the stocks workstream builds it. Keep these props stable, the draft room and
// other pages already render it:
//   ticker    the stock, e.g. "AAPL" (required)
//   name      company name, if the caller already has it
//   sector    sector, if the caller already has it
//   leagueId  league context (ownership in that league), or null
//   token     the signed-in token, for API calls
//   compact   true in narrow places (the draft drawer): fewer sections, a smaller chart
function StockInsight({ ticker, name = null, sector = null, compact = false }) {
  return (
    <section className={`stock-insight${compact ? ' stock-insight--compact' : ''}`} aria-label={`${ticker} details`}>
      <p className="eyebrow">{sector ?? 'Stock'}</p>
      <h2 className="mono">{ticker}</h2>
      {name && <p>{name}</p>}
      <p className="muted small">Company profile, recent price action and a chart are on the way.</p>
    </section>
  );
}

export default StockInsight;
