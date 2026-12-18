import { afterEach, describe, expect, it } from 'vitest';
import { forgetLeague, readLastLeagueId, rememberLeague } from './lastLeague.js';
import { leagueIdFromPath, parseId, paths, switchLeaguePath } from './paths.js';
import { clearReturnTo, isInvitePath, peekReturnTo, rememberReturnTo } from './returnTo.js';
import { pageTitle } from './usePageTitle.js';

afterEach(() => {
  window.localStorage.clear();
  window.sessionStorage.clear();
});

describe('paths', () => {
  it('builds every global address', () => {
    expect(paths.home()).toBe('/');
    expect(paths.leagues()).toBe('/leagues');
    expect(paths.newLeague()).toBe('/leagues/new');
    expect(paths.join('abc123')).toBe('/join/abc123');
    expect(paths.profile()).toBe('/profile');
    expect(paths.user(9)).toBe('/users/9');
    expect(paths.trophies()).toBe('/trophies');
    expect(paths.allStocks()).toBe('/stocks');
    expect(paths.admin()).toBe('/admin');
    expect(paths.admin(3)).toBe('/admin?league=3');
    expect(paths.resetPassword('t0k3n')).toBe('/reset-password?token=t0k3n');
  });

  it('builds every address inside a league', () => {
    expect(paths.leagueHome(3)).toBe('/leagues/3');
    expect(paths.calls(3)).toBe('/leagues/3/calls');
    expect(paths.standings(3)).toBe('/leagues/3/standings');
    expect(paths.draft(3)).toBe('/leagues/3/draft');
    expect(paths.stocks(3)).toBe('/leagues/3/stocks');
    expect(paths.stock(3, 'AAPL')).toBe('/leagues/3/stocks/AAPL');
    expect(paths.team(3, 12)).toBe('/leagues/3/teams/12');
    expect(paths.compare(3)).toBe('/leagues/3/compare');
    expect(paths.leagueSettings(3)).toBe('/leagues/3/settings');
    expect(paths.trades(3)).toBe('/leagues/3/trades');
    expect(paths.proposeTrade(3)).toBe('/leagues/3/trades/new');
    expect(paths.proposeTrade(3, 12)).toBe('/leagues/3/trades/new?with=12');
    expect(paths.moves(3)).toBe('/leagues/3/moves');
    expect(paths.moves(3, 'BRK.B')).toBe('/leagues/3/moves?add=BRK.B');
    expect(paths.transactions(3)).toBe('/leagues/3/transactions');
    expect(paths.recap(3)).toBe('/leagues/3/recap');
    expect(paths.recap(3, 2)).toBe('/leagues/3/recap/2');
    expect(paths.powerRankings(3)).toBe('/leagues/3/power-rankings');
    expect(paths.howToPlay()).toBe('/how-to-play');
  });

  it('encodes values, so a ticker or invite code can never break out of its segment', () => {
    expect(paths.stock(3, 'BRK/B')).toBe('/leagues/3/stocks/BRK%2FB');
    expect(paths.join('a b?c')).toBe('/join/a%20b%3Fc');
    expect(paths.resetPassword('a+b=')).toBe('/reset-password?token=a%2Bb%3D');
  });
});

describe('parseId', () => {
  it('reads positive whole numbers only', () => {
    expect(parseId('3')).toBe(3);
    expect(parseId(42)).toBe(42);
    expect(parseId('0')).toBeNull();
    expect(parseId('-1')).toBeNull();
    expect(parseId('03')).toBeNull();
    expect(parseId('new')).toBeNull();
    expect(parseId('3abc')).toBeNull();
    expect(parseId(undefined)).toBeNull();
  });
});

describe('leagueIdFromPath', () => {
  it('finds the league a path is about', () => {
    expect(leagueIdFromPath('/leagues/3')).toBe(3);
    expect(leagueIdFromPath('/leagues/3/draft')).toBe(3);
    expect(leagueIdFromPath('/leagues/new')).toBeNull();
    expect(leagueIdFromPath('/leagues')).toBeNull();
    expect(leagueIdFromPath('/profile')).toBeNull();
  });
});

describe('switchLeaguePath', () => {
  it('keeps the same section in the other league', () => {
    expect(switchLeaguePath('/leagues/3/standings', 7)).toBe('/leagues/7/standings');
    expect(switchLeaguePath('/leagues/3/draft', 7)).toBe('/leagues/7/draft');
    expect(switchLeaguePath('/leagues/3/settings', 7)).toBe('/leagues/7/settings');
  });

  it('goes to the nearest list from a page about one team or stock', () => {
    expect(switchLeaguePath('/leagues/3/teams/12', 7)).toBe('/leagues/7/standings');
    expect(switchLeaguePath('/leagues/3/stocks/AAPL', 7)).toBe('/leagues/7/stocks');
  });

  it("goes to the league's home from anywhere else", () => {
    expect(switchLeaguePath('/leagues/3', 7)).toBe('/leagues/7');
    expect(switchLeaguePath('/profile', 7)).toBe('/leagues/7');
    expect(switchLeaguePath('/leagues/3/nope', 7)).toBe('/leagues/7');
  });
});

describe('returnTo', () => {
  it('remembers a page to come back to after signing in', () => {
    rememberReturnTo('/leagues/3/draft?x=1');
    expect(peekReturnTo()).toBe('/leagues/3/draft?x=1');
    clearReturnTo();
    expect(peekReturnTo()).toBeNull();
  });

  it('refuses addresses outside the app and pages not worth returning to', () => {
    rememberReturnTo('https://evil.example/');
    rememberReturnTo('//evil.example/path');
    rememberReturnTo('/\\evil.example');
    rememberReturnTo('/');
    rememberReturnTo('/reset-password?token=abc');
    expect(peekReturnTo()).toBeNull();
  });

  it('spots invite links', () => {
    expect(isInvitePath('/join/abc')).toBe(true);
    expect(isInvitePath('/leagues/3')).toBe(false);
    expect(isInvitePath(null)).toBe(false);
  });
});

describe('lastLeague', () => {
  it('remembers the league last opened', () => {
    expect(readLastLeagueId()).toBeNull();
    rememberLeague(5);
    expect(readLastLeagueId()).toBe(5);
  });

  it('forgets a league only when it is the remembered one', () => {
    rememberLeague(5);
    forgetLeague(6);
    expect(readLastLeagueId()).toBe(5);
    forgetLeague(5);
    expect(readLastLeagueId()).toBeNull();
  });

  it('ignores a stored value that is not a league id', () => {
    window.localStorage.setItem('alphaDraft.leagueId', 'abc');
    expect(readLastLeagueId()).toBeNull();
  });
});

describe('pageTitle', () => {
  it('joins the parts with the app name last, skipping empty ones', () => {
    expect(pageTitle('Draft room', 'Tulane Trading Club')).toBe('Draft room · Tulane Trading Club · Alpha Draft');
    expect(pageTitle(undefined, 'Tulane Trading Club')).toBe('Tulane Trading Club · Alpha Draft');
    expect(pageTitle()).toBe('Alpha Draft');
  });
});
