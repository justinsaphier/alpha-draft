import { fireEvent, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { currentLocation, renderWithRouter } from '../../test/renderWithRouter.jsx';
import MobileTabBar from './MobileTabBar.jsx';

const PLAYER = { token: 't', email: 'player@example.com', role: 'PLAYER', userId: 4 };

function renderTabBar({ route = '/leagues/3/calls', leagueId = 3, showSettings = false, session = PLAYER, onToggleTheme = () => {} } = {}) {
  return renderWithRouter(
    <MobileTabBar leagueId={leagueId} leagueName="Tulane Trading Club" showSettings={showSettings} theme="dark" onToggleTheme={onToggleTheme} />,
    { route, session },
  );
}

const tabBar = () => screen.getByRole('navigation', { name: 'Main' });
const moreButton = () => within(tabBar()).getByRole('button', { name: 'More' });

afterEach(() => {
  window.localStorage.clear();
});

describe('MobileTabBar', () => {
  it("shows the league's main sections, with the current one marked", () => {
    renderTabBar();

    const links = within(tabBar()).getAllByRole('link');
    expect(links.map((link) => link.textContent)).toEqual(['Home', 'Calls', 'Standings', 'Draft']);
    expect(links.map((link) => link.getAttribute('href'))).toEqual([
      '/leagues/3',
      '/leagues/3/calls',
      '/leagues/3/standings',
      '/leagues/3/draft',
    ]);
    expect(within(tabBar()).getByRole('link', { name: 'Calls' })).toHaveAttribute('aria-current', 'page');
    expect(moreButton()).toHaveAttribute('aria-expanded', 'false');
  });

  it('opens a "More" sheet with the rest, as a dialog that takes focus', () => {
    renderTabBar();

    fireEvent.click(moreButton());

    const sheet = screen.getByRole('dialog', { name: 'More' });
    expect(sheet).toHaveAttribute('aria-modal', 'true');
    expect(sheet).toHaveFocus();
    expect(moreButton()).toHaveAttribute('aria-expanded', 'true');
    expect(within(sheet).getByRole('link', { name: 'Stocks' })).toHaveAttribute('href', '/leagues/3/stocks');
    expect(within(sheet).getByRole('link', { name: 'Compare' })).toHaveAttribute('href', '/leagues/3/compare');
    expect(within(sheet).queryByRole('link', { name: 'Settings' })).not.toBeInTheDocument();
    expect(within(sheet).getByRole('link', { name: 'All leagues' })).toHaveAttribute('href', '/leagues');
    expect(within(sheet).getByRole('link', { name: 'Trophy room' })).toHaveAttribute('href', '/trophies');
    expect(within(sheet).queryByRole('link', { name: 'Site admin' })).not.toBeInTheDocument();
  });

  it('lists Settings for someone who can manage the league', () => {
    renderTabBar({ showSettings: true });
    fireEvent.click(moreButton());

    const sheet = screen.getByRole('dialog', { name: 'More' });
    expect(within(sheet).getByRole('link', { name: 'Settings' })).toHaveAttribute('href', '/leagues/3/settings');
  });

  it('closes on Escape and gives focus back to the More button', () => {
    renderTabBar();
    fireEvent.click(moreButton());

    fireEvent.keyDown(document, { key: 'Escape' });

    expect(screen.queryByRole('dialog', { name: 'More' })).not.toBeInTheDocument();
    expect(moreButton()).toHaveFocus();
  });

  it('closes with its close button', () => {
    renderTabBar();
    fireEvent.click(moreButton());

    fireEvent.click(screen.getByRole('button', { name: 'Close' }));

    expect(screen.queryByRole('dialog', { name: 'More' })).not.toBeInTheDocument();
  });

  it('keeps Tab inside the sheet', () => {
    renderTabBar();
    fireEvent.click(moreButton());
    const sheet = screen.getByRole('dialog', { name: 'More' });
    const close = within(sheet).getByRole('button', { name: 'Close' });
    const signOut = within(sheet).getByRole('button', { name: 'Sign out' });

    signOut.focus();
    fireEvent.keyDown(document, { key: 'Tab' });
    expect(close).toHaveFocus();
    fireEvent.keyDown(document, { key: 'Tab', shiftKey: true });
    expect(signOut).toHaveFocus();
  });

  it('follows a link and closes', () => {
    renderTabBar();
    fireEvent.click(moreButton());

    fireEvent.click(screen.getByRole('link', { name: 'Compare' }));

    expect(currentLocation()).toBe('/leagues/3/compare');
    expect(screen.queryByRole('dialog', { name: 'More' })).not.toBeInTheDocument();
    // Compare lives under More, so More is the active tab.
    expect(moreButton()).toHaveClass('is-active');
  });

  it('switches the theme and signs out from the sheet', () => {
    const onToggleTheme = vi.fn();
    renderTabBar({ onToggleTheme });
    fireEvent.click(moreButton());

    fireEvent.click(screen.getByRole('button', { name: 'Light theme' }));
    expect(onToggleTheme).toHaveBeenCalled();

    fireEvent.click(screen.getByRole('button', { name: 'Sign out' }));
    expect(currentLocation()).toBe('/');
    expect(window.localStorage.getItem('alphaDraft.session')).toBeNull();
  });

  it('offers the places that need no league when there is none to point at', () => {
    renderTabBar({ route: '/trophies', leagueId: null });

    const links = within(tabBar()).getAllByRole('link');
    expect(links.map((link) => link.textContent)).toEqual(['Leagues', 'Stocks', 'Trophies', 'Profile']);
    expect(within(tabBar()).getByRole('link', { name: 'Trophies' })).toHaveAttribute('aria-current', 'page');
  });

  it('shows the site admin link to admins', () => {
    renderTabBar({ session: { ...PLAYER, role: 'ADMIN' } });
    fireEvent.click(moreButton());

    expect(screen.getByRole('link', { name: 'Site admin' })).toHaveAttribute('href', '/admin');
  });
});
