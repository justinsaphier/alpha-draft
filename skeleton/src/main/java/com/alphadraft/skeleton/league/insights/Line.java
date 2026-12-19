package com.alphadraft.skeleton.league.insights;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

// A sentence whose team and stock names can be links. text is the whole sentence, for copying; parts
// are the same words in order, with a teamId or a ticker on the ones to link.
public record Line(String text, List<Part> parts) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Part(String text, Long teamId, String ticker) {
    }

    static Line of(Object... words) {
        List<Part> parts = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        for (Object word : words) {
            Part part = word instanceof Part given ? given : new Part(String.valueOf(word), null, null);
            if (!part.text().isEmpty()) {
                parts.add(part);
                text.append(part.text());
            }
        }
        return new Line(text.toString(), parts);
    }

    static Part team(LeagueHistory.Member team) {
        return new Part(team.name(), team.id(), null);
    }

    static Part stock(String ticker) {
        return new Part(ticker, null, ticker);
    }

    // "Hedge Hogs" -> "Hedge Hogs'", "Buy the Dip" -> "Buy the Dip's". Goes after the team's link.
    static String possessive(LeagueHistory.Member team) {
        return team.name().toLowerCase(Locale.ROOT).endsWith("s") ? "'" : "'s";
    }

    // "+12.3", "-4.0". Never "-0.0".
    static String points(double value) {
        return String.format(Locale.US, "%+.1f", Math.abs(value) < 0.05 ? 0 : value);
    }

    static String percent(double value) {
        return points(value) + "%";
    }

    // A distance, without a sign.
    static String gap(double value) {
        return String.format(Locale.US, "%.1f", Math.abs(value));
    }

    static String ordinal(int n) {
        String end = n % 100 >= 11 && n % 100 <= 13 ? "th" : switch (n % 10) {
            case 1 -> "st";
            case 2 -> "nd";
            case 3 -> "rd";
            default -> "th";
        };
        return n + end;
    }

    static String count(int n, String thing) {
        return n + " " + thing + (n == 1 ? "" : "s");
    }
}
