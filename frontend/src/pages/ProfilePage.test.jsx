import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as accountService from '../services/accountService.js';
import ProfilePage from './ProfilePage.jsx';

vi.mock('../services/accountService.js', () => ({
  getMyProfile: vi.fn(),
  getPlayer: vi.fn(),
  updateMyProfile: vi.fn(),
  changePassword: vi.fn(),
}));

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

describe('ProfilePage', () => {
  beforeEach(() => vi.clearAllMocks());

  it('shows your profile, credentials and trophies', async () => {
    accountService.getMyProfile.mockResolvedValue(mine);
    render(<ProfilePage token="t" />);

    expect(await screen.findByRole('heading', { name: 'Warren' })).toBeInTheDocument();
    expect(screen.getAllByText('CFA charterholder').length).toBeGreaterThan(0);
    expect(screen.getByText('Fall League')).toBeInTheDocument();
    expect(screen.getByText(/Signed in as me@example.com/)).toBeInTheDocument();
    expect(screen.getByText(/request pending/)).toBeInTheDocument();
  });

  it('saves edits to your profile', async () => {
    accountService.getMyProfile.mockResolvedValue(mine);
    accountService.updateMyProfile.mockResolvedValue({ ...mine, credentials: 'CFA, CAIA', publicName: 'Warren' });
    render(<ProfilePage token="t" />);

    fireEvent.change(await screen.findByLabelText('Credentials'), { target: { value: 'CFA, CAIA' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save profile' }));

    expect(await screen.findByText('Profile saved.')).toBeInTheDocument();
    expect(accountService.updateMyProfile).toHaveBeenCalledWith(
      { displayName: 'Warren', bio: 'Value investor.', credentials: 'CFA, CAIA' },
      't',
    );
  });

  it('refuses a password change when the new passwords differ', async () => {
    accountService.getMyProfile.mockResolvedValue(mine);
    render(<ProfilePage token="t" />);

    fireEvent.change(await screen.findByLabelText('Current password'), { target: { value: 'old password' } });
    fireEvent.change(screen.getByLabelText('New password (at least 8 characters)'), { target: { value: 'new password' } });
    fireEvent.change(screen.getByLabelText('Confirm new password'), { target: { value: 'other password' } });
    fireEvent.click(screen.getByRole('button', { name: 'Change password' }));

    expect(await screen.findByText('The new passwords do not match.')).toBeInTheDocument();
    expect(accountService.changePassword).not.toHaveBeenCalled();
  });

  it("shows another player's profile without edit forms", async () => {
    accountService.getPlayer.mockResolvedValue({ ...mine, id: 9, email: null, publicName: 'Rival', leagues: [] });
    render(<ProfilePage userId={9} token="t" onBack={() => {}} />);

    expect(await screen.findByRole('heading', { name: 'Rival' })).toBeInTheDocument();
    expect(accountService.getPlayer).toHaveBeenCalledWith(9, 't');
    expect(screen.queryByRole('button', { name: 'Save profile' })).not.toBeInTheDocument();
    expect(screen.queryByText(/Signed in as/)).not.toBeInTheDocument();
  });
});
