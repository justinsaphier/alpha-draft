import { useOutletContext } from 'react-router';

// What every page under /leagues/:leagueId gets from LeagueLayout:
//   leagueId       the league's id, a number
//   league         its card from GET /leagues ({ name, status, myStatus, ... }); null until loaded
//   token          the signed-in player's token, for the service calls
//   onUnauthorized call on a 401 to sign the player out (api.js already does it for every request)
//   canManage      true when the player may change the league's settings
//   reloadLeagues  reloads the league list after a change (joined, renamed, deleted)
export function useLeagueContext() {
  const context = useOutletContext();
  if (!context || !('leagueId' in context)) {
    throw new Error('useLeagueContext must be used on a page under /leagues/:leagueId');
  }
  return context;
}
