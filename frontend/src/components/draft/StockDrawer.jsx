import { useState } from 'react';
import Sheet from '../layout/Sheet.jsx';
import StockInsight from '../stock/StockInsight.jsx';

// A stock's card beside the draft (from the bottom on phones), with Queue and, on your turn, Draft.
// Sheet takes care of Escape, keeping the focus inside and giving it back.
//   pick      the pick that took the stock, or null while it is available
//   onDraft   drafts it (async, throws when refused), or null when it can't be drafted now
//   onQueue   adds or removes it, or null when it can't be queued
function StockDrawer({ ticker, stock, round, leagueId, token, pick, isQueued, onQueue, onDraft, onClose }) {
  const [asking, setAsking] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  // The turn can pass while the drawer asks "Draft it?".
  const confirming = asking && onDraft != null;

  async function draft() {
    setBusy(true);
    setError(null);
    try {
      await onDraft(ticker);
    } catch (err) {
      setError(err.message);
      setBusy(false);
      setAsking(false);
    }
  }

  return (
    <Sheet title={round ? `${ticker}, round ${round.round}` : ticker} onClose={onClose}>
      <div className="dr-drawer">
        <StockInsight ticker={ticker} name={stock?.name} sector={stock?.sector} leagueId={leagueId} token={token} compact />
        <div className="dr-drawer__foot">
          {error && (
            <p className="notice notice--error" role="alert">
              {error}
            </p>
          )}
          {pick && (
            <p className="muted">
              Drafted by <strong>{pick.teamName}</strong> at #{pick.overall}.
            </p>
          )}
          {!pick && confirming && (
            <>
              <p className="strong">
                Draft {ticker} for {round.label}?
              </p>
              <div className="dr-drawer__actions">
                <button type="button" className="button" disabled={busy} onClick={() => setAsking(false)}>
                  Not yet
                </button>
                <button type="button" className="button button--primary" autoFocus disabled={busy} onClick={draft}>
                  {busy ? 'Drafting…' : `Yes, draft ${ticker}`}
                </button>
              </div>
            </>
          )}
          {!pick && !confirming && (
            <div className="dr-drawer__actions">
              {onQueue && (
                <button type="button" className="button" onClick={() => onQueue(ticker)}>
                  {isQueued ? 'Remove from queue' : 'Queue +'}
                </button>
              )}
              {onDraft && (
                <button type="button" className="button button--primary" onClick={() => setAsking(true)}>
                  Draft {ticker}
                </button>
              )}
              {!onQueue && !onDraft && <p className="muted small">Still available.</p>}
            </div>
          )}
        </div>
      </div>
    </Sheet>
  );
}

export default StockDrawer;
