// How many places a team moved with the last scored month: "▲ 2", "▼ 1" or a dash. Nothing before there
// are two months to compare.
function RankMove({ rank, previousRank }) {
  if (previousRank == null) return null;
  const places = previousRank - rank;
  if (places === 0) {
    return (
      <span className="rank-move muted">
        <span aria-hidden="true">–</span>
        <span className="sr-only">same place as the month before</span>
      </span>
    );
  }
  const up = places > 0;
  return (
    <span className={`rank-move ${up ? 'pos' : 'neg'}`}>
      <span aria-hidden="true">{up ? '▲' : '▼'}</span>
      <span className="sr-only">{up ? 'up' : 'down'}&nbsp;</span>
      {Math.abs(places)}
    </span>
  );
}

export default RankMove;
