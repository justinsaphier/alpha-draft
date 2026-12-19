import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router';
import LogSection from '../components/leagues/settings/LogSection.jsx';
import PlayersSection from '../components/leagues/settings/PlayersSection.jsx';
import SeasonSection from '../components/leagues/settings/SeasonSection.jsx';
import SettingsSection from '../components/leagues/settings/SettingsSection.jsx';
import TeamSection from '../components/leagues/settings/TeamSection.jsx';
import TradesSection from '../components/leagues/settings/TradesSection.jsx';
import { useToast } from '../components/toast/useToast.js';
import EmptyState from '../components/ui/EmptyState.jsx';
import ErrorState from '../components/ui/ErrorState.jsx';
import { PageSkeleton } from '../components/ui/Skeleton.jsx';
import { forgetLeague } from '../routes/lastLeague.js';
import { paths } from '../routes/paths.js';
import { useLeagueContext } from '../routes/useLeagueContext.js';
import { getLeague, getManageView } from '../services/leagueService.js';
import '../styles/leagues.css';

const TEAM = { id: 'team', label: 'Your team' };
// Only for whoever runs the league: its commissioner, or the site admin.
const MANAGER_SECTIONS = [
  { id: 'players', label: 'Players', Section: PlayersSection },
  { id: 'season', label: 'Draft & season', Section: SeasonSection },
  { id: 'league', label: 'League', Section: SettingsSection },
  { id: 'trades', label: 'Trade rules', Section: TradesSection },
  { id: 'log', label: 'Log', Section: LogSection },
];

// /leagues/:leagueId/settings. Every player finds their own team here; whoever runs the league also
// gets the commissioner's sections. The open section is in the address (?section=players).
function LeagueSettingsPage({ leagueId, token, onUnauthorized }) {
  const { league, canManage, reloadLeagues } = useLeagueContext();
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const toast = useToast();
  const isPlayer = league?.myStatus === 'ACCEPTED';
  const { summary, view, error, reload } = useSettings(leagueId, token, canManage);

  // Runs a change, says it worked, and shows the league as it is now. Throws if the change fails, so a
  // form or dialog can show why.
  const change = useCallback(
    async (action, message) => {
      const result = await action();
      toast.success(message);
      await Promise.all([reload(), reloadLeagues()]);
      return result;
    },
    [toast, reload, reloadLeagues],
  );

  // You left the league, or deleted it: there is nothing to stay here for.
  const goodbye = useCallback(
    async (message) => {
      forgetLeague(leagueId);
      navigate(paths.leagues(), { replace: true });
      toast.success(message);
      await reloadLeagues();
    },
    [leagueId, navigate, toast, reloadLeagues],
  );

  if (league && !isPlayer && !canManage) {
    return (
      <EmptyState
        as="h1"
        title="Settings are for the league’s players"
        action={
          <Link className="button" to={paths.leagueHome(leagueId)}>
            Back to the league
          </Link>
        }
      >
        You don’t have a team in {league.name}.
      </EmptyState>
    );
  }
  if (error && (!summary || (canManage && !view))) {
    return <ErrorState as="h1" title="Could not load the settings" message={error} onRetry={reload} />;
  }
  if (!summary || (canManage && !view)) {
    return <PageSkeleton label="Loading the settings…" />;
  }

  const sections = [...(summary.myTeam ? [TEAM] : []), ...(canManage ? MANAGER_SECTIONS : [])];
  const current = sections.find(({ id }) => id === params.get('section')) ?? sections[0];
  const waiting = view?.pending.length ?? 0;
  const { Section } = current;

  return (
    <div className="lg-settings">
      <header className="page-header">
        <h1>League settings</h1>
        <p className="lg-break">
          {summary.name}
          {summary.isCommissioner && ' · You’re the commissioner'}
          {!summary.isCommissioner && summary.commissionerTeamName && ` · Run by ${summary.commissionerTeamName}`}
        </p>
      </header>

      {sections.length > 1 && (
        <nav className="lg-tabs" aria-label="Settings sections">
          {sections.map(({ id, label }) => (
            <Link
              key={id}
              to={`${paths.leagueSettings(leagueId)}?section=${id}`}
              replace
              className={`lg-tabs__link${id === current.id ? ' is-current' : ''}`}
              aria-current={id === current.id ? 'page' : undefined}
            >
              {label}
              {id === 'players' && waiting > 0 && (
                <span className="lg-count">
                  {waiting}
                  {' '}<span className="sr-only">waiting to join</span>
                </span>
              )}
            </Link>
          ))}
        </nav>
      )}

      {current === TEAM ? (
        <TeamSection league={summary} token={token} onChange={change} onGone={goodbye} />
      ) : (
        <Section view={view} token={token} onChange={change} onGone={goodbye} onUnauthorized={onUnauthorized} />
      )}
    </div>
  );
}

async function loadSettings(leagueId, token, canManage) {
  try {
    const [summary, view] = await Promise.all([
      getLeague(leagueId, token),
      canManage ? getManageView(leagueId, token) : null,
    ]);
    return { leagueId, summary, view, error: null };
  } catch (err) {
    return { leagueId, error: err.message };
  }
}

// The league as its players see it and, for whoever runs it, the manager's view. After a failed
// reload the last answer stays on screen.
function useSettings(leagueId, token, canManage) {
  const [loaded, setLoaded] = useState({ leagueId: null });
  const keep = useCallback((next) => {
    setLoaded((current) => (next.error && current.leagueId === next.leagueId ? { ...current, ...next } : next));
  }, []);

  useEffect(() => {
    let cancelled = false;
    loadSettings(leagueId, token, canManage).then((next) => {
      if (!cancelled) keep(next);
    });
    return () => {
      cancelled = true;
    };
  }, [leagueId, token, canManage, keep]);
  const reload = useCallback(
    async () => keep(await loadSettings(leagueId, token, canManage)),
    [leagueId, token, canManage, keep],
  );

  const { summary = null, view = null, error = null } = loaded.leagueId === leagueId ? loaded : {};
  return { summary, view, error, reload };
}

export default LeagueSettingsPage;
