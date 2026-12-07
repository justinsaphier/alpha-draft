import { CartesianGrid, Line, LineChart, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { cumulativeSeries } from '../../utils/chartData.js';
import ChartTooltip from './ChartTooltip.jsx';

// The season race: every team's running points total by month, your team drawn on top and thicker.
function PerformanceChart({ standings, monthLabels, myTeamId, height = 280 }) {
  const data = cumulativeSeries(standings, monthLabels);
  if (data.length < 2) {
    return <p className="chart-empty">The chart fills in once the first month is live.</p>;
  }
  // Draw your team last so its line sits above the others.
  const teams = [...standings].sort((a, b) => (a.teamId === myTeamId) - (b.teamId === myTeamId));
  return (
    <div className="chart" style={{ height }}>
      <ResponsiveContainer width="100%" height="100%">
        <LineChart data={data} margin={{ top: 8, right: 12, bottom: 0, left: -12 }}>
          <CartesianGrid className="chart-grid" vertical={false} />
          <XAxis dataKey="label" className="chart-axis" tickLine={false} axisLine={false} dy={6} />
          <YAxis className="chart-axis" tickLine={false} axisLine={false} width={48} />
          <ReferenceLine y={0} className="chart-zero" />
          <Tooltip content={<ChartTooltip />} cursor={{ className: 'chart-cursor' }} />
          {teams.map((team) => {
            const mine = team.teamId === myTeamId;
            return (
              <Line
                key={team.teamId}
                type="monotone"
                dataKey={String(team.teamId)}
                name={team.name}
                stroke={team.color}
                strokeWidth={mine ? 3 : 1.5}
                strokeOpacity={myTeamId == null || mine ? 1 : 0.45}
                dot={mine ? { r: 3, strokeWidth: 0, fill: team.color } : false}
                activeDot={{ r: 5 }}
                isAnimationActive={false}
              />
            );
          })}
        </LineChart>
      </ResponsiveContainer>
    </div>
  );
}

export default PerformanceChart;
