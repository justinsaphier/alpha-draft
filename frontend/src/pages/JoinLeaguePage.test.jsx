import { fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { LeaguesContext } from '../leagues/context.js';
import { ApiError } from '../services/apiError.js';
import { peekReturnTo } from '../routes/returnTo.js';
import { joinByInvite, previewInvite } from '../services/inviteService.js';
import { renderWithRouter } from '../test/renderWithRouter.jsx';
import JoinLeaguePage from './JoinLeaguePage.jsx';

vi.mock('../services/inviteService.js', () => ({ previewInvite: vi.fn(), joinByInvite: vi.fn() }));

const INVITE = {
  leagueId: 12, name: 'Night Owls', status: 'REGISTRATION', leagueSize: 8, seatsLeft: 7, firstMonth: '2027-01', seasonMonths: 3,
  draftAt: null, pickSeconds: 90, commissionerTeamName: 'Owls', teams: [{ name: 'Owls', color: '#0ea5e9' }], myStatus: null,
};
const PLAYER = { token: 't', email: 'a@example.com', role: 'PLAYER', userId: 4 };
const reload = vi.fn().mockResolvedValue();

const renderPage = (session) =>
  renderWithRouter(
    <LeaguesContext.Provider value={{ leagues: [], reload }}>
      <JoinLeaguePage />
    </LeaguesContext.Provider>,
    { route: '/join/ABCD2345', path: '/join/:inviteCode', session },
  );

describe('JoinLeaguePage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    previewInvite.mockResolvedValue(INVITE);
  });
  afterEach(() => {
    window.localStorage.clear();
    window.sessionStorage.clear();
  });

  it('shows a visitor the league and the sign-up form', async () => {
    renderPage();
    expect(await screen.findByRole('heading', { level: 1, name: 'You’re invited to Night Owls' })).toBeInTheDocument();
    expect(screen.getByText('January 2027 to March 2027 (3 months)')).toBeInTheDocument();
    expect(screen.getByText('7 of 8')).toBeInTheDocument();
    expect(screen.getByRole('form', { name: 'Create account' })).toBeInTheDocument();
  });

  it('joins with a name and the first free color', async () => {
    joinByInvite.mockResolvedValue({ id: 12, name: 'Night Owls' });
    renderPage(PLAYER);
    fireEvent.change(await screen.findByLabelText('Team name'), { target: { value: 'Bulls' } });
    fireEvent.click(screen.getByRole('button', { name: 'Join the league' }));

    expect(await screen.findByText('You’re in. Welcome to Night Owls!')).toBeInTheDocument();
    expect(joinByInvite).toHaveBeenCalledWith('ABCD2345', { teamName: 'Bulls', teamColor: '#84cc16' }, 't');
    expect(reload).toHaveBeenCalled();
    expect(screen.getByTestId('location')).toHaveTextContent('/leagues/12');
  });

  it('shows the league is full when the last seat goes while joining', async () => {
    joinByInvite.mockRejectedValue(new ApiError(409, 'This league is full.'));
    renderPage(PLAYER);
    fireEvent.change(await screen.findByLabelText('Team name'), { target: { value: 'Bulls' } });
    previewInvite.mockResolvedValue({ ...INVITE, seatsLeft: 0 });
    fireEvent.click(screen.getByRole('button', { name: 'Join the league' }));
    expect(await screen.findByRole('heading', { name: 'This league is full' })).toBeInTheDocument();
  });

  it('keeps the form when only the team name is taken', async () => {
    joinByInvite.mockRejectedValue(new ApiError(409, 'Another team is called Owls.'));
    renderPage(PLAYER);
    fireEvent.change(await screen.findByLabelText('Team name'), { target: { value: 'Owls' } });
    fireEvent.click(screen.getByRole('button', { name: 'Join the league' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Another team is called Owls.');
    await waitFor(() => expect(previewInvite).toHaveBeenCalledTimes(2));
    expect(screen.getByLabelText('Team name')).toHaveValue('Owls');
  });

  it.each([
    [{ myStatus: 'ACCEPTED' }, 'You’re already in', 'Go to the league', '/leagues/12'],
    [{ status: 'DRAFTING' }, 'The draft has already started', 'Start your own league', '/leagues/new'],
    [{ seatsLeft: 0 }, 'This league is full', 'Start your own league', '/leagues/new'],
  ])('explains %o', async (change, title, link, href) => {
    previewInvite.mockResolvedValue({ ...INVITE, ...change });
    renderPage(PLAYER);
    expect(await screen.findByRole('heading', { name: title })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: link })).toHaveAttribute('href', href);
  });

  it('says so when the link does not work', async () => {
    previewInvite.mockRejectedValue(new ApiError(404, 'No such invite.'));
    renderPage();
    expect(await screen.findByRole('heading', { name: 'This invite link doesn’t work' })).toBeInTheDocument();
    await waitFor(() => expect(peekReturnTo()).toBeNull()); // so signing in does not come back here
  });

  it('can try again after a failure', async () => {
    previewInvite.mockRejectedValueOnce(new ApiError(500, 'Something went wrong.'));
    renderPage(PLAYER);
    fireEvent.click(await screen.findByRole('button', { name: /try again/i }));
    expect(await screen.findByRole('heading', { name: 'You’re invited to Night Owls' })).toBeInTheDocument();
  });
});
