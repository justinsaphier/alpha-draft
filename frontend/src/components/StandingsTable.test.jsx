import { screen, within } from '@testing-library/react';
import { expect, test } from 'vitest';
import { renderWithRouter } from '../test/renderWithRouter.jsx';
import StandingsTable from './StandingsTable.jsx';

const months = ['Oct 2026', 'Nov 2026', 'Dec 2026', 'Jan 2027'];
const row = (teamId, changes = {}) => ({
  teamId,
  rank: teamId,
  name: `T${teamId}`,
  color: '#ffffff',
  monthly: [],
  live: null,
  total: 0,
  best: 0,
  bestMonth: null,
  previousRank: null,
  ...changes,
});
const show = (props) =>
  renderWithRouter(<StandingsTable monthLabels={months} teamHref={(id, month) => `/t/${id}${month == null ? '' : `?month=${month + 1}`}`} {...props} />);
const cellsOf = (line) => [...line.children].map((cell) => cell.textContent);

test('a row has one cell per header, the live month ticks and later months get a dash', () => {
  show({
    standings: [row(1, { name: 'Alpha Capital', monthly: [3.5, -1.25], live: 0.5, total: 2.25, bestMonth: 0 })],
    liveById: { 1: 0.75 },
    liveMonth: 2,
  });
  const line = screen.getAllByRole('row')[1];
  const cells = cellsOf(line);
  expect(cells).toHaveLength(screen.getAllByRole('columnheader').length);
  expect(cells[2]).toBe('+2.3');
  expect(cells.slice(4)).toEqual(['+3.5★ best month', '-1.3', '+0.8', '—']);
  expect(within(line).getByRole('link', { name: /\+3\.5/ })).toHaveAttribute('href', '/t/1?month=1');
  expect(line.children[4]).toHaveClass('tint-up-4');
  expect(line.children[5]).toHaveClass('tint-down-2');
});

test('medals, places moved, and comparing with every team but yours', () => {
  show({
    standings: [row(1, { previousRank: 3 }), row(2, { previousRank: 2 }), row(3, { previousRank: 1 }), row(4)],
    myTeamId: 2,
    compareHref: (id) => `/compare?a=2&b=${id}`,
  });
  const [, first, second, third, fourth] = screen.getAllByRole('row');
  expect(first.children[0]).toHaveTextContent('1▲up 2');
  expect(second.children[0]).toHaveTextContent('same place');
  expect(third.children[0]).toHaveTextContent('3▼down 2');
  expect(fourth.children[0]).toHaveTextContent(/^4$/);
  expect(within(first).getByText('1')).toHaveClass('rank--1');
  expect(within(fourth).getByText('4')).not.toHaveClass('rank--3');
  expect(screen.getAllByRole('link', { name: /Compare/ }).map((link) => link.getAttribute('href'))).toEqual([
    '/compare?a=2&b=1',
    '/compare?a=2&b=3',
    '/compare?a=2&b=4',
  ]);
});
