import { formatReturn, toneOf } from '../../utils/stockMath.js';

const PERIODS = [
  ['week', '1W', 'One week'],
  ['month', '1M', 'One month'],
  ['threeMonth', '3M', 'Three months'],
];

// 1W / 1M / 3M returns side by side. A dash means the stored prices do not go back that far.
function ReturnChips({ action }) {
  return (
    <dl className="return-chips">
      {PERIODS.map(([field, label, name]) => (
        <div key={field} className="return-chips__item">
          <dt>
            <abbr title={name}>{label}</abbr>
          </dt>
          <dd className={`mono ${toneOf(action?.[field])}`}>{formatReturn(action?.[field])}</dd>
        </div>
      ))}
    </dl>
  );
}

export default ReturnChips;
