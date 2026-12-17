import { useContext } from 'react';
import { LeaguesContext } from './context.js';

// { leagues, isLoading, error, reload } for the signed-in player. Each league is a card from
// GET /leagues: { id, name, status, myStatus, myTeamName, leagueSize, seasonMonths, ... }.
export function useLeagueList() {
  const context = useContext(LeaguesContext);
  if (!context) {
    throw new Error('useLeagueList must be used inside a LeaguesProvider');
  }
  return context;
}
