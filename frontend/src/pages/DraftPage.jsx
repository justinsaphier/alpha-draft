import { useCallback, useContext, useEffect, useMemo, useRef, useState } from 'react';
import { flushSync } from 'react-dom';
import { Link } from 'react-router';
import AlertSettings from '../components/draft/AlertSettings.jsx';
import AutodraftSwitch from '../components/draft/AutodraftSwitch.jsx';
import AvailableStocks from '../components/draft/AvailableStocks.jsx';
import ClockBar from '../components/draft/ClockBar.jsx';
import DraftBoard from '../components/draft/DraftBoard.jsx';
import { DraftPanels, DraftTabs } from '../components/draft/DraftPanels.jsx';
import DraftRecap from '../components/draft/DraftRecap.jsx';
import LobbyHeader from '../components/draft/LobbyHeader.jsx';
import LobbyTeams from '../components/draft/LobbyTeams.jsx';
import QueuePanel from '../components/draft/QueuePanel.jsx';
import RecentPicks from '../components/draft/RecentPicks.jsx';
import RosterPanel from '../components/draft/RosterPanel.jsx';
import StockDrawer from '../components/draft/StockDrawer.jsx';
import TurnBanner from '../components/draft/TurnBanner.jsx';
import { madePicks, roundOfSector } from '../components/draft/draftMath.js';
import useDraftQueue from '../components/draft/useDraftQueue.js';
import useDraftRoom from '../components/draft/useDraftRoom.js';
import useHeaderHeight from '../components/draft/useHeaderHeight.js';
import useStockPool from '../components/draft/useStockPool.js';
import useTurnAlerts from '../components/draft/useTurnAlerts.js';
import ConfirmDialog from '../components/leagues/ConfirmDialog.jsx';
import { useToast } from '../components/toast/useToast.js';
import EmptyState from '../components/ui/EmptyState.jsx';
import ErrorState from '../components/ui/ErrorState.jsx';
import { PageSkeleton } from '../components/ui/Skeleton.jsx';
import useLeague from '../hooks/useLeague.js';
import { LeaguesContext } from '../leagues/context.js';
import { paths } from '../routes/paths.js';
import { makePick, setAutodraft } from '../services/draftService.js';
import '../styles/draft.css';

const NO_PICKS = [];
const FIRST_VIEW = { search: '', sort: 'ticker', round: null, page: 0 };

// The draft room: a lobby before the draft, the live board during it, and every roster after it.
function DraftPage({ leagueId, token, onUnauthorized }) {
  const toast = useToast();
  const room = useDraftRoom(leagueId, token);
  const { summary, error: leagueError, refresh: refreshLeague } = useLeague(leagueId, token, onUnauthorized);
  const pool = useStockPool(token);
  const reloadLeagues = useContext(LeaguesContext)?.reload;
  const headerHeight = useHeaderHeight();
  const { draft } = room;
  const status = draft?.status;
  const isLive = status === 'DRAFTING';
  const isPlaying = draft?.myTeamId != null;
  const picks = draft?.picks ?? NO_PICKS;

  const [opened, setOpened] = useState(null); // the ticker in the drawer
  const [asked, setAsked] = useState(null); // { ticker, overall } waiting for "Draft it?"
  const [askAutodraft, setAskAutodraft] = useState(false);
  const [isSavingAuto, setIsSavingAuto] = useState(false);
  const [tab, setTab] = useState('stocks');
  const [view, setView] = useState(FIRST_VIEW);
  const searchRef = useRef(null);

  const onQueueFailed = useCallback((message) => toast.error(`Your queue was not saved. ${message}`), [toast]);
  const queue = useDraftQueue(leagueId, token, isPlaying && (isLive || status === 'REGISTRATION'), onQueueFailed);

  const rounds = draft?.rounds ?? NO_PICKS;
  const { taken, recent, mine, doneRounds } = useMemo(() => {
    const made = madePicks(picks);
    const own = picks.filter((p) => p.teamId === draft?.myTeamId);
    return {
      taken: new Map(made.map((p) => [p.ticker, p])),
      recent: made,
      mine: own,
      doneRounds: new Set(own.filter((p) => p.ticker).map((p) => p.round)),
    };
  }, [picks, draft?.myTeamId]);
  const roundOf = useCallback((ticker) => roundOfSector(rounds, pool.byTicker.get(ticker)?.sector), [rounds, pool.byTicker]);

  const turn = isLive ? (picks.find((p) => p.overall === draft.currentOverall) ?? null) : null;
  const myTurn = Boolean(isLive && draft.myTurn);
  const myNext = isLive ? (mine.find((p) => p.overall === draft.myNextOverall) ?? null) : null;
  const roundNumbered = (number) => rounds.find((r) => r.round === number) ?? null;
  const turnRound = myTurn && turn ? roundNumbered(turn.round) : null;
  const myRound = myNext ? roundNumbered(myNext.round) : null;

  // The server drops these too; leaving them out here as well means they go the moment the board changes.
  const queued = useMemo(
    () => queue.tickers.filter((t) => !taken.has(t) && !doneRounds.has(roundOf(t)?.round)),
    [queue.tickers, taken, doneRounds, roundOf],
  );
  const queuedSet = useMemo(() => new Set(queued), [queued]);

  const alerts = useTurnAlerts(
    myTurn ? turn?.overall : null,
    `Round ${turn?.round}: draft a ${turn?.spotLabel} stock${summary ? ` in ${summary.name}` : ''}.`,
  );

  // What changed since the last board: a queued stock that someone else took, or the draft ending.
  const before = useRef(null);
  useEffect(() => {
    if (!draft) return;
    const last = before.current;
    before.current = { status, count: taken.size, queued };
    if (!last) return;
    if (last.status !== status) {
      refreshLeague();
      reloadLeagues?.();
      if (status === 'DRAFTING') toast.info('The draft has started!');
      if (last.status === 'DRAFTING' && status === 'PRESEASON') toast.success('That’s the draft! Here is every roster.');
    }
    if (taken.size > last.count) {
      const lost = recent.slice(0, taken.size - last.count).filter((p) => p.teamId !== draft.myTeamId && last.queued.includes(p.ticker));
      if (lost.length === 1) toast.info(`${lost[0].teamName} took ${lost[0].ticker} from your queue.`);
      if (lost.length > 1) toast.info(`${lost.map((p) => p.ticker).join(', ')} were taken from your queue.`);
    }
  }, [draft, status, taken, recent, queued, refreshLeague, reloadLeagues, toast]);

  // In the lobby, teams come and go and the draft time may move.
  useEffect(() => {
    if (status !== 'REGISTRATION') return undefined;
    const timer = setInterval(() => {
      if (!document.hidden) refreshLeague();
    }, 20_000);
    return () => clearInterval(timer);
  }, [status, refreshLeague]);

  async function draftStock(ticker) {
    try {
      const next = await makePick(leagueId, ticker, token);
      setAsked(null);
      setOpened(null);
      setView(FIRST_VIEW);
      room.apply(next);
      toast.success(`${ticker} is yours.`);
    } catch (err) {
      room.refresh(); // Most likely the turn passed or the stock just went: show where things stand.
      throw err;
    }
  }

  function toggleQueued(ticker) {
    // From what is on screen, so stocks that are gone drop out of the saved queue too.
    queue.change(() => (queuedSet.has(ticker) ? queued.filter((t) => t !== ticker) : [...queued, ticker]));
  }

  async function saveAutodraft(enabled) {
    setIsSavingAuto(true);
    try {
      await setAutodraft(leagueId, enabled, token);
      await room.refresh();
      setAskAutodraft(false);
    } finally {
      setIsSavingAuto(false);
    }
  }

  function changeAutodraft(enabled) {
    if (enabled && myTurn) setAskAutodraft(true);
    else saveAutodraft(enabled).catch((err) => toast.error(err.message));
  }

  function browseRound() {
    flushSync(() => {
      setTab('stocks');
      setView(FIRST_VIEW);
    });
    searchRef.current?.focus({ preventScroll: true });
    searchRef.current?.scrollIntoView?.({ block: 'center' });
  }

  if (!draft) {
    return room.error ? (
      <ErrorState as="h1" title="Could not open the draft room" message={room.error} onRetry={room.refresh} />
    ) : (
      <PageSkeleton label="Opening the draft room…" />
    );
  }

  const isOver = !isLive && status !== 'REGISTRATION';
  if (isOver && !isPlaying && summary && !summary.canManage) {
    return (
      <EmptyState as="h1" title="The draft is over" action={<Link className="button" to={paths.standings(leagueId)}>See the standings</Link>}>
        Only players in this league can see who drafted what.
      </EmptyState>
    );
  }

  const askToDraft = (ticker) => setAsked({ ticker, overall: turn.overall });
  const autodraft = <AutodraftSwitch on={draft.myAutodraft} isSaving={isSavingAuto} onChange={changeAutodraft} />;
  const panels = {
    stocks: {
      id: 'stocks',
      tab: 'stocks',
      content: (
        <AvailableStocks
          pool={pool}
          rounds={rounds}
          taken={taken}
          myRound={myRound?.round}
          currentRound={turn?.round}
          doneRounds={doneRounds}
          view={view}
          onView={setView}
          queued={queuedSet}
          canQueue={isPlaying}
          turnRound={turnRound?.round ?? null}
          leagueId={leagueId}
          searchRef={searchRef}
          onOpen={setOpened}
          onQueue={toggleQueued}
          onDraft={askToDraft}
        />
      ),
    },
    queue: {
      id: 'queue',
      tab: 'queue',
      content: (
        <QueuePanel
          tickers={queued}
          queue={queue}
          byTicker={pool.byTicker}
          roundOf={roundOf}
          myRound={myRound}
          leagueId={leagueId}
          onOpen={setOpened}
        >
          {autodraft}
        </QueuePanel>
      ),
    },
    roster: {
      id: 'roster',
      tab: 'roster',
      content: (
        <RosterPanel
          picks={mine}
          rounds={rounds}
          byTicker={pool.byTicker}
          leagueId={leagueId}
          nextOverall={draft.myNextOverall}
          onOpen={setOpened}
        />
      ),
    },
    board: { id: 'board', tab: 'board', content: <DraftBoard draft={draft} leagueId={leagueId} onOpen={setOpened} /> },
    recent: {
      id: 'recent',
      tab: 'board',
      content: <RecentPicks picks={recent} leagueId={leagueId} byTicker={pool.byTicker} onOpen={setOpened} />,
    },
    teams: {
      id: 'teams',
      tab: 'teams',
      content: summary ? (
        <LobbyTeams summary={summary} teamsInRoom={draft.teamsInRoom} myTeamId={draft.myTeamId} leagueId={leagueId} />
      ) : (
        leagueError && <ErrorState title="Could not load the teams" message={leagueError} onRetry={refreshLeague} />
      ),
    },
  };
  const queueTab = { id: 'queue', label: queued.length > 0 ? `Queue (${queued.length})` : 'Queue' };

  const stock = opened ? pool.byTicker.get(opened) : null;
  const openedRound = opened ? roundOf(opened) : null;
  const canChoose = opened && !taken.has(opened) && (isLive || status === 'REGISTRATION');

  return (
    <div className="dr" style={{ '--dr-top': `${headerHeight}px` }}>
      {status === 'REGISTRATION' && (
        <>
          <LobbyHeader
            draft={draft}
            offset={room.offset}
            leagueId={leagueId}
            league={summary}
            canManage={Boolean(summary?.canManage)}
            request={summary?.myRequest}
          />
          {isPlaying && <AlertSettings alerts={alerts} />}
          <DraftTabs
            tab={tab}
            onTab={setTab}
            tabs={[{ id: 'stocks', label: 'Stocks' }, ...(isPlaying ? [queueTab] : []), { id: 'teams', label: 'Teams' }]}
          />
          <DraftPanels layout="lobby" tab={tab} panels={isPlaying ? [panels.stocks, panels.queue, panels.teams] : [panels.stocks, panels.teams]} />
        </>
      )}

      {isLive && (
        <>
          <ClockBar draft={draft} offset={room.offset}>
            <DraftTabs
              tab={tab}
              onTab={setTab}
              tabs={[
                { id: 'stocks', label: 'Available' },
                ...(isPlaying ? [queueTab] : []),
                { id: 'board', label: 'Board' },
                ...(isPlaying ? [{ id: 'roster', label: 'Roster' }] : []),
              ]}
            />
          </ClockBar>
          {turnRound && (
            <TurnBanner
              round={turnRound}
              favourites={queued.filter((t) => roundOf(t)?.round === turnRound.round).slice(0, 3)}
              onDraft={askToDraft}
              onBrowse={browseRound}
            />
          )}
          {isPlaying && <AlertSettings alerts={alerts} />}
          <DraftPanels
            layout={isPlaying ? 'live' : 'watch'}
            tab={tab}
            panels={
              isPlaying
                ? [panels.stocks, panels.queue, panels.roster, panels.recent, panels.board]
                : [panels.stocks, panels.recent, panels.board]
            }
          />
          <p className="sr-only" aria-live="polite">
            {recent.length > 0 && `${recent[0].teamName} drafted ${recent[0].ticker}. `}
            {myTurn ? 'It’s your pick.' : `${draft.onTheClock} is on the clock.`}
          </p>
        </>
      )}

      {isOver && (
        <>
          <DraftRecap
            draft={draft}
            leagueId={leagueId}
            byTicker={pool.byTicker}
            canManage={Boolean(summary?.canManage)}
            onOpen={setOpened}
          />
          <section className="panel dr-panel dr-panel--board is-current">{panels.board.content}</section>
        </>
      )}

      {opened && (
        <StockDrawer
          key={opened}
          ticker={opened}
          stock={stock}
          round={openedRound}
          leagueId={leagueId}
          token={token}
          pick={taken.get(opened) ?? null}
          isQueued={queuedSet.has(opened)}
          onQueue={canChoose && isPlaying && !doneRounds.has(openedRound?.round) ? toggleQueued : null}
          onDraft={canChoose && turnRound && openedRound?.round === turnRound.round ? draftStock : null}
          onClose={() => setOpened(null)}
        />
      )}
      {asked && turnRound && asked.overall === turn.overall && (
        <ConfirmDialog
          title={`Draft ${asked.ticker}?`}
          confirmLabel={`Draft ${asked.ticker}`}
          onConfirm={() => draftStock(asked.ticker).catch((err) => {
            // The dialog may be gone by now (the turn passed), so the reason goes in a toast.
            setAsked(null);
            toast.error(err.message);
          })}
          onCancel={() => setAsked(null)}
        >
          <p>
            <strong>{pool.byTicker.get(asked.ticker)?.name ?? asked.ticker}</strong> fills your {turnRound.label} spot. A pick can’t be
            undone.
          </p>
        </ConfirmDialog>
      )}
      {askAutodraft && myTurn && (
        <ConfirmDialog
          title="Turn on autodraft?"
          confirmLabel="Turn it on"
          onConfirm={() => saveAutodraft(true)}
          onCancel={() => setAskAutodraft(false)}
        >
          <p>You’re on the clock, so your pick is made right away.</p>
        </ConfirmDialog>
      )}
    </div>
  );
}

export default DraftPage;
