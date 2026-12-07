import { barWidth } from '../../utils/chartData.js';

// A small inline bar centred on zero: green to the right for gains, red to the left for losses.
// `values` is the whole column, so every bar in a table shares one scale.
function DivergingBar({ value, values }) {
  const width = barWidth(value, values);
  const up = Number(value) >= 0;
  return (
    <span className="dbar" aria-hidden="true">
      <span className={`dbar__fill ${up ? 'dbar__fill--up' : 'dbar__fill--down'}`} style={{ width: `${width}%` }} />
    </span>
  );
}

export default DivergingBar;
