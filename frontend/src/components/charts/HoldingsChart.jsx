import { Bar, BarChart, CartesianGrid, Cell, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { pointsByHolding } from '../../utils/chartData.js';
import ChartTooltip from './ChartTooltip.jsx';

const UP = '#16c784';
const DOWN = '#f6465d';

// This month's points from each holding, green for gains and red for losses.
function HoldingsChart({ live, height = 240 }) {
  const data = pointsByHolding(live).map((row) => ({ ...row, name: row.levered ? `${row.ticker} 2x` : row.ticker }));
  if (data.length === 0) {
    return null;
  }
  return (
    <div className="chart" style={{ height }}>
      <ResponsiveContainer width="100%" height="100%">
        <BarChart data={data} layout="vertical" margin={{ top: 4, right: 16, bottom: 0, left: 4 }} barCategoryGap={6}>
          <CartesianGrid className="chart-grid" horizontal={false} />
          <XAxis type="number" className="chart-axis" tickLine={false} axisLine={false} />
          <YAxis type="category" dataKey="name" className="chart-axis chart-axis--mono" tickLine={false} axisLine={false} width={72} />
          <ReferenceLine x={0} className="chart-zero" />
          <Tooltip content={<ChartTooltip title="Points this month" />} cursor={{ className: 'chart-cursor' }} />
          <Bar dataKey="points" name="Points" radius={[3, 3, 3, 3]} isAnimationActive={false}>
            {data.map((row) => (
              <Cell key={row.ticker} fill={row.points >= 0 ? UP : DOWN} />
            ))}
          </Bar>
        </BarChart>
      </ResponsiveContainer>
    </div>
  );
}

export default HoldingsChart;
