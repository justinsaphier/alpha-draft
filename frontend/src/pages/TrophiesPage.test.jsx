import { fireEvent, screen } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import * as accountService from '../services/accountService.js';
import { currentLocation, renderWithRouter } from '../test/renderWithRouter.jsx';
import TrophiesPage from './TrophiesPage.jsx';

vi.mock('../services/accountService.js', () => ({
  getTrophyTable: vi.fn(),
}));

it('ranks players by leagues won and links to their profiles', async () => {
  accountService.getTrophyTable.mockResolvedValue([
    { rank: 1, userId: 4, name: 'Warren', credentials: 'CFA', wins: 3 },
    { rank: 2, userId: 7, name: 'Cathie', credentials: null, wins: 1 },
  ]);
  renderWithRouter(<TrophiesPage token="t" />, { route: '/trophies' });

  fireEvent.click(await screen.findByRole('link', { name: 'Warren' }));
  expect(currentLocation()).toBe('/users/4');
  expect(screen.getByRole('link', { name: 'Cathie' })).toHaveAttribute('href', '/users/7');
});

it('says so when no league has finished', async () => {
  accountService.getTrophyTable.mockResolvedValue([]);
  renderWithRouter(<TrophiesPage token="t" />, { route: '/trophies' });
  expect(await screen.findByText(/no trophies have been won/)).toBeInTheDocument();
});
