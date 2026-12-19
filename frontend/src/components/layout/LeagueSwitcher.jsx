import { Link, useLocation } from 'react-router';
import { leagueStatusLabel, myLeagues } from '../../leagues/status.js';
import { useLeagueList } from '../../leagues/useLeagueList.js';
import { paths, switchLeaguePath } from '../../routes/paths.js';
import Icon from './Icon.jsx';
import { usePopover } from './usePopover.js';

// What a league row says under its name: your team and the season stage, or a pending request.
function leagueMeta(league) {
  if (league.myStatus === 'PENDING') return 'Request pending';
  return [league.myTeamName, leagueStatusLabel(league.status)].filter(Boolean).join(' · ');
}

// The header's league picker: the league you are in, and a menu with your leagues first, then
// "All leagues" and "Create a league". Picking a league keeps you on the same section
// (standings stay standings), as on a fantasy football site.
function LeagueSwitcher({ leagueId }) {
  const { leagues, isLoading, error } = useLeagueList();
  const { pathname } = useLocation();
  const { isOpen, close, rootRef, buttonProps, panelProps } = usePopover();
  const current = leagueId == null ? null : (leagues.find((league) => league.id === leagueId) ?? null);
  const mine = myLeagues(leagues);

  let name = 'Your leagues';
  if (current) name = current.name;
  else if (leagueId != null && isLoading) name = 'Loading…';

  return (
    <div className="switcher" ref={rootRef}>
      <button
        {...buttonProps}
        className="switcher__button"
        aria-label={current ? `League: ${current.name}. Switch league` : 'Choose a league'}
      >
        <span className="switcher__text">
          <span className="switcher__kicker">{current ? leagueStatusLabel(current.status) : 'League'}</span>
          <span className="switcher__name">{name}</span>
        </span>
        <Icon name="chevronDown" size={16} className="switcher__chevron" />
      </button>

      {isOpen && (
        <div {...panelProps} className="popover switcher__panel">
          <p className="popover__heading" id={`${panelProps.id}-mine`}>
            My leagues
          </p>
          {mine.length > 0 ? (
            <ul className="popover__list" aria-labelledby={`${panelProps.id}-mine`}>
              {mine.map((league) => {
                const isCurrent = league.id === leagueId;
                return (
                  <li key={league.id}>
                    <Link
                      className={`switcher__item${isCurrent ? ' is-current' : ''}`}
                      to={switchLeaguePath(pathname, league.id)}
                      aria-current={isCurrent ? 'true' : undefined}
                      onClick={() => close()}
                    >
                      <span className="switcher__item-text">
                        <span className="switcher__item-name">{league.name}</span>
                        <span className="switcher__item-meta">{leagueMeta(league)}</span>
                      </span>
                      {isCurrent && <Icon name="check" size={16} className="switcher__check" />}
                    </Link>
                  </li>
                );
              })}
            </ul>
          ) : (
            <p className="popover__empty">
              {isLoading && 'Loading your leagues…'}
              {!isLoading && error && 'Your leagues could not be loaded. Try again in a moment.'}
              {!isLoading && !error && 'You’re not in a league yet. Find one to join, or start your own.'}
            </p>
          )}
          <div className="popover__footer">
            <Link className="popover__action" to={paths.leagues()} onClick={() => close()}>
              <Icon name="leagues" size={16} /> All leagues
            </Link>
            <Link className="popover__action" to={paths.newLeague()} onClick={() => close()}>
              <Icon name="plus" size={16} /> Create a league
            </Link>
          </div>
        </div>
      )}
    </div>
  );
}

export default LeagueSwitcher;
