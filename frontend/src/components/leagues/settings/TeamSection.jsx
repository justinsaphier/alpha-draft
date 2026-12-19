import { useState } from 'react';
import { Link } from 'react-router';
import { paths } from '../../../routes/paths.js';
import { leaveLeague, updateMyTeam } from '../../../services/inviteService.js';
import ConfirmDialog from '../ConfirmDialog.jsx';
import InviteLink from '../InviteLink.jsx';
import { teamErrors } from '../schedule.js';
import TeamFields from '../TeamFields.jsx';

// What every player can do: name and color their team, invite friends, and leave before the draft.
// league is the summary from GET /leagues/{id}.
function TeamSection({ league, token, onChange, onGone }) {
  const signUpsOpen = league.status === 'REGISTRATION';
  const seatsLeft = league.leagueSize - league.acceptedCount;
  return (
    <div className="lg-stack">
      <TeamPanel league={league} token={token} onChange={onChange} />
      {signUpsOpen && league.inviteCode && (
        <section className="panel" aria-labelledby="invite-title">
          <h2 id="invite-title">Invite friends</h2>
          <p className="muted">
            {seatsLeft > 0
              ? `${seatsLeft} ${seatsLeft === 1 ? 'seat is' : 'seats are'} open. Anyone with the link joins straight away.`
              : 'Every seat is taken, so the link won’t let anyone in until there is room.'}
          </p>
          <InviteLink code={league.inviteCode} leagueName={league.name} />
        </section>
      )}
      {signUpsOpen && <LeavePanel league={league} token={token} onGone={onGone} />}
    </div>
  );
}

function TeamPanel({ league, token, onChange }) {
  const { myTeam } = league;
  const [team, setTeam] = useState({ teamName: myTeam.name, teamColor: myTeam.color });
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);
  const taken = league.teams.filter(({ id }) => id !== myTeam.id).map(({ color }) => color);
  const changed = team.teamName.trim() !== myTeam.name || team.teamColor !== myTeam.color;

  async function save(event) {
    event.preventDefault();
    const missing = teamErrors(team).teamName;
    if (missing) {
      setError(missing);
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await onChange(() => updateMyTeam(league.id, { name: team.teamName.trim(), color: team.teamColor }, token), 'Team saved.');
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  if (league.status === 'COMPLETE') {
    return (
      <section className="panel" aria-labelledby="team-title">
        <h2 id="team-title">Your team</h2>
        <p>
          <span className="dot" style={{ background: myTeam.color }} aria-hidden="true" />
          <Link to={paths.team(league.id, myTeam.id)}>{myTeam.name}</Link>
        </p>
        <p className="muted small">The season is over, so team names are final.</p>
      </section>
    );
  }
  return (
    <section className="panel" aria-labelledby="team-title">
      <h2 id="team-title">Your team</h2>
      <form className="lg-form" onSubmit={save} noValidate>
        <TeamFields
          name={team.teamName}
          color={team.teamColor}
          taken={taken}
          error={error}
          onChange={(patch) => {
            setTeam((current) => ({ ...current, ...patch }));
            setError(null);
          }}
        />
        <div className="actions">
          <button type="submit" className="button button--primary" disabled={busy || !changed}>
            {busy ? 'Saving…' : 'Save team'}
          </button>
        </div>
      </form>
    </section>
  );
}

function LeavePanel({ league, token, onGone }) {
  const [asking, setAsking] = useState(false);

  async function leave() {
    await leaveLeague(league.id, token);
    await onGone(`You left ${league.name}.`);
  }

  return (
    <section className="panel" aria-labelledby="leave-title">
      <h2 id="leave-title">Leave the league</h2>
      {league.isCommissioner ? (
        <p className="muted">
          You run this league, so make someone else the commissioner first, under{' '}
          <Link to={`${paths.leagueSettings(league.id)}?section=players`}>Players</Link>.
        </p>
      ) : (
        <>
          <p className="muted">You can leave until the draft starts. Your seat opens up for someone else.</p>
          <div className="actions">
            <button type="button" className="button button--danger" onClick={() => setAsking(true)}>
              Leave the league
            </button>
          </div>
        </>
      )}
      {asking && (
        <ConfirmDialog
          title={`Leave ${league.name}?`}
          confirmLabel="Leave"
          danger
          onConfirm={leave}
          onCancel={() => setAsking(false)}
        >
          <p>{league.myTeam.name} gives up its seat. You need an invite link, or the commissioner’s approval, to come back.</p>
        </ConfirmDialog>
      )}
    </section>
  );
}

export default TeamSection;
