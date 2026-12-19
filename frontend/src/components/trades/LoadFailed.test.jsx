import { screen } from '@testing-library/react';
import { expect, test } from 'vitest';
import { renderWithRouter } from '../../test/renderWithRouter.jsx';
import LoadFailed from './LoadFailed.jsx';

test('someone outside the league is told so, with nothing to retry', () => {
  renderWithRouter(<LoadFailed leagueId={3} title="Could not load trades" status={403} message="No." onRetry={() => {}} />);
  expect(screen.getByRole('heading', { name: 'Trades are for league members' })).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Go to the league' })).toHaveAttribute('href', '/leagues/3');
  expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument();
});

test('any other failure can be tried again', () => {
  renderWithRouter(<LoadFailed leagueId={3} title="Could not load trades" status={500} message="Oops." onRetry={() => {}} />);
  expect(screen.getByRole('heading', { name: 'Could not load trades' })).toBeInTheDocument();
  expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument();
});
