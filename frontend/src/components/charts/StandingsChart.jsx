import { Bar, BarChart, CartesianGrid, Cell, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { totalsByTeam } from '../../utils/chartData.js';
import ChartTooltip from './ChartTooltip.jsx';

// Every team's season total including the live month, in its team colour, best first.
function StandingsChart({ standings, height = 260 }) {
  const data = totalsByTeam(standings);
  if (data.length === 0) {
    return null;
  }
  return (
    <div className="chart" style={{ height }}>
      <ResponsiveContainer width="100%" height="100%">
        <BarChart data={data} margin={{ top: 8, right: 8, bottom: 0, left: -12 }} barCategoryGap="28%">
          <CartesianGrid className="chart-grid" vertical={false} />
          <XAxis dataKey="name" className="chart-axis" tickLine={false} axisLine={false} interval={0} dy={6} />
          <YAxis className="chart-axis" tickLine={false} axisLine={false} width={48} />
          <ReferenceLine y={0} className="chart-zero" />
          <Tooltip content={<ChartTooltip title="Season total, with live month" />} cursor={{ className: 'chart-cursor' }} />
          <Bar dataKey="points" name="Points" radius={[4, 4, 0, 0]} isAnimationActive={false}>
            {data.map((row) => (
              <Cell key={row.teamId} fill={row.color} />
            ))}
          </Bar>
        </BarChart>
      </ResponsiveContainer>
    </div>
  );
}

export default StandingsChart;
