import { ColorType, CrosshairMode, LineSeries, LineStyle, createChart } from 'lightweight-charts';
import { useEffect, useMemo, useRef, useState } from 'react';
import { fillDays, seasonSeries } from '../../utils/chartData.js';
import { fmtPts } from '../../utils/points.js';

const MONTH_NAMES = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

// Axis and crosshair dates as "Oct 31" (the series use 'yyyy-mm-dd' business days).
function formatDay(time) {
  if (time && typeof time === 'object') return `${MONTH_NAMES[time.month - 1]} ${time.day}`;
  const date = new Date(typeof time === 'number' ? time * 1000 : time);
  return `${MONTH_NAMES[date.getUTCMonth()]} ${date.getUTCDate()}`;
}

// Reads the theme's colours from index.css, so the chart follows the light/dark switch.
function themeColors() {
  const css = getComputedStyle(document.documentElement);
  const v = (name) => css.getPropertyValue(name).trim();
  return { surface: v('--surface'), text: v('--muted'), grid: v('--chart-grid'), border: v('--border'), font: v('--mono') };
}

function chartOptions(c) {
  return {
    layout: {
      background: { type: ColorType.Solid, color: c.surface },
      textColor: c.text,
      fontFamily: c.font,
      fontSize: 11,
    },
    grid: { vertLines: { color: c.grid }, horzLines: { color: c.grid } },
    rightPriceScale: { borderColor: c.border, scaleMargins: { top: 0.1, bottom: 0.1 } },
    timeScale: {
      borderColor: c.border,
      fixLeftEdge: true,
      fixRightEdge: true,
      tickMarkFormatter: (time) => formatDay(time),
    },
    localization: { timeFormatter: (time) => formatDay(time) },
    crosshair: {
      mode: CrosshairMode.Normal,
      vertLine: { color: c.text, style: LineStyle.Dashed, labelBackgroundColor: c.border },
      horzLine: { color: c.text, style: LineStyle.Dashed, labelBackgroundColor: c.border },
    },
    handleScroll: false,
    handleScale: false,
  };
}

// The season race on a TradingView Lightweight Charts price chart: each team's running points
// total over time, yours drawn heavier with its value on the price axis. The legend above the
// chart shows every team's value at the crosshair (or the latest value when not hovering).
function SeasonChart({ standings, monthLabels, myTeamId, height = 300 }) {
  const container = useRef(null);
  const series = useMemo(() => seasonSeries(standings, monthLabels), [standings, monthLabels]);
  const latest = useMemo(
    () => Object.fromEntries(Object.entries(series).map(([id, pts]) => [id, pts[pts.length - 1]?.value ?? 0])),
    [series],
  );
  const [hover, setHover] = useState(null);
  const enoughPoints = Object.values(series).some((pts) => pts.length > 1);

  useEffect(() => {
    if (!enoughPoints || !container.current) return undefined;
    const chart = createChart(container.current, { ...chartOptions(themeColors()), autoSize: true });
    const byLine = new Map();
    for (const team of standings) {
      const mine = team.teamId === myTeamId;
      const line = chart.addSeries(LineSeries, {
        color: team.color,
        lineWidth: mine ? 3 : 1,
        lastValueVisible: mine,
        priceLineVisible: false,
        crosshairMarkerRadius: mine ? 4 : 3,
        priceFormat: { type: 'custom', formatter: (v) => fmtPts(v), minMove: 0.1 },
      });
      line.setData(fillDays(series[team.teamId] ?? []));
      byLine.set(line, team.teamId);
    }
    // autoSize measures the container after creation, so fit again whenever its size changes.
    const fit = () => chart.timeScale().fitContent();
    fit();
    const resize = new ResizeObserver(() => requestAnimationFrame(fit));
    resize.observe(container.current);
    chart.subscribeCrosshairMove((param) => {
      if (!param.time || !param.seriesData || param.seriesData.size === 0) {
        setHover(null);
        return;
      }
      const values = {};
      param.seriesData.forEach((point, line) => {
        values[byLine.get(line)] = point.value;
      });
      setHover(values);
    });
    // Re-colour when <html data-theme> changes.
    const observer = new MutationObserver(() => chart.applyOptions(chartOptions(themeColors())));
    observer.observe(document.documentElement, { attributes: true, attributeFilter: ['data-theme'] });
    return () => {
      observer.disconnect();
      resize.disconnect();
      chart.remove();
    };
  }, [enoughPoints, series, standings, myTeamId]);

  if (!enoughPoints) {
    return <p className="chart-empty">The chart fills in once the first month is live.</p>;
  }
  const values = hover ?? latest;
  const legend = [...standings].sort((a, b) => (values[b.teamId] ?? 0) - (values[a.teamId] ?? 0));
  return (
    <div className="season-chart">
      <ul className="chart-legend" aria-label="Points by team">
        {legend.map((team) => (
          <li key={team.teamId} className={team.teamId === myTeamId ? 'is-mine' : ''}>
            <span className="chart-legend__swatch" style={{ background: team.color }} aria-hidden="true" />
            <span className="chart-legend__name">{team.name}</span>
            <span className={`chart-legend__value ${(values[team.teamId] ?? 0) >= 0 ? 'pos' : 'neg'}`}>
              {fmtPts(values[team.teamId])}
            </span>
          </li>
        ))}
      </ul>
      <div ref={container} className="chart" style={{ height }} />
    </div>
  );
}

export default SeasonChart;
