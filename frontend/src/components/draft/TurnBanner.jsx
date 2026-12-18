// Shown on your turn: the favourites from your queue that fit this round, one press away.
function TurnBanner({ round, favourites, onDraft, onBrowse }) {
  return (
    <section className="dr-turn" aria-label="Your pick">
      <div className="dr-turn__text">
        <p className="dr-turn__title">You’re on the clock</p>
        <p className="muted small">
          {favourites.length > 0
            ? `First in your queue for ${round.label}:`
            : `Nothing in your queue fits this round. Pick a ${round.label} stock before time runs out, or one is picked at random.`}
        </p>
      </div>
      <div className="dr-turn__actions">
        {favourites.map((ticker, i) => (
          <button key={ticker} type="button" className={`button${i === 0 ? ' button--primary' : ''}`} onClick={() => onDraft(ticker)}>
            Draft {ticker}
          </button>
        ))}
        <button type="button" className={`button${favourites.length === 0 ? ' button--primary' : ''}`} onClick={onBrowse}>
          See this round’s stocks
        </button>
      </div>
    </section>
  );
}

export default TurnBanner;
