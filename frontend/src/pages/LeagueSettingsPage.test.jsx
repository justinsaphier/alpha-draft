import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Outlet, Route, Routes } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../components/toast/ToastProvider.jsx';
import * as inviteService from '../services/inviteService.js';
import * as leagueService from '../services/leagueService.js';
import LocationProbe from '../test/LocationProbe.jsx';
import { currentLocation } from '../test/renderWithRouter.jsx';
import LeagueSettingsPage from './LeagueSettingsPage.jsx';

vi.mock('../services/leagueService.js');
vi.mock('../services/inviteService.js');

const ME = { id: 31, name: 'Owls', color: '#0ea5e9' };
const SUMMARY = {
  id: 3, name: 'Night Owls', status: 'REGISTRATION', leagueSize: 8, acceptedCount: 2, inviteCode: 'ABCD2345', isCommissioner: false,
  commissionerTeamName: 'Bulls', myTeam: ME, teams: [ME, { id: 32, name: 'Bulls', color: '#84cc16' }],
};
const player = (teamId, teamName, over) => ({ teamId, teamName, color: '#0ea5e9', ownerId: teamId, ownerName: `${teamName} Owner`, email: null, isCommissioner: false, ...over });
const VIEW = {
  id: 3, name: 'Night Owls', status: 'REGISTRATION', leagueSize: 8, draftAt: null, firstMonth: '2027-01', pickSeconds: 90, seasonMonths: 3,
  currentMonth: 0, monthLabels: ['Jan 2027', 'Feb 2027', 'Mar 2027'], inviteCode: 'ABCD2345',
  pending: [player(40, 'Hopefuls')], players: [player(31, 'Owls', { isCommissioner: true }), player(32, 'Bulls')],
  botCount: 0, missingPrices: [], prices: [], audit: [{ at: '2026-12-18T12:00:00Z', action: 'JOIN', detail: 'Bulls joined.' }],
};

const reloadLeagues = vi.fn().mockResolvedValue();

function renderPage({ section, canManage = false, myStatus = 'ACCEPTED' } = {}) {
  const league = { id: 3, name: 'Night Owls', myStatus };
  render(
    <MemoryRouter initialEntries={[`/leagues/3/settings${section ? `?section=${section}` : ''}`]} useTransitions={false}>
      <ToastProvider>
        <Routes>
          <Route element={<Outlet context={{ leagueId: 3, league, canManage, reloadLeagues }} />}>
            <Route path="/leagues/3/settings" element={<LeagueSettingsPage leagueId={3} token="t" />} />
          </Route>
          <Route path="*" element={null} />
        </Routes>
        <LocationProbe />
      </ToastProvider>
    </MemoryRouter>,
  );
}

const inDialog = () => within(screen.getByRole('alertdialog'));

describe('LeagueSettingsPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    leagueService.getLeague.mockResolvedValue(SUMMARY);
    leagueService.getManageView.mockResolvedValue(VIEW);
  });

  it('gives a player their team, the invite link and a way out, and nothing else', async () => {
    renderPage();
    expect(await screen.findByRole('heading', { name: 'Your team' })).toBeInTheDocument();
    expect(screen.getByLabelText('Invite link').value).toMatch(/\/join\/ABCD2345$/);
    expect(screen.getByRole('button', { name: 'Leave the league' })).toBeInTheDocument();
    expect(screen.queryByRole('navigation', { name: 'Settings sections' })).not.toBeInTheDocument();
    expect(leagueService.getManageView).not.toHaveBeenCalled();
  });

  it('renames your team', async () => {
    inviteService.updateMyTeam.mockResolvedValue({});
    renderPage();
    fireEvent.change(await screen.findByLabelText('Team name'), { target: { value: 'Barn Owls' } });
    fireEvent.click(screen.getByRole('radio', { name: 'Red' }));
    fireEvent.click(screen.getByRole('button', { name: 'Save team' }));
    expect(await screen.findByText('Team saved.')).toBeInTheDocument();
    expect(inviteService.updateMyTeam).toHaveBeenCalledWith(3, { name: 'Barn Owls', color: '#ef4444' }, 't');
    await waitFor(() => expect(reloadLeagues).toHaveBeenCalled());
  });

  it('leaves the league after asking', async () => {
    inviteService.leaveLeague.mockResolvedValue(null);
    renderPage();
    fireEvent.click(await screen.findByRole('button', { name: 'Leave the league' }));
    fireEvent.click(inDialog().getByRole('button', { name: 'Leave' }));
    await waitFor(() => expect(currentLocation()).toBe('/leagues'));
    expect(screen.getByText('You left Night Owls.')).toBeInTheDocument();
  });

  it('turns away someone who neither plays in the league nor runs it', () => {
    renderPage({ myStatus: null });
    expect(screen.getByRole('heading', { name: 'Settings are for the league’s players' })).toBeInTheDocument();
  });

  it('lets the commissioner accept a request and remove a player', async () => {
    leagueService.acceptTeam.mockResolvedValue(null);
    leagueService.removeTeam.mockResolvedValue(null);
    renderPage({ section: 'players', canManage: true });

    fireEvent.click(await screen.findByRole('button', { name: 'Accept Hopefuls' }));
    expect(await screen.findByText('Hopefuls is in.')).toBeInTheDocument();
    expect(leagueService.acceptTeam).toHaveBeenCalledWith(3, 40, 't');

    // The commissioner can't be removed.
    expect(screen.queryByRole('button', { name: 'Remove Owls' })).not.toBeInTheDocument();
    await waitFor(() => expect(screen.getByRole('button', { name: 'Remove Bulls' })).toBeEnabled());
    fireEvent.click(screen.getByRole('button', { name: 'Remove Bulls' }));
    expect(leagueService.removeTeam).not.toHaveBeenCalled();
    fireEvent.click(inDialog().getByRole('button', { name: 'Remove' }));
    expect(await screen.findByText('Bulls was removed.')).toBeInTheDocument();
    expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
  });

  it('keeps the dialog open with the reason when a change is refused', async () => {
    leagueService.transferCommissioner.mockRejectedValue(new Error('That player left.'));
    renderPage({ section: 'players', canManage: true });
    fireEvent.click(await screen.findByRole('button', { name: 'Make commissioner: Bulls' }));
    fireEvent.click(inDialog().getByRole('button', { name: 'Hand it over' }));
    expect(await inDialog().findByRole('alert')).toHaveTextContent('That player left.');
  });

  it('starts the draft only after spelling out what happens', async () => {
    leagueService.startDraftNow.mockResolvedValue(null);
    renderPage({ section: 'season', canManage: true });
    fireEvent.click(await screen.findByRole('button', { name: 'Start the draft' }));
    expect(inDialog().getByText(/2 players and 6 bot teams will draft/)).toBeInTheDocument();
    fireEvent.click(inDialog().getByRole('button', { name: 'Start the draft' }));
    await waitFor(() => expect(leagueService.startDraftNow).toHaveBeenCalledWith(3, 't'));
  });

  it('saves the league settings, and cannot shrink below the players already in', async () => {
    leagueService.updateLeagueSettings.mockResolvedValue(null);
    leagueService.getManageView.mockResolvedValue({ ...VIEW, players: Array.from({ length: 7 }, (_, i) => player(50 + i, `T${i}`)) });
    renderPage({ section: 'league', canManage: true });
    expect(await screen.findByRole('radio', { name: '6' })).toBeDisabled();
    fireEvent.change(screen.getByLabelText('Time per pick'), { target: { value: '120' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save settings' }));
    expect(await screen.findByText('Settings saved.')).toBeInTheDocument();
    expect(leagueService.updateLeagueSettings).toHaveBeenCalledWith(
      3,
      { name: 'Night Owls', leagueSize: 8, firstMonth: '2027-01', seasonMonths: 3, pickSeconds: 120, draftAt: null },
      't',
    );
  });

  it('deletes the league once its name is typed', async () => {
    leagueService.deleteLeague.mockResolvedValue(null);
    renderPage({ section: 'league', canManage: true });
    fireEvent.click(await screen.findByRole('button', { name: 'Delete the league' }));
    expect(inDialog().getByRole('button', { name: 'Delete for good' })).toBeDisabled();
    fireEvent.change(inDialog().getByRole('textbox'), { target: { value: 'Night Owls' } });
    fireEvent.click(inDialog().getByRole('button', { name: 'Delete for good' }));
    await waitFor(() => expect(currentLocation()).toBe('/leagues'));
    expect(leagueService.deleteLeague).toHaveBeenCalledWith(3, 'Night Owls', 't');
  });

  it('corrects a closing price and can undo one', async () => {
    const season = {
      ...VIEW, status: 'IN_SEASON', pending: [],
      prices: [{ ticker: 'AAPL', name: 'Apple', livePrice: 200, months: { '-1': { price: 190, manual: true } } }],
    };
    leagueService.getManageView.mockResolvedValue(season);
    leagueService.setClosePrice.mockResolvedValue(null);
    leagueService.clearClosePrice.mockResolvedValue(null);
    renderPage({ section: 'season', canManage: true });

    fireEvent.change(await screen.findByLabelText('Stock'), { target: { value: 'AAPL' } });
    fireEvent.change(screen.getByLabelText('When'), { target: { value: '0' } });
    fireEvent.change(screen.getByLabelText('Closing price ($)'), { target: { value: '201.5' } });
    fireEvent.click(screen.getByRole('button', { name: 'Save price' }));
    await waitFor(() => expect(leagueService.setClosePrice).toHaveBeenCalledWith(3, 'AAPL', 0, 201.5, 't'));

    const undo = screen.getByRole('button', { name: 'Undo the AAPL correction, Season start' });
    await waitFor(() => expect(undo).toBeEnabled());
    fireEvent.click(undo);
    await waitFor(() => expect(leagueService.clearClosePrice).toHaveBeenCalledWith(3, 'AAPL', -1, 't'));
  });

  it('opens on the players for a site admin without a team', async () => {
    leagueService.getLeague.mockResolvedValue({ ...SUMMARY, myTeam: null });
    renderPage({ canManage: true, myStatus: null });
    expect(await screen.findByRole('heading', { name: 'Join requests' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /^Players/ })).toHaveAttribute('aria-current', 'page');
    expect(screen.queryByRole('link', { name: 'Your team' })).not.toBeInTheDocument();
  });
});
