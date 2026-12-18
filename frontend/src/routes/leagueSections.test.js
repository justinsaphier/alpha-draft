import { describe, expect, it } from 'vitest';
import { canManageLeague, canOpenSettings, leagueSectionOf, leagueSections } from './leagueSections.js';

describe('leagueSectionOf', () => {
  it('names the section a league address is in', () => {
    expect(leagueSectionOf('/leagues/3')).toBe('home');
    expect(leagueSectionOf('/leagues/3/')).toBe('home');
    expect(leagueSectionOf('/leagues/3/calls')).toBe('calls');
    expect(leagueSectionOf('/leagues/3/standings')).toBe('standings');
    expect(leagueSectionOf('/leagues/3/stocks/AAPL')).toBe('stocks');
    expect(leagueSectionOf('/leagues/3/settings')).toBe('settings');
  });

  it('counts a team page as part of the standings', () => {
    expect(leagueSectionOf('/leagues/3/teams/12')).toBe('standings');
  });

  it('gives null outside a league or for an unknown section', () => {
    expect(leagueSectionOf('/leagues')).toBeNull();
    expect(leagueSectionOf('/leagues/new')).toBeNull();
    expect(leagueSectionOf('/profile')).toBeNull();
    expect(leagueSectionOf('/leagues/3/nope')).toBeNull();
  });
});

describe('leagueSections', () => {
  it('lists Settings only for someone who may open them', () => {
    expect(leagueSections(false).map((s) => s.id)).toEqual(['home', 'calls', 'standings', 'draft', 'stocks', 'trades', 'compare']);
    expect(leagueSections(true).map((s) => s.id)).toContain('settings');
  });

  it('links each section inside the league', () => {
    const [home, calls] = leagueSections(false);
    expect(home.to(3)).toBe('/leagues/3');
    expect(calls.to(3)).toBe('/leagues/3/calls');
  });
});

describe('canOpenSettings', () => {
  it('is for the league’s players and whoever runs it', () => {
    expect(canOpenSettings({ myStatus: 'ACCEPTED', canManage: false }, false)).toBe(true);
    expect(canOpenSettings({ myStatus: null, canManage: true }, false)).toBe(true);
    expect(canOpenSettings({ myStatus: null }, true)).toBe(true);
    expect(canOpenSettings({ myStatus: 'PENDING', canManage: false }, false)).toBe(false);
    expect(canOpenSettings(null, false)).toBe(false);
  });
});

describe('canManageLeague', () => {
  it('lets the site admin manage any league', () => {
    expect(canManageLeague(null, true)).toBe(true);
  });

  it('lets a commissioner manage theirs', () => {
    expect(canManageLeague({ canManage: true }, false)).toBe(true);
    expect(canManageLeague({ canManage: false }, false)).toBe(false);
    expect(canManageLeague(null, false)).toBe(false);
  });
});
