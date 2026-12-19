import { fireEvent, screen, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { LeaguesProvider } from '../../leagues/LeaguesProvider.jsx';
import * as leagueService from '../../services/leagueService.js';
import { currentLocation, renderWithRouter } from '../../test/renderWithRouter.jsx';
import LeagueSwitcher from './LeagueSwitcher.jsx';

vi.mock('../../services/leagueService.js', () => ({
  listLeagues: vi.fn(),
}));

const LEAGUES = [
  { id: 5, name: 'Open League', status: 'REGISTRATION', myStatus: null, myTeamName: null },
  { id: 8, name: 'Pending League', status: 'REGISTRATION', myStatus: 'PENDING', myTeamName: 'Hopefuls' },
  { id: 3, name: 'Tulane Trading Club', status: 'IN_SEASON', myStatus: 'ACCEPTED', myTeamName: 'Moat Builders' },
  { id: 4, name: 'Summer Cup', status: 'DRAFTING', myStatus: 'ACCEPTED', myTeamName: 'Bulls' },
];

function renderSwitcher({ route = '/leagues/3/standings', leagueId = 3 } = {}) {
  return renderWithRouter(
    <LeaguesProvider token="t">
      <LeagueSwitcher leagueId={leagueId} />
    </LeaguesProvider>,
    { route },
  );
}

const switcherButton = () => screen.getByRole('button', { name: /Switch league|Choose a league/ });

beforeEach(() => {
  leagueService.listLeagues.mockResolvedValue(LEAGUES);
});

afterEach(() => {
  vi.clearAllMocks();
});

describe('LeagueSwitcher', () => {
  it('shows the league you are in and where its season stands', async () => {
    renderSwitcher();

    const button = await screen.findByRole('button', { name: 'League: Tulane Trading Club. Switch league' });
    expect(button).toHaveTextContent('In season');
    expect(button).toHaveAttribute('aria-expanded', 'false');
  });

  it('lists your leagues first: the ones you play in, then pending requests', async () => {
    renderSwitcher();
    fireEvent.click(await screen.findByRole('button', { name: /Switch league/ }));

    expect(switcherButton()).toHaveAttribute('aria-expanded', 'true');
    const mine = screen.getByRole('list', { name: 'My leagues' });
    const names = within(mine)
      .getAllByRole('link')
      .map((link) => link.textContent);
    expect(names).toEqual([
      'Tulane Trading ClubMoat Builders · In season',
      'Summer CupBulls · Drafting',
      'Pending LeagueRequest pending',
    ]);
    expect(within(mine).getByRole('link', { name: /Tulane Trading Club/ })).toHaveAttribute('aria-current', 'true');
    // A league you are not in is not one of "my leagues".
    expect(within(mine).queryByText('Open League')).not.toBeInTheDocument();
  });

  it('keeps you on the same section when you switch league', async () => {
    renderSwitcher({ route: '/leagues/3/standings' });
    fireEvent.click(await screen.findByRole('button', { name: /Switch league/ }));

    const summerCup = screen.getByRole('link', { name: /Summer Cup/ });
    expect(summerCup).toHaveAttribute('href', '/leagues/4/standings');
    fireEvent.click(summerCup);

    expect(currentLocation()).toBe('/leagues/4/standings');
    expect(screen.queryByRole('list', { name: 'My leagues' })).not.toBeInTheDocument();
  });

  it('links to all leagues and to creating one', async () => {
    renderSwitcher();
    fireEvent.click(await screen.findByRole('button', { name: /Switch league/ }));

    expect(screen.getByRole('link', { name: 'All leagues' })).toHaveAttribute('href', '/leagues');
    expect(screen.getByRole('link', { name: 'Create a league' })).toHaveAttribute('href', '/leagues/new');
  });

  it('closes on Escape and puts focus back on its button', async () => {
    renderSwitcher();
    const button = await screen.findByRole('button', { name: /Switch league/ });
    fireEvent.click(button);
    screen.getByRole('link', { name: /Summer Cup/ }).focus();

    fireEvent.keyDown(document, { key: 'Escape' });

    expect(screen.queryByRole('list', { name: 'My leagues' })).not.toBeInTheDocument();
    expect(button).toHaveFocus();
  });

  it('closes when you click elsewhere', async () => {
    renderSwitcher();
    fireEvent.click(await screen.findByRole('button', { name: /Switch league/ }));

    fireEvent.pointerDown(document.body);

    expect(screen.queryByRole('list', { name: 'My leagues' })).not.toBeInTheDocument();
  });

  it('moves through the leagues with the arrow keys', async () => {
    renderSwitcher();
    fireEvent.click(await screen.findByRole('button', { name: /Switch league/ }));
    const first = screen.getByRole('link', { name: /Tulane Trading Club/ });
    first.focus();

    fireEvent.keyDown(first, { key: 'ArrowDown' });
    expect(screen.getByRole('link', { name: /Summer Cup/ })).toHaveFocus();
    fireEvent.keyDown(document.activeElement, { key: 'End' });
    expect(screen.getByRole('link', { name: 'Create a league' })).toHaveFocus();
    fireEvent.keyDown(document.activeElement, { key: 'ArrowDown' });
    expect(first).toHaveFocus();
  });

  it('invites a player in no league to find or start one', async () => {
    leagueService.listLeagues.mockResolvedValue([LEAGUES[0]]);
    renderSwitcher({ route: '/leagues', leagueId: null });

    fireEvent.click(await screen.findByRole('button', { name: 'Choose a league' }));

    expect(await screen.findByText(/You’re not in a league yet/)).toBeInTheDocument();
  });
});
