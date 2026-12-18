import { screen } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import { getSiteStats } from '../services/inviteService.js';
import { renderWithRouter } from '../test/renderWithRouter.jsx';
import AdminPage from './AdminPage.jsx';

vi.mock('../services/inviteService.js', () => ({ getSiteStats: vi.fn() }));
vi.mock('../hooks/usePrices.js', () => ({ default: () => ({ status: null, refreshError: null, startRefresh: () => {} }) }));

const LEAGUE = { id: 3, name: 'Night Owls', status: 'IN_SEASON', acceptedCount: 5, leagueSize: 8, firstMonth: '2027-01', commissionerTeamName: 'Owls' };
const renderPage = () => renderWithRouter(<AdminPage leagues={[LEAGUE]} token="t" onUnauthorized={() => {}} />);

it('shows the site’s numbers and links each league to its settings', async () => {
  getSiteStats.mockResolvedValue({
    users: 12, leagues: 5, leaguesByStatus: { REGISTRATION: 2, IN_SEASON: 1 }, playerTeams: 20, stocks: 150, lastPriceDate: '2026-12-17',
  });
  renderPage();
  expect(await screen.findByText('1 playing, 2 open')).toBeInTheDocument();
  expect(screen.getByText('150')).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Settings for Night Owls' })).toHaveAttribute('href', '/leagues/3/settings');
});

it('still lists the leagues when the numbers fail to load', async () => {
  getSiteStats.mockRejectedValue(new Error('down'));
  renderPage();
  expect(await screen.findByText(/numbers could not be loaded/)).toBeInTheDocument();
  expect(screen.getByRole('link', { name: 'Night Owls' })).toBeInTheDocument();
});
