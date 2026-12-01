import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as leagueService from '../services/leagueService.js';
import LeaguesPage from './LeaguesPage.jsx';

vi.mock('../services/leagueService.js', () => ({
  joinLeague: vi.fn(),
}));

const leagues = [
  { id: 1, name: 'Open League', status: 'REGISTRATION', leagueSize: 8, seasonMonths: 3, firstMonth: '2027-01', acceptedCount: 2, myStatus: null, myTeamName: null, champion: null },
  { id: 2, name: 'Old League', status: 'COMPLETE', leagueSize: 6, seasonMonths: 1, firstMonth: '2026-10', acceptedCount: 6, myStatus: 'ACCEPTED', myTeamName: 'My Team', champion: 'My Team' },
];

describe('LeaguesPage', () => {
  beforeEach(() => vi.clearAllMocks());

  it('lists leagues with their season length, your place and the champion', () => {
    render(<LeaguesPage leagues={leagues} currentId={2} token="t" onOpen={() => {}} onChanged={() => {}} />);

    expect(screen.getByText(/3-month season from 2027-01/)).toBeInTheDocument();
    expect(screen.getByText(/You play in this league as My Team/)).toBeInTheDocument();
    expect(screen.getByText(/Champion:/)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Viewing this league' })).toBeDisabled();
  });

  it('asks to join an open league and reloads the list', async () => {
    leagueService.joinLeague.mockResolvedValue({});
    const onChanged = vi.fn().mockResolvedValue();
    render(<LeaguesPage leagues={leagues} currentId={2} token="t" onOpen={() => {}} onChanged={onChanged} />);

    fireEvent.change(screen.getByLabelText('Team name for Open League'), { target: { value: 'Rookies' } });
    fireEvent.click(screen.getByRole('button', { name: 'Request to join' }));

    await waitFor(() => expect(onChanged).toHaveBeenCalled());
    expect(leagueService.joinLeague).toHaveBeenCalledWith(1, 'Rookies', 't');
  });

  it('opens another league', () => {
    const onOpen = vi.fn();
    render(<LeaguesPage leagues={leagues} currentId={2} token="t" onOpen={onOpen} onChanged={() => {}} />);
    fireEvent.click(screen.getByRole('button', { name: 'Open league' }));
    expect(onOpen).toHaveBeenCalledWith(1);
  });

  it('says when there are no leagues', () => {
    render(<LeaguesPage leagues={[]} currentId={null} token="t" onOpen={() => {}} onChanged={() => {}} />);
    expect(screen.getByText(/no leagues yet/)).toBeInTheDocument();
  });
});
