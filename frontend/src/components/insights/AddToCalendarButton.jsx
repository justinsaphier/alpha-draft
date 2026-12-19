import { calendarFileName, leagueCalendar, leagueDates } from '../../utils/leagueCalendar.js';
import { useToast } from '../toast/useToast.js';

// Downloads the league's coming dates as a calendar file, which phones and computers open in their
// calendar app. Renders nothing when no date is left, so it can sit anywhere.
//   league  a league card or summary: { id, name, status, draftAt, firstMonth, seasonMonths }
//   team    the player's team name (or { name }); without one the season's dates still work
//   events  which dates: 'draft', 'calls' and 'scored'; all of them by default
function AddToCalendarButton({ league, team, events, label = 'Add to calendar', className = 'button' }) {
  const toast = useToast();
  const origin = window.location.origin;
  const dates = leagueDates({ league, events, origin });
  if (dates.length === 0) return null;
  const teamName = typeof team === 'string' ? team : team?.name;

  function download() {
    const file = new Blob([leagueCalendar({ league, events, origin })], { type: 'text/calendar;charset=utf-8' });
    const url = URL.createObjectURL(file);
    const link = document.createElement('a');
    link.href = url;
    link.download = calendarFileName(league.name);
    document.body.append(link);
    link.click();
    link.remove();
    // Safari reads the file after the click returns.
    setTimeout(() => URL.revokeObjectURL(url), 10_000);
    toast.success(
      `${dates.length === 1 ? 'One date is' : `${dates.length} dates are`} ready${teamName ? ` for ${teamName}` : ''}. Open the downloaded file to add ${dates.length === 1 ? 'it' : 'them'} to your calendar.`,
    );
  }

  return (
    <button type="button" className={className} onClick={download}>
      <svg className="icon" viewBox="0 0 20 20" width="16" height="16" fill="none" stroke="currentColor" strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
        <path d="M3.5 5h13v11.5h-13zM3.5 8.5h13M7 3v3M13 3v3M10 10.5v4M8 12.5h4" />
      </svg>
      {label}
    </button>
  );
}

export default AddToCalendarButton;
