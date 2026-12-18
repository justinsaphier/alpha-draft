import { act, render, screen } from '@testing-library/react';
import { beforeEach, expect, test, vi } from 'vitest';

const fake = vi.hoisted(() => ({ series: null, chart: null, hover: null }));

vi.mock('lightweight-charts', () => ({
  AreaSeries: 'Area',
  ColorType: { Solid: 'solid' },
  CrosshairMode: { Magnet: 1 },
  LineStyle: { Dashed: 2 },
  createChart: () => fake.chart,
}));

const { default: PriceChart } = await import('./PriceChart.jsx');

const POINTS = [
  { time: '2026-12-16', value: 100 },
  { time: '2026-12-17', value: 104.5 },
];

beforeEach(() => {
  fake.series = { setData: vi.fn(), update: vi.fn(), applyOptions: vi.fn() };
  fake.chart = {
    addSeries: () => fake.series,
    timeScale: () => ({ fitContent: vi.fn() }),
    subscribeCrosshairMove: (handler) => (fake.hover = handler),
    applyOptions: vi.fn(),
    remove: vi.fn(),
  };
  vi.stubGlobal('ResizeObserver', class {
    observe() {}
    disconnect() {}
  });
});

test('a live tick moves the last point instead of drawing everything again', () => {
  const { rerender, unmount } = render(<PriceChart points={POINTS} rangeLabel="Past month" />);
  expect(fake.series.setData).toHaveBeenCalledExactlyOnceWith(POINTS);
  expect(screen.getByText('+4.50%')).toHaveClass('pos');

  rerender(<PriceChart points={[...POINTS, { time: '2026-12-18', value: 99 }]} rangeLabel="Past month" />);
  rerender(<PriceChart points={[...POINTS, { time: '2026-12-18', value: 98 }]} rangeLabel="Past month" />);
  expect(fake.series.update).toHaveBeenLastCalledWith({ time: '2026-12-18', value: 98 });
  expect(fake.series.setData).toHaveBeenCalledTimes(1);
  expect(screen.getByText('-2.00%')).toHaveClass('neg');

  const year = [{ time: '2025-12-17', value: 50 }, ...POINTS];
  rerender(<PriceChart points={year} rangeLabel="Past year" />);
  expect(fake.series.setData).toHaveBeenLastCalledWith(year);

  unmount();
  expect(fake.chart.remove).toHaveBeenCalled();
});

test('the readout follows the crosshair, and the chart is described in words', () => {
  render(<PriceChart points={POINTS} rangeLabel="Past month" />);
  expect(screen.getByText(/Past month: from \$100.00 on .* to \$104.50/)).toBeInTheDocument();
  act(() => fake.hover({ time: '2026-12-16', seriesData: new Map([[fake.series, { value: 100 }]]) }));
  expect(screen.getByText('$100.00')).toBeInTheDocument();
  act(() => fake.hover({}));
  expect(screen.getByText('+4.50%')).toBeInTheDocument();
});

test('the colours are read again when the theme changes', async () => {
  render(<PriceChart points={POINTS} rangeLabel="Past month" />);
  const before = fake.chart.applyOptions.mock.calls.length;
  await act(async () => document.documentElement.setAttribute('data-theme', 'light'));
  expect(fake.chart.applyOptions.mock.calls.length).toBeGreaterThan(before);
  document.documentElement.removeAttribute('data-theme');
});
