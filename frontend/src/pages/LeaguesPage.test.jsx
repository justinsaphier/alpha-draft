import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as inviteService from '../services/inviteService.js';
import * as leagueService from '../services/leagueService.js';
import { currentLocation, renderWithRouter } from '../test/renderWithRouter.jsx';
import LeaguesPage from './LeaguesPage.jsx';

vi.mock('../services/leagueService.js', () => ({ joinLeague: vi.fn() }));
vi.mock('../services/inviteService.js', () => ({ getLeagueOverview: vi.fn(), leaveLeague: vi.fn() }));

const card = (over) => ({
  leagueSize: 8, seasonMonths: 3, firstMonth: '2027-01', acceptedCount: 5, myStatus: null, myTeamName: null, champion: null, draftAt: null, ...over,
});
const OPEN = card({ id: 1, name: 'Open League', status: 'REGISTRATION', commissionerTeamName: 'Owls' });
const DRAFTING = card({ id: 2, name: 'Draft Night', status: 'DRAFTING', myStatus: 'ACCEPTED', myTeamName: 'Bulls' });
const PENDING = card({ id: 3, name: 'Asked League', status: 'REGISTRATION', myStatus: 'PENDING', myTeamName: 'Hopefuls' });
const ELSEWHERE = card({ id: 4, name: 'Other Season', status: 'IN_SEASON' });

function renderPage(leagues, onChanged = vi.fn().mockResolvedValue()) {
  renderWithRouter(<LeaguesPage leagues={leagues} currentId={2} token="t" onChanged={onChanged} />, { route: '/leagues' });
  return onChanged;
}

describe('LeaguesPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    inviteService.getLeagueOverview.mockResolvedValue([]);
    inviteService.leaveLeague.mockResolvedValue(null);
  });

  it('says it is your pick and leads to the draft room', async () => {
    inviteService.getLeagueOverview.mockResolvedValue([{ leagueId: 2, myTurn: true }]);
    renderPage([OPEN, DRAFTING]);

    expect(await screen.findByText('It’s your pick!')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Make your pick: Draft Night' })).toHaveAttribute('href', '/leagues/2/draft');
  });

  it('still lists your leagues when the overview fails', async () => {
    inviteService.getLeagueOverview.mockRejectedValue(new Error('down'));
    renderPage([DRAFTING]);
    expect(await screen.findByText('The draft is on')).toBeInTheDocument();
  });

  it('asks to join an open league and reloads the list', async () => {
    leagueService.joinLeague.mockResolvedValue({});
    const onChanged = renderPage([OPEN]);

    fireEvent.click(screen.getByRole('button', { name: 'Ask to join Open League' }));
    fireEvent.change(screen.getByLabelText('Team name for Open League'), { target: { value: ' Rookies ' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send request' }));

    await waitFor(() => expect(onChanged).toHaveBeenCalled());
    expect(leagueService.joinLeague).toHaveBeenCalledWith(1, 'Rookies', 't');
  });

  it('takes back a request after asking', async () => {
    const onChanged = renderPage([PENDING]);
    fireEvent.click(screen.getByRole('button', { name: 'Take back the request to join Asked League' }));
    fireEvent.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: 'Take it back' }));

    await waitFor(() => expect(onChanged).toHaveBeenCalled());
    expect(inviteService.leaveLeague).toHaveBeenCalledWith(3, 't');
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
  });

  it('opens an invite from a pasted link', () => {
    renderPage([]);
    fireEvent.click(screen.getByRole('button', { name: 'Open invite' }));
    expect(screen.getByRole('alert')).toHaveTextContent('Paste the invite link');

    fireEvent.change(screen.getByLabelText('Invite link or code'), { target: { value: 'https://x.test/join/ABCD2345' } });
    fireEvent.click(screen.getByRole('button', { name: 'Open invite' }));
    expect(currentLocation()).toBe('/join/ABCD2345');
  });

  it('offers a way to start when you are in no league, and still lists the others', () => {
    renderPage([ELSEWHERE]);
    expect(screen.getByText('You’re not in a league yet')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Start your own' })).toHaveAttribute('href', '/leagues/new');
    expect(screen.getByRole('link', { name: 'Other Season', hidden: true })).toHaveAttribute('href', '/leagues/4');
  });
});
