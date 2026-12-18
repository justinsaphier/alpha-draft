import { fireEvent, render, screen } from '@testing-library/react';
import { expect, test, vi } from 'vitest';
import StockListControls from './StockListControls.jsx';
import {
  AVAILABILITY_STRATEGIES,
  DEFAULT_FILTER,
  DEFAULT_SORT,
  FILTER_STRATEGIES,
  SORT_STRATEGIES,
} from '../strategies/stockListStrategies.js';

function renderControls(overrides = {}) {
  const props = {
    query: '',
    sortKey: DEFAULT_SORT,
    filterKey: DEFAULT_FILTER,
    onQueryChange: vi.fn(),
    onSortChange: vi.fn(),
    availability: 'all',
    onFilterChange: vi.fn(),
    onAvailabilityChange: vi.fn(),
    ...overrides,
  };
  render(<StockListControls {...props} />);
  return props;
}

test('renders one option per sort and filter strategy', () => {
  renderControls();

  expect(screen.getByLabelText('Sort by').options).toHaveLength(Object.keys(SORT_STRATEGIES).length);
  expect(screen.getByLabelText('Sector').options).toHaveLength(Object.keys(FILTER_STRATEGIES).length);
});

test('shows the selected sort and filter keys', () => {
  renderControls();

  expect(screen.getByLabelText('Sort by')).toHaveValue(DEFAULT_SORT);
  expect(screen.getByLabelText('Sector')).toHaveValue(DEFAULT_FILTER);
});

test('reports a new sort key', () => {
  const otherSort = Object.keys(SORT_STRATEGIES).find((key) => key !== DEFAULT_SORT);
  const { onSortChange, onFilterChange } = renderControls();

  fireEvent.change(screen.getByLabelText('Sort by'), { target: { value: otherSort } });

  expect(onSortChange).toHaveBeenCalledWith(otherSort);
  expect(onFilterChange).not.toHaveBeenCalled();
});

test('reports a new filter key', () => {
  const otherFilter = Object.keys(FILTER_STRATEGIES).find((key) => key !== DEFAULT_FILTER);
  const { onSortChange, onFilterChange } = renderControls();

  fireEvent.change(screen.getByLabelText('Sector'), { target: { value: otherFilter } });

  expect(onFilterChange).toHaveBeenCalledWith(otherFilter);
  expect(onSortChange).not.toHaveBeenCalled();
});
test('reports what is typed in the search box', () => {
  const props = renderControls();

  fireEvent.change(screen.getByLabelText('Search'), { target: { value: 'apple' } });

  expect(props.onQueryChange).toHaveBeenCalledWith('apple');
});

test('offers owned and available only where stocks have owners', () => {
  const props = renderControls();
  const show = screen.getByLabelText('Show');
  expect(show.options).toHaveLength(Object.keys(AVAILABILITY_STRATEGIES).length);
  fireEvent.change(show, { target: { value: 'available' } });
  expect(props.onAvailabilityChange).toHaveBeenCalledWith('available');
});

test('outside a league there is nothing about owners', () => {
  renderControls({ availability: null });
  expect(screen.queryByLabelText('Show')).not.toBeInTheDocument();
  expect(screen.queryByRole('option', { name: 'Owner' })).not.toBeInTheDocument();
});
