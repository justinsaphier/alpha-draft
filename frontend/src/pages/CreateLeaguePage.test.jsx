import { fireEvent, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { upcomingMonths } from '../components/leagues/schedule.js';
import { LeaguesContext } from '../leagues/context.js';
import { startLeague } from '../services/inviteService.js';
import { currentLocation, renderWithRouter } from '../test/renderWithRouter.jsx';
import CreateLeaguePage from './CreateLeaguePage.jsx';

vi.mock('../services/inviteService.js', () => ({ startLeague: vi.fn() }));

const reload = vi.fn();
const renderPage = (route = '/leagues/new') =>
  renderWithRouter(
    <LeaguesContext.Provider value={{ leagues: [], reload }}>
      <CreateLeaguePage />
    </LeaguesContext.Provider>,
    { route, session: { token: 't', email: 'a@example.com', role: 'PLAYER', userId: 4 } },
  );
const next = () => fireEvent.click(screen.getByRole('button', { name: 'Continue' }));
const type = (label, value) => fireEvent.change(screen.getByLabelText(label), { target: { value } });

function fillIn() {
  type('League name', 'Night Owls');
  fireEvent.click(screen.getByRole('radio', { name: '6' }));
  next();
  next();
  type('Team name', 'Owl Capital');
  next();
}

describe('CreateLeaguePage', () => {
  beforeEach(() => {
    window.scrollTo = vi.fn();
    vi.clearAllMocks();
  });
  afterEach(() => {
    window.sessionStorage.clear();
    window.localStorage.clear();
  });

  it('walks through the steps, creates the league and shows its invite link', async () => {
    startLeague.mockResolvedValue({ id: 9, name: 'Night Owls', inviteCode: 'ABCD2345' });
    renderPage();
    fillIn();

    expect(currentLocation()).toBe('/leagues/new?step=review');
    expect(screen.getByRole('heading', { name: 'Check and create' })).toHaveFocus();
    expect(screen.getByText('Night Owls, 6 teams')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Create league' }));

    expect(await screen.findByRole('heading', { name: /Night Owls is ready/ })).toBeInTheDocument();
    expect(startLeague).toHaveBeenCalledWith(
      {
        name: 'Night Owls', leagueSize: 6, firstMonth: upcomingMonths()[0], seasonMonths: 3, pickSeconds: 90, draftAt: null,
        teamName: 'Owl Capital', teamColor: '#0ea5e9',
      },
      't',
    );
    expect(reload).toHaveBeenCalled();
    expect(screen.getByLabelText('Invite link')).toHaveValue(`${window.location.origin}/join/ABCD2345`);
    expect(screen.getByRole('link', { name: 'Go to your league' })).toHaveAttribute('href', '/leagues/9');
    expect(window.sessionStorage.getItem('alphaDraft.newLeague')).toBeNull();
  });

  it('asks for a name before going on', () => {
    renderPage();
    next();
    expect(screen.getByRole('alert')).toHaveTextContent('Give your league a name.');
    expect(screen.getByLabelText('League name')).toBeInvalid();
  });

  it('shows the first unfinished step when a later one is opened by its address', () => {
    renderPage('/leagues/new?step=review');
    expect(screen.getByRole('heading', { name: 'Name your league' })).toBeInTheDocument();
  });

  it('keeps what was typed after a refresh', () => {
    const { unmount } = renderPage();
    type('League name', 'Night Owls');
    unmount();
    renderPage();
    expect(screen.getByLabelText('League name')).toHaveValue('Night Owls');
  });

  it('shows why a league could not be created and keeps the form', async () => {
    startLeague.mockRejectedValue(new Error('Choose a later month.'));
    renderPage();
    fillIn();
    fireEvent.click(screen.getByRole('button', { name: 'Create league' }));
    await waitFor(() => expect(screen.getByRole('alert')).toHaveTextContent('Choose a later month.'));
    expect(screen.getByRole('button', { name: 'Create league' })).toBeEnabled();
  });
});
