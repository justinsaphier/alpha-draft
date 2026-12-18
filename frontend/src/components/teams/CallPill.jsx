// A call that can't change: Long, Short or no call, with the 2x badge.
function CallPill({ direction, levered }) {
  if (!direction) return <span className="muted">No call</span>;
  return (
    <span className="call-pill">
      <span className={`pill ${direction === 'LONG' ? 'pill--long' : 'pill--short'}`}>{direction === 'LONG' ? 'Long' : 'Short'}</span>
      {levered && <span className="call-pill__twice">2x</span>}
    </span>
  );
}

export default CallPill;
