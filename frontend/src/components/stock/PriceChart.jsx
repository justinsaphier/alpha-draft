import { AreaSeries, ColorType, CrosshairMode, LineStyle, createChart } from 'lightweight-charts';
import { useEffect, useRef, useState } from 'react';
import { formatPrice, formatTradeDate } from '../../utils/format.js';
import { changeOver, formatReturn, toneOf } from '../../utils/stockMath.js';

const MONTH_NAMES = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];

// Chart times come back as 'yyyy-mm-dd' or { year, month, day }.
function isoDay(time) {
  if (typeof time === 'string') return time;
  const pad = (n) => String(n).padStart(2, '0');
  return `${time.year}-${pad(time.month)}-${pad(time.day)}`;
}

function axisDay(time) {
  const [year, month, day] = isoDay(time).split('-').map(Number);
  return month === 1 && day <= 4 ? String(year) : `${MONTH_NAMES[month - 1]} ${day}`;
}

// Reads the theme's colours from index.css, so the chart follows the light/dark switch. Green when
// the range is up, red when it is down; the signed percentage above says the same in words.
function themeOptions(isUp) {
  const css = getComputedStyle(document.documentElement);
  const v = (name) => css.getPropertyValue(name).trim();
  const line = v(isUp ? '--positive' : '--danger') || '#888888';
  return {
    chart: {
      layout: {
        background: { type: ColorType.Solid, color: v('--surface') },
        textColor: v('--muted'),
        fontFamily: v('--mono'),
        fontSize: 11,
      },
      grid: { vertLines: { visible: false }, horzLines: { color: v('--chart-grid') } },
      rightPriceScale: { borderVisible: false, scaleMargins: { top: 0.08, bottom: 0.06 } },
      timeScale: { borderColor: v('--border'), fixLeftEdge: true, fixRightEdge: true, tickMarkFormatter: axisDay },
      localization: { timeFormatter: (time) => formatTradeDate(isoDay(time)) },
      crosshair: {
        mode: CrosshairMode.Magnet,
        vertLine: { color: v('--muted'), style: LineStyle.Dashed, labelBackgroundColor: v('--border-strong') },
        horzLine: { color: v('--muted'), style: LineStyle.Dashed, labelBackgroundColor: v('--border-strong') },
      },
      handleScroll: false,
      handleScale: false,
    },
    series: { lineColor: line, topColor: `${line}38`, bottomColor: `${line}00` },
  };
}

// A stock's daily closes as a full-size chart. points: [{ time: 'yyyy-mm-dd', value }], oldest first.
// The last point may be today's live price; when only that moves, the chart is updated in place, so it
// ticks without redrawing or losing the crosshair.
function PriceChart({ points, height = 320, rangeLabel }) {
  const container = useRef(null);
  const chartRef = useRef(null);
  const drawn = useRef([]);
  const [hover, setHover] = useState(null);

  const change = changeOver(points);
  const isUp = (change ?? 0) >= 0;
  const last = points[points.length - 1];

  useEffect(() => {
    const options = themeOptions(true);
    const chart = createChart(container.current, { ...options.chart, autoSize: true });
    const series = chart.addSeries(AreaSeries, {
      ...options.series,
      lineWidth: 2,
      priceLineVisible: false,
      crosshairMarkerRadius: 4,
      priceFormat: { type: 'price', precision: 2, minMove: 0.01 },
    });
    chartRef.current = { chart, series };
    // autoSize measures the container after creation, so fit again whenever its size changes.
    const resize = new ResizeObserver(() => requestAnimationFrame(() => chartRef.current?.chart.timeScale().fitContent()));
    resize.observe(container.current);
    chart.subscribeCrosshairMove((param) => {
      const point = param.time ? param.seriesData.get(series) : null;
      setHover(point ? { time: isoDay(param.time), value: point.value } : null);
    });
    return () => {
      chartRef.current = null;
      drawn.current = [];
      resize.disconnect();
      chart.remove();
    };
  }, []);

  useEffect(() => {
    const { chart, series } = chartRef.current;
    const before = drawn.current;
    const sameStart = before.length > 0 && before[0].time === points[0]?.time;
    const grewByOne = points.length - before.length;
    if (sameStart && (grewByOne === 0 || grewByOne === 1) && before[before.length - 1].time <= points[points.length - 1].time) {
      series.update(points[points.length - 1]);
    } else {
      series.setData(points);
    }
    if (points.length !== before.length) {
      chart.timeScale().fitContent();
    }
    drawn.current = points;
  }, [points]);

  // Colours follow the direction and the theme (<html data-theme>).
  useEffect(() => {
    const paint = () => {
      const options = themeOptions(isUp);
      chartRef.current?.chart.applyOptions(options.chart);
      chartRef.current?.series.applyOptions(options.series);
    };
    paint();
    const observer = new MutationObserver(paint);
    observer.observe(document.documentElement, { attributes: true, attributeFilter: ['data-theme'] });
    return () => observer.disconnect();
  }, [isUp]);

  return (
    <div className="price-chart">
      <p className="price-chart__readout">
        {hover ? (
          <>
            <span>{formatTradeDate(hover.time)}</span>
            <strong className="mono">{formatPrice(hover.value)}</strong>
          </>
        ) : (
          <>
            <span>{rangeLabel}</span>
            <strong className={`mono ${toneOf(change)}`}>{formatReturn(change, 2)}</strong>
          </>
        )}
      </p>
      <p className="sr-only">
        {rangeLabel}: from {formatPrice(points[0]?.value)} on {formatTradeDate(points[0]?.time)} to {formatPrice(last?.value)} on{' '}
        {formatTradeDate(last?.time)}.
      </p>
      <div ref={container} aria-hidden="true" style={{ height }} />
    </div>
  );
}

export default PriceChart;
