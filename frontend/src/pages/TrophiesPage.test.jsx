import { fireEvent, render, screen } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import * as accountService from '../services/accountService.js';
import TrophiesPage from './TrophiesPage.jsx';

vi.mock('../services/accountService.js', () => ({
  getTrophyTable: vi.fn(),
}));

it('ranks players by leagues won and opens a profile', async () => {
  accountService.getTrophyTable.mockResolvedValue([
    { rank: 1, userId: 4, name: 'Warren', credentials: 'CFA', wins: 3 },
    { rank: 2, userId: 7, name: 'Cathie', credentials: null, wins: 1 },
  ]);
  const onOpenProfile = vi.fn();
  render(<TrophiesPage token="t" onOpenProfile={onOpenProfile} />);

  fireEvent.click(await screen.findByRole('button', { name: 'Warren' }));
  expect(onOpenProfile).toHaveBeenCalledWith(4);
  expect(screen.getByText('Cathie')).toBeInTheDocument();
});

it('says so when no league has finished', async () => {
  accountService.getTrophyTable.mockResolvedValue([]);
  render(<TrophiesPage token="t" onOpenProfile={() => {}} />);
  expect(await screen.findByText(/no trophies have been won/)).toBeInTheDocument();
});
