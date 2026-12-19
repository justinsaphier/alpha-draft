package com.alphadraft.skeleton.league.insights;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// A league's scored months, loaded once, so the recap and the power rankings are plain arithmetic.
// points and calls have one entry per scored month; labels covers the whole season.
public record LeagueHistory(List<Member> teams, List<String> labels, List<Map<Long, Double>> points,
                            List<List<Call>> calls, List<Drafted> draft) {

    // A team and who runs it. The owner fields are null for a bot.
    public record Member(long id, String name, String color, boolean bot, Long ownerId, String ownerName) {
    }

    // One stock a team called in a month. returnPct is the stock's own move, in percent.
    public record Call(long teamId, String ticker, String name, String direction, boolean levered, double returnPct,
                       double points) {

        boolean isShort() {
            return "SHORT".equals(direction);
        }

        boolean right() {
            return points > 0;
        }
    }

    public record Drafted(long teamId, String ticker, String name, int round, int overall) {
    }

    // A team's place in the table after a month, ranked as the standings are: total, then best month.
    record Place(int rank, long teamId, double total) {
    }

    int scored() {
        return points.size();
    }

    Map<Long, Member> byId() {
        Map<Long, Member> out = new HashMap<>();
        teams.forEach(team -> out.put(team.id(), team));
        return out;
    }

    Map<Long, List<Call>> callsByTeam(int month) {
        Map<Long, List<Call>> out = new HashMap<>();
        teams.forEach(team -> out.put(team.id(), calls.get(month).stream().filter(c -> c.teamId() == team.id()).toList()));
        return out;
    }

    // Season totals up to and including a month.
    Map<Long, Double> totals(int month) {
        Map<Long, Double> out = new LinkedHashMap<>();
        for (Member team : teams) {
            out.put(team.id(), points.subList(0, month + 1).stream().mapToDouble(m -> m.get(team.id())).sum());
        }
        return out;
    }

    Map<Long, Place> table(int month) {
        Map<Long, Double> totals = totals(month);
        Comparator<Member> order = Comparator.comparingDouble((Member t) -> totals.get(t.id()))
                .thenComparingDouble(t -> points.subList(0, month + 1).stream().mapToDouble(m -> m.get(t.id())).max().orElse(0))
                .reversed().thenComparingLong(Member::id);
        List<Member> ranked = teams.stream().sorted(order).toList();
        Map<Long, Place> out = new LinkedHashMap<>();
        for (int i = 0; i < ranked.size(); i++) {
            long id = ranked.get(i).id();
            out.put(id, new Place(i + 1, id, totals.get(id)));
        }
        return out;
    }

    // The teams by one month's points, best first.
    List<Member> finish(int month) {
        Map<Long, Double> scores = points.get(month);
        return teams.stream().sorted(Comparator.comparingDouble((Member t) -> scores.get(t.id())).reversed()
                .thenComparingLong(Member::id)).toList();
    }
}
