package com.alphadraft.skeleton.league;

import com.alphadraft.skeleton.notification.NotificationCenter;
import com.alphadraft.skeleton.notification.NotificationType;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

// The words of every league email. Each names the league, since a player can be in several, and links to
// the page where the player can act. Only human teams are emailed; bots have no address.
// NotificationCenter decides whether and when the email goes: the player's choices, and how
// long to leave between two emails of a kind.
@Component
public class LeagueNotifications {

    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("EEEE, MMMM d 'at' h:mm a 'ET'", Locale.US).withZone(ZoneId.of("America/New_York"));

    // From this pick timer up, a draft is slow: players drop in for their turn instead of sitting in the
    // draft room, so every turn gets its own email.
    static final int SLOW_DRAFT_PICK_SECONDS = 3600;

    private final NotificationCenter center;

    public LeagueNotifications(NotificationCenter center) {
        this.center = center;
    }

    // ---- Draft -------------------------------------------------------------------------------------

    // Sent once for each draft time, so moving the draft sends a new reminder.
    public void draftStartsSoon(String leagueName, Team team, Instant draftAt) {
        toPlayer(team, NotificationType.DRAFT, leagueName + ": your draft starts soon",
                "The draft in " + leagueName + " starts on " + WHEN.format(draftAt) + ".\n\n"
                        + "Have a favourite in mind for each of the six spots. If you miss a pick, one is made for you."
                        + button("Open the draft room", team, "/draft"),
                "draft:" + team.getId() + ":" + draftAt.getEpochSecond());
    }

    public void draftStarted(String leagueName, List<Team> teams) {
        for (Team team : teams) {
            toPlayer(team, NotificationType.DRAFT, leagueName + ": the draft has started",
                    "The snake draft in " + leagueName + " is under way. When it is your turn, you have until the pick timer "
                            + "runs out to choose a stock for " + team.getName() + ". Can't stay? Put stocks in your draft "
                            + "queue or turn on autodraft, and your picks are made for you."
                            + button("Open the draft room", team, "/draft"), null);
        }
    }

    // pickId is the draft pick the player is on the clock for. A fast draft would fill an inbox, so it
    // sends one email a day; a slow one sends one for each turn.
    public void yourPick(String leagueName, Team team, String spotLabel, int pickSeconds, long pickId) {
        String subject = leagueName + ": your draft pick";
        String body = "You are on the clock in " + leagueName + ". Choose a stock for " + spotLabel + " within "
                + clock(pickSeconds) + ".";
        String button = button("Make your pick", team, "/draft");
        if (pickSeconds >= SLOW_DRAFT_PICK_SECONDS) {
            if (reachable(team)) {
                center.tellEveryTime(team.getOwnerEmail(), NotificationType.YOUR_PICK, subject, body + button, "turn:" + pickId);
            }
            return;
        }
        toPlayer(team, NotificationType.YOUR_PICK, subject,
                body + "\n\nWe send at most one email a day about a draft this quick, so keep the draft room open." + button, null);
    }

    public void autoPicked(String leagueName, Team team, String ticker) {
        toPlayer(team, NotificationType.YOUR_PICK, leagueName + ": your draft pick was made for you",
                "Your pick ran out of time, so " + ticker + " was drafted for " + team.getName() + "."
                        + button("Open the draft room", team, "/draft"), null);
    }

    // ---- Season ------------------------------------------------------------------------------------

    // Sent once a month, the day before the calls lock, to a player who has not sent theirs.
    public void callsDue(String leagueName, Team team, String monthLabel, int month) {
        toPlayer(team, NotificationType.CALLS_DUE, leagueName + ": your " + monthLabel + " calls are due",
                team.getName() + " has not sent its " + monthLabel + " calls in " + leagueName
                        + ", and they lock when the month starts.\n\nChoose long or short for each stock, and put 2x on one. "
                        + (month == 0 ? "If you do nothing, every stock counts as long."
                                : "If you do nothing, last month's calls are used again.")
                        + button("Set your calls", team, "/calls"), "calls:" + team.getId() + ":" + month);
    }

    public void monthScored(String leagueName, Team team, String monthLabel, double points, int rank, int teams,
                            String nextLabel) {
        String next = nextLabel == null ? "That was the last month of the season."
                : "Calls for " + nextLabel + " are open. Send them before the month starts.";
        toPlayer(team, NotificationType.MONTH_SCORED, leagueName + ": " + monthLabel + " is scored",
                team.getName() + " scored " + signed(points) + " points in " + monthLabel + " and is " + ordinal(rank)
                        + " of " + teams + " in " + leagueName + ".\n\n" + next
                        + button("See the standings", team, "/standings"), null);
    }

    public void leagueWon(String leagueName, Team team, double points) {
        toPlayer(team, NotificationType.LEAGUE_WON, "You won " + leagueName + "!",
                team.getName() + " finished first in " + leagueName + " with " + signed(points)
                        + " points. The trophy is on your profile."
                        + button("See the final standings", team, "/standings"), null);
    }

    // ---- Membership --------------------------------------------------------------------------------

    // Call after a commissioner or admin accepts a team's request to join.
    public void joinAccepted(String leagueName, Team team) {
        toPlayer(team, NotificationType.LEAGUE_JOINED, "You are in: " + leagueName,
                team.getName() + " has a place in " + leagueName + ". Next up is the draft; we will email you before it starts."
                        + button("Open the league", team, ""), null);
    }

    // ---- Trades. gets and gives are from the point of view of the team being told, e.g. "NVDA". -----

    public void tradeOffered(String leagueName, Team to, String fromTeamName, String gets, String gives) {
        toPlayer(to, NotificationType.TRADES, leagueName + ": a trade offer from " + fromTeamName,
                fromTeamName + " offers you a trade in " + leagueName + ".\n\nYou get " + gets + ".\nYou give " + gives + "."
                        + button("Answer the offer", to, "/trades"), null);
    }

    // effectiveMonth says when the swap counts, e.g. "January 2027"; null leaves that out.
    public void tradeAccepted(String leagueName, Team to, String otherTeamName, String gets, String gives,
                              String effectiveMonth) {
        toPlayer(to, NotificationType.TRADES, leagueName + ": your trade with " + otherTeamName + " is accepted",
                "Your trade with " + otherTeamName + " in " + leagueName + " is accepted.\n\nYou get " + gets + ".\nYou give "
                        + gives + "." + (effectiveMonth == null ? "" : "\n\nIt counts from " + effectiveMonth + ".")
                        + button("See your trades", to, "/trades"), null);
    }

    public void tradeVetoed(String leagueName, Team to, String otherTeamName, String gets, String gives) {
        toPlayer(to, NotificationType.TRADES, leagueName + ": your trade was vetoed",
                "The commissioner of " + leagueName + " vetoed your trade with " + otherTeamName + " (your " + gives + " for "
                        + gets + "). Both rosters stay as they were." + button("See your trades", to, "/trades"), null);
    }

    // ------------------------------------------------------------------------------------------------

    private void toPlayer(Team team, NotificationType type, String subject, String body, String onceKey) {
        if (reachable(team)) {
            center.tell(team.getOwnerEmail(), type, subject, body, onceKey);
        }
    }

    private static boolean reachable(Team team) {
        return !team.isBot() && team.getOwnerEmail() != null;
    }

    private String button(String label, Team team, String page) {
        return "\n\n" + label + ": " + center.link("/leagues/" + team.getLeagueId() + page);
    }

    private static String signed(double points) {
        return String.format(Locale.US, "%+.1f", points);
    }

    private static String clock(int seconds) {
        if (seconds < 120) {
            return seconds + " seconds";
        }
        if (seconds % 3600 == 0) {
            return seconds == 3600 ? "1 hour" : seconds / 3600 + " hours";
        }
        return seconds / 60 + " minutes" + (seconds % 60 == 0 ? "" : " " + seconds % 60 + " seconds");
    }

    static String ordinal(int n) {
        int tens = n % 100;
        String suffix = tens >= 11 && tens <= 13 ? "th" : switch (n % 10) {
            case 1 -> "st";
            case 2 -> "nd";
            case 3 -> "rd";
            default -> "th";
        };
        return n + suffix;
    }
}
