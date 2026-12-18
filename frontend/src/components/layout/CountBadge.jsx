// A small number on a tab or menu item, such as trade offers waiting. Draws nothing at zero.
function CountBadge({ count, label }) {
  if (!count) return null;
  return (
    <span className="count-badge">
      <span className="sr-only">, </span>
      {count}
      <span className="sr-only"> {label}</span>
    </span>
  );
}

export default CountBadge;
