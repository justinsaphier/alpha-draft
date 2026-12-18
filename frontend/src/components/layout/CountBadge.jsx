// A small number on a tab or menu item, such as trade offers waiting. Draws nothing at zero. A
// screen reader hears it after the item's own name: "Trades, 2 offers to answer".
function CountBadge({ count, label }) {
  if (!count) return null;
  return (
    <>
      <span className="sr-only">{`, ${count} ${label}`}</span>
      <span className="count-badge" aria-hidden="true">
        {count}
      </span>
    </>
  );
}

export default CountBadge;
