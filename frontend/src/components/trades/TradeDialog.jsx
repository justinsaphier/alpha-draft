import ConfirmDialog from './ConfirmDialog.jsx';

const tickers = (trade, side) => trade.swaps.map((swap) => swap[side].ticker).join(', ');

// The question asked before accepting, rejecting, withdrawing or vetoing a trade.
function TradeDialog({ action, trade, reason, onReason, onConfirm, onClose }) {
  const actions = { onConfirm, onClose };
  if (action === 'accept') {
    return (
      <ConfirmDialog title={`Accept ${trade.from.name}'s offer?`} confirmLabel="Accept trade" {...actions}>
        <p>
          You give <strong>{tickers(trade, 'get')}</strong> and get <strong>{tickers(trade, 'give')}</strong>
          {trade.effectiveLabel && `, counting from ${trade.effectiveLabel}`}. The month being played now is not affected.
        </p>
        <p className="muted small">
          Calls already made for that month stay with the roster spot. Other offers with these stocks are cancelled.
        </p>
      </ConfirmDialog>
    );
  }
  if (action === 'reject') {
    return (
      <ConfirmDialog title={`Reject ${trade.from.name}'s offer?`} confirmLabel="Reject offer" tone="danger" {...actions}>
        <p>You keep {tickers(trade, 'get')}. They can still send you a different offer.</p>
      </ConfirmDialog>
    );
  }
  if (action === 'cancel') {
    return (
      <ConfirmDialog
        title={`Withdraw your offer to ${trade.to.name}?`}
        confirmLabel="Withdraw offer"
        cancelLabel="Keep it"
        tone="danger"
        {...actions}
      >
        <p>They will no longer be able to accept it.</p>
      </ConfirmDialog>
    );
  }
  return (
    <ConfirmDialog title="Veto this trade?" confirmLabel="Veto trade" tone="danger" {...actions}>
      <p>
        {trade.from.name} and {trade.to.name} keep the stocks they have. Both are told, with your reason.
      </p>
      <label className="confirm__field">
        Reason (optional)
        <textarea rows={2} maxLength={200} value={reason} onChange={(event) => onReason(event.target.value)} />
      </label>
    </ConfirmDialog>
  );
}

export default TradeDialog;
