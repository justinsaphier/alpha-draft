import { render, screen, within } from '@testing-library/react';
import StandingsTable from './StandingsTable.jsx';

const months = ['Oct 2026', 'Nov 2026', 'Dec 2026', 'Jan 2027'];

test('a row has one cell per month header, with dashes for months not yet scored', () => {
  render(
    <StandingsTable
      monthLabels={months}
      standings={[{ teamId: 1, rank: 1, name: 'Alpha Capital', color: '#0ea5e9', monthly: [3.5, -1.25], live: 0.5, total: 2.25, best: 3.5 }]}
    />,
  );
  const headers = screen.getAllByRole('columnheader').map((th) => th.textContent);
  const cells = within(screen.getAllByRole('row')[1]).getAllByRole('cell').map((td) => td.textContent);

  expect(cells).toHaveLength(headers.length);
  expect(cells.slice(2, 6)).toEqual(['+3.5', '-1.3', '—', '—']);
  expect(cells.slice(6)).toEqual(['+0.5', '+2.3', '', '+3.5']);
});

test('the top three ranks get medal styles', () => {
  const row = (rank) => ({ teamId: rank, rank, name: `T${rank}`, color: '#fff', monthly: [], live: null, total: 0, best: 0 });
  render(<StandingsTable monthLabels={[]} standings={[row(1), row(2), row(3), row(4)]} />);

  expect(screen.getByText('1')).toHaveClass('rank--1');
  expect(screen.getByText('3')).toHaveClass('rank--3');
  expect(screen.getByText('4')).not.toHaveClass('rank--1', 'rank--2', 'rank--3');
});
