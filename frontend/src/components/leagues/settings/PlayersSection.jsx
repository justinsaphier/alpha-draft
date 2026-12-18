import { useState } from 'react';
import { Link } from 'react-router';
import { paths } from '../../../routes/paths.js';
import { acceptTeam, makeNewInvite, rejectTeam, removeTeam, transferCommissioner } from '../../../services/leagueService.js';
import { useToast } from '../../toast/useToast.js';
import ConfirmDialog from '../ConfirmDialog.jsx';
import InviteLink from '../InviteLink.jsx';

// Who plays: requests to answer, the players already in, the invite link, and handing the league over.
// view is the manager's view from GET /leagues/{id}/manage.
function PlayersSection({ view, token, onChange }) {
  const toast = useToast();
  const [busy, setBusy] = useState(false);
  // The question on screen: { kind: 'remove' | 'transfer', player } or { kind: 'invite' }.
  const [asking, setAsking] = useState(null);
  const signUpsOpen = view.status === 'REGISTRATION';
  const isFull = view.players.length >= view.leagueSize;
  const hasCommissioner = view.players.some(({ isCommissioner }) => isCommissioner);

  async function answer(action, message) {
    setBusy(true);
    try {
      await onChange(action, message);
    } catch (err) {
      toast.error(err.message);
    } finally {
      setBusy(false);
    }
  }

  // Closes the dialog as soon as the change is made: the page behind it, where the toast is read
  // out, is unreachable until then.
  const confirmed = (action, message) => () =>
    onChange(async () => {
      await action();
      setAsking(null);
    }, message);

  return (
    <div className="lg-stack">
      {signUpsOpen && (
        <section className="panel" aria-labelledby="requests-title">
          <h2 id="requests-title">Join requests</h2>
          {view.pending.length === 0 && <p className="muted">No one is waiting.</p>}
          {view.pending.length > 0 && isFull && (
            <p className="notice">The league is full. Raise its size or remove a team to let someone in.</p>
          )}
          {view.pending.length > 0 && (
            <ul className="lg-people">
              {view.pending.map((player) => (
                <li key={player.teamId}>
                  <Person player={player} />
                  <div className="lg-people__actions">
                    <button
                      type="button"
                      className="button button--primary"
                      disabled={busy || isFull}
                      onClick={() =>
                        answer(() => acceptTeam(view.id, player.teamId, token), `${player.teamName} is in.`)
                      }
                    >
                      Accept{' '}<span className="sr-only">{player.teamName}</span>
                    </button>
                    <button
                      type="button"
                      className="button"
                      disabled={busy}
                      onClick={() =>
                        answer(() => rejectTeam(view.id, player.teamId, token), `${player.teamName} was turned down.`)
                      }
                    >
                      Decline{' '}<span className="sr-only">{player.teamName}</span>
                    </button>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </section>
      )}

      <section className="panel" aria-labelledby="players-title">
        <h2 id="players-title">
          Players ({view.players.length} of {view.leagueSize})
        </h2>
        {view.players.length === 0 && <p className="muted">No one has joined yet.</p>}
        <ul className="lg-people">
          {view.players.map((player) => (
            <li key={player.teamId}>
              <Person player={player} leagueId={view.id} />
              {!player.isCommissioner && (
                <div className="lg-people__actions">
                  <button
                    type="button"
                    className="button button--quiet"
                    disabled={busy}
                    onClick={() => setAsking({ kind: 'transfer', player })}
                  >
                    Make commissioner<span className="sr-only">: {player.teamName}</span>
                  </button>
                  {signUpsOpen && (
                    <button
                      type="button"
                      className="button button--danger"
                      disabled={busy}
                      onClick={() => setAsking({ kind: 'remove', player })}
                    >
                      Remove{' '}<span className="sr-only">{player.teamName}</span>
                    </button>
                  )}
                </div>
              )}
            </li>
          ))}
        </ul>
        <p className="muted small">
          {signUpsOpen
            ? 'Bot teams fill the empty seats when the draft starts.'
            : `${view.botCount} bot ${view.botCount === 1 ? 'team plays' : 'teams play'} too. Teams are fixed once the draft starts.`}
        </p>
      </section>

      {signUpsOpen && (
        <section className="panel" aria-labelledby="link-title">
          <h2 id="link-title">Invite link</h2>
          <InviteLink code={view.inviteCode} leagueName={view.name} />
          <div className="actions">
            <button type="button" className="button button--quiet" onClick={() => setAsking({ kind: 'invite' })}>
              Make a new link
            </button>
          </div>
        </section>
      )}

      {asking?.kind === 'remove' && (
        <ConfirmDialog
          title={`Remove ${asking.player.teamName}?`}
          confirmLabel="Remove"
          danger
          onConfirm={confirmed(
            () => removeTeam(view.id, asking.player.teamId, token),
            `${asking.player.teamName} was removed.`,
          )}
          onCancel={() => setAsking(null)}
        >
          <p>Their seat opens up. They could come back with the invite link, so make a new link to keep them out.</p>
        </ConfirmDialog>
      )}
      {asking?.kind === 'transfer' && (
        <ConfirmDialog
          title={`Make ${asking.player.teamName} the commissioner?`}
          confirmLabel="Hand it over"
          onConfirm={confirmed(
            () => transferCommissioner(view.id, asking.player.teamId, token),
            `${asking.player.teamName} now runs the league.`,
          )}
          onCancel={() => setAsking(null)}
        >
          <p>
            {hasCommissioner
              ? 'They take over the settings, the draft and the season. The current commissioner keeps their team but can’t undo this.'
              : 'They will run the settings, the draft and the season.'}
          </p>
        </ConfirmDialog>
      )}
      {asking?.kind === 'invite' && (
        <ConfirmDialog
          title="Make a new invite link?"
          confirmLabel="Make a new link"
          onConfirm={confirmed(() => makeNewInvite(view.id, token), 'New invite link ready.')}
          onCancel={() => setAsking(null)}
        >
          <p>The current link stops working straight away. Players already in the league stay.</p>
        </ConfirmDialog>
      )}
    </div>
  );
}

// A team and the person behind it. The email is there only when the site admin is looking.
function Person({ player, leagueId }) {
  return (
    <div className="lg-person">
      <span className="dot" style={{ background: player.color }} aria-hidden="true" />
      <div className="lg-person__text">
        <p className="strong lg-break">
          {leagueId == null ? player.teamName : <Link to={paths.team(leagueId, player.teamId)}>{player.teamName}</Link>}
          {player.isCommissioner && <span className="badge">Commissioner</span>}
        </p>
        <p className="muted small lg-break">
          {player.ownerId == null ? 'Account removed' : <Link to={paths.user(player.ownerId)}>{player.ownerName}</Link>}
          {player.email && ` · ${player.email}`}
        </p>
      </div>
    </div>
  );
}

export default PlayersSection;
