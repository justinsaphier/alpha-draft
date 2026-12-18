import { useState } from 'react';
import { Link } from 'react-router';
import { LivePrice } from '../../live/index.js';
import { paths } from '../../routes/paths.js';
import { formatPrice } from '../../utils/format.js';
import { formatReturn, toneOf } from '../../utils/stockMath.js';
import StockForm from '../StockForm.jsx';
import OwnerChip from './OwnerChip.jsx';
import StockInsight from './StockInsight.jsx';

// One stock in the pool's table, with its preview (the stock card) or the admin's edit form opened
// underneath. Only a rendered row asks for a live price, so the page decides how many are followed.
function StockRow({ stock, columns, leagueId, token, showOwner, canAdd, isOpen, onToggle, onUpdate, onDelete }) {
  const [isEditing, setIsEditing] = useState(false);
  const { ticker } = stock;
  const previewId = `stock-preview-${stock.id}`;

  async function save(changes) {
    await onUpdate(stock.id, changes);
    setIsEditing(false);
  }

  return (
    <>
      <tr className={isOpen ? 'is-open' : undefined}>
        <th scope="row" className="stock-table__ticker mono">
          <Link className="ticker-link" to={leagueId == null ? paths.anyStock(ticker) : paths.stock(leagueId, ticker)}>
            {ticker}
          </Link>
        </th>
        <td className="stock-table__name">{stock.name}</td>
        <td className="stock-table__sector">{stock.sector}</td>
        <td className="num stock-table__price">
          <LivePrice ticker={ticker} showPercent placeholder={formatPrice(stock.lastClose) || '—'} />
        </td>
        <Return value={stock.month} label="1M" />
        <Return value={stock.threeMonth} label="3M" extra />
        <Return value={stock.ytd} label="YTD" extra />
        {showOwner && (
          <td className="stock-table__owner">
            <OwnerChip leagueId={leagueId} owner={stock.owner} />
          </td>
        )}
        <td className="stock-table__actions">
          {canAdd && !stock.owner && (
            <Link className="button button--small" to={paths.moves(leagueId, ticker)} aria-label={`Add ${ticker}`}>
              Add
            </Link>
          )}
          {onUpdate && (
            <button
              type="button"
              className="button button--small button--quiet"
              aria-label={`Edit ${ticker}`}
              onClick={() => setIsEditing(true)}
            >
              Edit
            </button>
          )}
          {onDelete && <DeleteButton ticker={ticker} onDelete={() => onDelete(stock.id)} />}
          <button
            type="button"
            className="preview-toggle"
            aria-expanded={isOpen}
            aria-controls={isOpen ? previewId : undefined}
            aria-label={`Preview ${ticker}`}
            onClick={onToggle}
          >
            <svg width="16" height="16" viewBox="0 0 16 16" aria-hidden="true">
              <path d="M4 6l4 4 4-4" />
            </svg>
          </button>
        </td>
      </tr>
      {isEditing && onUpdate && (
        <tr className="stock-table__extra">
          <td colSpan={columns}>
            <StockForm initialStock={stock} submitLabel="Save" onSubmit={save} onCancel={() => setIsEditing(false)} />
          </td>
        </tr>
      )}
      {isOpen && (
        <tr className="stock-table__extra">
          <td colSpan={columns} id={previewId}>
            <StockInsight ticker={ticker} name={stock.name} sector={stock.sector} leagueId={leagueId} token={token} compact />
          </td>
        </tr>
      )}
    </>
  );
}

// extra columns are left out on phones, where the preview shows them instead.
function Return({ value, label, extra = false }) {
  return (
    <td className={`num stock-table__return ${toneOf(value)}${extra ? ' stock-table__extra-return' : ''}`} data-label={label}>
      {formatReturn(value)}
    </td>
  );
}

// Deleting a stock cannot be undone, so the first press asks and the second does it.
function DeleteButton({ ticker, onDelete }) {
  const [sure, setSure] = useState(false);
  return (
    <button
      type="button"
      className="button button--small button--danger"
      aria-label={sure ? `Confirm deleting ${ticker}` : `Delete ${ticker}`}
      onClick={() => (sure ? onDelete() : setSure(true))}
      onBlur={() => setSure(false)}
    >
      {sure ? 'Confirm?' : 'Delete'}
    </button>
  );
}

export default StockRow;
