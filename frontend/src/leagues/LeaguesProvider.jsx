import useLeagues from '../hooks/useLeagues.js';
import { LeaguesContext } from './context.js';

// Loads the league list once for the whole app: the header's switcher, the league pages and the
// leagues page all read the same list with useLeagueList(), and reload() refreshes it for everyone.
// owner names the signed-in player (see useLeagues); it defaults to the token.
export function LeaguesProvider({ token, owner, children }) {
  const value = useLeagues(token, owner ?? token);
  return <LeaguesContext.Provider value={value}>{children}</LeaguesContext.Provider>;
}
