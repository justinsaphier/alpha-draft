package com.alphadraft.skeleton.league;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Turns one audit row into a sentence for the league's feed, in pieces, so the page can link the teams
// and tickers in it. The audit log keeps only text, so the teams are found by name: one renamed since
// then stays plain text. Wording it does not know is shown as it was written.
final class ActivityLine {

    // Plain text, or a name to link: teamId is set on a team's name and ticker on a stock's.
    record Part(String text, Long teamId, String ticker) {
    }

    private static final String MONTH = "([A-Z][a-z]{2} \\d{4})";
    private static final String TICKER = "([A-Z0-9.\\-]+)";
    private static final String TICKERS = "([A-Z0-9.\\-]+(?: \\+ [A-Z0-9.\\-]+)*)";
    private static final Pattern CALLS = Pattern.compile("(.+) (?:saved|confirmed) " + MONTH + " calls");
    private static final Pattern LOCK = Pattern.compile(MONTH + " calls are locked");
    private static final Pattern PICK = Pattern.compile("(.+) drafted " + TICKER + "( in round .+)");
    private static final Pattern TIMER_PICK = Pattern.compile("Timer ran out: " + TICKER + " drafted for (.+)( in round .+)");
    private static final Pattern TRADE = Pattern.compile("(.+) traded " + TICKERS + " to (.+) for " + TICKERS + "(, from .+)?");
    private static final Pattern MOVE = Pattern.compile("(.+)( added | dropped )" + TICKER + "( off waivers)?(, from " + MONTH + ")?");
    private static final Pattern RENAME = Pattern.compile("(.+) is now called (.+)");
    private static final Pattern SCORE = Pattern.compile(MONTH + " is final\\. ?(.*)");

    private final List<Part> parts = new ArrayList<>();
    private final Collection<Team> teams;
    private Team actor;
    private String month;

    private ActivityLine(Collection<Team> teams) {
        this.teams = teams;
    }

    static ActivityLine of(String action, String detail, Collection<Team> teams, boolean manager) {
        ActivityLine line = new ActivityLine(teams);
        if (!line.writeKnown(action, detail, manager)) {
            line.startingWithATeam(detail);
        }
        return line;
    }

    List<Part> parts() {
        return parts;
    }

    String message() {
        StringBuilder out = new StringBuilder();
        parts.forEach(part -> out.append(part.text()));
        return out.toString();
    }

    // The team that did it, when there is one and it still has that name.
    Team actor() {
        return actor;
    }

    // "Dec 2026" when the line is about a month that locked or was scored.
    String month() {
        return month;
    }

    // False, with nothing written, when the sentence is best shown as it is.
    private boolean writeKnown(String action, String detail, boolean manager) {
        return switch (action) {
            case "CALLS" -> calls(CALLS.matcher(detail));
            case "LOCK" -> lock(LOCK.matcher(detail));
            case "PICK" -> timerPick(TIMER_PICK.matcher(detail)) || pick(PICK.matcher(detail));
            case "TRADE" -> trade(TRADE.matcher(detail));
            case "ADD", "DROP" -> move(MOVE.matcher(detail));
            case "SCORE" -> score(SCORE.matcher(detail));
            // Written with the raw settings in it, a UTC draft time included.
            case "SETTINGS" -> detail.startsWith("League \"") ? text("The commissioner updated the league's settings")
                    : rename(RENAME.matcher(detail));
            case "CREATE" -> text("The league was created");
            case "OVERRIDE" -> !manager && text("The commissioner corrected a closing price");
            default -> false;
        };
    }

    private boolean calls(Matcher m) {
        return m.matches() && team(m.group(1)) && text(" locked in their " + m.group(2) + " calls");
    }

    private boolean lock(Matcher m) {
        if (!m.matches()) {
            return false;
        }
        month = m.group(1);
        return text(month + " calls are locked. Every team's calls are now open to see.");
    }

    // The app did this one, not the team, so there is no actor and the team's owner hears about it.
    private boolean timerPick(Matcher m) {
        boolean written = m.matches() && text("Time ran out, so ") && ticker(m.group(1)) && text(" was drafted for ")
                && team(m.group(2)) && text(m.group(3));
        actor = written ? null : actor;
        return written;
    }

    private boolean pick(Matcher m) {
        return m.matches() && team(m.group(1).replaceFirst(" \\(bot\\)$", "")) && text(" drafted ") && ticker(m.group(2))
                && text(m.group(3));
    }

    private boolean trade(Matcher m) {
        return m.matches() && team(m.group(1)) && text(" traded ") && tickers(m.group(2)) && text(" to ") && team(m.group(3))
                && text(" for ") && tickers(m.group(4)) && text(m.group(5));
    }

    private boolean move(Matcher m) {
        return m.matches() && team(m.group(1)) && text(m.group(2)) && ticker(m.group(3)) && text(m.group(4)) && text(m.group(5));
    }

    private boolean score(Matcher m) {
        if (!m.matches()) {
            return false;
        }
        month = m.group(1);
        return text(month + " has been scored. " + m.group(2));
    }

    // The team goes by its new name now, so that is the one to link.
    private boolean rename(Matcher m) {
        return m.matches() && find(m.group(2)) != null && text(m.group(1) + " is now called ") && team(m.group(2));
    }

    // "Hedge Hogs joined the league": the longest team name the sentence starts with becomes a link.
    private void startingWithATeam(String detail) {
        Team found = null;
        for (Team team : teams) {
            if (detail.startsWith(team.getName() + " ") && (found == null || team.getName().length() > found.getName().length())) {
                found = team;
            }
        }
        if (found == null) {
            text(detail);
        } else {
            team(found.getName());
            text(detail.substring(found.getName().length()));
        }
    }

    private Team find(String name) {
        return teams.stream().filter(team -> team.getName().equals(name)).findFirst().orElse(null);
    }

    // These add a piece and return true, so a sentence reads as one expression above.

    private boolean team(String name) {
        Team team = find(name);
        actor = actor == null ? team : actor;
        return parts.add(new Part(name, team == null ? null : team.getId(), null));
    }

    private boolean tickers(String joined) {
        String[] each = joined.split(" \\+ ");
        for (int i = 0; i < each.length; i++) {
            text(i == 0 ? null : " + ");
            ticker(each[i]);
        }
        return true;
    }

    private boolean ticker(String ticker) {
        return parts.add(new Part(ticker, null, ticker));
    }

    private boolean text(String text) {
        if (text != null && !text.isEmpty()) {
            parts.add(new Part(text, null, null));
        }
        return true;
    }
}
