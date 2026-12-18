import { fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { SESSION_KEY } from '../auth/session.js';
import * as accountService from '../services/accountService.js';
import { renderWithRouter } from '../test/renderWithRouter.jsx';
import ProfilePage from './ProfilePage.jsx';

vi.mock('../services/accountService.js', () => ({
  getMyProfile: vi.fn(),
  getPlayer: vi.fn(),
  updateMyProfile: vi.fn(),
  changePassword: vi.fn(),
  refreshSession: vi.fn(),
  getNotifications: vi.fn(),
  updateNotifications: vi.fn(),
}));

const SESSION = { token: 't', email: 'me@example.com', role: 'PLAYER', userId: 4 };

const mine = {
  id: 4,
  email: 'me@example.com',
  displayName: 'Warren',
  publicName: 'Warren',
  bio: 'Value investor.',
  credentials: 'CFA charterholder',
  role: 'PLAYER',
  trophyCount: 2,
  trophies: [
    { leagueId: 1, leagueName: 'Fall League', teamName: 'Moat Builders', points: 42.5, seasonMonths: 3, awardedAt: '2026-11-30T20:00:00Z' },
    { leagueId: 2, leagueName: 'Winter League', teamName: 'Moat Builders', points: 12, seasonMonths: 1, awardedAt: '2026-10-31T20:00:00Z' },
  ],
  leagues: [{ leagueId: 3, leagueName: 'Spring League', leagueStatus: 'REGISTRATION', teamName: 'Moat Builders', teamStatus: 'PENDING' }],
};

function renderPage(props = {}) {
  return renderWithRouter(<ProfilePage token="t" {...props} />, { route: '/profile', session: SESSION });
}

const storedSession = () => JSON.parse(window.localStorage.getItem(SESSION_KEY));

async function changePasswordTo(password) {
  fireEvent.change(await screen.findByLabelText('Current password'), { target: { value: 'old password' } });
  fireEvent.change(screen.getByLabelText('New password'), { target: { value: password } });
  fireEvent.change(screen.getByLabelText('Confirm new password'), { target: { value: password } });
  fireEvent.click(screen.getByRole('button', { name: 'Change password' }));
}

const PREFERENCES = [
  { type: 'TRADES', label: 'Trades', description: 'Offers and answers.', enabled: true },
  { type: 'DRAFT', label: 'Draft day', description: 'Before your draft.', enabled: false },
];

describe('ProfilePage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    accountService.getNotifications.mockResolvedValue({ preferences: PREFERENCES });
  });
  afterEach(() => window.localStorage.clear());

  it('shows your profile, credentials and trophies', async () => {
    accountService.getMyProfile.mockResolvedValue(mine);
    renderPage();

    expect(await screen.findByRole('heading', { name: 'Warren' })).toBeInTheDocument();
    expect(screen.getAllByText('CFA charterholder').length).toBeGreaterThan(0);
    expect(screen.getByText('Fall League')).toBeInTheDocument();
    expect(screen.getByText(/Signed in as me@example.com/)).toBeInTheDocument();
    expect(screen.getByText(/request pending/)).toBeInTheDocument();
  });

  it('links trophies to their league standings and leagues to their home page', async () => {
    accountService.getMyProfile.mockResolvedValue(mine);
    renderPage();

    expect(await screen.findByRole('link', { name: 'Fall League' })).toHaveAttribute('href', '/leagues/1/standings');
    expect(screen.getByRole('link', { name: 'Spring League' })).toHaveAttribute('href', '/leagues/3');
  });

  it('saves edits to your profile and says so in a toast', async () => {
    accountService.getMyProfile.mockResolvedValue(mine);
    accountService.updateMyProfile.mockResolvedValue({ ...mine, credentials: 'CFA, CAIA', publicName: 'Warren' });
    renderPage();

    fireEvent.change(await screen.findByLabelText('Credentials'), { target: { value: 'CFA, CAIA' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save profile' }));

    expect(await screen.findByRole('status')).toHaveTextContent('Profile saved.');
    expect(accountService.updateMyProfile).toHaveBeenCalledWith(
      { displayName: 'Warren', bio: 'Value investor.', credentials: 'CFA, CAIA' },
      't',
    );
  });

  it('refuses a password change when the new passwords differ', async () => {
    accountService.getMyProfile.mockResolvedValue(mine);
    renderPage();

    fireEvent.change(await screen.findByLabelText('Current password'), { target: { value: 'old password' } });
    fireEvent.change(screen.getByLabelText('New password'), { target: { value: 'new password' } });
    fireEvent.change(screen.getByLabelText('Confirm new password'), { target: { value: 'other password' } });
    fireEvent.click(screen.getByRole('button', { name: 'Change password' }));

    expect(await screen.findByText('The new passwords do not match.')).toBeInTheDocument();
    expect(accountService.changePassword).not.toHaveBeenCalled();
  });

  it('keeps you signed in with the fresh token a password change sends back', async () => {
    accountService.getMyProfile.mockResolvedValue(mine);
    accountService.changePassword.mockResolvedValue({ token: 'new-token', email: 'me@example.com', role: 'PLAYER', userId: 4 });
    renderPage();

    await changePasswordTo('new password');

    expect(await screen.findByRole('status')).toHaveTextContent('Password changed.');
    expect(accountService.changePassword).toHaveBeenCalledWith('old password', 'new password', 't');
    await waitFor(() => expect(storedSession().token).toBe('new-token'));
    expect(storedSession()).toEqual({ token: 'new-token', email: 'me@example.com', role: 'PLAYER', userId: 4 });
    // The page stays as it was: no reload of the profile for the new token.
    expect(accountService.getMyProfile).toHaveBeenCalledTimes(1);
  });

  it('keeps the current session when an older backend answers 204 with no body', async () => {
    accountService.getMyProfile.mockResolvedValue(mine);
    accountService.changePassword.mockResolvedValue(null);
    renderPage();

    await changePasswordTo('new password');

    expect(await screen.findByRole('status')).toHaveTextContent('Password changed.');
    expect(storedSession()).toEqual(SESSION);
  });

  it('shows career stats', async () => {
    accountService.getMyProfile.mockResolvedValue({
      ...mine,
      career: { leaguesPlayed: 2, championships: 1, bestFinish: 1, bestFinishTeams: 8, totalPoints: 214.66 },
    });
    renderPage();

    expect(await screen.findByText('1st')).toBeInTheDocument();
    expect(screen.getByText('of 8')).toBeInTheDocument();
    expect(screen.getByText('+214.7')).toBeInTheDocument();
  });

  it('turns one kind of email off, and back on when saving fails', async () => {
    accountService.getMyProfile.mockResolvedValue(mine);
    accountService.updateNotifications.mockResolvedValueOnce({}).mockRejectedValueOnce(new Error('No luck.'));
    renderPage();

    const trades = await screen.findByRole('switch', { name: 'Trades' });
    fireEvent.click(trades);
    expect(trades).not.toBeChecked();
    expect(accountService.updateNotifications).toHaveBeenCalledWith({ TRADES: false }, 't');
    expect(await screen.findByText('“Trades” emails are off.')).toBeInTheDocument();

    fireEvent.click(trades);
    expect(await screen.findByText('No luck.')).toBeInTheDocument();
    expect(trades).not.toBeChecked();
  });

  it("shows another player's profile without edit forms", async () => {
    accountService.getPlayer.mockResolvedValue({ ...mine, id: 9, email: null, publicName: 'Rival', leagues: [] });
    renderPage({ userId: 9, onBack: () => {} });

    expect(await screen.findByRole('heading', { name: 'Rival' })).toBeInTheDocument();
    expect(accountService.getPlayer).toHaveBeenCalledWith(9, 't');
    expect(screen.queryByRole('button', { name: 'Save profile' })).not.toBeInTheDocument();
    expect(screen.queryByText(/Signed in as/)).not.toBeInTheDocument();
  });
});
