import { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router';
import { useAuth } from '../auth/useAuth.js';
import InviteLink from '../components/leagues/InviteLink.jsx';
import { LeagueFields, ScheduleFields } from '../components/leagues/ScheduleFields.jsx';
import {
  draftTime,
  fromLocalInput,
  leagueErrors,
  monthCount,
  pickTimerLabel,
  scheduleErrors,
  seasonSpan,
  teamErrors,
  upcomingMonths,
} from '../components/leagues/schedule.js';
import TeamFields from '../components/leagues/TeamFields.jsx';
import { TEAM_COLORS } from '../constants/teamColors.js';
import { useLeagueList } from '../leagues/useLeagueList.js';
import { paths } from '../routes/paths.js';
import { startLeague } from '../services/inviteService.js';
import '../styles/leagues.css';

const STEPS = [
  { id: 'league', label: 'League', title: 'Name your league', check: leagueErrors },
  { id: 'schedule', label: 'Schedule', title: 'Pick your season', check: scheduleErrors },
  { id: 'team', label: 'Your team', title: 'Set up your team', check: teamErrors },
  { id: 'review', label: 'Review', title: 'Check and create', check: () => ({}) },
];

// What has been filled in so far, kept for this tab so a refresh or a trip to another page loses nothing.
const DRAFT_KEY = 'alphaDraft.newLeague';

function blankForm() {
  return {
    name: '',
    leagueSize: 8,
    firstMonth: upcomingMonths()[0],
    seasonMonths: 3,
    pickSeconds: 90,
    scheduleDraft: false,
    draftAt: '',
    teamName: '',
    teamColor: TEAM_COLORS[0].value,
  };
}

function readDraft() {
  const blank = blankForm();
  try {
    const saved = { ...blank, ...JSON.parse(window.sessionStorage.getItem(DRAFT_KEY)) };
    return saved.firstMonth < blank.firstMonth ? { ...saved, firstMonth: blank.firstMonth } : saved;
  } catch {
    return blank;
  }
}

function saveDraft(form) {
  try {
    if (form) window.sessionStorage.setItem(DRAFT_KEY, JSON.stringify(form));
    else window.sessionStorage.removeItem(DRAFT_KEY);
  } catch {
    // Storage blocked: the form still works, it just won't survive a refresh.
  }
}

// /leagues/new: four short steps, each with its own address (?step=schedule) so Back goes one step
// back, then an invite link to share. The created league travels in the history entry, so the
// invite screen survives a refresh too.
function CreateLeaguePage() {
  const { state } = useLocation();
  return state?.created ? <InviteFriends league={state.created} /> : <CreateLeague />;
}

function CreateLeague() {
  const { token } = useAuth();
  const { reload } = useLeagueList();
  const navigate = useNavigate();
  const [params, setParams] = useSearchParams();
  const [form, setForm] = useState(readDraft);
  const [errors, setErrors] = useState({});
  const [problem, setProblem] = useState(null);
  const [busy, setBusy] = useState(false);
  const headingRef = useRef(null);

  // A step opened by its address shows only once the steps before it are filled in.
  const wanted = Math.max(0, STEPS.findIndex(({ id }) => id === params.get('step')));
  const unfinished = STEPS.findIndex(({ check }) => Object.keys(check(form)).length > 0);
  const index = unfinished === -1 ? wanted : Math.min(wanted, unfinished);
  const step = STEPS[index];

  useEffect(() => saveDraft(form), [form]);

  const shown = useRef(index);
  useEffect(() => {
    if (shown.current === index) return;
    shown.current = index;
    window.scrollTo(0, 0);
    headingRef.current?.focus();
  }, [index]);

  function change(patch) {
    setForm((current) => ({ ...current, ...patch }));
    setErrors({});
    setProblem(null);
  }

  function goTo(id) {
    setErrors({});
    setParams(id === STEPS[0].id ? {} : { step: id });
  }

  async function submit(event) {
    event.preventDefault();
    const found = step.check(form);
    setErrors(found);
    if (Object.keys(found).length > 0) return;
    if (index < STEPS.length - 1) {
      goTo(STEPS[index + 1].id);
      return;
    }
    setBusy(true);
    setProblem(null);
    try {
      const { id, name, inviteCode } = await startLeague(
        {
          name: form.name.trim(),
          leagueSize: Number(form.leagueSize),
          firstMonth: form.firstMonth,
          seasonMonths: Number(form.seasonMonths),
          pickSeconds: Number(form.pickSeconds),
          draftAt: form.scheduleDraft ? fromLocalInput(form.draftAt) : null,
          teamName: form.teamName.trim(),
          teamColor: form.teamColor,
        },
        token,
      );
      saveDraft(null);
      reload();
      navigate(paths.newLeague(), { replace: true, state: { created: { id, name, inviteCode } } });
    } catch (err) {
      setProblem(err.message);
      setBusy(false);
    }
  }

  return (
    <div className="lg-narrow">
      <header className="page-header">
        <h1>Create a league</h1>
        <p>You’ll run it as the commissioner, and play in it too.</p>
      </header>

      <ol className="lg-steps" aria-label="Steps">
        {STEPS.map(({ id, label }, i) => (
          <li key={id} className={i === index ? 'is-current' : i < index ? 'is-done' : ''}>
            {i < index ? (
              <button type="button" className="lg-steps__link" onClick={() => goTo(id)}>
                <span className="lg-steps__number" aria-hidden="true">
                  ✓
                </span>
                <span className="lg-steps__label">{label}</span>
                <span className="sr-only">(done, go back to it)</span>
              </button>
            ) : (
              <span className="lg-steps__link" aria-current={i === index ? 'step' : undefined}>
                <span className="lg-steps__number" aria-hidden="true">
                  {i + 1}
                </span>
                <span className="lg-steps__label">{label}</span>
              </span>
            )}
          </li>
        ))}
      </ol>

      <form className="panel lg-form" onSubmit={submit} noValidate aria-labelledby="create-step-title">
        <h2 id="create-step-title" ref={headingRef} tabIndex={-1} className="lg-title">
          {step.title}
        </h2>
        {step.id === 'league' && <LeagueFields values={form} errors={errors} onChange={change} />}
        {step.id === 'schedule' && <ScheduleFields values={form} errors={errors} onChange={change} />}
        {step.id === 'team' && (
          <TeamFields name={form.teamName} color={form.teamColor} error={errors.teamName} onChange={change} />
        )}
        {step.id === 'review' && <Review form={form} onEdit={goTo} />}
        {problem && (
          <p className="notice notice--error" role="alert">
            {problem}
          </p>
        )}
        <div className="lg-form__foot">
          {index > 0 ? (
            <button type="button" className="button" disabled={busy} onClick={() => goTo(STEPS[index - 1].id)}>
              Back
            </button>
          ) : (
            <Link className="button" to={paths.leagues()}>
              Cancel
            </Link>
          )}
          <button type="submit" className="button button--primary" disabled={busy}>
            {step.id !== 'review' && 'Continue'}
            {step.id === 'review' && (busy ? 'Creating…' : 'Create league')}
          </button>
        </div>
      </form>
    </div>
  );
}

function Review({ form, onEdit }) {
  const rows = [
    { step: 'league', term: 'League', value: `${form.name.trim()}, ${form.leagueSize} teams` },
    {
      step: 'schedule',
      term: 'Season',
      value: `${seasonSpan(form.firstMonth, form.seasonMonths)} (${monthCount(form.seasonMonths)})`,
    },
    {
      step: 'schedule',
      term: 'Draft',
      value: `${form.scheduleDraft ? draftTime(fromLocalInput(form.draftAt)) : 'When you start it'}, ${pickTimerLabel(form.pickSeconds)} per pick`,
    },
    { step: 'team', term: 'Your team', value: form.teamName.trim(), color: form.teamColor },
  ];
  return (
    <>
      <dl className="lg-facts">
        {rows.map(({ step, term, value, color }) => (
          <div key={term}>
            <dt>{term}</dt>
            <dd>
              {color && <span className="dot" style={{ background: color }} aria-hidden="true" />}
              {value}
            </dd>
            <button type="button" className="text-link" onClick={() => onEdit(step)}>
              Change{' '}<span className="sr-only">{term.toLowerCase()}</span>
            </button>
          </div>
        ))}
      </dl>
      <p className="muted small">You can change all of this until the draft starts.</p>
    </>
  );
}

function InviteFriends({ league }) {
  return (
    <div className="lg-narrow">
      <section className="panel lg-form lg-celebrate">
        <p className="eyebrow">You’re the commissioner</p>
        <h1>{league.name} is ready. Invite your friends.</h1>
        <p className="muted">Anyone with this link joins straight away, with no approval needed.</p>
        <InviteLink code={league.inviteCode} leagueName={league.name} />
        <div className="lg-form__foot">
          <Link className="button button--primary" to={paths.leagueHome(league.id)}>
            Go to your league
          </Link>
        </div>
        <p className="muted small">The link is always in the league’s settings.</p>
      </section>
    </div>
  );
}

export default CreateLeaguePage;
