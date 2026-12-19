package com.alphadraft.skeleton.league.insights;

import com.alphadraft.skeleton.league.insights.LeagueHistory.Call;
import com.alphadraft.skeleton.league.insights.LeagueHistory.Member;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

// Who is really the best team. Half the score is the season total, a quarter the latest month and a
// quarter the all-play record. Each is the share of the league a team is ahead of, so one huge month
// cannot buy first place. Pure arithmetic over a LeagueHistory.
final class PowerRankings {

    static final double SEASON = 0.5;
    static final double LATEST = 0.25;
    static final double ALL_PLAY = 0.25;

    // score is 0 to 100. move is how many places the team rose since the month before (0 in the first).
    record Row(int rank, Member team, double score, double seasonPoints, double monthPoints, AllPlay allPlay, int move,
               int standing, Line blurb) {
    }

    // The market measured against the same teams. after is how many teams it would rank behind.
    record Benchmark(double score, double seasonPoints, double monthPoints, AllPlay allPlay, int after) {
    }

    private PowerRankings() {
    }

    private record Scored(Member team, double score, double season, AllPlay allPlay) {
    }

    // market holds the benchmark's points for each month, null where they are not known.
    static List<Row> of(LeagueHistory history, int month, List<Double> market) {
        List<Scored> now = scored(history, month);
        Map<Long, Integer> before = new HashMap<>();
        if (month > 0) {
            List<Scored> old = scored(history, month - 1);
            for (int i = 0; i < old.size(); i++) {
                before.put(old.get(i).team().id(), i + 1);
            }
        }
        Map<Long, LeagueHistory.Place> table = history.table(month);
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < now.size(); i++) {
            Scored s = now.get(i);
            long id = s.team().id();
            rows.add(new Row(i + 1, s.team(), s.score() * 100, s.season(), history.points().get(month).get(id), s.allPlay(),
                    before.getOrDefault(id, i + 1) - (i + 1), table.get(id).rank(), null));
        }
        return withBlurbs(history, month, market, rows);
    }

    // Null unless the market's points are known for every month so far.
    static Benchmark benchmark(LeagueHistory history, int month, List<Double> market, List<Row> rows) {
        if (!known(market, month)) {
            return null;
        }
        double season = market.subList(0, month + 1).stream().mapToDouble(Double::doubleValue).sum();
        double latest = market.get(month);
        AllPlay allPlay = AllPlay.NONE;
        for (int m = 0; m <= month; m++) {
            allPlay = allPlay.plus(AllPlay.against(market.get(m), history.points().get(m).values()));
        }
        double score = 100 * (SEASON * AllPlay.against(season, history.totals(month).values()).share()
                + LATEST * AllPlay.against(latest, history.points().get(month).values()).share()
                + ALL_PLAY * allPlay.share());
        int after = (int) rows.stream().filter(row -> row.score() >= score).count();
        return new Benchmark(score, season, latest, allPlay, after);
    }

    private static boolean known(List<Double> market, int month) {
        return market.subList(0, month + 1).stream().allMatch(Objects::nonNull);
    }

    private static List<Scored> scored(LeagueHistory history, int month) {
        Map<Long, Double> totals = history.totals(month);
        List<Scored> out = new ArrayList<>();
        for (Member team : history.teams()) {
            AllPlay allPlay = AllPlay.NONE;
            for (int m = 0; m <= month; m++) {
                allPlay = allPlay.plus(AllPlay.of(team.id(), history.points().get(m)));
            }
            double score = SEASON * AllPlay.of(team.id(), totals).share()
                    + LATEST * AllPlay.of(team.id(), history.points().get(month)).share()
                    + ALL_PLAY * allPlay.share();
            out.add(new Scored(team, score, totals.get(team.id()), allPlay));
        }
        out.sort((a, b) -> {
            if (Math.abs(a.score() - b.score()) > AllPlay.SAME) {
                return Double.compare(b.score(), a.score());
            }
            int season = Double.compare(b.season(), a.season());
            return season != 0 ? season : Long.compare(a.team().id(), b.team().id());
        });
        return out;
    }

    // The one line under each team: the most telling thing about it, and where possible not the same
    // kind of thing twice in one list.

    private enum Kind { LUCK, STREAK, CARRIED, TREND, MOVER, ANCHOR, WINS, EYE, PLAIN }

    private static List<Row> withBlurbs(LeagueHistory history, int month, List<Double> market, List<Row> rows) {
        Map<Long, Double> accuracy = new HashMap<>();
        rows.forEach(row -> accuracy.put(row.team().id(), accuracy(history, month, row.team().id())));
        Map<Kind, Integer> used = new EnumMap<>(Kind.class);
        List<Row> out = new ArrayList<>();
        for (Row row : rows) {
            Map<Kind, Line> fits = fitting(history, month, market, row, accuracy);
            // The first kind not used yet, then one used once; the plain line only when nothing else fits.
            Kind chosen = fits.keySet().stream().filter(kind -> kind != Kind.PLAIN && used.getOrDefault(kind, 0) < 2)
                    .min(Comparator.comparingInt(kind -> used.getOrDefault(kind, 0))).orElse(Kind.PLAIN);
            used.merge(chosen, 1, Integer::sum);
            out.add(new Row(row.rank(), row.team(), row.score(), row.seasonPoints(), row.monthPoints(), row.allPlay(),
                    row.move(), row.standing(), fits.get(chosen)));
        }
        return out;
    }

    private static Map<Kind, Line> fitting(LeagueHistory history, int month, List<Double> market, Row row,
                                           Map<Long, Double> accuracy) {
        long id = row.team().id();
        String label = history.labels().get(month);
        int months = month + 1;
        List<Double> scores = history.points().subList(0, months).stream().map(m -> m.get(id)).toList();
        Map<Kind, Line> fits = new LinkedHashMap<>();

        int better = row.standing() - row.rank();
        if (better >= 2 && row.allPlay().share() > 0.5) {
            fits.put(Kind.LUCK, Line.of("Only " + Line.ordinal(row.standing()) + " in the standings, but "
                    + record(row.allPlay()) + " against the whole league says they are better than that."));
        } else if (better <= -2 && row.allPlay().share() < 0.5) {
            fits.put(Kind.LUCK, Line.of("Sits " + Line.ordinal(row.standing()) + " in the standings, but "
                    + record(row.allPlay()) + " against the whole league says watch out."));
        }
        if (months >= 2 && known(market, month)) {
            long beaten = 0;
            for (int m = 0; m < months; m++) {
                beaten += scores.get(m) > market.get(m) ? 1 : 0;
            }
            if (beaten == months) {
                fits.put(Kind.STREAK, Line.of("Has beaten the market in all " + months + " months."));
            } else if (beaten == 0) {
                fits.put(Kind.STREAK, Line.of("Still looking for a first month ahead of the market."));
            }
        }
        Map<String, Double> byStock = new LinkedHashMap<>();
        for (int m = 0; m < months; m++) {
            for (Call call : history.calls().get(m)) {
                if (call.teamId() == id) {
                    byStock.merge(call.ticker(), call.points(), Double::sum);
                }
            }
        }
        Comparator<Map.Entry<String, Double>> byPoints = Map.Entry.comparingByValue();
        Map.Entry<String, Double> star = byStock.entrySet().stream().max(byPoints).orElse(null);
        if (star != null && star.getValue() >= 10 && star.getValue() >= row.seasonPoints() * 0.4) {
            fits.put(Kind.CARRIED, row.seasonPoints() > 0 && star.getValue() > row.seasonPoints()
                    ? Line.of("Would be below zero without ", Line.stock(star.getKey()), " and its " + Line.points(star.getValue()) + ".")
                    : row.seasonPoints() > 0
                    ? Line.of(Line.stock(star.getKey()), " alone has brought " + Line.points(star.getValue()) + " of their "
                            + Line.points(row.seasonPoints()) + ".")
                    : Line.of(Line.stock(star.getKey()), " (" + Line.points(star.getValue()) + ") deserves better company."));
        }
        if (months >= 3) {
            double first = scores.get(month - 2);
            double second = scores.get(month - 1);
            double third = scores.get(month);
            String run = Line.points(first) + ", " + Line.points(second) + ", " + Line.points(third) + ".";
            if (first < second && second < third) {
                fits.put(Kind.TREND, Line.of("Better every month: " + run));
            } else if (first > second && second > third) {
                fits.put(Kind.TREND, Line.of("Slipping every month: " + run));
            }
        }
        if (Math.abs(row.move()) >= 2) {
            fits.put(Kind.MOVER, Line.of((row.move() > 0 ? "Up " : "Down ") + Math.abs(row.move()) + " places"
                    + ((row.move() > 0) == (row.monthPoints() > 0) ? " after " : " despite ")
                    + Line.points(row.monthPoints()) + " in " + label + "."));
        }
        Map.Entry<String, Double> anchor = byStock.entrySet().stream().min(byPoints).orElse(null);
        if (anchor != null && anchor.getValue() <= -10) {
            fits.put(Kind.ANCHOR, Line.of("Calls on ", Line.stock(anchor.getKey()), " have cost them "
                    + Line.gap(anchor.getValue()) + " points."));
        }
        List<String> won = new ArrayList<>();
        for (int m = 0; m < months; m++) {
            if (history.finish(m).get(0).id() == id) {
                won.add(history.labels().get(m));
            }
        }
        if (!won.isEmpty()) {
            fits.put(Kind.WINS, Line.of("Had the league's top score in " + join(won) + "."));
        }
        double mine = accuracy.get(id);
        if (mine > 0.5 && accuracy.values().stream().allMatch(other -> other <= mine)) {
            fits.put(Kind.EYE, Line.of("Gets " + Math.round(mine * 100) + "% of calls right, the "
                    + (accuracy.values().stream().filter(other -> other == mine).count() > 1 ? "joint best" : "best")
                    + " rate in the league."));
        }
        AllPlay latest = AllPlay.of(id, history.points().get(month));
        fits.put(Kind.PLAIN, latest.wins() == 0 && latest.ties() == 0
                ? Line.of("Finished last in " + label + ", with " + Line.points(row.monthPoints()) + ".")
                : Line.of("Outscored " + latest.wins() + " of the other " + (history.teams().size() - 1)
                + " teams in " + label + "."));
        return fits;
    }

    private static double accuracy(LeagueHistory history, int month, long teamId) {
        return history.calls().subList(0, month + 1).stream().flatMap(Collection::stream)
                .filter(call -> call.teamId() == teamId).mapToInt(call -> call.right() ? 1 : 0).average().orElse(0);
    }

    static String record(AllPlay play) {
        return play.wins() + "-" + play.losses() + (play.ties() == 0 ? "" : "-" + play.ties());
    }

    static String join(List<String> words) {
        int last = words.size() - 1;
        return last < 1 ? String.join("", words) : String.join(", ", words.subList(0, last)) + " and " + words.get(last);
    }
}
