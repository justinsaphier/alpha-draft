import { useState } from 'react';
import { getLeagueOverview } from '../services/inviteService.js';
import usePolling from './usePolling.js';

// What this league needs from you (GET /leagues/overview), or null while loading and for someone
// without a team. A failed load keeps the last answer.
export default function useLeagueOverview(leagueId, token, ms) {
  const [rows, setRows] = useState([]);
  async function load() {
    try {
      setRows((await getLeagueOverview(token)) ?? []);
    } catch {
      // The page works without it; the next round tries again.
    }
  }
  usePolling(load, ms);
  return rows.find((row) => row.leagueId === leagueId) ?? null;
}
